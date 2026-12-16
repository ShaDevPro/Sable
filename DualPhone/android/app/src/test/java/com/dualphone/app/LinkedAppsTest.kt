package com.dualphone.app

import com.dualphone.app.core.common.LinkedActionKind
import com.dualphone.app.core.common.LinkedAppAction
import com.dualphone.app.core.common.LinkedAppKind
import com.dualphone.app.core.common.classifyLinkedMimeType
import com.dualphone.app.core.common.deduplicateLinkedActions
import com.dualphone.app.core.common.whatsappChatDigits
import com.dualphone.app.core.common.whatsappDigitsForFallback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkedAppsTest {
    @Test
    fun `classifies WhatsApp, Business, Viber, Telegram, and Signal mimetypes`() {
        assertEquals(
            LinkedAppKind.WHATSAPP to LinkedActionKind.MESSAGE,
            classifyLinkedMimeType("vnd.android.cursor.item/vnd.com.whatsapp.profile"),
        )
        assertEquals(
            LinkedAppKind.WHATSAPP_BUSINESS to LinkedActionKind.VIDEO_CALL,
            classifyLinkedMimeType("vnd.android.cursor.item/vnd.com.whatsapp.w4b.video.call"),
        )
        assertEquals(
            LinkedAppKind.VIBER to LinkedActionKind.VOICE_CALL,
            classifyLinkedMimeType("vnd.android.cursor.item/vnd.com.viber.voip.viber_number_call"),
        )
        assertEquals(
            LinkedAppKind.TELEGRAM to LinkedActionKind.MESSAGE,
            classifyLinkedMimeType("vnd.android.cursor.item/vnd.org.telegram.messenger.android.profile"),
        )
        assertEquals(
            LinkedAppKind.SIGNAL to LinkedActionKind.VOICE_CALL,
            classifyLinkedMimeType("vnd.android.cursor.item/vnd.org.thoughtcrime.securesms.call"),
        )
        assertNull(classifyLinkedMimeType("vnd.android.cursor.item/vnd.com.viber.voip.viber_out_call_viber"))
        assertNull(classifyLinkedMimeType("vnd.android.cursor.item/phone_v2"))
    }

    @Test
    fun `deduplicates and sorts linked actions cleanly`() {
        val input = listOf(
            LinkedAppAction(LinkedAppKind.TELEGRAM, LinkedActionKind.VOICE_CALL, 30L, "m2", "org.telegram.messenger"),
            LinkedAppAction(LinkedAppKind.WHATSAPP, LinkedActionKind.MESSAGE, 10L, "m1", "com.whatsapp"),
            LinkedAppAction(LinkedAppKind.WHATSAPP, LinkedActionKind.MESSAGE, 11L, "m1", "com.whatsapp"),
            LinkedAppAction(LinkedAppKind.WHATSAPP, LinkedActionKind.VOICE_CALL, 0L, "invalid", "com.whatsapp"),
        )
        val result = deduplicateLinkedActions(input)
        assertEquals(2, result.size)
        assertEquals(LinkedAppKind.WHATSAPP, result[0].app)
        assertEquals(10L, result[0].dataId)
        assertEquals(LinkedAppKind.TELEGRAM, result[1].app)
    }

    @Test
    fun `formats local numbers as E164 digits for WhatsApp fallback`() {
        assertEquals("213675066944", whatsappDigitsForFallback("0675 06 69 44", "DZ"))
        assertEquals("33612345678", whatsappDigitsForFallback("+33 6 12 34 56 78", "DZ"))
    }

    @Test
    fun `extracts WhatsApp chat number from synchronized JID`() {
        assertEquals("213675066944", whatsappChatDigits("213675066944@s.whatsapp.net", "DZ"))
        assertEquals("213675066944", whatsappChatDigits("+213 675 06 69 44", "DZ"))
        assertNull(whatsappChatDigits("not a phone number", "DZ"))
    }
}
