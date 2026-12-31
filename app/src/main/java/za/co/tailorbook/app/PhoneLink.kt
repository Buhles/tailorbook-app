package za.co.tailorbook.app

// The same rules as app/Services/WhatsAppLink.php on the website.
object PhoneLink {

    /** The digits WhatsApp needs ("26876000001"), or null when the number can't be made international safely. */
    fun internationalNumber(phone: String?, countryCode: String): String? {
        val raw = phone.orEmpty().trim()
        val digits = raw.filter { it in '0'..'9' }
        val code = countryCode.filter { it in '0'..'9' }

        return when {
            digits.isEmpty() -> null
            raw.startsWith("+") -> digits
            digits.startsWith("00") -> digits.drop(2).ifEmpty { null }
            code.isEmpty() -> if (digits.startsWith("0")) null else digits
            digits.startsWith(code) && digits.length >= code.length + 7 -> digits
            else -> digits.trimStart('0').ifEmpty { null }?.let { code + it }
        }
    }

    fun whatsApp(phone: String?, countryCode: String): String? =
        internationalNumber(phone, countryCode)?.let { "https://wa.me/$it" }

    fun call(phone: String?, countryCode: String): String? {
        if (phone.orEmpty().none { it in '0'..'9' }) return null

        return internationalNumber(phone, countryCode)?.let { "tel:+$it" }
            ?: ("tel:" + phone.orEmpty().filter { it in '0'..'9' || it == '+' })
    }
}
