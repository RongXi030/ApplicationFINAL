package com.example.applicationfinal.logic;

import com.example.applicationfinal.data.CareTypes;
import com.example.applicationfinal.data.Models;
import com.example.applicationfinal.util.DateUtil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 每日例行設定與首頁「今日進度」（FR-01-10～15）。
 * 設定以 JSON 存在群組資料裡（雲端同步，家人接手也能沿用）；進度格狀態由當天紀錄即時算出，不另存。
 * <pre>
 * {"items":{"med":15,"feed":7,"bath":4},          ← 每個定時項目要做的時段（位元 0 早上、1 中午、2 晚上、3 睡前）
 *  "ranges":[[360,600],[660,840],[1020,1200],[1200,1380]],   ← 各時段的開始／結束（當天第幾分鐘）
 *  "interval":{"diaper":0,"turn":0}}               ← 距上次多久變橘色（小時，0＝不提醒）
 * </pre>
 */
public final class Routine {

    public static final int SLOTS = 4;
    /** 可以放進進度格的定時項目。 */
    public static final String[] CANDIDATES = {CareTypes.MED, CareTypes.FEED, CareTypes.BATH};
    /** 計時卡（不定時項目）。 */
    public static final String[] TIMERS = {CareTypes.DIAPER, CareTypes.TURN};

    /** 定時項目 → 時段位元遮罩；沒有在裡面的項目不放進進度格。保持 CANDIDATES 的順序。 */
    public final Map<String, Integer> items = new LinkedHashMap<>();
    public final int[][] ranges = {{6 * 60, 10 * 60}, {11 * 60, 14 * 60}, {17 * 60, 20 * 60}, {20 * 60, 23 * 60}};
    public final Map<String, Integer> interval = new LinkedHashMap<>();

    private Routine() {
        for (String t : TIMERS) interval.put(t, 0);
    }

    /** 預設：餵藥四個時段、餵食三餐、洗澡晚上；換尿布與翻身不預設間隔（由照顧者依醫護建議設定）。 */
    public static Routine defaults() {
        Routine r = new Routine();
        r.items.put(CareTypes.MED, 0b1111);
        r.items.put(CareTypes.FEED, 0b0111);
        r.items.put(CareTypes.BATH, 0b0100);
        return r;
    }

    public static Routine parse(String json) {
        if (json == null || json.isEmpty()) return defaults();
        try {
            JSONObject o = new JSONObject(json);
            Routine r = new Routine();
            JSONObject it = o.optJSONObject("items");
            if (it != null) {
                for (String t : CANDIDATES) if (it.has(t)) r.items.put(t, it.getInt(t) & 0b1111);
            }
            JSONArray rg = o.optJSONArray("ranges");
            if (rg != null) {
                for (int i = 0; i < SLOTS && i < rg.length(); i++) {
                    JSONArray a = rg.getJSONArray(i);
                    r.ranges[i][0] = a.getInt(0);
                    r.ranges[i][1] = a.getInt(1);
                }
            }
            JSONObject iv = o.optJSONObject("interval");
            if (iv != null) for (String t : TIMERS) r.interval.put(t, Math.max(0, iv.optInt(t, 0)));
            return r;
        } catch (Exception e) {
            return defaults();
        }
    }

    public String toJson() {
        try {
            JSONObject o = new JSONObject();
            JSONObject it = new JSONObject();
            for (Map.Entry<String, Integer> e : items.entrySet()) it.put(e.getKey(), e.getValue());
            o.put("items", it);
            JSONArray rg = new JSONArray();
            for (int[] r : ranges) rg.put(new JSONArray().put(r[0]).put(r[1]));
            o.put("ranges", rg);
            JSONObject iv = new JSONObject();
            for (Map.Entry<String, Integer> e : interval.entrySet()) iv.put(e.getKey(), e.getValue());
            o.put("interval", iv);
            return o.toString();
        } catch (Exception e) {
            return "";
        }
    }

