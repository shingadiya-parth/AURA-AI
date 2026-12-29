package com.example.aura.accessibility

import com.example.aura.ai.AuraAiBrain
import com.example.aura.core.ScreenAnalysis
import com.example.aura.core.ScreenSnapshot
import com.example.aura.security.SecurityManager

class ScreenUnderstandingEngine(
    private val aiBrain: AuraAiBrain,
    private val securityManager: SecurityManager
) {
    fun getCurrentSnapshot(): ScreenSnapshot {
        val service = AuraAccessibilityService.instance
        if (service != null) {
            return service.refreshSnapshot()
        }
        return AuraAccessibilityService.latestSnapshot.value
    }

    suspend fun inspectAndAnalyze(question: String, includeScreenshot: Boolean = true): ScreenAnalysis {
        val snap = getCurrentSnapshot()
        if (snap.isBlockedFinancialScreen) {
            return ScreenAnalysis(
                screenSummary = "Blocked: Financial, payment, or OTP screen detected.",
                screenType = "Protected Financial/OTP",
                detectedActions = emptyList(),
                detectedErrors = listOf(snap.blockReason),
                isFinancialOrOtp = true,
                suggestedNextStep = "Stop automation immediately and hand control back to the user."
            )
        }

        val bitmap = if (includeScreenshot) {
            ScreenCaptureService.instance?.captureSingleFrame()
        } else {
            null
        }

        val summary = snap.toCompactSummary()
        val analysis = aiBrain.analyzeScreen(bitmap, summary, question)

        // Double-check AI flag and text summary against local security rules
        val localCheck = securityManager.checkScreenText(
            snap.packageName,
            "${analysis.screenSummary} ${analysis.screenType}"
        )
        return if (analysis.isFinancialOrOtp || !localCheck.allowed) {
            analysis.copy(
                isFinancialOrOtp = true,
                suggestedNextStep = "Stop automation immediately; financial or OTP screen detected."
            )
        } else {
            analysis
        }
    }
}
