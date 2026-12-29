package com.example.aura.interaction

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import com.example.aura.accessibility.AuraAccessibilityService
import com.example.aura.accessibility.ScreenUnderstandingEngine
import com.example.aura.core.AuraTools
import com.example.aura.core.ConnectedAppInfo
import com.example.aura.core.ToolResult
import com.example.aura.data.AuraRepository
import com.example.aura.security.SecurityManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class AndroidInteractionEngine(
    private val context: Context,
    private val securityManager: SecurityManager,
    private val screenEngine: ScreenUnderstandingEngine,
    private val repository: AuraRepository
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    // Reserved for optional one-shot deep navigation (no built-in Studio route)
    private val _pendingUiRoute = MutableStateFlow<String?>(null)
    val pendingUiRoute: StateFlow<String?> = _pendingUiRoute.asStateFlow()

    fun consumePendingUiRoute(): String? {
        val current = _pendingUiRoute.value
        _pendingUiRoute.value = null
        return current
    }

    fun getInstalledConnectedApps(): List<ConnectedAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        val seen = mutableSetOf<String>()
        return resolveInfos.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            if (!seen.add(pkg) || pkg == context.packageName) return@mapNotNull null
            val label = info.loadLabel(pm)?.toString().orEmpty().ifBlank { pkg }
            val blocked = !securityManager.isPackageBlocked(pkg).allowed
            val category = categorizeApp(label, pkg, blocked)
            ConnectedAppInfo(
                appName = label,
                packageName = pkg,
                category = category,
                isFinancialBlocked = blocked,
                supportsDirectIntent = true
            )
        }.sortedWith(compareBy<ConnectedAppInfo> { it.isFinancialBlocked }.thenBy { it.appName.lowercase() })
    }

    private fun categorizeApp(label: String, pkg: String, blocked: Boolean): String {
        val low = "$label $pkg".lowercase()
        return when {
            blocked -> "Financial (Blocked)"
            low.contains("capcut") || low.contains("inshot") || low.contains("vn") || low.contains("kinemaster") -> "Video Editor"
            low.contains("whatsapp") || low.contains("telegram") || low.contains("signal") || low.contains("messaging") || low.contains("mms") -> "Messaging"
            low.contains("youtube") || low.contains("video") || low.contains("vlc") || low.contains("netflix") || low.contains("spotify") -> "Media"
            low.contains("chrome") || low.contains("browser") || low.contains("firefox") || low.contains("edge") -> "Browser"
            low.contains("notes") || low.contains("keep") || low.contains("docs") || low.contains("calendar") || low.contains("clock") -> "Productivity"
            low.contains("camera") || low.contains("photos") || low.contains("gallery") -> "Camera & Photos"
            else -> "App"
        }
    }

    fun launchPackage(packageName: String, enforceAppAccess: Boolean = false): ToolResult {
        val check = if (enforceAppAccess) {
            securityManager.isAppControlAllowed(packageName)
        } else {
            securityManager.isPackageBlocked(packageName)
        }
        if (!check.allowed) {
            return ToolResult(
                success = false,
                toolName = AuraTools.OPEN_APP,
                message = check.reason,
                requiresUserAction = check.category == "APP_ACCESS_DISABLED",
                blockedBySecurity = check.category != "APP_ACCESS_DISABLED"
            )
        }
        return try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent == null) {
                ToolResult(false, AuraTools.OPEN_APP, "No launchable activity found for $packageName.")
            } else {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                ToolResult(
                    success = true,
                    toolName = AuraTools.OPEN_APP,
                    message = "Launched $packageName.",
                    outputData = packageName,
                    verificationNote = "Verify active window switched to $packageName"
                )
            }
        } catch (e: Exception) {
            ToolResult(false, AuraTools.OPEN_APP, "Failed launching $packageName: ${e.localizedMessage}")
        }
    }

    private fun checkForegroundAppAccess(toolName: String): ToolResult? {
        val fgPkg = AuraAccessibilityService.foregroundPackage.value.trim().lowercase()
        if (fgPkg.isBlank()) return null
        // Allow neutral launcher/home transitions and AURA itself
        if (fgPkg == context.packageName.lowercase() ||
            fgPkg.contains("launcher") ||
            fgPkg == "com.android.systemui"
        ) {
            return null
        }
        val check = securityManager.isAppControlAllowed(fgPkg)
        if (!check.allowed) {
            return ToolResult(
                success = false,
                toolName = toolName,
                message = check.reason,
                requiresUserAction = check.category == "APP_ACCESS_DISABLED",
                blockedBySecurity = check.category != "APP_ACCESS_DISABLED"
            )
        }
        return null
    }

    private fun resolveDefaultBrowserPackage(url: String): String {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        val info = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        val pkg = info?.activityInfo?.packageName.orEmpty()
        if (pkg.isNotBlank() && pkg != "android") return pkg
        return listOf("com.android.chrome", "org.mozilla.firefox", "com.microsoft.emmx")
            .firstOrNull { context.packageManager.getLaunchIntentForPackage(it) != null }
            ?: "com.android.chrome"
    }

    suspend fun executeTool(
        taskId: Long,
        toolName: String,
        argsJson: String,
        enforceAppAccess: Boolean = true
    ): ToolResult {
        val args = runCatching { JSONObject(argsJson.ifBlank { "{}" }) }.getOrDefault(JSONObject())

        if (enforceAppAccess && toolName in setOf(
                AuraTools.TAP_ELEMENT,
                AuraTools.LONG_PRESS_ELEMENT,
                AuraTools.SCROLL_SCREEN,
                AuraTools.SWIPE_SCREEN,
                AuraTools.TYPE_TEXT
            )
        ) {
            val fgDenied = checkForegroundAppAccess(toolName)
            if (fgDenied != null) return fgDenied
        }

        return when (toolName) {
            AuraTools.FIND_INSTALLED_APP -> {
                val query = args.optString("query", args.optString("appName", "")).trim().lowercase()
                val matches = getInstalledConnectedApps().filter {
                    query.isEmpty() || it.appName.lowercase().contains(query) || it.packageName.lowercase().contains(query)
                }
                if (matches.isEmpty()) {
                    ToolResult(false, toolName, "No installed app matched \"$query\".")
                } else {
                    val top = matches.take(5).joinToString("; ") { "${it.appName} (${it.packageName}${if (it.isFinancialBlocked) " - BLOCKED" else ""})" }
                    ToolResult(true, toolName, "Found ${matches.size} app(s): $top", outputData = matches.first().packageName)
                }
            }

            AuraTools.OPEN_APP -> {
                val pkgArg = args.optString("packageName", "").trim()
                val nameArg = args.optString("appName", args.optString("query", "")).trim()
                val targetPkg = if (pkgArg.isNotBlank()) {
                    pkgArg
                } else {
                    findBestPackageForName(nameArg)
                }
                if (targetPkg.isBlank()) {
                    ToolResult(false, toolName, "Could not find installed app named \"$nameArg\".")
                } else {
                    val res = launchPackage(targetPkg, enforceAppAccess = enforceAppAccess)
                    if (res.blockedBySecurity) {
                        repository.recordSecurityEvent(
                            category = "APP_LAUNCH_BLOCKED",
                            target = targetPkg,
                            reason = res.message,
                            actionTaken = "Prevented launching financial app"
                        )
                    } else if (res.success) {
                        delay(800L)
                        val verifyPkg = AuraAccessibilityService.foregroundPackage.value
                        return res.copy(
                            verificationNote = if (verifyPkg.equals(targetPkg, ignoreCase = true)) {
                                "Verified foreground app is $verifyPkg."
                            } else {
                                "Launch intent dispatched; foreground package currently '${verifyPkg.ifBlank { "not observable without Accessibility" }}'."
                            }
                        )
                    }
                    res
                }
            }

            AuraTools.GET_SCREEN_CONTENT -> {
                val service = AuraAccessibilityService.instance
                    ?: return ToolResult(
                        success = false,
                        toolName = toolName,
                        message = "Accessibility Service is disabled. Enable it in App Permissions to read screen content.",
                        requiresUserAction = true
                    )
                val snap = service.refreshSnapshot()
                if (snap.isBlockedFinancialScreen) {
                    repository.recordSecurityEvent(
                        category = "PROTECTED_SCREEN_BLOCKED",
                        target = snap.packageName,
                        reason = snap.blockReason,
                        actionTaken = "Refused screen reading"
                    )
                    ToolResult(false, toolName, snap.blockReason, blockedBySecurity = true)
                } else {
                    ToolResult(
                        success = true,
                        toolName = toolName,
                        message = "Read ${snap.elements.size} UI elements from ${snap.packageName.ifBlank { "screen" }}.",
                        outputData = snap.toCompactSummary(30)
                    )
                }
            }

            AuraTools.CAPTURE_SCREEN -> {
                val question = args.optString("question", "Describe the visible screen and next action.")
                try {
                    val analysis = screenEngine.inspectAndAnalyze(question, includeScreenshot = true)
                    if (analysis.isFinancialOrOtp) {
                        repository.recordSecurityEvent(
                            category = "VISION_SECURITY_STOP",
                            target = AuraAccessibilityService.foregroundPackage.value,
                            reason = "Gemini vision flagged financial/OTP content.",
                            actionTaken = "Stopped task automation"
                        )
                        ToolResult(false, toolName, analysis.suggestedNextStep, blockedBySecurity = true)
                    } else {
                        ToolResult(
                            success = true,
                            toolName = toolName,
                            message = "${analysis.screenType}: ${analysis.screenSummary}",
                            outputData = analysis.suggestedNextStep,
                            verificationNote = "Actions detected: ${analysis.detectedActions.take(4).joinToString(", ")}"
                        )
                    }
                } catch (e: Exception) {
                    ToolResult(false, toolName, "Screen analysis failed: ${e.localizedMessage}")
                }
            }

            AuraTools.TAP_ELEMENT -> {
                val service = AuraAccessibilityService.instance
                    ?: return ToolResult(false, toolName, "Accessibility Service is required to tap elements.", requiresUserAction = true)
                val query = args.optString("query", args.optString("text", "")).trim()
                val (ok, msg) = service.tapByTextOrDescription(query)
                ToolResult(ok, toolName, msg, blockedBySecurity = msg.startsWith("Security block"))
            }

            AuraTools.LONG_PRESS_ELEMENT -> {
                val service = AuraAccessibilityService.instance
                    ?: return ToolResult(false, toolName, "Accessibility Service is required to long-press elements.", requiresUserAction = true)
                val query = args.optString("query", args.optString("text", "")).trim()
                val (ok, msg) = service.longPressByText(query)
                ToolResult(ok, toolName, msg, blockedBySecurity = msg.startsWith("Security block"))
            }

            AuraTools.SCROLL_SCREEN -> {
                val service = AuraAccessibilityService.instance
                    ?: return ToolResult(false, toolName, "Accessibility Service is required to scroll.", requiresUserAction = true)
                val dir = args.optString("direction", "down")
                val (ok, msg) = service.scroll(dir)
                ToolResult(ok, toolName, msg, blockedBySecurity = msg.startsWith("Security block"))
            }

            AuraTools.SWIPE_SCREEN -> {
                val service = AuraAccessibilityService.instance
                    ?: return ToolResult(false, toolName, "Accessibility Service is required to swipe.", requiresUserAction = true)
                val dir = args.optString("direction", "").trim()
                val (ok, msg) = if (dir.isNotBlank()) {
                    service.swipeDirection(dir)
                } else {
                    service.swipe(
                        startX = args.optDouble("startX", 500.0).toFloat(),
                        startY = args.optDouble("startY", 1400.0).toFloat(),
                        endX = args.optDouble("endX", 500.0).toFloat(),
                        endY = args.optDouble("endY", 500.0).toFloat()
                    )
                }
                ToolResult(ok, toolName, msg, blockedBySecurity = msg.startsWith("Security block"))
            }

            AuraTools.TYPE_TEXT -> {
                val service = AuraAccessibilityService.instance
                    ?: return ToolResult(false, toolName, "Accessibility Service is required to enter text.", requiresUserAction = true)
                val text = args.optString("text", "")
                val target = args.optString("target", "").ifBlank { null }
                val (ok, msg) = service.typeTextIntoFocusedOrQuery(text, target)
                ToolResult(ok, toolName, msg, blockedBySecurity = msg.startsWith("Security block"))
            }

            AuraTools.PRESS_BACK -> {
                val service = AuraAccessibilityService.instance
                    ?: return ToolResult(false, toolName, "Accessibility Service is required to press Back.", requiresUserAction = true)
                val (ok, msg) = service.pressBackGlobal()
                ToolResult(ok, toolName, msg)
            }

            AuraTools.PRESS_HOME -> {
                val service = AuraAccessibilityService.instance
                    ?: return ToolResult(false, toolName, "Accessibility Service is required to go Home.", requiresUserAction = true)
                val (ok, msg) = service.pressHomeGlobal()
                ToolResult(ok, toolName, msg)
            }

            AuraTools.NAVIGATE_TO_URL -> {
                val rawUrl = args.optString("url", "").trim()
                if (rawUrl.isBlank()) return ToolResult(false, toolName, "Missing URL.")
                val url = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "https://$rawUrl"
                val sec = securityManager.checkScreenText("browser", url)
                if (!sec.allowed) return ToolResult(false, toolName, sec.reason, blockedBySecurity = true)
                if (enforceAppAccess) {
                    val browserPkg = resolveDefaultBrowserPackage(url)
                    val access = securityManager.isAppControlAllowed(browserPkg)
                    if (!access.allowed) {
                        return ToolResult(
                            success = false,
                            toolName = toolName,
                            message = access.reason,
                            requiresUserAction = access.category == "APP_ACCESS_DISABLED",
                            blockedBySecurity = access.category != "APP_ACCESS_DISABLED"
                        )
                    }
                }
                return try {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    val titleSnippet = fetchPageTitleSafely(url)
                    ToolResult(
                        success = true,
                        toolName = toolName,
                        message = "Opened $url in browser.",
                        outputData = titleSnippet
                    )
                } catch (e: Exception) {
                    ToolResult(false, toolName, "Failed opening URL: ${e.localizedMessage}")
                }
            }

            AuraTools.SEARCH_WEB -> {
                val query = args.optString("query", "").trim()
                val platform = args.optString("platform", "google").lowercase()
                if (query.isBlank()) return ToolResult(false, toolName, "Missing search query.")
                val isYouTube = platform.contains("youtube")
                val encoded = URLEncoder.encode(query, "UTF-8")
                val url = if (isYouTube) {
                    "https://www.youtube.com/results?search_query=$encoded"
                } else {
                    "https://www.google.com/search?q=$encoded"
                }
                if (enforceAppAccess) {
                    val targetPkg = if (isYouTube) "com.google.android.youtube" else resolveDefaultBrowserPackage(url)
                    val access = securityManager.isAppControlAllowed(targetPkg)
                    if (!access.allowed) {
                        return ToolResult(
                            success = false,
                            toolName = toolName,
                            message = access.reason,
                            requiresUserAction = access.category == "APP_ACCESS_DISABLED",
                            blockedBySecurity = access.category != "APP_ACCESS_DISABLED"
                        )
                    }
                }
                return try {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        if (isYouTube && context.packageManager.getLaunchIntentForPackage("com.google.android.youtube") != null) {
                            setPackage("com.google.android.youtube")
                        }
                    }
                    context.startActivity(intent)
                    repository.addNote(
                        title = "Search: $query",
                        body = "Opened ${if (isYouTube) "YouTube" else "Google"} search URL: $url",
                        sourceTaskId = taskId
                    )
                    ToolResult(true, toolName, "Searched ${if (isYouTube) "YouTube" else "Google"} for \"$query\".", outputData = url)
                } catch (e: Exception) {
                    ToolResult(false, toolName, "Failed launching search: ${e.localizedMessage}")
                }
            }

            AuraTools.SELECT_FILE -> {
                openRealGalleryOrPhotos(toolName, args.optString("mimeType", "image/*"))
            }

            AuraTools.EDIT_VIDEO, AuraTools.TRIM_VIDEO, AuraTools.EXPORT_VIDEO -> {
                openExternalVideoEditor(toolName, args.optString("app", "capcut"), args.optString("command", ""))
            }

            AuraTools.SEND_MESSAGE -> {
                val app = args.optString("app", "whatsapp").lowercase()
                val recipient = args.optString("recipient", "").trim()
                val message = args.optString("message", "").trim()
                val safeCheck = securityManager.checkCommand(message)
                if (!safeCheck.allowed) {
                    return ToolResult(false, toolName, safeCheck.reason, blockedBySecurity = true)
                }
                return try {
                    val intent = if (app.contains("whatsapp")) {
                        val digits = recipient.filter { it.isDigit() }
                        val encodedMsg = URLEncoder.encode(message, "UTF-8")
                        if (digits.length >= 8) {
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits?text=$encodedMsg"))
                        } else {
                            Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                setPackage("com.whatsapp")
                                putExtra(Intent.EXTRA_TEXT, message)
                            }
                        }
                    } else {
                        Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(recipient)}")).apply {
                            putExtra("sms_body", message)
                        }
                    }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

                    context.startActivity(intent)
                    ToolResult(
                        success = true,
                        toolName = toolName,
                        message = "Prepared draft message for ${recipient.ifBlank { "selected contact" }} in ${if (app.contains("whatsapp")) "WhatsApp" else "Messages"}. User completes final Send tap for safety.",
                        verificationNote = "Message handed off to messaging app compose screen."
                    )
                } catch (e: Exception) {
                    ToolResult(false, toolName, "Could not launch messaging app: ${e.localizedMessage}")
                }
            }

            AuraTools.CREATE_REMINDER -> {
                val title = args.optString("title", "AURA Reminder")
                val hour = args.optInt("hour", 9).coerceIn(0, 23)
                val minute = args.optInt("minute", 0).coerceIn(0, 59)
                return try {
                    val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                        putExtra(AlarmClock.EXTRA_MESSAGE, title)
                        putExtra(AlarmClock.EXTRA_HOUR, hour)
                        putExtra(AlarmClock.EXTRA_MINUTES, minute)
                        putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    ToolResult(true, toolName, "Opened Clock to set reminder \"$title\" at %02d:%02d.".format(hour, minute))
                } catch (e: Exception) {
                    repository.addNote("Reminder: $title", "Scheduled time: %02d:%02d".format(hour, minute), taskId)
                    ToolResult(true, toolName, "Clock app unavailable; saved reminder note locally for \"$title\".")
                }
            }

            AuraTools.CREATE_NOTE -> {
                val title = args.optString("title", "Task Note")
                val body = securityManager.redactSensitiveText(args.optString("body", ""))
                val noteId = repository.addNote(title, body, taskId)
                ToolResult(true, toolName, "Saved note \"$title\" (#$noteId) to local Task History.", outputData = noteId.toString())
            }

            AuraTools.GET_TASK_STATUS -> {
                val task = repository.getTask(taskId)
                if (task == null) {
                    ToolResult(false, toolName, "Task #$taskId not found.")
                } else {
                    ToolResult(true, toolName, "${task.status} (${task.progressPercent}%): ${task.currentAction}")
                }
            }

            else -> ToolResult(false, toolName, "Unsupported tool: $toolName")
        }
    }

    private suspend fun openRealGalleryOrPhotos(toolName: String, mimeType: String): ToolResult {
        val preferredGalleryPkgs = listOf(
            "com.sec.android.gallery3d",
            "com.google.android.apps.photos",
            "com.miui.gallery",
            "com.coloros.gallery3d",
            "com.vivo.gallery",
            "com.oneplus.gallery"
        )
        val installed = preferredGalleryPkgs.firstOrNull {
            context.packageManager.getLaunchIntentForPackage(it) != null
        }
        if (installed != null) {
            val res = launchPackage(installed)
            delay(700L)
            return res.copy(
                toolName = toolName,
                message = "Opened ${installed.substringAfterLast('.').replaceFirstChar { it.uppercase() }} Gallery to select media. Use Accessibility actions (long_press_element / tap_element) to select items.",
                verificationNote = if (AuraAccessibilityService.instance != null) {
                    "Accessibility ready for on-screen selection."
                } else {
                    "Enable Accessibility Service so AURA can tap photos automatically."
                }
            )
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, mimeType.ifBlank { "image/*" })
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ToolResult(
                success = true,
                toolName = toolName,
                message = "Opened system Gallery viewer for media selection.",
                verificationNote = "System media viewer launched."
            )
        } catch (e: Exception) {
            ToolResult(false, toolName, "Could not open Gallery or Google Photos: ${e.localizedMessage}")
        }
    }

    private suspend fun openExternalVideoEditor(toolName: String, requestedApp: String, command: String): ToolResult {
        val candidates = buildList {
            when (requestedApp.lowercase()) {
                "inshot" -> add("com.camerasideas.instashot")
                "vn" -> add("com.frontrow.vlog")
                else -> add("com.lemon.lvoverseas") // CapCut
            }
            add("com.lemon.lvoverseas")
            add("com.frontrow.vlog")
            add("com.camerasideas.instashot")
            add("com.google.android.apps.photos")
        }.distinct()

        val foundPkg = candidates.firstOrNull {
            context.packageManager.getLaunchIntentForPackage(it) != null
        }
        if (foundPkg == null) {
            return ToolResult(
                success = false,
                toolName = toolName,
                message = "CapCut (or another video editor like VN/InShot) is not installed on this device. Install CapCut so AURA can automate editing directly inside it.",
                requiresUserAction = true
            )
        }

        val launch = launchPackage(foundPkg)
        delay(800L)
        val friendly = when (foundPkg) {
            "com.lemon.lvoverseas" -> "CapCut"
            "com.frontrow.vlog" -> "VN Video Editor"
            "com.camerasideas.instashot" -> "InShot"
            "com.google.android.apps.photos" -> "Google Photos"
            else -> foundPkg
        }
        return launch.copy(
            toolName = toolName,
            message = if (launch.success) {
                "Opened $friendly for cross-app editing${if (command.isNotBlank()) " (goal: $command)" else ""}."
            } else {
                launch.message
            },
            outputData = foundPkg,
            verificationNote = if (AuraAccessibilityService.instance != null) {
                "Accessibility connected — AURA can now inspect and tap controls inside $friendly."
            } else {
                "Enable Accessibility Service in Permissions so AURA can tap inside $friendly automatically."
            }
        )
    }

    private fun findBestPackageForName(name: String): String {
        val low = name.trim().lowercase()
        if (low.isBlank()) return ""
        val apps = getInstalledConnectedApps()
        val exact = apps.firstOrNull { it.appName.lowercase() == low || it.packageName.lowercase() == low }
        if (exact != null) return exact.packageName
        val partial = apps.firstOrNull { it.appName.lowercase().contains(low) || it.packageName.lowercase().contains(low) }
        return partial?.packageName ?: when {
            low.contains("capcut") -> "com.lemon.lvoverseas"
            low.contains("photos") -> "com.google.android.apps.photos"
            low.contains("gallery") -> listOf("com.sec.android.gallery3d", "com.google.android.apps.photos", "com.miui.gallery")
                .firstOrNull { context.packageManager.getLaunchIntentForPackage(it) != null }
                ?: "com.google.android.apps.photos"
            low.contains("whatsapp") -> "com.whatsapp"
            low.contains("youtube") -> "com.google.android.youtube"
            low.contains("chrome") -> "com.android.chrome"
            low.contains("instagram") -> "com.instagram.android"
            low.contains("telegram") -> "org.telegram.messenger"
            low.contains("spotify") -> "com.spotify.music"
            low.contains("maps") -> "com.google.android.apps.maps"
            low.contains("gmail") -> "com.google.android.gm"
            low.contains("settings") -> "com.android.settings"
            else -> ""
        }
    }

    private fun fetchPageTitleSafely(url: String): String {
        return try {
            val req = Request.Builder().url(url).header("User-Agent", "AURA-Android-Agent/1.0").build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return "HTTP ${resp.code}"
                val body = resp.body?.string()?.take(20_000).orEmpty()
                val titleMatch = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                    .find(body)
                titleMatch?.groupValues?.getOrNull(1)?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
            }
        } catch (_: Exception) {
            ""
        }
    }
}
