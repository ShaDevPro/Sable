package app.sable.telephony

import android.telephony.SmsManager
import org.junit.Assert.assertEquals
import org.junit.Test

class SmsSendFailureTest {
    @Test
    fun normalizesFullPhoneNumbersForTheSelectedSimCountry() {
        val result = normalizeSmsAddress("0550 123 456", "dz") { address, country ->
            assertEquals("0550 123 456", address)
            assertEquals("DZ", country)
            "+213550123456"
        }

        assertEquals("+213550123456", result)
    }

    @Test
    fun preservesShortCodesAndUnparseableAddresses() {
        var shortCodeFormatterCalled = false
        val shortCode = normalizeSmsAddress("600", "DZ") { _, _ ->
            shortCodeFormatterCalled = true
            null
        }
        val invalidNumber = normalizeSmsAddress("1234567890", "DZ") { _, _ -> null }

        assertEquals("600", shortCode)
        assertEquals("1234567890", invalidNumber)
        assertEquals(false, shortCodeFormatterCalled)
    }

    @Test
    fun mapsSmsManagerResultsToUsefulFailureCodes() {
        assertEquals("generic", smsErrorCode(SmsManager.RESULT_ERROR_GENERIC_FAILURE))
        assertEquals("no_service", smsErrorCode(SmsManager.RESULT_ERROR_NO_SERVICE))
        assertEquals("radio_off", smsErrorCode(SmsManager.RESULT_ERROR_RADIO_OFF))
        assertEquals("null_pdu", smsErrorCode(SmsManager.RESULT_ERROR_NULL_PDU))
        assertEquals("limit_exceeded", smsErrorCode(SmsManager.RESULT_ERROR_LIMIT_EXCEEDED))
        assertEquals("fdn_check_failure", smsErrorCode(SmsManager.RESULT_ERROR_FDN_CHECK_FAILURE))
        assertEquals("generic_37", smsErrorCode(SmsManager.RESULT_ERROR_GENERIC_FAILURE, 37))
        assertEquals("no_service", smsErrorCode(SmsManager.RESULT_ERROR_NO_SERVICE, 37))
    }

    @Test
    fun preservesSpecificSubmissionFailures() {
        assertEquals("security_exception", smsSubmissionErrorCode(SecurityException(), "send_exception"))
        assertEquals("unsupported", smsSubmissionErrorCode(UnsupportedOperationException(), "send_exception"))
        assertEquals("invalid_subscription", smsSubmissionErrorCode(IllegalArgumentException(), "invalid_subscription"))
    }

    @Test
    fun classifiesHardVsTransientSmsSendFailures() {
        assertEquals(true, isImmediateSmsFailure(SmsManager.RESULT_ERROR_RADIO_OFF))
        assertEquals(true, isImmediateSmsFailure(SmsManager.RESULT_ERROR_NO_SERVICE))
        assertEquals(true, isImmediateSmsFailure(SmsManager.RESULT_ERROR_FDN_CHECK_FAILURE))
        assertEquals(true, isImmediateSmsFailure(SmsManager.RESULT_ERROR_NULL_PDU))
        assertEquals(false, isImmediateSmsFailure(SmsManager.RESULT_ERROR_GENERIC_FAILURE))
        assertEquals(false, isImmediateSmsFailure(SmsManager.RESULT_RIL_SMS_SEND_FAIL_RETRY))
        assertEquals(false, isImmediateSmsFailure(0))
    }
}
