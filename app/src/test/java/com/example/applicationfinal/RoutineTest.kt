package com.example.applicationfinal

import com.example.applicationfinal.data.CareTypes
import com.example.applicationfinal.data.Models
import com.example.applicationfinal.logic.Routine
import com.example.applicationfinal.util.DateUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineTest {

    companion object {
        private val DAY = DateUtil.dayStart(System.currentTimeMillis())

        private fun at(h: Int, m: Int): Long = DAY + (h * 60L + m) * 60_000L

        private fun rec(type: String, sub: String?, ts: Long): Models.CareRecord {
            val r = Models.CareRecord()
            r.type = type
            r.sub = sub
            r.ts = ts
            return r
        }
    }

    @Test
    fun recordBetweenSlotsGoesToPreviousSlot() {
        val r = Routine.defaults()
        assertEquals(0, r.slotFor(at(10, 30))) // 10:30 餵藥算早上（規格書範例）
        assertEquals(0, r.slotFor(at(3, 0)))   // 比第一個時段早算第一個
        assertEquals(1, r.slotFor(at(11, 0)))
        assertEquals(3, r.slotFor(at(23, 30)))
    }

    @Test
    fun gridStates() {
        val r = Routine.defaults()
        val list = ArrayList<Models.CareRecord>()
        list.add(rec(CareTypes.MED, null, at(8, 12)))
        list.add(rec(CareTypes.FEED, null, at(7, 40)))
        list.add(rec(CareTypes.FEED, null, at(12, 5)))
        val g = r.grid(list, at(15, 0))
        val rows = r.rows()
        assertEquals(CareTypes.MED, rows[0])
        assertEquals(Routine.DONE, g[0][0].state)
        assertEquals(at(8, 12), g[0][0].record!!.ts)
        assertEquals(Routine.DUE, g[0][1].state)      // 中午已過還沒餵藥
        assertEquals(Routine.LATER, g[0][2].state)
        assertEquals(Routine.DONE, g[1][1].state)
        assertEquals(Routine.NOT_NEEDED, g[1][3].state) // 餵食沒有睡前
        assertEquals(Routine.NOT_NEEDED, g[2][0].state) // 洗澡只有晚上
        assertEquals(Routine.LATER, g[2][2].state)
    }

    @Test
    fun tappedCellKeepsItsSlot() {
        val r = Routine.defaults()
        val list = ArrayList<Models.CareRecord>()
        // 12:30 補記早上的藥：從早上的格子按下去，算早上而不是中午
        list.add(rec(CareTypes.MED, Routine.slotTag(0), at(12, 30)))
        val g = r.grid(list, at(12, 40))
        assertEquals(Routine.DONE, g[0][0].state)
        assertEquals(Routine.LATER, g[0][1].state)
    }

    @Test
    fun timerOverdueOnlyWhenIntervalSet() {
        val r = Routine.defaults()
        val now = at(15, 0)
        assertFalse(r.overdue(CareTypes.TURN, at(10, 0), now)) // 沒有預設間隔
        r.interval[CareTypes.TURN] = 2
        assertTrue(r.overdue(CareTypes.TURN, at(12, 55), now))
        assertFalse(r.overdue(CareTypes.TURN, at(13, 30), now))
        assertFalse(r.overdue(CareTypes.TURN, 0, now)) // 從沒記錄過不變色
    }
}
