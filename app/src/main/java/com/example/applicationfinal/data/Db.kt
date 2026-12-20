package com.example.applicationfinal.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.applicationfinal.sync.Sync
import com.example.applicationfinal.util.DateUtil
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

/**
 * 本機資料庫（也是雲端資料的離線快取）。
 * 每次寫入都會交給 [Sync] 同步到 Firestore；雲端傳回的變更用 applyRemote* 寫回，不會再上傳。
 * 私人區設定不放這裡，只存在 [Prefs]（NFR-09）。
 */
class Db private constructor(private val app: Context) : SQLiteOpenHelper(app, "care.db", null, 3) {

    companion object {
        private var instance: Db? = null

        @JvmStatic
        @Synchronized
        fun get(c: Context): Db {
            if (instance == null) instance = Db(c.applicationContext)
            return instance!!
        }

        private val RANDOM = SecureRandom()

        /** 跨手機不會重複的 ID。 */
        @JvmStatic
        fun newId(): Long {
            var id: Long
            do {
                id = RANDOM.nextLong() and 0x1FFFFFFFFFFFFFL // 53 bits，JavaScript 也能精確表示
            } while (id == 0L)
            return id
        }

        /** 由字串推出固定 ID，讓不同手機自動補出的同一個時段有相同 ID。 */
        internal fun stableId(key: String): Long {
            return try {
                val h = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(StandardCharsets.UTF_8))
                var v = 0L
                for (i in 0 until 8) v = (v shl 8) or (h[i].toLong() and 0xFF)
                v = v and 0x1FFFFFFFFFFFFFL
                if (v == 0L) 1 else v
            } catch (e: Exception) {
                newId()
            }
        }

        private fun randomCode(): String = String.format(Locale.US, "%06d", RANDOM.nextInt(1_000_000))

