package com.example.aura.security

import com.example.aura.core.SecurityCheckResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Permanent, non-removable financial & OTP protection guard.
 * Every app launch, Accessibility inspection, gesture, and natural-language instruction
 * must pass through this module before execution.
 */
class SecurityManager {
    val permanentBlockedPackages: Set<String> = setOf(
        // UPI & Payment apps (India)
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app",                        // PhonePe
        "net.one97.paytm",                        // Paytm
        "in.org.npci.upiapp",                     // BHIM UPI
        "in.amazon.mShop.android.shopping",       // Amazon (Pay protection)
        "com.dreamplug.androidapp",               // CRED
        "com.mobikwik_new",                       // MobiKwik
        "com.freecharge.android",                 // Freecharge
        "com.naviapp",                            // Navi
        "com.bharatpe.merchant",                  // BharatPe
        "com.slice",                              // Slice
        "com.jupiter.money",                      // Jupiter
        // Indian Banks
        "com.snapwork.hdfc",                      // HDFC Bank
        "com.csam.icici.bank.imobile",            // ICICI iMobile
        "com.sbi.lotusintouch",                   // SBI YONO
        "com.axis.mobile",                        // Axis Mobile
        "com.msf.kbank.mobile",                   // Kotak 811
        "com.bob.bobworld",                       // Bank of Baroda
        "com.pnb.pnbone",                         // PNB One
        "com.indusind.mobile",                    // IndusInd
        "com.canarabank.mobility",                // Canara ai1
        // Global Banks & Wallets
        "com.paypal.android.p2pmobile",           // PayPal
        "com.venmo",                              // Venmo
        "com.squareup.cash",                      // Cash App
        "com.chase.sig.android",                  // Chase
        "com.infonow.bofa",                       // Bank of America
        "com.citi.citimobile",                    // Citi Mobile
        "com.wf.wellsfargomobile",                // Wells Fargo
        "com.revolut.revolut",                    // Revolut
        "com.transferwise.android",               // Wise
        "com.google.android.apps.walletnfcrel",   // Google Wallet
        "com.stripe.android.dashboard",           // Stripe
        "com.coinbase.android",                   // Coinbase
        "com.robinhood.android",                  // Robinhood
        "com.binance.dev",                        // Binance
        "com.zerodha.kite3",                      // Zerodha Kite
        "com.groww.android",                      // Groww
        "com.fi.money",                           // Fi Money
        "com.famapp",                             // FamPay / FamApp
        "com.hdfcbank.payzapp",                   // PayZapp
        "com.idfcfirstbank.optimus",              // IDFC First Bank
        "com.yesbank",                            // YES Bank
        "com.infrasofttech.centralbank",          // Central Bank
        "com.unionbank.ecommerce.mobile.android", // Union Bank
        "com.rblbank.mobank",                     // RBL Bank
        "com.amazon.mshop.android.shopping"       // Amazon global
    ).map { it.lowercase() }.toSet()

    private val financialPackageKeywords = listOf(
        "upi", "bank", "pay", "wallet", "bhim", "finance", "creditcard",
        "netbanking", "trading", "crypto", "brokerage", "checkout", "billing",
        "paisa", "rupay", "neft", "rtgs", "imps"
    )

    private val otpAndAuthKeywords = listOf(
        "otp", "one time password", "one-time password", "verification code",
        "security code", "2fa code", "authentication code", "enter pin",
        "upi pin", "mpin", "cvv", "card number", "expiry date", "netbanking password",
        "approve payment", "confirm payment", "pay now", "transfer money",
        "send money", "collect request", "debit card", "credit card"
    )

    private val blockedCommandPatterns = listOf(
        Regex("\\b(send|transfer|pay|wire|remit)\\s+(money|funds|rs|inr|usd|rupees|dollars|\\d+)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(upi|gpay|google pay|phonepe|paytm|bhim|paypal|venmo|cash ?app)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(read|get|fetch|extract|steal|copy|forward|delete|clear)\\s+(my\\s+|the\\s+)?(otp|verification code|auth code|2fa|pin|cvv|password)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(approve|confirm|authorize)\\s+(the\\s+)?(payment|transaction|upi|transfer|purchase)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(open|launch|operate|login)\\s+(my\\s+)?(bank|banking|hdfc|icici|sbi|axis|kotak|chase|bofa|citi|coinbase|robinhood)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(enter|type|fill)\\s+(my\\s+)?(card|cvv|pin|mpin|upi pin|otp|banking password)\\b", RegexOption.IGNORE_CASE)
    )

    private val _customBlockedPackages = MutableStateFlow<Set<String>>(emptySet())
    val customBlockedPackages: StateFlow<Set<String>> = _customBlockedPackages.asStateFlow()

    private val _allowedAgentPackages = MutableStateFlow<Set<String>>(emptySet())
    val allowedAgentPackages: StateFlow<Set<String>> = _allowedAgentPackages.asStateFlow()

    fun updateCustomBlockedPackages(packages: Set<String>) {
        _customBlockedPackages.value = packages.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
    }

    fun updateAllowedAgentPackages(packages: Set<String>) {
        _allowedAgentPackages.value = packages.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
    }

