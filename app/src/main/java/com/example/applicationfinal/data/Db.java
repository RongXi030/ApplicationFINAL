package com.example.applicationfinal.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.example.applicationfinal.sync.Sync;
import com.example.applicationfinal.util.DateUtil;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 本機資料庫（也是雲端資料的離線快取）。
 * 每次寫入都會交給 {@link Sync} 同步到 Firestore；雲端傳回的變更用 applyRemote* 寫回，不會再上傳。
 * 私人區設定不放這裡，只存在 {@link Prefs}（NFR-09）。
 */
public class Db extends SQLiteOpenHelper {

    private static Db instance;

    public static synchronized Db get(Context c) {
        if (instance == null) instance = new Db(c.getApplicationContext());
        return instance;
    }

    private final Context app;
    private static final SecureRandom RANDOM = new SecureRandom();

    private Db(Context c) {
        super(c, "care.db", null, 3);
        app = c;
    }

    /** 跨手機不會重複的 ID。 */
    public static long newId() {
        long id;
        do id = RANDOM.nextLong() & 0x1FFFFFFFFFFFFFL; while (id == 0); // 53 bits，JavaScript 也能精確表示
        return id;
    }

    /** 由字串推出固定 ID，讓不同手機自動補出的同一個時段有相同 ID。 */
    static long stableId(String key) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            long v = 0;
            for (int i = 0; i < 8; i++) v = (v << 8) | (h[i] & 0xFF);
            v &= 0x1FFFFFFFFFFFFFL;
            return v == 0 ? 1 : v;
        } catch (Exception e) {
            return newId();
        }
    }

    @Override
    public void onCreate(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE users(id INTEGER PRIMARY KEY, nickname TEXT, role TEXT, created INTEGER, lang TEXT, auth_uid TEXT)");
        d.execSQL("CREATE TABLE grp(id INTEGER PRIMARY KEY AUTOINCREMENT, elder TEXT, caregiver_id INTEGER, code TEXT, code_expiry INTEGER, routine TEXT)");
        d.execSQL("CREATE TABLE records(id INTEGER PRIMARY KEY, type TEXT, sub TEXT, ts INTEGER, recorder_id INTEGER, memo_path TEXT)");
        d.execSQL("CREATE INDEX idx_records_ts ON records(ts)");
        d.execSQL("CREATE TABLE slots(id INTEGER PRIMARY KEY, date TEXT, period INTEGER, series INTEGER, claimer_id INTEGER, reminded INTEGER, with_notes INTEGER, created INTEGER)");
        d.execSQL("CREATE TABLE notes(id INTEGER PRIMARY KEY, category INTEGER, content TEXT, updated INTEGER)");
        d.execSQL("CREATE TABLE shared(id INTEGER PRIMARY KEY, kind TEXT, ts INTEGER)");
        d.execSQL("CREATE TABLE series_skip(series INTEGER, date TEXT)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase d, int oldV, int newV) {
        if (oldV < 2) {
            d.execSQL("ALTER TABLE users ADD COLUMN lang TEXT");
            d.execSQL("ALTER TABLE users ADD COLUMN auth_uid TEXT");
        }
        if (oldV < 3) d.execSQL("ALTER TABLE grp ADD COLUMN routine TEXT");
    }

    private void push(String table, long id, ContentValues v) {
        Sync.get(app).push(table, String.valueOf(id), v);
    }

    private void pushDelete(String table, long id) {
        Sync.get(app).delete(table, String.valueOf(id));
    }

    /** 讀出整列（上傳雲端用，不含本機欄位 memo_path）。 */
    public ContentValues row(String table, long id) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT * FROM " + table + " WHERE id=?", new String[]{"" + id})) {
            if (!c.moveToFirst()) return null;
            ContentValues v = new ContentValues();
            for (int i = 0; i < c.getColumnCount(); i++) {
                String col = c.getColumnName(i);
                if (col.equals("id") || col.equals("memo_path")) continue;
                switch (c.getType(i)) {
                    case Cursor.FIELD_TYPE_INTEGER: v.put(col, c.getLong(i)); break;
                    case Cursor.FIELD_TYPE_STRING: v.put(col, c.getString(i)); break;
                    case Cursor.FIELD_TYPE_NULL: v.putNull(col); break;
                    default: break;
                }
            }
            return v;
        }
    }

    public List<Long> ids(String table) {
        List<Long> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id FROM " + table, null)) {
            while (c.moveToNext()) out.add(c.getLong(0));
        }
        return out;
    }

    // ───────────── 雲端寫回（不會再上傳） ─────────────

    public void applyRemote(String table, long id, ContentValues v) {
        SQLiteDatabase d = getWritableDatabase();
        v.remove("memo_path"); // 語音備註只留在錄音的手機
        int n = d.update(table, v, "id=?", new String[]{"" + id});
        if (n == 0) {
            v.put("id", id);
            d.insert(table, null, v);
        }
    }

    public void applyRemoteDelete(String table, long id) {
        getWritableDatabase().delete(table, "id=?", new String[]{"" + id});
    }

    public void applyRemoteSkip(long series, String date) {
        if (!skipped(series, date)) insertSkip(series, date);
    }

    public void applyRemoteGroup(String elder, long caregiverId, String code, long expiry, String routine) {
        ContentValues v = new ContentValues();
        if (routine != null) v.put("routine", routine);
        v.put("elder", elder);
        v.put("caregiver_id", caregiverId);
        v.put("code", code);
        v.put("code_expiry", expiry);
        SQLiteDatabase d = getWritableDatabase();
        if (d.update("grp", v, null, null) == 0) d.insert("grp", null, v);
    }

    // ───────────── 使用者與群組 ─────────────

    public Models.User currentUser() {
        long id = Prefs.currentUserId(app);
        return id == 0 ? null : user(id);
    }

    public Models.User user(long id) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,nickname,role FROM users WHERE id=?", new String[]{"" + id})) {
            return c.moveToFirst() ? readUser(c) : null;
        }
    }

    public List<Models.User> users() {
        List<Models.User> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,nickname,role FROM users ORDER BY role='family', created", null)) {
            while (c.moveToNext()) out.add(readUser(c));
        }
        return out;
    }

    public List<Models.User> familyMembers() {
        List<Models.User> out = new ArrayList<>();
        for (Models.User u : users()) if (!u.isCaregiver()) out.add(u);
        return out;
    }

    public String nickname(long userId) {
        Models.User u = user(userId);
        return u == null ? "?" : u.nickname;
    }

    /** 使用者的語言（雲端同步，讓別的手機用對方的語言寫通知）。 */
    public String userLang(long id) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT lang FROM users WHERE id=?", new String[]{"" + id})) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    public String authUid(long id) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT auth_uid FROM users WHERE id=?", new String[]{"" + id})) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    public void setUserLang(long id, String lang) {
        Prefs.setLang(app, id, lang);
        ContentValues v = new ContentValues();
        v.put("lang", lang);
        getWritableDatabase().update("users", v, "id=?", new String[]{"" + id});
        push("users", id, v);
    }

    private Models.User readUser(Cursor c) {
        Models.User u = new Models.User();
        u.id = c.getLong(0);
        u.nickname = c.getString(1);
        u.role = c.getString(2);
        return u;
    }

    public long addUser(String nickname, String role, String lang, String authUid) {
        long id = newId();
        ContentValues v = new ContentValues();
        v.put("id", id);
        v.put("nickname", nickname);
        v.put("role", role);
        v.put("created", System.currentTimeMillis());
        v.put("lang", lang);
        v.put("auth_uid", authUid);
        getWritableDatabase().insert("users", null, v);
        v.remove("id");
        push("users", id, v);
        return id;
    }

    public void removeUser(long id) {
        String uid = authUid(id);
        SQLiteDatabase d = getWritableDatabase();
        d.delete("users", "id=?", new String[]{"" + id});
        pushDelete("users", id);
        if (uid != null) Sync.get(app).removeMember(uid);
        // 移除成員後，他認領的未來時段回到等待認領
        for (Long sid : idsWhere("slots", "claimer_id=?", "" + id)) claimSlot(sid, 0);
    }

    private List<Long> idsWhere(String table, String where, String... args) {
        List<Long> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id FROM " + table + " WHERE " + where, args)) {
            while (c.moveToNext()) out.add(c.getLong(0));
        }
        return out;
    }

    public Models.Group group() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,elder,caregiver_id,code,code_expiry FROM grp LIMIT 1", null)) {
            if (!c.moveToFirst()) return null;
            Models.Group g = new Models.Group();
            g.id = c.getLong(0);
            g.elder = c.getString(1);
            g.caregiverId = c.getLong(2);
            g.code = c.getString(3);
            g.codeExpiry = c.getLong(4);
            return g;
        }
    }

    /** 建立照顧者與群組（本機），回傳照顧者 ID。雲端群組由 Sync.createGroup 建立。 */
    public long createGroup(String caregiverName, String elder, String lang) {
        long uid = addUser(caregiverName, Models.ROLE_CAREGIVER, lang, Sync.get(app).authUid());
        ContentValues v = new ContentValues();
        v.put("elder", elder);
        v.put("caregiver_id", uid);
        v.put("code", randomCode());
        v.put("code_expiry", System.currentTimeMillis() + 7 * DateUtil.DAY);
        getWritableDatabase().insert("grp", null, v);
        return uid;
    }

    public void setElder(String elder) {
        ContentValues v = new ContentValues();
        v.put("elder", elder);
        getWritableDatabase().update("grp", v, null, null);
        Sync.get(app).pushGroup();
    }

    /** 每日例行設定（JSON，見 Routine）；null 表示還沒設定過，用預設值。 */
    public String routineJson() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT routine FROM grp LIMIT 1", null)) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }

    public void setRoutine(String json) {
        ContentValues v = new ContentValues();
        v.put("routine", json);
        getWritableDatabase().update("grp", v, null, null);
        Sync.get(app).pushGroup();
    }

    private static String randomCode() {
        return String.format(Locale.US, "%06d", RANDOM.nextInt(1_000_000));
    }

    /** 產生新的 6 碼邀請碼，有效 7 天；舊碼立即失效（FR-03-5）。 */
    public String regenerateCode() {
        Models.Group old = group();
        String code = randomCode();
        ContentValues v = new ContentValues();
        v.put("code", code);
        v.put("code_expiry", System.currentTimeMillis() + 7 * DateUtil.DAY);
        getWritableDatabase().update("grp", v, null, null);
        Sync.get(app).replaceInvite(old == null ? null : old.code);
        return code;
    }

    /** 驗證邀請碼（單機示範版用）；正確且未過期回傳 true。 */
    public boolean checkCode(String code) {
        Models.Group g = group();
        return g != null && g.code != null && g.code.equals(code) && System.currentTimeMillis() < g.codeExpiry;
    }

    /** 清空本機所有群組資料（不影響雲端）。 */
    public void wipeLocal() {
        SQLiteDatabase d = getWritableDatabase();
        for (String t : new String[]{"users", "grp", "records", "slots", "notes", "shared", "series_skip"}) d.delete(t, null, null);
    }

    // ───────────── 照顧紀錄 ─────────────

    public long addRecord(String type, String sub, long ts, long recorderId, String memoPath) {
        long id = newId();
        ContentValues v = new ContentValues();
        v.put("type", type);
        v.put("sub", sub);
        v.put("ts", ts);
        v.put("recorder_id", recorderId);
        ContentValues local = new ContentValues(v);
        local.put("id", id);
        local.put("memo_path", memoPath);
        getWritableDatabase().insert("records", null, local);
        push("records", id, v);
        if (memoPath != null) Sync.get(app).pushMemo(id, ts, memoPath);
        return id;
    }

    public void deleteRecord(long id) {
        Models.CareRecord r = record(id);
        getWritableDatabase().delete("records", "id=?", new String[]{"" + id});
        pushDelete("records", id);
        if (r != null && r.memoPath != null) {
            //noinspection ResultOfMethodCallIgnored
            new java.io.File(r.memoPath).delete();
            pushDelete("memos", id);
        }
    }

    /** 這筆紀錄在本機已經有語音備註檔。 */
    public boolean hasMemoFile(long id) {
        Models.CareRecord r = record(id);
        return r != null && r.memoPath != null && new java.io.File(r.memoPath).isFile();
    }

    /** 從雲端下載語音備註後記下本機路徑（本機欄位，不上傳）。紀錄還沒同步到時回傳 false。 */
    public boolean setMemoPath(long id, String path) {
        ContentValues v = new ContentValues();
        v.put("memo_path", path);
        return getWritableDatabase().update("records", v, "id=?", new String[]{"" + id}) > 0;
    }

    public void updateRecordTime(long id, long ts) {
        ContentValues v = new ContentValues();
        v.put("ts", ts);
        getWritableDatabase().update("records", v, "id=?", new String[]{"" + id});
        push("records", id, v);
    }

    public Models.CareRecord record(long id) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,type,sub,ts,recorder_id,memo_path FROM records WHERE id=?", new String[]{"" + id})) {
            return c.moveToFirst() ? readRecord(c) : null;
        }
    }

    public List<Models.CareRecord> records(long from, long to) {
        List<Models.CareRecord> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,type,sub,ts,recorder_id,memo_path FROM records WHERE ts>=? AND ts<? ORDER BY ts",
                new String[]{"" + from, "" + to})) {
            while (c.moveToNext()) out.add(readRecord(c));
        }
        return out;
    }

    public int count(long from, long to) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM records WHERE ts>=? AND ts<?",
                new String[]{"" + from, "" + to})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    public int count(String type, long from, long to) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM records WHERE type=? AND ts>=? AND ts<?",
                new String[]{type, "" + from, "" + to})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    /** 某項目最近一次紀錄的時間；沒有則回傳 0。 */
    public long lastTs(String type) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT MAX(ts) FROM records WHERE type=?", new String[]{type})) {
            return c.moveToFirst() ? c.getLong(0) : 0;
        }
    }

    private Models.CareRecord readRecord(Cursor c) {
        Models.CareRecord r = new Models.CareRecord();
        r.id = c.getLong(0);
        r.type = c.getString(1);
        r.sub = c.getString(2);
        r.ts = c.getLong(3);
        r.recorderId = c.getLong(4);
        r.memoPath = c.getString(5);
        return r;
    }

    // ───────────── 班表時段 ─────────────

    public long addSlot(String date, int period, long series, boolean withNotes) {
        return insertSlot(newId(), date, period, series, withNotes);
    }

    private long insertSlot(long id, String date, int period, long series, boolean withNotes) {
        ContentValues v = new ContentValues();
        v.put("date", date);
        v.put("period", period);
        v.put("series", series);
        v.put("claimer_id", 0);
        v.put("reminded", 0);
        v.put("with_notes", withNotes ? 1 : 0);
        v.put("created", System.currentTimeMillis());
        ContentValues local = new ContentValues(v);
        local.put("id", id);
        getWritableDatabase().insert("slots", null, local);
        push("slots", id, v);
        return id;
    }

    public void setSeries(long slotId, long series) {
        ContentValues v = new ContentValues();
        v.put("series", series);
        getWritableDatabase().update("slots", v, "id=?", new String[]{"" + slotId});
        push("slots", slotId, v);
    }

    public boolean slotExists(String date, int period) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT 1 FROM slots WHERE date=? AND period=?",
                new String[]{date, "" + period})) {
            return c.moveToFirst();
        }
    }

    public Models.Slot slot(long id) {
        try (Cursor c = getReadableDatabase().rawQuery(SLOT_COLS + " WHERE id=?", new String[]{"" + id})) {
            return c.moveToFirst() ? readSlot(c) : null;
        }
    }

    /** 日期區間 [from, to]（含），以 yyyy-MM-dd 字串比較。 */
    public List<Models.Slot> slots(String from, String to) {
        List<Models.Slot> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(SLOT_COLS + " WHERE date>=? AND date<=? ORDER BY date, period",
                new String[]{from, to})) {
            while (c.moveToNext()) out.add(readSlot(c));
        }
        return out;
    }

    public List<Models.Slot> slotsFrom(String from) {
        return slots(from, "9999-12-31");
    }

    public void claimSlot(long id, long userId) {
        ContentValues v = new ContentValues();
        v.put("claimer_id", userId);
        getWritableDatabase().update("slots", v, "id=?", new String[]{"" + id});
        push("slots", id, v);
    }

    /** 只改本機（雲端已由交易更新）。 */
    public void claimSlotLocal(long id, long userId) {
        ContentValues v = new ContentValues();
        v.put("claimer_id", userId);
        getWritableDatabase().update("slots", v, "id=?", new String[]{"" + id});
    }

    public void setReminded(long id) {
        ContentValues v = new ContentValues();
        v.put("reminded", 1);
        getWritableDatabase().update("slots", v, "id=?", new String[]{"" + id});
        push("slots", id, v);
    }

    /** 刪除單一時段；若屬於每週重複系列，記下略過日期，之後不會再自動補回。 */
    public void deleteSlot(long id) {
        Models.Slot s = slot(id);
        if (s != null && s.series > 0 && !skipped(s.series, s.date)) {
            insertSkip(s.series, s.date);
            ContentValues v = new ContentValues();
            v.put("series", s.series);
            v.put("date", s.date);
            Sync.get(app).push("series_skip", s.series + "_" + s.date, v);
        }
        getWritableDatabase().delete("slots", "id=?", new String[]{"" + id});
        pushDelete("slots", id);
    }

    private void insertSkip(long series, String date) {
        ContentValues v = new ContentValues();
        v.put("series", series);
        v.put("date", date);
        getWritableDatabase().insert("series_skip", null, v);
    }

    public List<String[]> skips() {
        List<String[]> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT series, date FROM series_skip", null)) {
            while (c.moveToNext()) out.add(new String[]{"" + c.getLong(0), c.getString(1)});
        }
        return out;
    }

    private boolean skipped(long series, String date) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT 1 FROM series_skip WHERE series=? AND date=?",
                new String[]{"" + series, date})) {
            return c.moveToFirst();
        }
    }

    /** 刪除某系列從某日期起（含）的所有時段，並回傳被刪除的時段（用來通知認領者）。 */
    public List<Models.Slot> deleteSeriesFrom(long series, String fromDate) {
        List<Models.Slot> gone = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(SLOT_COLS + " WHERE series=? AND date>=?",
                new String[]{"" + series, fromDate})) {
            while (c.moveToNext()) gone.add(readSlot(c));
        }
        for (Models.Slot s : gone) {
            getWritableDatabase().delete("slots", "id=?", new String[]{"" + s.id});
            pushDelete("slots", s.id);
        }
        // 停止重複：剩下（較早）的時段脫離系列，之後不再自動產生
        for (Long id : idsWhere("slots", "series=?", "" + series)) setSeries(id, 0);
        return gone;
    }

    /** 每週重複的系列：補齊到今天起 4 週後（FR-04-8）。回傳新建的時段。 */
    public List<Long> extendSeries() {
        List<Long> created = new ArrayList<>();
        String horizon = DateUtil.iso(DateUtil.addDays(System.currentTimeMillis(), 28));
        List<long[]> series = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT series, MAX(date), period, with_notes FROM slots WHERE series>0 GROUP BY series", null)) {
            while (c.moveToNext()) {
                series.add(new long[]{c.getLong(0), DateUtil.parseIso(c.getString(1)), c.getInt(2), c.getInt(3)});
            }
        }
        // 系列中被刪除的最後幾週也要算進「已產生到哪一天」
        for (long[] s : series) {
            try (Cursor c = getReadableDatabase().rawQuery("SELECT MAX(date) FROM series_skip WHERE series=?", new String[]{"" + s[0]})) {
                if (c.moveToFirst() && c.getString(0) != null) s[1] = Math.max(s[1], DateUtil.parseIso(c.getString(0)));
            }
        }
        for (long[] s : series) {
            long d = DateUtil.addDays(s[1], 7);
            while (DateUtil.iso(d).compareTo(horizon) <= 0) {
                String iso = DateUtil.iso(d);
                if (!slotExists(iso, (int) s[2]) && !skipped(s[0], iso)) {
                    // 固定 ID：不同手機同時補出同一個時段時，雲端只會有一筆
                    created.add(insertSlot(stableId(s[0] + "_" + iso), iso, (int) s[2], s[0], s[3] == 1));
                }
                d = DateUtil.addDays(d, 7);
            }
        }
        return created;
    }

    private static final String SLOT_COLS = "SELECT id,date,period,series,claimer_id,reminded,with_notes FROM slots";

    private Models.Slot readSlot(Cursor c) {
        Models.Slot s = new Models.Slot();
        s.id = c.getLong(0);
        s.date = c.getString(1);
        s.period = c.getInt(2);
        s.series = c.getLong(3);
        s.claimerId = c.getLong(4);
        s.reminded = c.getInt(5) == 1;
        s.withNotes = c.getInt(6) == 1;
        return s;
    }

    // ───────────── 交接筆記 ─────────────

    public List<Models.Note> notes() {
        List<Models.Note> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,category,content,updated FROM notes ORDER BY category, updated", null)) {
            while (c.moveToNext()) {
                Models.Note n = new Models.Note();
                n.id = c.getLong(0);
                n.category = c.getInt(1);
                n.content = c.getString(2);
                n.updated = c.getLong(3);
                out.add(n);
            }
        }
        return out;
    }

    public void saveNote(long id, int category, String content) {
        ContentValues v = new ContentValues();
        v.put("category", category);
        v.put("content", content);
        v.put("updated", System.currentTimeMillis());
        if (id == 0) {
            id = newId();
            ContentValues local = new ContentValues(v);
            local.put("id", id);
            getWritableDatabase().insert("notes", null, local);
        } else {
            getWritableDatabase().update("notes", v, "id=?", new String[]{"" + id});
        }
        push("notes", id, v);
    }

    public void deleteNote(long id) {
        getWritableDatabase().delete("notes", "id=?", new String[]{"" + id});
        pushDelete("notes", id);
    }

    // ───────────── 分享給群組的說明卡（M08） ─────────────

    public void addShared(String kind) {
        long id = newId();
        ContentValues v = new ContentValues();
        v.put("kind", kind);
        v.put("ts", System.currentTimeMillis());
        ContentValues local = new ContentValues(v);
        local.put("id", id);
        getWritableDatabase().insert("shared", null, local);
        push("shared", id, v);
    }

    public long lastShared(String kind) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT MAX(ts) FROM shared WHERE kind=?", new String[]{kind})) {
            return c.moveToFirst() ? c.getLong(0) : 0;
        }
    }
}