        private const val SLOT_COLS = "SELECT id,date,period,series,claimer_id,reminded,with_notes FROM slots"
    }

    override fun onCreate(d: SQLiteDatabase) {
        d.execSQL("CREATE TABLE users(id INTEGER PRIMARY KEY, nickname TEXT, role TEXT, created INTEGER, lang TEXT, auth_uid TEXT)")
        d.execSQL("CREATE TABLE grp(id INTEGER PRIMARY KEY AUTOINCREMENT, elder TEXT, caregiver_id INTEGER, code TEXT, code_expiry INTEGER, routine TEXT)")
        d.execSQL("CREATE TABLE records(id INTEGER PRIMARY KEY, type TEXT, sub TEXT, ts INTEGER, recorder_id INTEGER, memo_path TEXT)")
        d.execSQL("CREATE INDEX idx_records_ts ON records(ts)")
        d.execSQL("CREATE TABLE slots(id INTEGER PRIMARY KEY, date TEXT, period INTEGER, series INTEGER, claimer_id INTEGER, reminded INTEGER, with_notes INTEGER, created INTEGER)")
        d.execSQL("CREATE TABLE notes(id INTEGER PRIMARY KEY, category INTEGER, content TEXT, updated INTEGER)")
        d.execSQL("CREATE TABLE shared(id INTEGER PRIMARY KEY, kind TEXT, ts INTEGER)")
        d.execSQL("CREATE TABLE series_skip(series INTEGER, date TEXT)")
    }

    override fun onUpgrade(d: SQLiteDatabase, oldV: Int, newV: Int) {
        if (oldV < 2) {
            d.execSQL("ALTER TABLE users ADD COLUMN lang TEXT")
            d.execSQL("ALTER TABLE users ADD COLUMN auth_uid TEXT")
        }
        if (oldV < 3) d.execSQL("ALTER TABLE grp ADD COLUMN routine TEXT")
    }

    private fun push(table: String, id: Long, v: ContentValues) {
        Sync.get(app).push(table, id.toString(), v)
    }

    private fun pushDelete(table: String, id: Long) {
        Sync.get(app).delete(table, id.toString())
    }

    /** 讀出整列（上傳雲端用，不含本機欄位 memo_path）。 */
    fun row(table: String, id: Long): ContentValues? {
        readableDatabase.rawQuery("SELECT * FROM $table WHERE id=?", arrayOf("" + id)).use { c ->
            if (!c.moveToFirst()) return null
            val v = ContentValues()
            for (i in 0 until c.columnCount) {
                val col = c.getColumnName(i)
                if (col == "id" || col == "memo_path") continue
                when (c.getType(i)) {
                    Cursor.FIELD_TYPE_INTEGER -> v.put(col, c.getLong(i))
                    Cursor.FIELD_TYPE_STRING -> v.put(col, c.getString(i))
                    Cursor.FIELD_TYPE_NULL -> v.putNull(col)
                    else -> {}
                }
            }
            return v
        }
    }

    fun ids(table: String): List<Long> {
        val out = ArrayList<Long>()
        readableDatabase.rawQuery("SELECT id FROM $table", null).use { c ->
            while (c.moveToNext()) out.add(c.getLong(0))
        }
        return out
    }

    // ───────────── 雲端寫回（不會再上傳） ─────────────

    fun applyRemote(table: String, id: Long, v: ContentValues) {
        val d = writableDatabase
        v.remove("memo_path") // 語音備註只留在錄音的手機
        val n = d.update(table, v, "id=?", arrayOf("" + id))
        if (n == 0) {
            v.put("id", id)
            d.insert(table, null, v)
        }
    }

    fun applyRemoteDelete(table: String, id: Long) {
        writableDatabase.delete(table, "id=?", arrayOf("" + id))
    }

    fun applyRemoteSkip(series: Long, date: String?) {
        if (!skipped(series, date)) insertSkip(series, date)
    }

    fun applyRemoteGroup(elder: String?, caregiverId: Long, code: String?, expiry: Long, routine: String?) {
        val v = ContentValues()
        if (routine != null) v.put("routine", routine)
        v.put("elder", elder)
        v.put("caregiver_id", caregiverId)
        v.put("code", code)
        v.put("code_expiry", expiry)
        val d = writableDatabase
        if (d.update("grp", v, null, null) == 0) d.insert("grp", null, v)
    }

    // ───────────── 使用者與群組 ─────────────

    fun currentUser(): Models.User? {
        val id = Prefs.currentUserId(app)
        return if (id == 0L) null else user(id)
    }

    fun user(id: Long): Models.User? {
        readableDatabase.rawQuery("SELECT id,nickname,role FROM users WHERE id=?", arrayOf("" + id)).use { c ->
            return if (c.moveToFirst()) readUser(c) else null
        }
    }

    fun users(): List<Models.User> {
        val out = ArrayList<Models.User>()
        readableDatabase.rawQuery("SELECT id,nickname,role FROM users ORDER BY role='family', created", null).use { c ->
            while (c.moveToNext()) out.add(readUser(c))
        }
        return out
    }

    fun familyMembers(): List<Models.User> {
        val out = ArrayList<Models.User>()
        for (u in users()) if (!u.isCaregiver()) out.add(u)
        return out
    }

    fun nickname(userId: Long): String? {
        val u = user(userId)
        return if (u == null) "?" else u.nickname
    }

    /** 使用者的語言（雲端同步，讓別的手機用對方的語言寫通知）。 */
    fun userLang(id: Long): String? {
        readableDatabase.rawQuery("SELECT lang FROM users WHERE id=?", arrayOf("" + id)).use { c ->
            return if (c.moveToFirst()) c.getString(0) else null
        }
    }

    fun authUid(id: Long): String? {
        readableDatabase.rawQuery("SELECT auth_uid FROM users WHERE id=?", arrayOf("" + id)).use { c ->
            return if (c.moveToFirst()) c.getString(0) else null
        }
    }

    fun setUserLang(id: Long, lang: String) {
        Prefs.setLang(app, id, lang)
        val v = ContentValues()
        v.put("lang", lang)
        writableDatabase.update("users", v, "id=?", arrayOf("" + id))
        push("users", id, v)
    }

    private fun readUser(c: Cursor): Models.User {
        val u = Models.User()
        u.id = c.getLong(0)
        u.nickname = c.getString(1)
        u.role = c.getString(2)
        return u
    }

    fun addUser(nickname: String?, role: String?, lang: String?, authUid: String?): Long {
        val id = newId()
        val v = ContentValues()
        v.put("id", id)
        v.put("nickname", nickname)
        v.put("role", role)
        v.put("created", System.currentTimeMillis())
        v.put("lang", lang)
        v.put("auth_uid", authUid)
        writableDatabase.insert("users", null, v)
        v.remove("id")
        push("users", id, v)
        return id
    }

    fun removeUser(id: Long) {
        val uid = authUid(id)
        val d = writableDatabase
        d.delete("users", "id=?", arrayOf("" + id))
        pushDelete("users", id)
        if (uid != null) Sync.get(app).removeMember(uid)
        // 移除成員後，他認領的未來時段回到等待認領
        for (sid in idsWhere("slots", "claimer_id=?", "" + id)) claimSlot(sid, 0)
    }

    private fun idsWhere(table: String, where: String, vararg args: String): List<Long> {
        val out = ArrayList<Long>()
        readableDatabase.rawQuery("SELECT id FROM $table WHERE $where", args).use { c ->
            while (c.moveToNext()) out.add(c.getLong(0))
        }
        return out
    }

    fun group(): Models.Group? {
        readableDatabase.rawQuery("SELECT id,elder,caregiver_id,code,code_expiry FROM grp LIMIT 1", null).use { c ->
            if (!c.moveToFirst()) return null
            val g = Models.Group()
            g.id = c.getLong(0)
            g.elder = c.getString(1)
            g.caregiverId = c.getLong(2)
            g.code = c.getString(3)
            g.codeExpiry = c.getLong(4)
            return g
        }
    }

    /** 建立照顧者與群組（本機），回傳照顧者 ID。雲端群組由 Sync.createGroup 建立。 */
    fun createGroup(caregiverName: String, elder: String, lang: String): Long {
        val uid = addUser(caregiverName, Models.ROLE_CAREGIVER, lang, Sync.get(app).authUid())
        val v = ContentValues()
        v.put("elder", elder)
        v.put("caregiver_id", uid)
        v.put("code", randomCode())
        v.put("code_expiry", System.currentTimeMillis() + 7 * DateUtil.DAY)
        writableDatabase.insert("grp", null, v)
        return uid
    }

    fun setElder(elder: String) {
        val v = ContentValues()
        v.put("elder", elder)
        writableDatabase.update("grp", v, null, null)
        Sync.get(app).pushGroup()
    }

    /** 每日例行設定（JSON，見 Routine）；null 表示還沒設定過，用預設值。 */
    fun routineJson(): String? {
        readableDatabase.rawQuery("SELECT routine FROM grp LIMIT 1", null).use { c ->
            return if (c.moveToFirst()) c.getString(0) else null
        }
    }

    fun setRoutine(json: String) {
        val v = ContentValues()
        v.put("routine", json)
        writableDatabase.update("grp", v, null, null)
        Sync.get(app).pushGroup()
    }

    /** 產生新的 6 碼邀請碼，有效 7 天；舊碼立即失效（FR-03-5）。 */
    fun regenerateCode(): String {
        val old = group()
        val code = randomCode()
        val v = ContentValues()
        v.put("code", code)
        v.put("code_expiry", System.currentTimeMillis() + 7 * DateUtil.DAY)
        writableDatabase.update("grp", v, null, null)
        Sync.get(app).replaceInvite(old?.code)
        return code
    }

    /** 驗證邀請碼（單機示範版用）；正確且未過期回傳 true。 */
    fun checkCode(code: String): Boolean {
        val g = group()
        return g != null && g.code != null && g.code == code && System.currentTimeMillis() < g.codeExpiry
    }

    /** 清空本機所有群組資料（不影響雲端）。 */
    fun wipeLocal() {
        val d = writableDatabase
        for (t in arrayOf("users", "grp", "records", "slots", "notes", "shared", "series_skip")) d.delete(t, null, null)
    }

    // ───────────── 照顧紀錄 ─────────────

    fun addRecord(type: String, sub: String?, ts: Long, recorderId: Long, memoPath: String?): Long {
        val id = newId()
        val v = ContentValues()
        v.put("type", type)
        v.put("sub", sub)
        v.put("ts", ts)
        v.put("recorder_id", recorderId)
        val local = ContentValues(v)
        local.put("id", id)
        local.put("memo_path", memoPath)
        writableDatabase.insert("records", null, local)
        push("records", id, v)
        if (memoPath != null) Sync.get(app).pushMemo(id, ts, memoPath)
        return id
    }

    fun deleteRecord(id: Long) {
        val r = record(id)
        writableDatabase.delete("records", "id=?", arrayOf("" + id))
        pushDelete("records", id)
        if (r?.memoPath != null) {
            File(r.memoPath!!).delete()
            pushDelete("memos", id)
        }
    }

    /** 這筆紀錄在本機已經有語音備註檔。 */
    fun hasMemoFile(id: Long): Boolean {
        val r = record(id)
        return r?.memoPath != null && File(r.memoPath!!).isFile
    }

    /** 從雲端下載語音備註後記下本機路徑（本機欄位，不上傳）。紀錄還沒同步到時回傳 false。 */
    fun setMemoPath(id: Long, path: String): Boolean {
        val v = ContentValues()
        v.put("memo_path", path)
        return writableDatabase.update("records", v, "id=?", arrayOf("" + id)) > 0
    }

    fun updateRecordTime(id: Long, ts: Long) {
        val v = ContentValues()
        v.put("ts", ts)
        writableDatabase.update("records", v, "id=?", arrayOf("" + id))
        push("records", id, v)
    }

    fun record(id: Long): Models.CareRecord? {
        readableDatabase.rawQuery("SELECT id,type,sub,ts,recorder_id,memo_path FROM records WHERE id=?", arrayOf("" + id)).use { c ->
            return if (c.moveToFirst()) readRecord(c) else null
        }
    }

    fun records(from: Long, to: Long): List<Models.CareRecord> {
        val out = ArrayList<Models.CareRecord>()
        readableDatabase.rawQuery(
            "SELECT id,type,sub,ts,recorder_id,memo_path FROM records WHERE ts>=? AND ts<? ORDER BY ts",
            arrayOf("" + from, "" + to)
        ).use { c ->
            while (c.moveToNext()) out.add(readRecord(c))
        }
        return out
    }

    fun count(from: Long, to: Long): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM records WHERE ts>=? AND ts<?", arrayOf("" + from, "" + to)).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun count(type: String, from: Long, to: Long): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM records WHERE type=? AND ts>=? AND ts<?",
            arrayOf(type, "" + from, "" + to)
        ).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    /** 某項目最近一次紀錄的時間；沒有則回傳 0。 */
    fun lastTs(type: String): Long {
        readableDatabase.rawQuery("SELECT MAX(ts) FROM records WHERE type=?", arrayOf(type)).use { c ->
            return if (c.moveToFirst()) c.getLong(0) else 0
        }
    }

    private fun readRecord(c: Cursor): Models.CareRecord {
        val r = Models.CareRecord()
        r.id = c.getLong(0)
        r.type = c.getString(1)
        r.sub = c.getString(2)
        r.ts = c.getLong(3)
        r.recorderId = c.getLong(4)
        r.memoPath = c.getString(5)
        return r
    }

    // ───────────── 班表時段 ─────────────

    fun addSlot(date: String, period: Int, series: Long, withNotes: Boolean): Long =
        insertSlot(newId(), date, period, series, withNotes)

    private fun insertSlot(id: Long, date: String, period: Int, series: Long, withNotes: Boolean): Long {
        val v = ContentValues()
        v.put("date", date)
        v.put("period", period)
        v.put("series", series)
        v.put("claimer_id", 0)
        v.put("reminded", 0)
        v.put("with_notes", if (withNotes) 1 else 0)
        v.put("created", System.currentTimeMillis())
        val local = ContentValues(v)
        local.put("id", id)
        writableDatabase.insert("slots", null, local)
        push("slots", id, v)
        return id
    }

    fun setSeries(slotId: Long, series: Long) {
        val v = ContentValues()
        v.put("series", series)
        writableDatabase.update("slots", v, "id=?", arrayOf("" + slotId))
        push("slots", slotId, v)
    }

    fun slotExists(date: String, period: Int): Boolean {
        readableDatabase.rawQuery("SELECT 1 FROM slots WHERE date=? AND period=?", arrayOf(date, "" + period)).use { c ->
            return c.moveToFirst()
        }
    }

    fun slot(id: Long): Models.Slot? {
        readableDatabase.rawQuery("$SLOT_COLS WHERE id=?", arrayOf("" + id)).use { c ->
            return if (c.moveToFirst()) readSlot(c) else null
        }
    }

    /** 日期區間 [from, to]（含），以 yyyy-MM-dd 字串比較。 */
    fun slots(from: String, to: String): List<Models.Slot> {
        val out = ArrayList<Models.Slot>()
        readableDatabase.rawQuery("$SLOT_COLS WHERE date>=? AND date<=? ORDER BY date, period", arrayOf(from, to)).use { c ->
            while (c.moveToNext()) out.add(readSlot(c))
        }
        return out
    }

    fun slotsFrom(from: String): List<Models.Slot> = slots(from, "9999-12-31")

    fun claimSlot(id: Long, userId: Long) {
        val v = ContentValues()
        v.put("claimer_id", userId)
        writableDatabase.update("slots", v, "id=?", arrayOf("" + id))
        push("slots", id, v)
    }

    /** 只改本機（雲端已由交易更新）。 */
    fun claimSlotLocal(id: Long, userId: Long) {
        val v = ContentValues()
        v.put("claimer_id", userId)
        writableDatabase.update("slots", v, "id=?", arrayOf("" + id))
    }

    fun setReminded(id: Long) {
        val v = ContentValues()
        v.put("reminded", 1)
        writableDatabase.update("slots", v, "id=?", arrayOf("" + id))
        push("slots", id, v)
    }

    /** 刪除單一時段；若屬於每週重複系列，記下略過日期，之後不會再自動補回。 */
    fun deleteSlot(id: Long) {
        val s = slot(id)
        if (s != null && s.series > 0 && !skipped(s.series, s.date)) {
            insertSkip(s.series, s.date)
            val v = ContentValues()
            v.put("series", s.series)
            v.put("date", s.date)
            Sync.get(app).push("series_skip", s.series.toString() + "_" + s.date, v)
        }
        writableDatabase.delete("slots", "id=?", arrayOf("" + id))
        pushDelete("slots", id)
    }

    private fun insertSkip(series: Long, date: String?) {
        val v = ContentValues()
        v.put("series", series)
        v.put("date", date)
        writableDatabase.insert("series_skip", null, v)
    }

    fun skips(): List<Array<String?>> {
        val out = ArrayList<Array<String?>>()
        readableDatabase.rawQuery("SELECT series, date FROM series_skip", null).use { c ->
            while (c.moveToNext()) out.add(arrayOf("" + c.getLong(0), c.getString(1)))
        }
        return out
    }

    private fun skipped(series: Long, date: String?): Boolean {
        readableDatabase.rawQuery("SELECT 1 FROM series_skip WHERE series=? AND date=?", arrayOf("" + series, date)).use { c ->
            return c.moveToFirst()
        }
    }

    /** 刪除某系列從某日期起（含）的所有時段，並回傳被刪除的時段（用來通知認領者）。 */
    fun deleteSeriesFrom(series: Long, fromDate: String?): List<Models.Slot> {
        val gone = ArrayList<Models.Slot>()
        readableDatabase.rawQuery("$SLOT_COLS WHERE series=? AND date>=?", arrayOf("" + series, fromDate)).use { c ->
            while (c.moveToNext()) gone.add(readSlot(c))
        }
        for (s in gone) {
            writableDatabase.delete("slots", "id=?", arrayOf("" + s.id))
            pushDelete("slots", s.id)
        }
        // 停止重複：剩下（較早）的時段脫離系列，之後不再自動產生
        for (id in idsWhere("slots", "series=?", "" + series)) setSeries(id, 0)
        return gone
    }

    /** 每週重複的系列：補齊到今天起 4 週後（FR-04-8）。回傳新建的時段。 */
    fun extendSeries(): List<Long> {
        val created = ArrayList<Long>()
        val horizon = DateUtil.iso(DateUtil.addDays(System.currentTimeMillis(), 28))
        val series = ArrayList<LongArray>()
        readableDatabase.rawQuery(
            "SELECT series, MAX(date), period, with_notes FROM slots WHERE series>0 GROUP BY series", null
        ).use { c ->
            while (c.moveToNext()) {
                series.add(longArrayOf(c.getLong(0), DateUtil.parseIso(c.getString(1)), c.getInt(2).toLong(), c.getInt(3).toLong()))
            }
        }
        // 系列中被刪除的最後幾週也要算進「已產生到哪一天」
        for (s in series) {
            readableDatabase.rawQuery("SELECT MAX(date) FROM series_skip WHERE series=?", arrayOf("" + s[0])).use { c ->
                if (c.moveToFirst() && c.getString(0) != null) s[1] = Math.max(s[1], DateUtil.parseIso(c.getString(0)))
            }
        }
        for (s in series) {
            var d = DateUtil.addDays(s[1], 7)
            while (DateUtil.iso(d) <= horizon) {
                val iso = DateUtil.iso(d)
                if (!slotExists(iso, s[2].toInt()) && !skipped(s[0], iso)) {
                    // 固定 ID：不同手機同時補出同一個時段時，雲端只會有一筆
                    created.add(insertSlot(stableId(s[0].toString() + "_" + iso), iso, s[2].toInt(), s[0], s[3] == 1L))
                }
                d = DateUtil.addDays(d, 7)
            }
        }
        return created
    }

    private fun readSlot(c: Cursor): Models.Slot {
        val s = Models.Slot()
        s.id = c.getLong(0)
        s.date = c.getString(1)
        s.period = c.getInt(2)
        s.series = c.getLong(3)
        s.claimerId = c.getLong(4)
        s.reminded = c.getInt(5) == 1
        s.withNotes = c.getInt(6) == 1
        return s
    }

    // ───────────── 交接筆記 ─────────────

    fun notes(): List<Models.Note> {
        val out = ArrayList<Models.Note>()
        readableDatabase.rawQuery("SELECT id,category,content,updated FROM notes ORDER BY category, updated", null).use { c ->
            while (c.moveToNext()) {
                val n = Models.Note()
                n.id = c.getLong(0)
                n.category = c.getInt(1)
                n.content = c.getString(2)
                n.updated = c.getLong(3)
                out.add(n)
            }
        }
        return out
    }

    fun saveNote(id: Long, category: Int, content: String) {
        var noteId = id
        val v = ContentValues()
        v.put("category", category)
        v.put("content", content)
        v.put("updated", System.currentTimeMillis())
        if (noteId == 0L) {
            noteId = newId()
            val local = ContentValues(v)
            local.put("id", noteId)
            writableDatabase.insert("notes", null, local)
        } else {
            writableDatabase.update("notes", v, "id=?", arrayOf("" + noteId))
        }
        push("notes", noteId, v)
    }

    fun deleteNote(id: Long) {
        writableDatabase.delete("notes", "id=?", arrayOf("" + id))
        pushDelete("notes", id)
    }

    // ───────────── 分享給群組的說明卡（M08） ─────────────

    fun addShared(kind: String) {
        val id = newId()
        val v = ContentValues()
        v.put("kind", kind)
        v.put("ts", System.currentTimeMillis())
        val local = ContentValues(v)
        local.put("id", id)
        writableDatabase.insert("shared", null, local)
        push("shared", id, v)
    }

    fun lastShared(kind: String): Long {
        readableDatabase.rawQuery("SELECT MAX(ts) FROM shared WHERE kind=?", arrayOf(kind)).use { c ->
            return if (c.moveToFirst()) c.getLong(0) else 0
        }
    }
}
