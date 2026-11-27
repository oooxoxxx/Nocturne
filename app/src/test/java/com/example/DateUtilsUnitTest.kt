package com.example

import com.example.data.model.JournalMood
import com.example.util.DateUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class DateUtilsUnitTest {
    @Test
    fun `countWords handles whitespace and empty strings`() {
        assertEquals(0, DateUtils.countWords("   "))
        assertEquals(4, DateUtils.countWords("Quiet thoughts at midnight"))
        assertEquals(3, DateUtils.countWords("  one\ntwo\tthree  "))
    }

    @Test
    fun `countWords handles CJK and mixed text`() {
        assertEquals(6, DateUtils.countWords("今晚月色真美"))
        assertEquals(6, DateUtils.countWords("黑曜石 Journal 測試"))
    }

    @Test
    fun `calculateStreaks computes current and longest streaks`() {
        val today = DateUtils.todayKey()
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val yesterday = DateUtils.dateKeyFromCalendar(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        )
        val (current, longest) = DateUtils.calculateStreaks(setOf(yesterday, today, "2025-01-01", "2025-01-02", "2025-01-03"))
        assertEquals(2, current)
        assertEquals(3, longest)
    }

    @Test
    fun `monthGridCells aligns to 7-day weeks`() {
        val cells = DateUtils.monthGridCells(2026, Calendar.NOVEMBER)
        assertTrue(cells.size % 7 == 0)
        assertEquals(30, cells.count { it.dayOfMonth != null })
    }

    @Test
    fun `JournalMood fromRaw safely falls back to REFLECTIVE`() {
        assertEquals(JournalMood.GRATITUDE, JournalMood.fromRaw("GRATITUDE"))
        assertEquals(JournalMood.REFLECTIVE, JournalMood.fromRaw("NON_EXISTENT"))
        assertEquals(JournalMood.REFLECTIVE, JournalMood.fromRaw(null))
    }
}
