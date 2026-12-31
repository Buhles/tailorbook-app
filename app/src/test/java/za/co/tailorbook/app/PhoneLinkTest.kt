package za.co.tailorbook.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The same examples as tests/Unit/WhatsAppLinkTest.php on the website. */
class PhoneLinkTest {

    @Test
    fun numbersBecomeInternational() {
        fun check(phone: String?, code: String, expected: String?) =
            assertEquals("$phone with '$code'", expected, PhoneLink.internationalNumber(phone, code))

        check("+44 7911 123456", "", "447911123456")
        check("0044 7911 123456", "", "447911123456")
        check("07911 123456", "44", "447911123456")
        check("7911 123456", "44", "447911123456")
        check("447911123456", "44", "447911123456")
        check("(0)7911-123 456", "+44", "447911123456")
        check("447911123456", "", "447911123456")
        check("07911 123456", "", null)
        check("", "44", null)
        check(null, "44", null)
        check("n/a", "44", null)
    }

    @Test
    fun links() {
        assertEquals("https://wa.me/447911123456", PhoneLink.whatsApp("07911 123456", "44"))
        assertNull(PhoneLink.whatsApp("07911 123456", ""))
        assertEquals("tel:+447911123456", PhoneLink.call("07911 123456", "44"))
        assertEquals("tel:07911123456", PhoneLink.call("07911 123456", ""))
        assertNull(PhoneLink.call("n/a", "44"))
    }
}
