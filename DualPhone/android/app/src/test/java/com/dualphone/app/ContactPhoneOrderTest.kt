package com.dualphone.app

import com.dualphone.app.core.common.CallEntry
import com.dualphone.app.core.common.CallKind
import com.dualphone.app.core.common.ContactDraft
import com.dualphone.app.core.common.LabeledValue
import com.dualphone.app.core.common.PhoneField
import com.dualphone.app.core.common.appendPhoneToDraft
import com.dualphone.app.core.common.findLastUsedPhoneKey
import com.dualphone.app.core.common.orderPhonesWithLastUsed
import com.dualphone.app.core.common.selectLastUsedContactNumber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContactPhoneOrderTest {
    private fun entry(id: Long, number: String, dateMillis: Long) = CallEntry(
        id = id,
        number = number,
        normalized = number,
        presentationRestricted = false,
        name = null,
        photoUri = null,
        kind = CallKind.OUTGOING,
        dateMillis = dateMillis,
        durationSec = 10L,
        phoneAccountId = null,
        simLabel = null,
    )

    @Test
    fun `puts last used phone number first when a call exists`() {
        val phones = listOf(
            LabeledValue("0550 11 22 33", 2, primary = true),
            LabeledValue("0675 06 69 44", 2, primary = false),
            LabeledValue("021 12 34 56", 1, primary = false),
        )
        val calls = listOf(
            entry(1L, "0550112233", 1000L),
            entry(2L, "+213675066944", 2000L),
        )
        val key = findLastUsedPhoneKey(phones, calls)
        val ordered = orderPhonesWithLastUsed(phones, key)
        assertEquals("0675 06 69 44", ordered.first().value)
        assertEquals("0550 11 22 33", ordered[1].value)
        assertEquals("021 12 34 56", ordered[2].value)
    }

    @Test
    fun `preserves original phone order when no call exists`() {
        val phones = listOf(
            LabeledValue("0550 11 22 33", 2, primary = true),
            LabeledValue("0675 06 69 44", 2, primary = false),
        )
        val key = findLastUsedPhoneKey(phones, listOf(entry(1L, "0770000000", 3000L)))
        assertNull(key)
        assertEquals(phones, orderPhonesWithLastUsed(phones, key))
    }

    @Test
    fun `selects last used number in contact list or falls back to primary`() {
        val latest = mapOf("675066944" to 2000L, "550112233" to 1000L)
        assertEquals(
            "0675 06 69 44",
            selectLastUsedContactNumber(listOf("0550 11 22 33", "0675 06 69 44"), latest, "0550 11 22 33"),
        )
        assertEquals(
            "0550 11 22 33",
            selectLastUsedContactNumber(listOf("0550 11 22 33", "0675 06 69 44"), emptyMap(), "0550 11 22 33"),
        )
    }

    @Test
    fun `appends new phone number to existing contact draft without duplicating`() {
        val draft = ContactDraft(
            contactId = 10L,
            givenName = "Amine",
            phones = listOf(PhoneField("0550 11 22 33", primary = true)),
        )
        val appended = appendPhoneToDraft(draft, "0675 06 69 44")
        assertEquals(2, appended.phones.size)
        assertEquals("0675 06 69 44", appended.phones[1].number)

        val noDup = appendPhoneToDraft(appended, "+213675066944")
        assertEquals(2, noDup.phones.size)
    }
}
