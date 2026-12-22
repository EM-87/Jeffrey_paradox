package com.em87.weirdclock

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The names of days, written out by hand: the pictures' files, and what
 * is asked of the services that take them.
 */
class CivilDaysTest {

    /** Every day the globe could look for a picture of, and centuries either side, named as a calendar would. */
    @Test
    fun `a day is named the way a calendar would name it`() {
        val by = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        val days = (CivilDays.epochDay(2000, 1, 1)..CivilDays.epochDay(2030, 1, 1)) +
            (CivilDays.epochDay(1583, 1, 1)..CivilDays.epochDay(2600, 1, 1) step 13)
        for (day in days) {
            val name = by.format(java.util.Date(day * CivilDays.DAY_MS))
            assertEquals(name, CivilDays.nameOf(day))
            // And back: its midnight, and the day before it.
            assertEquals(name, day * CivilDays.DAY_MS, DailyImageStore.msOf(name))
            assertEquals(name, CivilDays.nameOf(day - 1), DailyImageStore.before(name))
        }
    }
}
