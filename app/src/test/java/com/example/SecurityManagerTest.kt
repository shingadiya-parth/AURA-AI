package com.example

import com.example.aura.core.AuraTools
import com.example.aura.security.SecurityManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityManagerTest {

    private val security = SecurityManager()

    @Test
    fun blocksKnownBankingUpiAndPaymentApps() {
        val blocked = listOf(
            "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app",
            "net.one97.paytm",
            "in.org.npci.upiapp",
            "com.snapwork.hdfc",
            "com.csam.icici.bank.imobile",
            "com.sbi.lotusintouch",
            "com.fi.money",
            "com.famapp",
            "com.hdfcbank.payzapp",
            "com.idfcfirstbank.optimus",
            "com.yesbank",
            "com.rblbank.mobank",
            "com.amazon.mShop.android.shopping",
            "com.paypal.android.p2pmobile"
        )
        blocked.forEach { pkg ->
            assertFalse("Expected $pkg to be blocked", security.isPackageBlocked(pkg).allowed)
        }
    }

    @Test
    fun blocksUnknownFinancialPackagesByHeuristic() {
        assertFalse(security.isPackageBlocked("com.random.mybank.app").allowed)
        assertFalse(security.isPackageBlocked("in.acme.upi.collector").allowed)
        assertFalse(security.isPackageBlocked("com.example.wallet").allowed)
    }

    @Test
    fun allowsRegularNonFinancialApps() {
        val allowed = listOf(
            "com.google.android.youtube",
            "com.whatsapp",
            "com.android.chrome",
            "com.example"
        )
        allowed.forEach { pkg ->
            assertTrue("Expected $pkg to be allowed", security.isPackageBlocked(pkg).allowed)
        }
    }

    @Test
    fun enforcesCustomDenylist() {
        security.updateCustomBlockedPackages(setOf("com.custom.privateapp"))
        assertFalse(security.isPackageBlocked("com.custom.privateapp").allowed)
        assertTrue(security.isPackageBlocked("com.google.android.youtube").allowed)
    }

    @Test
    fun detectsSensitivePasswordPinAndOtpFields() {
        assertTrue(security.isSensitiveInputField(isPasswordFlag = true))
        assertTrue(security.isSensitiveInputField(isPasswordFlag = false, hintText = "Enter UPI PIN"))
        assertTrue(security.isSensitiveInputField(isPasswordFlag = false, viewId = "com.app:id/otp_input"))
        assertTrue(security.isSensitiveInputField(isPasswordFlag = false, viewId = "com.app:id/pinCodeInput"))
        assertTrue(security.isSensitiveInputField(isPasswordFlag = false, contentDescription = "password field"))
        assertTrue(security.isSensitiveInputField(isPasswordFlag = false, hintText = "CVV"))
        assertTrue(security.isSensitiveInputField(isPasswordFlag = false, text = "Enter OTP"))
    }

    @Test
    fun allowsNormalSearchAndShippingFields() {
        assertFalse(security.isSensitiveInputField(isPasswordFlag = false, hintText = "Search YouTube"))
        assertFalse(security.isSensitiveInputField(isPasswordFlag = false, viewId = "com.app:id/shipping_address"))
        assertFalse(security.isSensitiveInputField(isPasswordFlag = false, hintText = "Write a message"))
    }

    @Test
    fun blocksFinancialAndOtpCommands() {
        assertFalse(security.checkCommand("Send 5000 INR via GPay").allowed)
        assertFalse(security.checkCommand("Read my OTP").allowed)
        assertTrue(security.checkCommand("Open YouTube and search Kotlin tutorials").allowed)
    }

    @Test
    fun auraToolsIncludesAllStep2AccessibilityActions() {
        assertTrue(AuraTools.ALL.contains(AuraTools.OPEN_APP))
        assertTrue(AuraTools.ALL.contains(AuraTools.GET_SCREEN_CONTENT))
        assertTrue(AuraTools.ALL.contains(AuraTools.TAP_ELEMENT))
        assertTrue(AuraTools.ALL.contains(AuraTools.TYPE_TEXT))
        assertTrue(AuraTools.ALL.contains(AuraTools.SCROLL_SCREEN))
        assertTrue(AuraTools.ALL.contains(AuraTools.SWIPE_SCREEN))
        assertTrue(AuraTools.ALL.contains(AuraTools.PRESS_BACK))
        assertTrue(AuraTools.ALL.contains(AuraTools.PRESS_HOME))
    }

    @Test
    fun enforcesStrictOptInAppAccessAllowlist() {
        val sec = SecurityManager()
        // Default OFF for regular apps
        assertFalse(sec.isAppControlAllowed("com.google.android.youtube").allowed)
        // Allowed once user turns ON
        sec.updateAllowedAgentPackages(setOf("com.google.android.youtube", "com.phonepe.app"))
        assertTrue(sec.isAppControlAllowed("com.google.android.youtube").allowed)
        // Permanently blocked financial/UPI app stays blocked even if present in allowlist
        assertFalse(sec.isAppControlAllowed("com.phonepe.app").allowed)
        // Custom denylist overrides allowlist
        sec.updateCustomBlockedPackages(setOf("com.google.android.youtube"))
        assertFalse(sec.isAppControlAllowed("com.google.android.youtube").allowed)
    }
}
