package app.sable

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsIntentParserTest {
    @Test
    fun explicitSmsRecipientTakesPriorityAndUriRecipientIsFallback() {
        assertEquals("+33612345678", resolveSmsRecipient("+33612345678", ""))
        assertEquals("+33612345678", resolveSmsRecipient(null, "+33612345678"))
        assertEquals("+33612345678", resolveSmsRecipient("", "+33612345678"))
    }

    @Test
    fun smsIntentOpensConversationUnlessItContainsPrefilledMessageText() {
        assertTrue(shouldOpenConversationFromSmsIntent("+33612345678", ""))
        assertFalse(shouldOpenConversationFromSmsIntent("+33612345678", "Prérempli"))
        assertFalse(shouldOpenConversationFromSmsIntent("", ""))
    }

    @Test
    fun opaqueSmsUriBodyDecodesQueryValues() {
        assertEquals(
            "hello world & more +",
            opaqueSmsBody("+15551234567?body=hello+world%20%26%20more%20%2B"),
        )
    }

    @Test
    fun opaqueSmsUriWithoutBodyReturnsNull() {
        assertNull(opaqueSmsBody("+15551234567"))
    }
}
