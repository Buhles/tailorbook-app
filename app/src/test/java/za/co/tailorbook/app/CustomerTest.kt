package za.co.tailorbook.app

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomerTest {

    private fun customer(phone: String? = "+268 7685-9449", dueDate: String? = null) =
        Customer("uuid", "Thandi", "Dlamini", phone, dueDate, null, emptyMap())

    @Test
    fun searchFindsNameAndPhoneInAnyOrder() {
        assertTrue(customer().matches(""))
        assertTrue(customer().matches("  dlam THA "))
        assertTrue(customer().matches("thandi 7685"))
        assertTrue(customer().matches("76859449"))
        assertFalse(customer().matches("thandi zulu"))
        assertFalse(customer(phone = null).matches("7685"))
    }

    @Test
    fun dueDateIsCountedInWholeDays() {
        val today = LocalDate.of(2026, 12, 31)

        assertNull(customer().daysUntilDue(today))
        assertEquals("Overdue", dueLabel(customer(dueDate = "2026-12-30").daysUntilDue(today)!!))
        assertEquals("Due today", dueLabel(customer(dueDate = "2026-12-31").daysUntilDue(today)!!))
        assertEquals("Due in 1 day", dueLabel(customer(dueDate = "2027-01-01").daysUntilDue(today)!!))
        assertEquals("overdue by 2 days", dueDetail(-2))
    }

    @Test
    fun measurementsShowWithoutUselessZeros() {
        assertEquals("30", measurementText(30.0))
        assertEquals("30.5", measurementText(30.5))
        assertEquals("—", measurementText(null))
    }

    @Test
    fun typedMeasurementsAreChecked() {
        assertNull(parseMeasurement("  "))
        assertEquals(30.5, parseMeasurement(" 30,5 ")!!, 0.0)
        for (wrong in listOf("abc", "-1", "1001", "3.0.5", "NaN")) {
            assertThrows(NumberFormatException::class.java) { parseMeasurement(wrong) }
        }
    }
}
