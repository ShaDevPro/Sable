package com.dualphone.app.feature.phone

import android.content.Intent
import com.dualphone.app.core.common.PhoneField
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneLaunchTest {
    @Test
    fun launcherOpensRecentsWhileDialIntentsOpenKeypad() {
        assertFalse(shouldOpenKeypad(Intent.ACTION_MAIN, null))
        assertTrue(shouldOpenKeypad(Intent.ACTION_DIAL, null))
        assertTrue(shouldOpenKeypad(Intent.ACTION_CALL, null))
    }

    @Test
    fun numericDialIntentKeepsNumberEntryOnKeypad() {
        assertFalse(shouldOpenKeypad(Intent.ACTION_MAIN, "+15551234567"))
    }

    @Test
    fun notificationLaunchWithoutActionKeepsRecentsDefault() {
        assertFalse(shouldOpenKeypad(null, null))
    }

    @Test
    fun contactInsertIntentPrefillsNamePhoneEmailAndCompany() {
        val draft = contactDraftFromInsert(
            name = "Sable test",
            phone = "+15551230009",
            phoneType = 2,
            email = "test@example.com",
            emailType = 1,
            company = "Sable",
            jobTitle = "Tester",
        )

        assertEquals("Sable test", draft.givenName)
        assertEquals("Sable", draft.company)
        assertEquals("Tester", draft.jobTitle)
        assertEquals(PhoneField(number = "+15551230009", type = 2, primary = true), draft.phones.single())
        assertEquals("test@example.com", draft.emails.single().value)
        assertEquals(1, draft.emails.single().type)
    }
}
