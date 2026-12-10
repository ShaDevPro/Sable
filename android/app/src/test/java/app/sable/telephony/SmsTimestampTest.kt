package app.sable.telephony

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsTimestampTest {
    @Test
    fun `keeps positive primary timestamp`() {
        assertEquals(1_764_850_000_000L, resolveValidTimestamp(1_764_850_000_000L, 1_700_000_000_000L, 1_800_000_000_000L))
    }

    @Test
    fun `falls back to secondary timestamp when primary is zero or negative`() {
        assertEquals(1_764_850_000_000L, resolveValidTimestamp(0L, 1_764_850_000_000L, 1_800_000_000_000L))
        assertEquals(1_764_850_000_000L, resolveValidTimestamp(-3_600_000L, 1_764_850_000_000L, 1_800_000_000_000L))
    }

    @Test
    fun `falls back to current wall clock when both timestamps are invalid`() {
        assertEquals(1_800_000_000_000L, resolveValidTimestamp(0L, 0L, 1_800_000_000_000L))
        assertEquals(1_800_000_000_000L, resolveValidTimestamp(-1L, -3_600_000L, 1_800_000_000_000L))
    }

    @Test
    fun `filters out-of-order historical rollback rows from trusted timeline`() {
        val raw = listOf(
            52L to 1_795_033_070_339L,
            83L to 1_795_624_755_000L,
            84L to 1_795_033_070_340L,
            85L to 1_795_033_070_341L,
            86L to 1_795_678_412_000L,
            107L to 1_796_304_241_000L,
            108L to 1_795_033_070_342L,
            109L to 1_795_033_070_343L,
            110L to 1_796_390_438_568L,
        )
        val trusted = trustedMonotonicSmsTimeline(raw)
        assertEquals(listOf(52L, 83L, 86L, 107L, 110L), trusted.map { it.first })
    }

    @Test
    fun `interpolates missing sms timestamps between trusted neighbors`() {
        val prevId = 107L
        val prevDate = 1_796_304_241_000L
        val nextId = 110L
        val nextDate = 1_796_390_438_568L

        val ts108 = interpolateSmsTimestamp(108L, prevId, prevDate, nextId, nextDate, 1_796_406_900_000L)
        val ts109 = interpolateSmsTimestamp(109L, prevId, prevDate, nextId, nextDate, 1_796_406_900_000L)
        assertTrue(ts108 in (prevDate + 1) until nextDate)
        assertTrue(ts109 in (ts108 + 1) until nextDate)
    }
}
