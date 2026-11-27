package com.example.util

import androidx.annotation.StringRes
import com.example.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateUtils {
    private fun keyFormatter() = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private fun displayFullFormatter() = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
    private fun displayLongFormatter() = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault())
    private fun monthYearFormatter() = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
    private fun timeFormatter() = SimpleDateFormat("h:mm a", Locale.getDefault())

    fun todayKey(): String = keyFormatter().format(Date())

    fun dateKeyFromCalendar(year: Int, monthZeroBased: Int, dayOfMonth: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, dayOfMonth)
        }
        return keyFormatter().format(cal.time)
    }

    fun parseDateKey(dateKey: String): Calendar? {
        if (dateKey.length != 10) return null
        return try {
            val date = keyFormatter().parse(dateKey) ?: return null
            Calendar.getInstance().apply { time = date }
        } catch (_: Exception) {
            null
        }
    }

    fun formatShortDate(dateKey: String): String {
        val cal = parseDateKey(dateKey) ?: return dateKey
        return displayFullFormatter().format(cal.time)
    }

    fun formatLongDate(dateKey: String): String {
        val cal = parseDateKey(dateKey) ?: return dateKey
        return displayLongFormatter().format(cal.time)
    }

    fun formatTime(date: Date?): String {
        if (date == null) return ""
        return timeFormatter().format(date)
    }

    fun formatMonthYear(year: Int, monthZeroBased: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return monthYearFormatter().format(cal.time)
    }

    @StringRes
    fun greetingResForHour(hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Int =
        when (hourOfDay) {
            in 5..11 -> R.string.greeting_morning
            in 12..16 -> R.string.greeting_afternoon
            in 17..20 -> R.string.greeting_evening
            else -> R.string.greeting_late_night
        }

    data class WeekDayItem(
        val dateKey: String,
        val dayLetter: String,
        val dayNumber: String,
        val isToday: Boolean
    )

    fun currentSevenDays(): List<WeekDayItem> {
        val today = todayKey()
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -6)
        val dayLetterFmt = SimpleDateFormat("EEEEE", Locale.getDefault())
        return (0 until 7).map {
            val key = keyFormatter().format(cal.time)
            val item = WeekDayItem(
                dateKey = key,
                dayLetter = dayLetterFmt.format(cal.time).uppercase(Locale.getDefault()),
                dayNumber = cal.get(Calendar.DAY_OF_MONTH).toString(),
                isToday = key == today
            )
            cal.add(Calendar.DAY_OF_YEAR, 1)
            item
        }
    }

    data class MonthDayCell(
        val dayOfMonth: Int?,
        val dateKey: String?
    )

    fun monthGridCells(year: Int, monthZeroBased: Int): List<MonthDayCell> {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val leadingBlanks = firstDayOfWeek - Calendar.SUNDAY
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val cells = mutableListOf<MonthDayCell>()
        repeat(leadingBlanks) { cells.add(MonthDayCell(null, null)) }
        for (day in 1..daysInMonth) {
            cells.add(MonthDayCell(day, dateKeyFromCalendar(year, monthZeroBased, day)))
        }
        while (cells.size % 7 != 0) {
            cells.add(MonthDayCell(null, null))
        }
        return cells
    }

    fun calculateStreaks(entryDateKeys: Set<String>): Pair<Int, Int> {
        if (entryDateKeys.isEmpty()) return 0 to 0
        val sortedDates = entryDateKeys.mapNotNull { parseDateKey(it) }
            .sortedBy { it.timeInMillis }
        if (sortedDates.isEmpty()) return 0 to 0

        var longest = 1
        var run = 1
        for (i in 1 until sortedDates.size) {
            val prev = sortedDates[i - 1].clone() as Calendar
            prev.add(Calendar.DAY_OF_YEAR, 1)
            if (keyFormatter().format(prev.time) == keyFormatter().format(sortedDates[i].time)) {
                run++
                if (run > longest) longest = run
            } else if (keyFormatter().format(sortedDates[i - 1].time) != keyFormatter().format(sortedDates[i].time)) {
                run = 1
            }
        }

        val today = todayKey()
        val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val yesterday = keyFormatter().format(yesterdayCal.time)

        var current = 0
        val cursor = when {
            entryDateKeys.contains(today) -> Calendar.getInstance()
            entryDateKeys.contains(yesterday) -> yesterdayCal
            else -> null
        }
        if (cursor != null) {
            while (entryDateKeys.contains(keyFormatter().format(cursor.time))) {
                current++
                cursor.add(Calendar.DAY_OF_YEAR, -1)
            }
        }
        return current to longest
    }

    fun countWords(text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        var cjkCount = 0
        val nonCjkBuilder = StringBuilder()
        for (ch in trimmed) {
            val block = Character.UnicodeBlock.of(ch)
            val isCjk = block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
                block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
                block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_B ||
                block == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS ||
                block == Character.UnicodeBlock.HIRAGANA ||
                block == Character.UnicodeBlock.KATAKANA
            if (isCjk) {
                cjkCount++
                nonCjkBuilder.append(' ')
            } else {
                nonCjkBuilder.append(ch)
            }
        }
        val latinWords = nonCjkBuilder.toString()
            .trim()
            .takeIf { it.isNotEmpty() }
            ?.split(Regex("\\s+"))
            ?.count { token -> token.any { it.isLetterOrDigit() } }
            ?: 0
        return cjkCount + latinWords
    }
}
