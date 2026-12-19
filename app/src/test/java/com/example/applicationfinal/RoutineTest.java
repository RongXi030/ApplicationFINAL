package com.example.applicationfinal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.applicationfinal.data.CareTypes;
import com.example.applicationfinal.data.Models;
import com.example.applicationfinal.logic.Routine;
import com.example.applicationfinal.util.DateUtil;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class RoutineTest {

    private static final long DAY = DateUtil.dayStart(System.currentTimeMillis());

    private static long at(int h, int m) { return DAY + (h * 60L + m) * 60_000L; }

    private static Models.CareRecord rec(String type, String sub, long ts) {
        Models.CareRecord r = new Models.CareRecord();
        r.type = type;
        r.sub = sub;
        r.ts = ts;
        return r;
    }

    @Test
    public void recordBetweenSlotsGoesToPreviousSlot() {
        Routine r = Routine.defaults();
        assertEquals(0, r.slotFor(at(10, 30))); // 10:30 餵藥算早上（規格書範例）
        assertEquals(0, r.slotFor(at(3, 0)));   // 比第一個時段早算第一個
        assertEquals(1, r.slotFor(at(11, 0)));
        assertEquals(3, r.slotFor(at(23, 30)));
    }

    @Test
    public void gridStates() {
        Routine r = Routine.defaults();
        List<Models.CareRecord> list = new ArrayList<>();
        list.add(rec(CareTypes.MED, null, at(8, 12)));
        list.add(rec(CareTypes.FEED, null, at(7, 40)));
        list.add(rec(CareTypes.FEED, null, at(12, 5)));
        Routine.Cell[][] g = r.grid(list, at(15, 0));
        String[] rows = r.rows();
        assertEquals(CareTypes.MED, rows[0]);
        assertEquals(Routine.DONE, g[0][0].state);
        assertEquals(at(8, 12), g[0][0].record.ts);
        assertEquals(Routine.DUE, g[0][1].state);      // 中午已過還沒餵藥
        assertEquals(Routine.LATER, g[0][2].state);
        assertEquals(Routine.DONE, g[1][1].state);
        assertEquals(Routine.NOT_NEEDED, g[1][3].state); // 餵食沒有睡前
        assertEquals(Routine.NOT_NEEDED, g[2][0].state); // 洗澡只有晚上
        assertEquals(Routine.LATER, g[2][2].state);
    }

    @Test
    public void tappedCellKeepsItsSlot() {
        Routine r = Routine.defaults();
        List<Models.CareRecord> list = new ArrayList<>();
        // 12:30 補記早上的藥：從早上的格子按下去，算早上而不是中午
        list.add(rec(CareTypes.MED, Routine.slotTag(0), at(12, 30)));
        Routine.Cell[][] g = r.grid(list, at(12, 40));
        assertEquals(Routine.DONE, g[0][0].state);
        assertEquals(Routine.LATER, g[0][1].state);
    }

    @Test
    public void timerOverdueOnlyWhenIntervalSet() {
        Routine r = Routine.defaults();
        long now = at(15, 0);
        assertFalse(r.overdue(CareTypes.TURN, at(10, 0), now)); // 沒有預設間隔
        r.interval.put(CareTypes.TURN, 2);
        assertTrue(r.overdue(CareTypes.TURN, at(12, 55), now));
        assertFalse(r.overdue(CareTypes.TURN, at(13, 30), now));
        assertFalse(r.overdue(CareTypes.TURN, 0, now)); // 從沒記錄過不變色
    }
}
