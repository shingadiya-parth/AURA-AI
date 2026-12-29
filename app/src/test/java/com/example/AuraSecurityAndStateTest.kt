package com.example

import com.example.aura.core.TaskStateMachine
import com.example.aura.core.TaskStatus
import com.example.aura.data.AuraSettingsState
import com.example.aura.data.ReplyLanguage
import com.example.aura.security.SecurityManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuraSecurityAndStateTest {

    private val security = SecurityManager()

    @Test
    fun blocksPermanentFinancialApps() {
        assertFalse(security.isPackageBlocked("com.google.android.apps.nbu.paisa.user").allowed)
        assertFalse(security.isPackageBlocked("com.phonepe.app").allowed)
        assertFalse(security.isPackageBlocked("net.one97.paytm").allowed)
        assertFalse(security.isPackageBlocked("com.paypal.android.p2pmobile").allowed)
        assertFalse(security.isPackageBlocked("com.snapwork.hdfc").allowed)
    }

    @Test
    fun allowsSafeProductivityAndMediaApps() {
        assertTrue(security.isPackageBlocked("com.google.android.youtube").allowed)
        assertTrue(security.isPackageBlocked("com.whatsapp").allowed)
        assertTrue(security.isPackageBlocked("com.android.chrome").allowed)
        assertTrue(security.isPackageBlocked("com.mxtech.videoplayer").allowed)
        assertTrue(security.isPackageBlocked("com.lemon.lvoverseas").allowed)
    }

    @Test
    fun blocksFinancialAndOtpInstructions() {
        assertFalse(security.checkCommand("Send 5000 INR via GPay").allowed)
        assertFalse(security.checkCommand("Read my OTP from SMS").allowed)
        assertFalse(security.checkCommand("Approve the UPI payment request").allowed)
        assertFalse(security.checkCommand("Open my HDFC bank account").allowed)
        assertFalse(security.checkCommand("Enter my CVV and PIN").allowed)
    }

    @Test
    fun redactsSensitiveOtpNumbers() {
        val redacted = security.redactSensitiveText("Your OTP code is 482910")
        assertFalse(redacted.contains("482910"))
        assertTrue(redacted.contains("••••••"))
    }

    @Test
    fun validatesTaskStateMachineTransitions() {
        assertTrue(TaskStateMachine.canTransition(TaskStatus.PENDING, TaskStatus.PLANNING))
        assertTrue(TaskStateMachine.canTransition(TaskStatus.PLANNING, TaskStatus.RUNNING))
        assertTrue(TaskStateMachine.canTransition(TaskStatus.RUNNING, TaskStatus.WAITING_FOR_USER))
        assertTrue(TaskStateMachine.canTransition(TaskStatus.RUNNING, TaskStatus.PAUSED))
        assertTrue(TaskStateMachine.canTransition(TaskStatus.PAUSED, TaskStatus.RUNNING))
        assertTrue(TaskStateMachine.canTransition(TaskStatus.RUNNING, TaskStatus.RECOVERING))
        assertTrue(TaskStateMachine.canTransition(TaskStatus.RUNNING, TaskStatus.COMPLETED))
        assertFalse(TaskStateMachine.canTransition(TaskStatus.COMPLETED, TaskStatus.RUNNING))
        assertEquals(TaskStatus.CANCELLED, TaskStateMachine.transition(TaskStatus.RUNNING, TaskStatus.CANCELLED))
    }

    @Test
    fun defaultsToEnglishWithMultilingualRepliesOff() {
        val defaults = AuraSettingsState()
        assertEquals(ReplyLanguage.ENGLISH, defaults.activeReplyLanguage)
        assertFalse(defaults.gujaratiReplyEnabled)
        assertFalse(defaults.hindiReplyEnabled)
    }

    @Test
    fun generatesPersonalizedJarvisGreetings() {
        assertTrue(ReplyLanguage.ENGLISH.wakeGreeting("Parth").contains("Yes Parth"))
        assertTrue(ReplyLanguage.GUJARATI.wakeGreeting("Parth").contains("Bolo Parth"))
        assertTrue(ReplyLanguage.HINDI.wakeGreeting("Parth").contains("Bolo Parth"))
    }
}
