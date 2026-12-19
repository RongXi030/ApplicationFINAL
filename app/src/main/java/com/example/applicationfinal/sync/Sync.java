package com.example.applicationfinal.sync;

import android.content.ContentValues;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.applicationfinal.data.Db;
import com.example.applicationfinal.data.Models;
import com.example.applicationfinal.data.Prefs;
import com.example.applicationfinal.notify.Notifier;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.Blob;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentChange;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Firebase 雲端同步。
 * <pre>
 * invites/{6碼}                     → gid、到期時間（家人用邀請碼找到群組）
 * groups/{gid}                      → 長輩稱呼、照顧者 ID、邀請碼、到期時間、ownerUid
 * groups/{gid}/members/{authUid}    → 群組成員（安全規則用來判斷誰能讀寫）
 * groups/{gid}/users|records|slots|notes|shared|series_skip/{id}
 * groups/{gid}/notifs/{id}          → 給某位成員的通知，對方手機收到後顯示並刪除
 * groups/{gid}/memos/{紀錄 ID}       → 照顧紀錄的語音備註（Blob），只有照顧者的手機會下載
 * </pre>
 * 私人區（疲勞提醒、小幫手、密碼）完全不經過這裡（NFR-09）。
 * 沒有 google-services.json 時 enabled()=false，所有方法都不做事，App 以單機示範版執行。
 */
public final class Sync {
    private static final String TAG = "Sync";
    private static Sync instance;

    public static synchronized Sync get(Context c) {
        if (instance == null) instance = new Sync(c.getApplicationContext());
        return instance;
    }

    public static final int OK = 0, TAKEN = 1, OFFLINE = 2, BAD_CODE = 3;

    public interface Result { void done(int result); }

    private static final String[] TABLES = {"users", "records", "slots", "notes", "shared", "series_skip"};

    private final Context app;
    private final boolean enabled;
    private final List<ListenerRegistration> regs = new ArrayList<>();
    private ListenerRegistration notifReg;
    private long notifUser;
    private final List<Runnable> changeListeners = new CopyOnWriteArrayList<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Set<String> shownNotifs = new HashSet<>();
    private boolean resetPending;

    private Sync(Context c) {
        app = c;
        enabled = !FirebaseApp.getApps(c).isEmpty();
        if (enabled && com.example.applicationfinal.BuildConfig.USE_EMULATOR) {
            // 只在測試建置使用。先在電腦執行 adb reverse tcp:8080 tcp:8080 與 adb reverse tcp:9099 tcp:9099
            FirebaseFirestore.getInstance().useEmulator("127.0.0.1", 8080);
            FirebaseAuth.getInstance().useEmulator("127.0.0.1", 9099);
        }
    }

    /** 有 Firebase 設定檔。 */
    public boolean enabled() { return enabled; }

    /** 已連上雲端群組。 */
    public boolean connected() { return enabled && !Prefs.cloudGid(app).isEmpty(); }

    private FirebaseFirestore fs() { return FirebaseFirestore.getInstance(); }

    public String authUid() {
        if (!enabled) return null;
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        return u == null ? null : u.getUid();
    }