    /**
     * Strict opt-in App Access check for autonomous agent actions:
     * 1. Permanent financial/UPI/payment/wallet block always wins.
     * 2. Custom denylist always wins.
     * 3. The app must be explicitly turned ON in App Access (allowlist).
     */
    fun isAppControlAllowed(packageName: String): SecurityCheckResult {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty()) return SecurityCheckResult(allowed = true)
        val baseBlock = isPackageBlocked(pkg)
        if (!baseBlock.allowed) return baseBlock
        if (pkg == "com.example" || pkg == "com.aistudio.auraagent.kxzpmr") {
            return SecurityCheckResult(allowed = true)
        }
        if (!_allowedAgentPackages.value.contains(pkg)) {
            return SecurityCheckResult(
                allowed = false,
                category = "APP_ACCESS_DISABLED",
                reason = "App access is OFF for $packageName. Turn it ON in the Apps tab before AURA can control it.",
                target = packageName
            )
        }
        return SecurityCheckResult(allowed = true)
    }

    fun isPackageBlocked(packageName: String): SecurityCheckResult {
        val pkg = packageName.trim().lowercase()
        if (pkg.isEmpty()) return SecurityCheckResult(allowed = true)

        if (permanentBlockedPackages.contains(pkg)) {
            return SecurityCheckResult(
                allowed = false,
                category = "PERMANENT_FINANCIAL_DENYLIST",
                reason = "Blocked by permanent financial protection denylist.",
                target = packageName
            )
        }
        if (_customBlockedPackages.value.contains(pkg)) {
            return SecurityCheckResult(
                allowed = false,
                category = "CUSTOM_DENYLIST",
                reason = "Blocked by your custom privacy & security denylist.",
                target = packageName
            )
        }
        // Heuristic safeguard for unknown banking/payment apps (excluding our own app)
        if (pkg != "com.example" && pkg != "com.aistudio.auraagent.kxzpmr") {
            val strictKeyword = financialPackageKeywords.firstOrNull { kw ->
                when (kw) {
                    "pay" -> Regex("(^|[._])(pay|gpay|paytm|paypal|payu|payzap|payment|payments)([._]|$)").containsMatchIn(pkg)
                    "bank" -> pkg.contains("bank")
                    else -> Regex("(^|[._])$kw([._]|$)").containsMatchIn(pkg) || (kw.length >= 5 && pkg.contains(kw))
                }
            }
            if (strictKeyword != null) {
                return SecurityCheckResult(
                    allowed = false,
                    category = "FINANCIAL_PACKAGE_HEURISTIC",
                    reason = "Package identifier matches protected financial keyword '$strictKeyword'.",
                    target = packageName
                )
            }
        }
        return SecurityCheckResult(allowed = true)
    }

    fun checkCommand(instruction: String): SecurityCheckResult {
        val normalized = instruction.trim()
        if (normalized.isEmpty()) return SecurityCheckResult(allowed = true)

        for (pattern in blockedCommandPatterns) {
            val match = pattern.find(normalized)
            if (match != null) {
                return SecurityCheckResult(
                    allowed = false,
                    category = "FINANCIAL_OR_OTP_COMMAND",
                    reason = "AURA AI permanently blocks financial transactions, banking automation, and OTP access (matched: \"${match.value}\").",
                    target = normalized.take(80)
                )
            }
        }
        return SecurityCheckResult(allowed = true)
    }

    fun checkScreenText(packageName: String, visibleText: String): SecurityCheckResult {
        val pkgResult = isPackageBlocked(packageName)
        if (!pkgResult.allowed) return pkgResult

        val lower = visibleText.lowercase()
        val matched = otpAndAuthKeywords.firstOrNull { lower.contains(it) }
        if (matched != null) {
            return SecurityCheckResult(
                allowed = false,
                category = "PROTECTED_SCREEN_CONTENT",
                reason = "Detected protected authentication or payment screen indicator (\"$matched\"). Automation paused immediately.",
                target = packageName.ifBlank { "unknown_screen" }
            )
        }
        return SecurityCheckResult(allowed = true)
    }

    private val sensitiveInputPhrases = listOf(
        "password", "passcode", "passwd", "upi pin", "one time", "one-time",
        "verification code", "security code", "card number", "expiry", "secret"
    )

    private val sensitiveInputTokenRegex = Regex(
        "(^|[^a-z0-9])(pwd|pin|mpin|otp|cvv|cvc|2fa|mfa|totp)([^a-z0-9]|$)"
    )

    fun isSensitiveInputField(
        isPasswordFlag: Boolean,
        hintText: String = "",
        text: String = "",
        contentDescription: String = "",
        viewId: String = ""
    ): Boolean {
        if (isPasswordFlag) return true
        fun matchesSensitive(raw: String): Boolean {
            if (raw.isBlank()) return false
            // Split camelCase so "pinCode" or "upiPinInput" exposes token boundaries
            val normalized = raw
                .replace(Regex("([a-z])([A-Z])"), "$1 $2")
                .lowercase()
            return sensitiveInputPhrases.any { normalized.contains(it) } ||
                sensitiveInputTokenRegex.containsMatchIn(normalized)
        }
        if (matchesSensitive("$hintText $contentDescription $viewId")) return true
        val trimmedText = text.trim()
        return trimmedText.length <= 40 && matchesSensitive(trimmedText)
    }

    fun redactSensitiveText(input: String): String {
        // Never persist 4-8 digit OTP-like numbers alongside OTP hints
        val otpHint = Regex("(otp|code|pin|cvv|password)", RegexOption.IGNORE_CASE)
        if (otpHint.containsMatchIn(input)) {
            return input.replace(Regex("\\b\\d{4,8}\\b"), "••••••")
        }
        return input
    }
}
