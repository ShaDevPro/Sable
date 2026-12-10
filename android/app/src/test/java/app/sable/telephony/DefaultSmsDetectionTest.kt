package app.sable.telephony

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultSmsDetectionTest {
    private val sablePkg = "app.sable"

    @Test
    fun `detects default sms via RoleManager even when legacy package lags on MIUI`() {
        assertTrue(
            isDefaultSmsApp(
                roleHeld = true,
                defaultPackage = "com.android.mms",
                secureSettingPackage = "com.android.mms",
                packageName = sablePkg,
            ),
        )
    }

    @Test
    fun `detects default sms via secure setting or legacy default package`() {
        assertTrue(
            isDefaultSmsApp(
                roleHeld = false,
                defaultPackage = sablePkg,
                secureSettingPackage = null,
                packageName = sablePkg,
            ),
        )
        assertTrue(
            isDefaultSmsApp(
                roleHeld = false,
                defaultPackage = null,
                secureSettingPackage = sablePkg,
                packageName = sablePkg,
            ),
        )
    }

    @Test
    fun `returns false when another app holds all default sms signals`() {
        assertFalse(
            isDefaultSmsApp(
                roleHeld = false,
                defaultPackage = "com.android.mms",
                secureSettingPackage = "com.android.mms",
                packageName = sablePkg,
            ),
        )
    }
}
