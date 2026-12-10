package app.sable.telephony

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressesTest {
    @Test
    fun `matches local and international algerian mobile numbers`() {
        assertTrue(Addresses.areSameAddress("0675 06 69 44", "+213675066944"))
        assertTrue(Addresses.areSameAddress("+213 675 06 69 44", "0675066944"))
        assertTrue(Addresses.areSameAddress("00213675066944", "0675 06 69 44"))
        assertTrue(Addresses.areSameAddress("+2130675066944", "0675066944"))
        assertTrue(Addresses.areSameAddress("0675066944", "675066944"))
    }

    @Test
    fun `uses canonical E164 resolver to distinguish foreign international numbers`() {
        val dzResolver: (String) -> String? = { addr ->
            when {
                addr.startsWith("+") -> addr
                addr.startsWith("0") && addr.length == 10 -> "+213${addr.drop(1)}"
                else -> addr
            }
        }
        assertTrue(Addresses.areSameAddress("0675066944", "+213675066944", dzResolver))
        assertFalse(Addresses.areSameAddress("0675066944", "+33675066944", dzResolver))
    }

    @Test
    fun `keeps short codes and alphanumeric senders strict`() {
        assertTrue(Addresses.areSameAddress("Google", "GOOGLE"))
        assertFalse(Addresses.areSameAddress("Google", "GoogleAuth"))
        assertFalse(Addresses.areSameAddress("600", "1600"))
        assertFalse(Addresses.areSameAddress("600", "+213600"))
        assertFalse(Addresses.areSameAddress("0675066944", "0775066944"))
    }
}
