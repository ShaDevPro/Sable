package app.sable.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneExtractorTest {
    @Test
    fun `extracts local and international phone numbers from sms body`() {
        val text = "Appelez-moi au 0553 91 50 88 ou +213 675 06 69 44 svp."
        val numbers = PhoneExtractor.numbers(text)
        assertEquals(listOf("0553915088", "+213675066944"), numbers)
    }

    @Test
    fun `ignores short otp codes, dates, and URL coordinates`() {
        assertTrue(PhoneExtractor.numbers("G-329836 est votre code de validation Google.").isEmpty())
        assertTrue(PhoneExtractor.numbers("Avant le 15/12/2026 pour 2499.99 DA.").isEmpty())
        assertTrue(PhoneExtractor.numbers("https://maps.google.com/?q=33.8018018,2.8838647").isEmpty())
    }
}
