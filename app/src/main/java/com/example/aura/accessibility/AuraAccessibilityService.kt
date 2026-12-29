package com.example.aura.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.aura.core.AuraContainer
import com.example.aura.core.ScreenElement
import com.example.aura.core.ScreenSnapshot
import com.example.aura.overlay.FloatingAssistantService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

private const val TAG = "AuraAccessibility"
private const val CONTENT_REFRESH_THROTTLE_MS = 400L

class AuraAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var lastContentRefreshMs = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
        Log.d(TAG, "AuraAccessibilityService connected.")
        refreshSnapshot()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        if (pkg.isNotBlank() && pkg != _foregroundPackage.value) {
            _foregroundPackage.value = pkg
        }
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                lastContentRefreshMs = System.currentTimeMillis()
                refreshSnapshot()
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                val now = System.currentTimeMillis()
                if (now - lastContentRefreshMs >= CONTENT_REFRESH_THROTTLE_MS) {
                    lastContentRefreshMs = now
                    refreshSnapshot()
                }
            }
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "AuraAccessibilityService interrupted.")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
        serviceScope.cancel()
    }

    fun refreshSnapshot(): ScreenSnapshot {
        val security = AuraContainer.getOrNull()?.securityManager
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard?.isKeyguardLocked == true) {
            val lockedSnap = ScreenSnapshot(
                packageName = "lockscreen",
                timestampMs = System.currentTimeMillis(),
                elements = emptyList(),
                isBlockedFinancialScreen = true,
                blockReason = "Device is locked. AURA never reads or bypasses the lock screen."
            )
            _latestSnapshot.value = lockedSnap
            return lockedSnap
        }
        val root = rootInActiveWindow
        if (root == null) {
            val pkg = _foregroundPackage.value
            val pkgCheck = security?.isPackageBlocked(pkg)
            val snap = ScreenSnapshot(
                packageName = pkg,
                timestampMs = System.currentTimeMillis(),
                elements = emptyList(),
                isBlockedFinancialScreen = pkgCheck?.allowed == false,
                blockReason = pkgCheck?.reason.orEmpty()
            )
            _latestSnapshot.value = snap
            return snap
        }

        val pkg = root.packageName?.toString().orEmpty().ifBlank { _foregroundPackage.value }
        _foregroundPackage.value = pkg

        val pkgCheck = security?.isPackageBlocked(pkg)
        if (pkgCheck != null && !pkgCheck.allowed) {
            val blocked = ScreenSnapshot(
                packageName = pkg,
                timestampMs = System.currentTimeMillis(),
                elements = emptyList(),
                isBlockedFinancialScreen = true,
                blockReason = pkgCheck.reason
            )
            _latestSnapshot.value = blocked
            recordSecurityAlert(pkgCheck.category, pkg, pkgCheck.reason)
            return blocked
        }

        val collected = mutableListOf<ScreenElement>()
        val textBuffer = StringBuilder()
        traverseNodes(root, collected, textBuffer, maxNodes = 80)

        val screenCheck = security?.checkScreenText(pkg, textBuffer.toString())
        if (screenCheck != null && !screenCheck.allowed) {
            val blocked = ScreenSnapshot(
                packageName = pkg,
                timestampMs = System.currentTimeMillis(),
                elements = emptyList(),
                isBlockedFinancialScreen = true,
                blockReason = screenCheck.reason
            )
            _latestSnapshot.value = blocked
            recordSecurityAlert(screenCheck.category, pkg, screenCheck.reason)
            return blocked
        }

        val snap = ScreenSnapshot(
            packageName = pkg,
            timestampMs = System.currentTimeMillis(),
            elements = collected,
            isBlockedFinancialScreen = false
        )
        _latestSnapshot.value = snap
        return snap
    }

    private fun traverseNodes(
        node: AccessibilityNodeInfo?,
        out: MutableList<ScreenElement>,
        textBuf: StringBuilder,
        maxNodes: Int
    ) {
        if (node == null || out.size >= maxNodes) return

        val isPassword = isProtectedInputNode(node)
        val rawText = if (isPassword) "" else node.text?.toString().orEmpty().trim()
        val rawDesc = if (isPassword) "" else node.contentDescription?.toString().orEmpty().trim()
        val viewId = node.viewIdResourceName.orEmpty()
        val cls = node.className?.toString().orEmpty()

        val bounds = Rect()
        node.getBoundsInScreen(bounds)

        if (rawText.isNotBlank() || rawDesc.isNotBlank() || node.isClickable || node.isEditable || node.isScrollable || isPassword) {
            out.add(
                ScreenElement(
                    text = rawText.take(120),
                    contentDescription = rawDesc.take(120),
                    className = cls,
                    viewId = viewId,
                    boundsLeft = bounds.left,
                    boundsTop = bounds.top,
                    boundsRight = bounds.right,
                    boundsBottom = bounds.bottom,
                    isClickable = node.isClickable,
                    isEditable = node.isEditable,
                    isScrollable = node.isScrollable,
                    isPassword = isPassword
                )
            )
            if (!isPassword) {
                if (rawText.isNotBlank()) textBuf.append(rawText).append(' ')
                if (rawDesc.isNotBlank()) textBuf.append(rawDesc).append(' ')
            }
        }

        for (i in 0 until node.childCount) {
            if (out.size >= maxNodes) break
            traverseNodes(node.getChild(i), out, textBuf, maxNodes)
        }
    }

    private fun recordSecurityAlert(category: String, target: String, reason: String) {
        val now = System.currentTimeMillis()
        if (target == lastBlockedTarget && now - lastBlockedTimeMs < 10_000L) return
        lastBlockedTarget = target
        lastBlockedTimeMs = now
        serviceScope.launch {
            AuraContainer.getOrNull()?.repository?.recordSecurityEvent(
                category = category,
                target = target,
                reason = reason,
                actionTaken = "Blocked screen inspection & automation"
            )
        }
    }

    fun tapByAnyKeyword(keywords: List<String>): Pair<Boolean, String> {
        for (kw in keywords) {
            val res = tapByTextOrDescription(kw)
            if (res.first) return res
            if (res.second.startsWith("Security block")) return res
        }
        return false to "No matching control found for ${keywords.take(3).joinToString(", ")}."
    }

    fun tapByTextOrDescription(query: String): Pair<Boolean, String> {
        val snap = refreshSnapshot()
        if (snap.isBlockedFinancialScreen) {
            return false to "Security block: ${snap.blockReason}"
        }
        val root = rootInActiveWindow ?: return false to "No active window accessible."
        val clean = query.trim().lowercase()
        val target = findBestNodeByQuery(root, clean)
            ?: return false to "Could not find UI element matching \"$query\"."

        if (isProtectedInputNode(target)) {
            return false to "Security block: refused to tap protected password, PIN, or OTP field."
        }

        var clickable: AccessibilityNodeInfo? = target
        var depth = 0
        while (clickable != null && !clickable.isClickable && depth < 5) {
            clickable = clickable.parent
            depth++
        }
        val nodeToClick = clickable ?: target
        val rect = Rect()
        nodeToClick.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            FloatingAssistantService.showTapPulse(rect.centerX(), rect.centerY())
        }

        val clicked = nodeToClick.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        return if (clicked) {
            true to "Tapped \"$query\"."
        } else if (!rect.isEmpty) {
            dispatchTapGesture(rect.centerX().toFloat(), rect.centerY().toFloat())
            true to "Tapped \"$query\" at (${rect.centerX()}, ${rect.centerY()})."
        } else {
            false to "Element \"$query\" refused click action and has empty screen bounds."
        }
    }

    fun longPressByText(query: String): Pair<Boolean, String> {
        val snap = refreshSnapshot()
        if (snap.isBlockedFinancialScreen) {
            return false to "Security block: ${snap.blockReason}"
        }
        val root = rootInActiveWindow ?: return false to "No active window accessible."
        val target = findBestNodeByQuery(root, query.trim().lowercase())
            ?: return false to "Could not find UI element matching \"$query\"."
        if (isProtectedInputNode(target)) {
            return false to "Security block: refused to long-press protected password, PIN, or OTP field."
        }
        val rect = Rect()
        target.getBoundsInScreen(rect)
        if (!rect.isEmpty) FloatingAssistantService.showTapPulse(rect.centerX(), rect.centerY())
        val ok = target.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
        return if (ok) true to "Long-pressed \"$query\"." else false to "Element \"$query\" does not support long press."
    }

    fun typeTextIntoFocusedOrQuery(text: String, targetQuery: String?): Pair<Boolean, String> {
        val snap = refreshSnapshot()
        if (snap.isBlockedFinancialScreen) {
            return false to "Security block: ${snap.blockReason}"
        }
        val security = AuraContainer.getOrNull()?.securityManager
        val textCheck = security?.checkScreenText(snap.packageName, text)
        if (textCheck != null && !textCheck.allowed) {
            return false to "Security block: refused to type sensitive financial/OTP data."
        }
        val root = rootInActiveWindow ?: return false to "No active window accessible."
        val node = if (!targetQuery.isNullOrBlank()) {
            findBestNodeByQuery(root, targetQuery.trim().lowercase())
        } else {
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findFirstEditable(root)
        } ?: return false to "No editable input field found on screen."

        if (isProtectedInputNode(node)) {
            return false to "Security block: AURA never enters text into password, PIN, or OTP fields. Please type it yourself."
        }

        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (!rect.isEmpty) FloatingAssistantService.showTapPulse(rect.centerX(), rect.centerY())

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return if (ok) {
            true to "Typed \"$text\"."
        } else {
            false to "Target field blocked programmatic text input."
        }
    }

    fun scroll(direction: String): Pair<Boolean, String> {
        val snap = refreshSnapshot()
        if (snap.isBlockedFinancialScreen) {
            return false to "Security block: ${snap.blockReason}"
        }
        val root = rootInActiveWindow ?: return false to "No active window accessible."
        val forward = !direction.equals("up", ignoreCase = true) &&
            !direction.equals("backward", ignoreCase = true)
        val scrollable = findScrollableNode(root)
        if (scrollable != null) {
            val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            if (scrollable.performAction(action)) {
                return true to "Scrolled ${if (forward) "down" else "up"}."
            }
        }
        val dm = resources.displayMetrics
        val cx = dm.widthPixels / 2f
        val startY = if (forward) dm.heightPixels * 0.72f else dm.heightPixels * 0.30f
        val endY = if (forward) dm.heightPixels * 0.28f else dm.heightPixels * 0.75f
        val path = Path().apply {
            moveTo(cx, startY)
            lineTo(cx, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 260))
            .build()
        val dispatched = dispatchGesture(gesture, null, null)
        return if (dispatched) true to "Swiped ${if (forward) "down" else "up"}." else false to "Scroll gesture could not be dispatched."
    }

    fun swipeDirection(direction: String, durationMs: Long = 260L): Pair<Boolean, String> {
        val snap = refreshSnapshot()
        if (snap.isBlockedFinancialScreen) {
            return false to "Security block: ${snap.blockReason}"
        }
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        val dir = direction.trim().lowercase()
        val (sx, sy, ex, ey) = when (dir) {
            "left" -> arrayOf(w * 0.82f, h * 0.50f, w * 0.18f, h * 0.50f)
            "right" -> arrayOf(w * 0.18f, h * 0.50f, w * 0.82f, h * 0.50f)
            "up" -> arrayOf(w * 0.50f, h * 0.72f, w * 0.50f, h * 0.28f)
            else -> arrayOf(w * 0.50f, h * 0.28f, w * 0.50f, h * 0.75f)
        }
        return swipe(sx, sy, ex, ey, durationMs, dir)
    }

    fun swipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long = 280L,
        label: String = "custom"
    ): Pair<Boolean, String> {
        val snap = refreshSnapshot()
        if (snap.isBlockedFinancialScreen) {
            return false to "Security block: ${snap.blockReason}"
        }
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs.coerceIn(80L, 1200L)))
            .build()
        val ok = dispatchGesture(gesture, null, null)
        return if (ok) true to "Swiped $label." else false to "Swipe gesture could not be dispatched."
    }

    fun openAppByPackage(packageName: String): Pair<Boolean, String> {
        val security = AuraContainer.getOrNull()?.securityManager
        val check = security?.isPackageBlocked(packageName)
        if (check != null && !check.allowed) {
            recordSecurityAlert(check.category, packageName, check.reason)
            return false to "Security block: ${check.reason}"
        }
        return try {
            val intent = packageManager.getLaunchIntentForPackage(packageName)
                ?: return false to "App $packageName is not installed or launchable."
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            true to "Opened $packageName."
        } catch (e: Exception) {
            false to "Could not open $packageName: ${e.localizedMessage}"
        }
    }

    fun pressBackGlobal(): Pair<Boolean, String> {
        val ok = performGlobalAction(GLOBAL_ACTION_BACK)
        return if (ok) true to "Went back." else false to "Failed to perform Back action."
    }

    fun pressHomeGlobal(): Pair<Boolean, String> {
        val ok = performGlobalAction(GLOBAL_ACTION_HOME)
        return if (ok) true to "Returned to Home screen." else false to "Failed to perform Home action."
    }

    suspend fun tapCoordinatesFallback(x: Float, y: Float): Boolean {
        val snap = refreshSnapshot()
        if (snap.isBlockedFinancialScreen) return false
        FloatingAssistantService.showTapPulse(x.toInt(), y.toInt())
        return suspendCancellableCoroutine { cont ->
            val path = Path().apply { moveTo(x, y) }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, 70))
                .build()
            val started = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null
            )
            if (!started && cont.isActive) cont.resume(false)
        }
    }

    private fun dispatchTapGesture(x: Float, y: Float) {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 70))
            .build()
        dispatchGesture(gesture, null, null)
    }

    private fun findBestNodeByQuery(root: AccessibilityNodeInfo, queryLower: String): AccessibilityNodeInfo? {
        if (queryLower.isBlank()) return null
        var bestNode: AccessibilityNodeInfo? = null
        var bestScore = 0

        fun visit(node: AccessibilityNodeInfo?) {
            if (node == null) return
            val text = node.text?.toString().orEmpty().trim().lowercase()
            val desc = node.contentDescription?.toString().orEmpty().trim().lowercase()
            val id = node.viewIdResourceName.orEmpty().lowercase()

            var score = 0
            when {
                text == queryLower || desc == queryLower -> score = 100
                text.startsWith(queryLower) || desc.startsWith(queryLower) -> score = 80
                id.endsWith("/$queryLower") || id.endsWith(":id/$queryLower") -> score = 75
                text.contains(queryLower) || desc.contains(queryLower) -> score = 55
                id.contains(queryLower) -> score = 40
            }
            if (score > 0 && node.isClickable) score += 15
            if (score > bestScore) {
                bestScore = score
                bestNode = node
            }
            for (i in 0 until node.childCount) {
                visit(node.getChild(i))
            }
        }
        visit(root)
        return bestNode
    }

    private fun isProtectedInputNode(node: AccessibilityNodeInfo): Boolean {
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            node.hintText?.toString().orEmpty()
        } else {
            ""
        }
        val security = AuraContainer.getOrNull()?.securityManager
        return security?.isSensitiveInputField(
            isPasswordFlag = node.isPassword,
            hintText = hint,
            text = node.text?.toString().orEmpty(),
            contentDescription = node.contentDescription?.toString().orEmpty(),
            viewId = node.viewIdResourceName.orEmpty()
        ) ?: node.isPassword
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && !isProtectedInputNode(node)) return node
        for (i in 0 until node.childCount) {
            val found = findFirstEditable(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun findScrollableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val found = findScrollableNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    companion object {
        @Volatile
        var instance: AuraAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _foregroundPackage = MutableStateFlow("")
        val foregroundPackage: StateFlow<String> = _foregroundPackage.asStateFlow()

        private val _latestSnapshot = MutableStateFlow(ScreenSnapshot())
        val latestSnapshot: StateFlow<ScreenSnapshot> = _latestSnapshot.asStateFlow()

        private var lastBlockedTarget = ""
        private var lastBlockedTimeMs = 0L
    }
}
