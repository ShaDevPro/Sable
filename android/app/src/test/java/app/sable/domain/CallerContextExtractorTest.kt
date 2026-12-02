package app.sable.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallerContextExtractorTest {
    @Test
    fun matchesInternationalAndLocalPhoneFormats() {
        assertTrue(CallerContextExtractor.phoneEquivalent("+33612345678", "0612345678"))
        assertTrue(CallerContextExtractor.phoneEquivalent("00212 612-345678", "0612345678"))
        assertFalse(CallerContextExtractor.phoneEquivalent("1234", "0612341234"))
    }

    @Test
    fun extractsSignatureCluesAndSkipsOtpAndRawNumbers() {
        assertEquals(
            "Karim",
            CallerContextExtractor.extractFromConversation(
                title = "+33612345678",
                addressKey = "+33612345678",
                incomingBodies = listOf("Bonjour, c'est Karim de l'atelier."),
            ),
        )
        assertEquals(
            "Clinique Atlas",
            CallerContextExtractor.extractFromConversation(
                title = "Clinique Atlas",
                addressKey = "+212522000000",
                incomingBodies = emptyList(),
            ),
        )
        assertNull(
            CallerContextExtractor.extractFromConversation(
                title = "0612345678",
                addressKey = "0612345678",
                incomingBodies = listOf("Your code is 123456", "Merci beaucoup"),
            ),
        )
    }

    @Test
    fun extractsMentionedContactNameAroundPhoneNumber() {
        assertEquals(
            "Dr Benali",
            CallerContextExtractor.extractFromMention(
                "Voici le numéro de Dr Benali : 06 12 34 56 78 pour demain.",
                "+33612345678",
            ),
        )
        assertNull(
            CallerContextExtractor.extractFromMention(
                "Appelez le 06 99 88 77 66 svp.",
                "+33612345678",
            ),
        )
    }
}