    public boolean has(String item) { return items.containsKey(item); }

    public boolean needs(String item, int slot) {
        Integer m = items.get(item);
        return m != null && (m & (1 << slot)) != 0;
    }

    public void setItem(String item, boolean on) {
        if (!on) {
            items.remove(item);
            return;
        }
        if (has(item)) return;
        // 依 CANDIDATES 順序重排，畫面上的列順序固定
        Map<String, Integer> copy = new LinkedHashMap<>(items);
        items.clear();
        for (String t : CANDIDATES) {
            if (t.equals(item)) items.put(t, defaults().items.containsKey(t) ? defaults().items.get(t) : 0b0001);
            else if (copy.containsKey(t)) items.put(t, copy.get(t));
        }
    }

    public void setSlot(String item, int slot, boolean on) {
        Integer m = items.get(item);
        if (m == null) return;
        items.put(item, on ? (m | (1 << slot)) : (m & ~(1 << slot)));
    }

    /** 有要做任何時段的項目（列）。 */
    public boolean rowVisible(String item) {
        Integer m = items.get(item);
        return m != null && m != 0;
    }

    /**
     * 沒有指定時段的紀錄，依時間放進「最近一個已開始的時段」：
     * 例如早上 06:00–10:00、中午 11:00 開始，10:30 記錄餵藥算早上。比第一個時段還早算第一個時段。
     */
    public int slotFor(long ts) {
        int m = DateUtil.minutesOfDay(ts);
        int best = 0;
        for (int i = 0; i < SLOTS; i++) if (ranges[i][0] <= m) best = i;
        return best;
    }

    /** 從進度格的格子按下去記錄時，紀錄的 sub 記下時段（"slot0"～"slot3"），提早或補記都算進那一格。 */
    public static String slotTag(int slot) { return "slot" + slot; }

    public int slotOf(Models.CareRecord r) {
        if (r.sub != null && r.sub.startsWith("slot")) {
            try {
                int s = Integer.parseInt(r.sub.substring(4));
                if (s >= 0 && s < SLOTS) return s;
            } catch (NumberFormatException ignored) {
            }
        }
        return slotFor(r.ts);
    }

    public static final int NOT_NEEDED = 0, DONE = 1, DUE = 2, LATER = 3;

    /** 一格的狀態與（已完成時）那筆紀錄。 */
    public static class Cell {
        public int state;
        public Models.CareRecord record;
    }

    /** 算出今天的進度格：[項目][時段]。records 為今天的紀錄。 */
    public Cell[][] grid(List<Models.CareRecord> records, long now) {
        String[] rows = items.keySet().toArray(new String[0]);
        Cell[][] g = new Cell[rows.length][SLOTS];
        int nowMin = DateUtil.minutesOfDay(now);
        for (int i = 0; i < rows.length; i++) {
            for (int s = 0; s < SLOTS; s++) {
                Cell c = new Cell();
                if (!needs(rows[i], s)) c.state = NOT_NEEDED;
                else c.state = nowMin >= ranges[s][1] ? DUE : LATER;
                g[i][s] = c;
            }
        }
        for (Models.CareRecord r : records) {
            for (int i = 0; i < rows.length; i++) {
                if (!rows[i].equals(r.type)) continue;
                int s = slotOf(r);
                Cell c = g[i][s];
                if (c.state == NOT_NEEDED) continue;
                // 同一格有多筆時顯示最早那筆
                if (c.record == null || r.ts < c.record.ts) c.record = r;
                c.state = DONE;
            }
        }
        return g;
    }

    public String[] rows() { return items.keySet().toArray(new String[0]); }

    /** 計時卡是否已超過設定的間隔（lastTs=0 表示從沒記錄過，不變色）。 */
    public boolean overdue(String timer, long lastTs, long now) {
        Integer h = interval.get(timer);
        return h != null && h > 0 && lastTs > 0 && now - lastTs > h * DateUtil.HOUR;
    }
}
