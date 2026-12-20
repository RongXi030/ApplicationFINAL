package com.example.applicationfinal.sync

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.applicationfinal.BuildConfig
import com.example.applicationfinal.data.Db
import com.example.applicationfinal.data.Models
import com.example.applicationfinal.data.Prefs
import com.example.applicationfinal.notify.Notifier
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Transaction
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.CopyOnWriteArrayList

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
class Sync private constructor(private val app: Context) {

    companion object {
        private const val TAG = "Sync"

        @SuppressLint("StaticFieldLeak") // 只存 Application Context
        private var instance: Sync? = null

        @JvmStatic
        @Synchronized
        fun get(c: Context): Sync {
            if (instance == null) instance = Sync(c.applicationContext)
            return instance!!
        }

        const val OK = 0
        const val TAKEN = 1
        const val OFFLINE = 2
        const val BAD_CODE = 3

        private val TABLES = arrayOf("users", "records", "slots", "notes", "shared", "series_skip")

        /** Firestore 單一文件上限 1 MiB；32 kbps 的錄音約可錄 3 分半。 */
        private const val MEMO_MAX = 900 * 1024

        private fun memoDoc(ts: Long, path: String?): Map<String, Any>? {
            if (path == null) return null
            val data = readFile(File(path))
            if (data == null || data.isEmpty()) return null
            if (data.size > MEMO_MAX) {
                Log.w(TAG, "memo too large: " + data.size)
                return null
            }
            val m = HashMap<String, Any>()
            m["ts"] = ts
            m["data"] = Blob.fromBytes(data)
            return m
        }

        private fun readFile(f: File): ByteArray? {
            if (!f.isFile) return null
            return try {
                FileInputStream(f).use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                    }
                    out.toByteArray()
                }
            } catch (e: Exception) {
                null
            }
        }

        private fun writeFile(f: File, data: ByteArray): Boolean {
            return try {
                FileOutputStream(f).use { out -> out.write(data) }
                true
            } catch (e: Exception) {
                false
            }
        }

        // ───────────── 轉換 ─────────────

        private fun toMap(v: ContentValues): Map<String, Any?> {
            val m = HashMap<String, Any?>()
            for (k in v.keySet()) {
                var o = v.get(k)
                if (o is Int) o = o.toLong()
                m[k] = o
            }
            return m
        }

        private fun fromMap(m: Map<String, Any?>?): ContentValues {
            val v = ContentValues()
            if (m == null) return v
            for ((key, o) in m) {
                when (o) {
                    null -> v.putNull(key)
                    is Long -> v.put(key, o)
                    is Double -> v.put(key, Math.round(o))
                    is Boolean -> v.put(key, if (o) 1 else 0)
                    else -> v.put(key, o.toString())
                }
            }
            return v
        }
    }

    fun interface Result {
        fun done(result: Int)
    }

    private val enabled: Boolean = FirebaseApp.getApps(app).isNotEmpty()
    private val regs = ArrayList<ListenerRegistration>()
    private var notifReg: ListenerRegistration? = null
    private var notifUser: Long = 0
    private val changeListeners = CopyOnWriteArrayList<Runnable>()
    private val main = Handler(Looper.getMainLooper())
    private val shownNotifs = HashSet<String>()
    private var resetPending = false

    init {
        if (enabled && BuildConfig.USE_EMULATOR) {
            // 只在測試建置使用。先在電腦執行 adb reverse tcp:8080 tcp:8080 與 adb reverse tcp:9099 tcp:9099
            FirebaseFirestore.getInstance().useEmulator("127.0.0.1", 8080)
            FirebaseAuth.getInstance().useEmulator("127.0.0.1", 9099)
        }
    }

    /** 有 Firebase 設定檔。 */
    fun enabled(): Boolean = enabled

    /** 已連上雲端群組。 */
    fun connected(): Boolean = enabled && Prefs.cloudGid(app).isNotEmpty()

    private fun fs(): FirebaseFirestore = FirebaseFirestore.getInstance()

    fun authUid(): String? {
        if (!enabled) return null
        val u = FirebaseAuth.getInstance().currentUser
        return u?.uid
    }

    private fun ensureAuth(): Task<String> {
        val u = FirebaseAuth.getInstance().currentUser
        if (u != null) return Tasks.forResult(u.uid)
        return FirebaseAuth.getInstance().signInAnonymously().continueWith { t ->
            if (!t.isSuccessful || t.result.user == null) throw t.exception ?: Exception("auth")
            t.result.user!!.uid
        }
    }

    private fun groupDoc(): DocumentReference = fs().collection("groups").document(Prefs.cloudGid(app))

    private fun col(table: String): CollectionReference = groupDoc().collection(table)

    // ───────────── 啟動 ─────────────

    /** App 啟動時呼叫：登入、開始監聽；舊的單機群組會自動上傳成雲端群組。 */
    fun start() {
        if (!enabled) return
        ensureAuth().addOnSuccessListener {
            if (connected()) {
                listen()
            } else {
                val me = Db.get(app).currentUser()
                if (me != null && me.isCaregiver() && Db.get(app).group() != null) createGroup(null)
            }
        }.addOnFailureListener { e -> Log.w(TAG, "auth failed", e) }
    }

    // ───────────── 建立／加入／離開 ─────────────

    /** 把本機的群組（剛建立或單機時期的資料）建立成雲端群組並全部上傳。 */
    fun createGroup(done: Runnable?) {
        if (!enabled) {
            done?.run()
            return
        }
        val db = Db.get(app)
        ensureAuth().onSuccessTask { uid ->
            val g = db.group()!!
            val gid = fs().collection("groups").document().id
            val gd = HashMap<String, Any?>()
            gd["ownerUid"] = uid
            gd["elder"] = g.elder
            gd["caregiverId"] = g.caregiverId
            gd["code"] = g.code
            gd["codeExpiry"] = g.codeExpiry
            gd["routine"] = db.routineJson()
            val ref = fs().collection("groups").document(gid)
            ref.set(gd)
                .onSuccessTask { ref.collection("members").document(uid).set(member(g.code)) }
                .onSuccessTask {
                    Prefs.setCloudGid(app, gid)
                    // 照顧者的使用者資料補上登入 ID
                    val v = ContentValues()
                    v.put("auth_uid", uid)
                    db.applyRemote("users", g.caregiverId, v)
                    uploadAll()
                }
                .onSuccessTask { invite(g.code!!, g.codeExpiry) }
        }.addOnCompleteListener { t ->
            if (!t.isSuccessful) Log.w(TAG, "createGroup failed", t.exception)
            else listen()
            done?.run()
        }
    }

    private fun member(code: String?): Map<String, Any?> {
        val m = HashMap<String, Any?>()
        m["code"] = code
        m["joined"] = System.currentTimeMillis()
        return m
    }

    private fun invite(code: String, expiry: Long): Task<Void> {
        val m = HashMap<String, Any>()
        m["gid"] = Prefs.cloudGid(app)
        m["expiry"] = expiry
        return fs().collection("invites").document(code).set(m)
    }

    /** 上傳本機全部資料（分批，每批最多 400 筆）。 */
    private fun uploadAll(): Task<Void> {
        val db = Db.get(app)
        val tasks = ArrayList<Task<Void>>()
        var batch = fs().batch()
        var n = 0
        for (t in TABLES) {
            if (t == "series_skip") {
                for (s in db.skips()) {
                    val m = HashMap<String, Any?>()
                    m["series"] = java.lang.Long.parseLong(s[0]!!)
                    m["date"] = s[1]
                    batch.set(col(t).document(s[0] + "_" + s[1]), m)
                    if (++n % 400 == 0) {
                        tasks.add(batch.commit())
                        batch = fs().batch()
                    }
                }
                continue
            }
            for (id in db.ids(t)) {
                val v = db.row(t, id) ?: continue
                batch.set(col(t).document(id.toString()), toMap(v))
                if (++n % 400 == 0) {
                    tasks.add(batch.commit())
                    batch = fs().batch()
                }
            }
        }
        tasks.add(batch.commit())
        // 語音備註一筆可能接近 1 MiB，不放進批次，各自上傳
        for (id in db.ids("records")) {
            val r = db.record(id)
            val m = if (r == null) null else memoDoc(r.ts, r.memoPath)
            if (m != null) tasks.add(col("memos").document(id.toString()).set(m))
        }
        return Tasks.whenAll(tasks)
    }

    /** 家人用邀請碼加入雲端群組（S02）。 */
    fun join(code: String, nickname: String, lang: String, cb: Result) {
        val db = Db.get(app)
        var gid: String? = null
        var authUid: String? = null
        ensureAuth().onSuccessTask { uid ->
            authUid = uid
            fs().collection("invites").document(code).get()
        }.onSuccessTask { inv ->
            val exp = inv.getLong("expiry")
            if (!inv.exists() || exp == null || exp < System.currentTimeMillis()) throw BadCode()
            gid = inv.getString("gid")
            fs().collection("groups").document(gid!!).collection("members").document(authUid!!).set(member(code))
        }.onSuccessTask { fs().collection("groups").document(gid!!).get() }
            .addOnSuccessListener { g ->
                if (gid != Prefs.cloudGid(app)) {
                    stop()
                    db.wipeLocal()
                }
                Prefs.setCloudGid(app, gid!!)
                applyGroup(g)
                val userId = db.addUser(nickname, Models.ROLE_FAMILY, lang, authUid)
                Prefs.setLang(app, userId, lang)
                Prefs.setCurrentUser(app, userId)
                listen()
                cb.done(OK)
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "join failed", e)
                val bad = e is BadCode || (e is FirebaseFirestoreException &&
                    e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
                cb.done(if (bad) BAD_CODE else OFFLINE)
            }
    }

    private class BadCode : Exception()

    /** 家人離開群組：刪除自己的成員資料。 */
    fun leave(userId: Long) {
        if (!connected()) return
        val uid = authUid()
        col("users").document(userId.toString()).delete()
        if (uid != null) col("members").document(uid).delete()
        stop()
        Prefs.setCloudGid(app, "")
    }

    /** 照顧者刪除整個雲端群組。 */
    fun deleteGroup(done: Runnable) {
        if (!connected()) {
            done.run()
            return
        }
        val db = Db.get(app)
        val g = db.group()
        val myUid = authUid()
        stop()
        val refs = ArrayList<DocumentReference>()
        for (t in TABLES) {
            if (t == "series_skip") {
                for (s in db.skips()) refs.add(col(t).document(s[0] + "_" + s[1]))
            } else {
                for (id in db.ids(t)) refs.add(col(t).document(id.toString()))
            }
        }
        for (id in db.ids("records")) refs.add(col("memos").document(id.toString()))
        for (id in db.ids("users")) {
            val u = db.authUid(id)
            if (u != null && u != myUid) refs.add(col("members").document(u))
        }
        if (g?.code != null) refs.add(fs().collection("invites").document(g.code!!))
        refs.add(groupDoc())
        if (myUid != null) refs.add(col("members").document(myUid)) // 最後刪自己，之前都還有權限
        val tasks = ArrayList<Task<Void>>()
        var b = fs().batch()
        var n = 0
        for (r in refs) {
            b.delete(r)
            if (++n % 400 == 0) {
                tasks.add(b.commit())
                b = fs().batch()
            }
        }
        tasks.add(b.commit())
        Prefs.setCloudGid(app, "")
        Tasks.whenAll(tasks).addOnCompleteListener { done.run() }
    }

    fun removeMember(authUid: String) {
        if (connected()) col("members").document(authUid).delete()
    }

    // ───────────── 寫入 ─────────────

    fun push(table: String, docId: String, v: ContentValues) {
        if (!connected()) return
        col(table).document(docId).set(toMap(v), SetOptions.merge())
            .addOnFailureListener { e -> Log.w(TAG, "push $table", e) }
    }

    fun delete(table: String, docId: String) {
        if (!connected()) return
        col(table).document(docId).delete()
    }

    fun pushGroup() {
        if (!connected()) return
        val g = Db.get(app).group() ?: return
        val m = HashMap<String, Any?>()
        m["elder"] = g.elder
        m["caregiverId"] = g.caregiverId
        m["code"] = g.code
        m["codeExpiry"] = g.codeExpiry
        m["routine"] = Db.get(app).routineJson()
        groupDoc().set(m, SetOptions.merge())
    }

    /** 換邀請碼：舊碼的 invites 文件刪掉、新碼建立。 */
    fun replaceInvite(oldCode: String?) {
        if (!connected()) return
        val g = Db.get(app).group()!!
        pushGroup()
        if (oldCode != null) fs().collection("invites").document(oldCode).delete()
        invite(g.code!!, g.codeExpiry)
    }

    /** 認領時段：用交易避免兩位家人同時認領同一個時段。 */
    fun claim(slotId: Long, userId: Long, cb: Result) {
        val db = Db.get(app)
        if (!connected()) {
            val s = db.slot(slotId)
            if (s == null || s.isClaimed()) {
                cb.done(TAKEN)
            } else {
                db.claimSlot(slotId, userId)
                cb.done(OK)
            }
            return
        }
        val ref = col("slots").document(slotId.toString())
        fs().runTransaction(Transaction.Function<Void?> { tr ->
            val s = tr.get(ref)
            val cl = s.getLong("claimer_id")
            if (!s.exists() || (cl != null && cl != 0L)) {
                throw FirebaseFirestoreException("taken", FirebaseFirestoreException.Code.ABORTED)
            }
            tr.update(ref, "claimer_id", userId)
            null
        }).addOnSuccessListener {
            db.claimSlotLocal(slotId, userId)
            cb.done(OK)
        }.addOnFailureListener { e ->
            val taken = e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.ABORTED
            cb.done(if (taken) TAKEN else OFFLINE)
        }
    }

    /** 送通知給另一位成員（文字已用對方的語言寫好）。 */
    fun sendNotif(toUserId: Long, kind: String?, text: String) {
        if (!connected()) return
        val m = HashMap<String, Any?>()
        m["to"] = toUserId
        m["kind"] = kind
        m["text"] = text
        m["ts"] = System.currentTimeMillis()
        col("notifs").add(m)
    }

    // ───────────── 監聽雲端變更 ─────────────

    private fun listen() {
        stop()
        if (!connected()) return
        val db = Db.get(app)
        regs.add(groupDoc().addSnapshotListener { snap, err ->
            if (err != null) {
                if (err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) removedFromGroup()
                return@addSnapshotListener
            }
            if (snap == null) return@addSnapshotListener
            if (!snap.exists()) {
                if (!snap.metadata.isFromCache) removedFromGroup()
                return@addSnapshotListener
            }
            applyGroup(snap)
            changed()
        })
        val since = System.currentTimeMillis() - 120L * 24 * 60 * 60 * 1000 // 只同步最近 120 天的紀錄
        for (t in TABLES) {
            val q: Query = if (t == "records") col(t).whereGreaterThanOrEqualTo("ts", since) else col(t)
            regs.add(q.addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                applyChanges(db, t, snap)
            })
        }
        listenMemos(db, since)
        listenNotifs()
    }

    // ───────────── 語音備註（第 9 節：照顧紀錄的語音備註存雲端） ─────────────

    /** 上傳一筆紀錄的語音備註；沒有網路時 Firestore 會先存著，連線後自動送出。 */
    fun pushMemo(recordId: Long, ts: Long, path: String) {
        if (!connected()) return
        val m = memoDoc(ts, path) ?: return
        col("memos").document(recordId.toString()).set(m)
            .addOnFailureListener { e -> Log.w(TAG, "push memo", e) }
    }

    /** 照顧者的手機（例如換了手機）把雲端的語音備註下載回本機。家人看不到紀錄明細，不下載。 */
    private fun listenMemos(db: Db, since: Long) {
        val me = db.currentUser()
        if (me == null || !me.isCaregiver()) return
        val dir = File(app.filesDir, "memos")
        regs.add(col("memos").whereGreaterThanOrEqualTo("ts", since).addSnapshotListener { snap, err ->
            if (err != null || snap == null) return@addSnapshotListener
            var any = false
            for (dc in snap.documentChanges) {
                if (dc.type == DocumentChange.Type.REMOVED) continue
                val id: Long = try {
                    java.lang.Long.parseLong(dc.document.id)
                } catch (e: NumberFormatException) {
                    continue
                }
                if (db.hasMemoFile(id)) continue
                val b = dc.document.getBlob("data") ?: continue
                dir.mkdirs()
                val f = File(dir, "memo_$id.m4a")
                if (writeFile(f, b.toBytes()) && db.setMemoPath(id, f.absolutePath)) any = true
            }
            if (any) changed()
        })
    }

    /** 換使用者（示範切換）時重新監聽自己的通知。 */
    fun listenNotifs() {
        notifReg?.remove()
        notifReg = null
        if (!connected()) return
        notifUser = Prefs.currentUserId(app)
        if (notifUser == 0L) return
        notifReg = col("notifs").whereEqualTo("to", notifUser).addSnapshotListener { snap, err ->
            if (err != null || snap == null) return@addSnapshotListener
            for (dc in snap.documentChanges) {
                if (dc.type == DocumentChange.Type.ADDED) deliver(dc.document)
            }
        }
    }

    private fun deliver(d: DocumentSnapshot) {
        if (!shownNotifs.add(d.id)) return
        val to = d.getLong("to")
        if (to == null || to != Prefs.currentUserId(app)) return
        Notifier.postLocal(app, to, d.getString("kind"), d.getString("text"))
        d.reference.delete()
    }

    /** 背景工作用：App 沒開時也取回通知（WorkManager 每 15 分鐘）。必須在背景執行緒呼叫。 */
    @Throws(Exception::class)
    fun pullNotifsBlocking() {
        if (!connected() || authUid() == null) return
        val me = Prefs.currentUserId(app)
        if (me == 0L) return
        val q: QuerySnapshot = Tasks.await(col("notifs").whereEqualTo("to", me).get())
        for (d in q.documents) {
            if (!shownNotifs.add(d.id)) continue
            Notifier.postLocal(app, me, d.getString("kind"), d.getString("text"))
            Tasks.await(d.reference.delete())
        }
    }

    private fun applyGroup(g: DocumentSnapshot) {
        val cg = g.getLong("caregiverId")
        val exp = g.getLong("codeExpiry")
        Db.get(app).applyRemoteGroup(
            g.getString("elder"), cg ?: 0, g.getString("code"), exp ?: 0,
            g.getString("routine")
        )
    }

    private fun applyChanges(db: Db, table: String, snap: QuerySnapshot) {
        val me = Prefs.currentUserId(app)
        var any = false
        for (dc in snap.documentChanges) {
            val d = dc.document
            any = true
            if (table == "series_skip") {
                val s = d.getLong("series")
                if (s != null && dc.type != DocumentChange.Type.REMOVED) db.applyRemoteSkip(s, d.getString("date"))
                continue
            }
            val id: Long = try {
                java.lang.Long.parseLong(d.id)
            } catch (e: NumberFormatException) {
                continue
            }
            if (dc.type == DocumentChange.Type.REMOVED) {
                db.applyRemoteDelete(table, id)
                if (table == "users" && id == me && !snap.metadata.isFromCache) {
                    removedFromGroup()
                    return
                }
            } else {
                db.applyRemote(table, id, fromMap(d.data))
            }
        }
        if (any) changed()
    }

    /** 被移出群組或群組被刪除：清掉本機資料，回到開始畫面。 */
    private fun removedFromGroup() {
        if (resetPending) return
        resetPending = true
        stop()
        val lang = Prefs.lang(app)
        Db.get(app).wipeLocal()
        Prefs.clearAll(app)
        Prefs.setLang(app, 0, lang)
        changed()
        main.postDelayed({ resetPending = false }, 2000)
    }

    fun stop() {
        for (r in regs) r.remove()
        regs.clear()
        notifReg?.remove()
        notifReg = null
    }

    // ───────────── 通知畫面更新 ─────────────

    fun addChangeListener(r: Runnable) {
        changeListeners.add(r)
    }

    fun removeChangeListener(r: Runnable) {
        changeListeners.remove(r)
    }

    private val fire = Runnable { for (r in changeListeners) r.run() }

    private fun changed() {
        main.removeCallbacks(fire)
        main.postDelayed(fire, 300)
    }
}