    private Task<String> ensureAuth() {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u != null) return Tasks.forResult(u.getUid());
        return FirebaseAuth.getInstance().signInAnonymously().continueWith(t -> {
            if (!t.isSuccessful() || t.getResult().getUser() == null) throw t.getException() != null ? t.getException() : new Exception("auth");
            return t.getResult().getUser().getUid();
        });
    }

    private DocumentReference groupDoc() { return fs().collection("groups").document(Prefs.cloudGid(app)); }

    private CollectionReference col(String table) { return groupDoc().collection(table); }

    // ───────────── 啟動 ─────────────

    /** App 啟動時呼叫：登入、開始監聽；舊的單機群組會自動上傳成雲端群組。 */
    public void start() {
        if (!enabled) return;
        ensureAuth().addOnSuccessListener(uid -> {
            if (connected()) {
                listen();
            } else {
                Models.User me = Db.get(app).currentUser();
                if (me != null && me.isCaregiver() && Db.get(app).group() != null) createGroup(null);
            }
        }).addOnFailureListener(e -> Log.w(TAG, "auth failed", e));
    }

    // ───────────── 建立／加入／離開 ─────────────

    /** 把本機的群組（剛建立或單機時期的資料）建立成雲端群組並全部上傳。 */
    public void createGroup(Runnable done) {
        if (!enabled) {
            if (done != null) done.run();
            return;
        }
        Db db = Db.get(app);
        ensureAuth().onSuccessTask(uid -> {
            Models.Group g = db.group();
            String gid = fs().collection("groups").document().getId();
            Map<String, Object> gd = new HashMap<>();
            gd.put("ownerUid", uid);
            gd.put("elder", g.elder);
            gd.put("caregiverId", g.caregiverId);
            gd.put("code", g.code);
            gd.put("codeExpiry", g.codeExpiry);
            gd.put("routine", db.routineJson());
            DocumentReference ref = fs().collection("groups").document(gid);
            return ref.set(gd)
                    .onSuccessTask(x -> ref.collection("members").document(uid).set(member(g.code)))
                    .onSuccessTask(x -> {
                        Prefs.setCloudGid(app, gid);
                        // 照顧者的使用者資料補上登入 ID
                        ContentValues v = new ContentValues();
                        v.put("auth_uid", uid);
                        db.applyRemote("users", g.caregiverId, v);
                        return uploadAll();
                    })
                    .onSuccessTask(x -> invite(g.code, g.codeExpiry));
        }).addOnCompleteListener(t -> {
            if (!t.isSuccessful()) Log.w(TAG, "createGroup failed", t.getException());
            else listen();
            if (done != null) done.run();
        });
    }

    private Map<String, Object> member(String code) {
        Map<String, Object> m = new HashMap<>();
        m.put("code", code);
        m.put("joined", System.currentTimeMillis());
        return m;
    }

    private Task<Void> invite(String code, long expiry) {
        Map<String, Object> m = new HashMap<>();
        m.put("gid", Prefs.cloudGid(app));
        m.put("expiry", expiry);
        return fs().collection("invites").document(code).set(m);
    }

    /** 上傳本機全部資料（分批，每批最多 400 筆）。 */
    private Task<Void> uploadAll() {
        Db db = Db.get(app);
        List<Task<Void>> tasks = new ArrayList<>();
        WriteBatch batch = fs().batch();
        int n = 0;
        for (String t : TABLES) {
            if (t.equals("series_skip")) {
                for (String[] s : db.skips()) {
                    Map<String, Object> m = new HashMap<>();
                    m.put("series", Long.parseLong(s[0]));
                    m.put("date", s[1]);
                    batch.set(col(t).document(s[0] + "_" + s[1]), m);
                    if (++n % 400 == 0) { tasks.add(batch.commit()); batch = fs().batch(); }
                }
                continue;
            }
            for (long id : db.ids(t)) {
                ContentValues v = db.row(t, id);
                if (v == null) continue;
                batch.set(col(t).document(String.valueOf(id)), toMap(v));
                if (++n % 400 == 0) { tasks.add(batch.commit()); batch = fs().batch(); }
            }
        }
        tasks.add(batch.commit());
        // 語音備註一筆可能接近 1 MiB，不放進批次，各自上傳
        for (long id : db.ids("records")) {
            Models.CareRecord r = db.record(id);
            Map<String, Object> m = r == null ? null : memoDoc(r.ts, r.memoPath);
            if (m != null) tasks.add(col("memos").document(String.valueOf(id)).set(m));
        }
        return Tasks.whenAll(tasks);
    }

    /** 家人用邀請碼加入雲端群組（S02）。 */
    public void join(String code, String nickname, String lang, Result cb) {
        Db db = Db.get(app);
        final String[] gidHolder = new String[1];
        final String[] uidHolder = new String[1];
        ensureAuth().onSuccessTask(uid -> {
            uidHolder[0] = uid;
            return fs().collection("invites").document(code).get();
        }).onSuccessTask(inv -> {
            Long exp = inv.getLong("expiry");
            if (!inv.exists() || exp == null || exp < System.currentTimeMillis()) throw new BadCode();
            gidHolder[0] = inv.getString("gid");
            return fs().collection("groups").document(gidHolder[0]).collection("members").document(uidHolder[0]).set(member(code));
        }).onSuccessTask(x -> fs().collection("groups").document(gidHolder[0]).get())
                .addOnSuccessListener(g -> {
                    if (!gidHolder[0].equals(Prefs.cloudGid(app))) {
                        stop();
                        db.wipeLocal();
                    }
                    Prefs.setCloudGid(app, gidHolder[0]);
                    applyGroup(g);
                    long userId = db.addUser(nickname, Models.ROLE_FAMILY, lang, uidHolder[0]);
                    Prefs.setLang(app, userId, lang);
                    Prefs.setCurrentUser(app, userId);
                    listen();
                    cb.done(OK);
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "join failed", e);
                    boolean bad = e instanceof BadCode || (e instanceof FirebaseFirestoreException
                            && ((FirebaseFirestoreException) e).getCode() == FirebaseFirestoreException.Code.PERMISSION_DENIED);
                    cb.done(bad ? BAD_CODE : OFFLINE);
                });
    }

    private static class BadCode extends Exception {}

    /** 家人離開群組：刪除自己的成員資料。 */
    public void leave(long userId) {
        if (!connected()) return;
        String uid = authUid();
        col("users").document(String.valueOf(userId)).delete();
        if (uid != null) col("members").document(uid).delete();
        stop();
        Prefs.setCloudGid(app, "");
    }

    /** 照顧者刪除整個雲端群組。 */
    public void deleteGroup(Runnable done) {
        if (!connected()) {
            done.run();
            return;
        }
        Db db = Db.get(app);
        Models.Group g = db.group();
        String myUid = authUid();
        stop();
        List<DocumentReference> refs = new ArrayList<>();
        for (String t : TABLES) {
            if (t.equals("series_skip")) {
                for (String[] s : db.skips()) refs.add(col(t).document(s[0] + "_" + s[1]));
            } else {
                for (long id : db.ids(t)) refs.add(col(t).document(String.valueOf(id)));
            }
        }
        for (long id : db.ids("records")) refs.add(col("memos").document(String.valueOf(id)));
        for (long id : db.ids("users")) {
            String u = db.authUid(id);
            if (u != null && !u.equals(myUid)) refs.add(col("members").document(u));
        }
        if (g != null && g.code != null) refs.add(fs().collection("invites").document(g.code));
        refs.add(groupDoc());
        if (myUid != null) refs.add(col("members").document(myUid)); // 最後刪自己，之前都還有權限
        List<Task<Void>> tasks = new ArrayList<>();
        WriteBatch b = fs().batch();
        int n = 0;
        for (DocumentReference r : refs) {
            b.delete(r);
            if (++n % 400 == 0) { tasks.add(b.commit()); b = fs().batch(); }
        }
        tasks.add(b.commit());
        Prefs.setCloudGid(app, "");
        Tasks.whenAll(tasks).addOnCompleteListener(t -> done.run());
    }

    public void removeMember(String authUid) {
        if (connected()) col("members").document(authUid).delete();
    }

    // ───────────── 寫入 ─────────────

    public void push(String table, String docId, ContentValues v) {
        if (!connected()) return;
        col(table).document(docId).set(toMap(v), SetOptions.merge())
                .addOnFailureListener(e -> Log.w(TAG, "push " + table, e));
    }

    public void delete(String table, String docId) {
        if (!connected()) return;
        col(table).document(docId).delete();
    }

    public void pushGroup() {
        if (!connected()) return;
        Models.Group g = Db.get(app).group();
        if (g == null) return;
        Map<String, Object> m = new HashMap<>();
        m.put("elder", g.elder);
        m.put("caregiverId", g.caregiverId);
        m.put("code", g.code);
        m.put("codeExpiry", g.codeExpiry);
        m.put("routine", Db.get(app).routineJson());
        groupDoc().set(m, SetOptions.merge());
    }

    /** 換邀請碼：舊碼的 invites 文件刪掉、新碼建立。 */
    public void replaceInvite(String oldCode) {
        if (!connected()) return;
        Models.Group g = Db.get(app).group();
        pushGroup();
        if (oldCode != null) fs().collection("invites").document(oldCode).delete();
        invite(g.code, g.codeExpiry);
    }

    /** 認領時段：用交易避免兩位家人同時認領同一個時段。 */
    public void claim(long slotId, long userId, Result cb) {
        Db db = Db.get(app);
        if (!connected()) {
            Models.Slot s = db.slot(slotId);
            if (s == null || s.isClaimed()) cb.done(TAKEN);
            else {
                db.claimSlot(slotId, userId);
                cb.done(OK);
            }
            return;
        }
        DocumentReference ref = col("slots").document(String.valueOf(slotId));
        fs().runTransaction(tr -> {
            DocumentSnapshot s = tr.get(ref);
            Long cl = s.getLong("claimer_id");
            if (!s.exists() || (cl != null && cl != 0)) {
                throw new FirebaseFirestoreException("taken", FirebaseFirestoreException.Code.ABORTED);
            }
            tr.update(ref, "claimer_id", userId);
            return null;
        }).addOnSuccessListener(x -> {
            db.claimSlotLocal(slotId, userId);
            cb.done(OK);
        }).addOnFailureListener(e -> {
            boolean taken = e instanceof FirebaseFirestoreException
                    && ((FirebaseFirestoreException) e).getCode() == FirebaseFirestoreException.Code.ABORTED;
            cb.done(taken ? TAKEN : OFFLINE);
        });
    }

    /** 送通知給另一位成員（文字已用對方的語言寫好）。 */
    public void sendNotif(long toUserId, String kind, String text) {
        if (!connected()) return;
        Map<String, Object> m = new HashMap<>();
        m.put("to", toUserId);
        m.put("kind", kind);
        m.put("text", text);
        m.put("ts", System.currentTimeMillis());
        col("notifs").add(m);
    }

    // ───────────── 監聽雲端變更 ─────────────

    private void listen() {
        stop();
        if (!connected()) return;
        Db db = Db.get(app);
        regs.add(groupDoc().addSnapshotListener((snap, err) -> {
            if (err != null) {
                if (err.getCode() == FirebaseFirestoreException.Code.PERMISSION_DENIED) removedFromGroup();
                return;
            }
            if (snap == null) return;
            if (!snap.exists()) {
                if (!snap.getMetadata().isFromCache()) removedFromGroup();
                return;
            }
            applyGroup(snap);
            changed();
        }));
        long since = System.currentTimeMillis() - 120L * 24 * 60 * 60 * 1000; // 只同步最近 120 天的紀錄
        for (String t : TABLES) {
            com.google.firebase.firestore.Query q = t.equals("records") ? col(t).whereGreaterThanOrEqualTo("ts", since) : col(t);
            regs.add(q.addSnapshotListener((snap, err) -> {
                if (err != null || snap == null) return;
                applyChanges(db, t, snap);
            }));
        }
        listenMemos(db, since);
        listenNotifs();
    }

    // ───────────── 語音備註（第 9 節：照顧紀錄的語音備註存雲端） ─────────────

    /** Firestore 單一文件上限 1 MiB；32 kbps 的錄音約可錄 3 分半。 */
    private static final int MEMO_MAX = 900 * 1024;

    /** 上傳一筆紀錄的語音備註；沒有網路時 Firestore 會先存著，連線後自動送出。 */
    public void pushMemo(long recordId, long ts, String path) {
        if (!connected()) return;
        Map<String, Object> m = memoDoc(ts, path);
        if (m == null) return;
        col("memos").document(String.valueOf(recordId)).set(m)
                .addOnFailureListener(e -> Log.w(TAG, "push memo", e));
    }

    private static Map<String, Object> memoDoc(long ts, String path) {
        if (path == null) return null;
        byte[] data = readFile(new File(path));
        if (data == null || data.length == 0) return null;
        if (data.length > MEMO_MAX) {
            Log.w(TAG, "memo too large: " + data.length);
            return null;
        }
        Map<String, Object> m = new HashMap<>();
        m.put("ts", ts);
        m.put("data", Blob.fromBytes(data));
        return m;
    }

    /** 照顧者的手機（例如換了手機）把雲端的語音備註下載回本機。家人看不到紀錄明細，不下載。 */
    private void listenMemos(Db db, long since) {
        Models.User me = db.currentUser();
        if (me == null || !me.isCaregiver()) return;
        File dir = new File(app.getFilesDir(), "memos");
        regs.add(col("memos").whereGreaterThanOrEqualTo("ts", since).addSnapshotListener((snap, err) -> {
            if (err != null || snap == null) return;
            boolean any = false;
            for (DocumentChange dc : snap.getDocumentChanges()) {
                if (dc.getType() == DocumentChange.Type.REMOVED) continue;
                long id;
                try {
                    id = Long.parseLong(dc.getDocument().getId());
                } catch (NumberFormatException e) {
                    continue;
                }
                if (db.hasMemoFile(id)) continue;
                Blob b = dc.getDocument().getBlob("data");
                if (b == null) continue;
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                File f = new File(dir, "memo_" + id + ".m4a");
                if (writeFile(f, b.toBytes()) && db.setMemoPath(id, f.getAbsolutePath())) any = true;
            }
            if (any) changed();
        }));
    }

    private static byte[] readFile(File f) {
        if (!f.isFile()) return null;
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean writeFile(File f, byte[] data) {
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(data);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** 換使用者（示範切換）時重新監聽自己的通知。 */
    public void listenNotifs() {
        if (notifReg != null) notifReg.remove();
        notifReg = null;
        if (!connected()) return;
        notifUser = Prefs.currentUserId(app);
        if (notifUser == 0) return;
        notifReg = col("notifs").whereEqualTo("to", notifUser).addSnapshotListener((snap, err) -> {
            if (err != null || snap == null) return;
            for (DocumentChange dc : snap.getDocumentChanges()) {
                if (dc.getType() == DocumentChange.Type.ADDED) deliver(dc.getDocument());
            }
        });
    }

    private void deliver(DocumentSnapshot d) {
        if (!shownNotifs.add(d.getId())) return;
        Long to = d.getLong("to");
        if (to == null || to != Prefs.currentUserId(app)) return;
        Notifier.postLocal(app, to, d.getString("kind"), d.getString("text"));
        d.getReference().delete();
    }

    /** 背景工作用：App 沒開時也取回通知（WorkManager 每 15 分鐘）。必須在背景執行緒呼叫。 */
    public void pullNotifsBlocking() throws Exception {
        if (!connected() || authUid() == null) return;
        long me = Prefs.currentUserId(app);
        if (me == 0) return;
        QuerySnapshot q = Tasks.await(col("notifs").whereEqualTo("to", me).get());
        for (DocumentSnapshot d : q.getDocuments()) {
            if (!shownNotifs.add(d.getId())) continue;
            Notifier.postLocal(app, me, d.getString("kind"), d.getString("text"));
            Tasks.await(d.getReference().delete());
        }
    }

    private void applyGroup(DocumentSnapshot g) {
        Long cg = g.getLong("caregiverId");
        Long exp = g.getLong("codeExpiry");
        Db.get(app).applyRemoteGroup(g.getString("elder"), cg == null ? 0 : cg, g.getString("code"), exp == null ? 0 : exp,
                g.getString("routine"));
    }

    private void applyChanges(Db db, String table, QuerySnapshot snap) {
        long me = Prefs.currentUserId(app);
        boolean any = false;
        for (DocumentChange dc : snap.getDocumentChanges()) {
            DocumentSnapshot d = dc.getDocument();
            any = true;
            if (table.equals("series_skip")) {
                Long s = d.getLong("series");
                if (s != null && dc.getType() != DocumentChange.Type.REMOVED) db.applyRemoteSkip(s, d.getString("date"));
                continue;
            }
            long id;
            try {
                id = Long.parseLong(d.getId());
            } catch (NumberFormatException e) {
                continue;
            }
            if (dc.getType() == DocumentChange.Type.REMOVED) {
                db.applyRemoteDelete(table, id);
                if (table.equals("users") && id == me && !snap.getMetadata().isFromCache()) {
                    removedFromGroup();
                    return;
                }
            } else {
                db.applyRemote(table, id, fromMap(d.getData()));
            }
        }
        if (any) changed();
    }

    /** 被移出群組或群組被刪除：清掉本機資料，回到開始畫面。 */
    private void removedFromGroup() {
        if (resetPending) return;
        resetPending = true;
        stop();
        String lang = Prefs.lang(app);
        Db.get(app).wipeLocal();
        Prefs.clearAll(app);
        Prefs.setLang(app, 0, lang);
        changed();
        main.postDelayed(() -> resetPending = false, 2000);
    }

    public void stop() {
        for (ListenerRegistration r : regs) r.remove();
        regs.clear();
        if (notifReg != null) notifReg.remove();
        notifReg = null;
    }

    // ───────────── 通知畫面更新 ─────────────

    public void addChangeListener(Runnable r) { changeListeners.add(r); }

    public void removeChangeListener(Runnable r) { changeListeners.remove(r); }

    private final Runnable fire = () -> { for (Runnable r : changeListeners) r.run(); };

    private void changed() {
        main.removeCallbacks(fire);
        main.postDelayed(fire, 300);
    }

    // ───────────── 轉換 ─────────────

    private static Map<String, Object> toMap(ContentValues v) {
        Map<String, Object> m = new HashMap<>();
        for (String k : v.keySet()) {
            Object o = v.get(k);
            if (o instanceof Integer) o = ((Integer) o).longValue();
            m.put(k, o);
        }
        return m;
    }

    private static ContentValues fromMap(Map<String, Object> m) {
        ContentValues v = new ContentValues();
        if (m == null) return v;
        for (Map.Entry<String, Object> e : m.entrySet()) {
            Object o = e.getValue();
            if (o == null) v.putNull(e.getKey());
            else if (o instanceof Long) v.put(e.getKey(), (Long) o);
            else if (o instanceof Double) v.put(e.getKey(), Math.round((Double) o));
            else if (o instanceof Boolean) v.put(e.getKey(), (Boolean) o ? 1 : 0);
            else v.put(e.getKey(), o.toString());
        }
        return v;
    }
}
