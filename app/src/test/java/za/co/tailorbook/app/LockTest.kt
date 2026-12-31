package za.co.tailorbook.app

import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LockTest {

    private val now = 1_800_000_000_000
    private fun daysAgo(days: Long) = now - TimeUnit.DAYS.toMillis(days)

    @Test
    fun locksAfterSevenDaysWithoutTheServer() {
        assertNull(Lock.reasonAt(now, now, false))
        assertNull(Lock.reasonAt(now, daysAgo(7), false))
        assertEquals(Lock.Reason.TOO_LONG_OFFLINE, Lock.reasonAt(now, daysAgo(7) - 1, false))
    }

    @Test
    fun settingTheDateBackDoesNotHelp() {
        assertNull(Lock.reasonAt(now, daysAgo(-1), false))
        assertEquals(Lock.Reason.TOO_LONG_OFFLINE, Lock.reasonAt(now, daysAgo(-2), false))
    }

    @Test
    fun switchedOffComesFirst() {
        assertEquals(Lock.Reason.SWITCHED_OFF, Lock.reasonAt(now, now, true))
        assertEquals(Lock.Reason.SWITCHED_OFF, Lock.reasonAt(now, daysAgo(30), true))
    }
}
