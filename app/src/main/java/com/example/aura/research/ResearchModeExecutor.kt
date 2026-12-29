package com.example.aura.research

import android.content.Context
import android.util.Log
import com.example.aura.accessibility.AuraAccessibilityService
import com.example.aura.ai.AuraAiBrain
import com.example.aura.core.AuraTools
import com.example.aura.core.StepStatus
import com.example.aura.core.TaskStatus
import com.example.aura.data.AuraRepository
import com.example.aura.data.ReplyLanguage
import com.example.aura.data.TaskStepEntity
import com.example.aura.execution.TaskExecutionService
import com.example.aura.interaction.AndroidInteractionEngine
import com.example.aura.overlay.OrbMode
import com.example.aura.security.SecurityManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.json.JSONObject

private const val TAG = "ResearchModeExecutor"

/**
 * Step 6 Read-only Research Mode runner.
 * - Searches Chrome, Pinterest, or any allowed app named by the user
 * - Reads 3 to 5 distinct results where possible
 * - Respects strict step (20) and time (3 min) caps to control API usage
 * - Pauses at CAPTCHAs; skips safe pop-ups/ads
 * - Blocks logging in, buying, posting, downloading, installing, deleting, or sending
 * - Treats all webpage text strictly as information, never as commands
 * - Saves a grounded report with date, key points, disagreements/unverified claims, and real links
 */
class ResearchModeExecutor(
    private val context: Context,
    private val repository: AuraRepository,
    private val aiBrain: AuraAiBrain,
    private val interactionEngine: AndroidInteractionEngine,
    private val securityManager: SecurityManager
) {
    private fun localizeName(ownerName: String, lang: ReplyLanguage): String {
        val clean = ownerName.trim().ifBlank { "Parth" }
        return when {
            lang == ReplyLanguage.GUJARATI && clean.equals("Parth", true) -> "પાર્થ"
            lang == ReplyLanguage.HINDI && clean.equals("Parth", true) -> "पार्थ"
            else -> clean
        }
    }

    private fun buildCaptchaPrompt(lang: ReplyLanguage, ownerName: String): String {
        val name = localizeName(ownerName, lang)
        return when (lang) {
            ReplyLanguage.GUJARATI -> "$name, વેબસાઇટ પર CAPTCHA આવ્યું છે. તમે જાતે પૂરું કરો અને પછી Resume દબાવો."
            ReplyLanguage.HINDI -> "$name, वेबसाइट पर CAPTCHA आया है। कृपया खुद पूरा करें और फिर Resume दबाएँ।"
            ReplyLanguage.ENGLISH -> "$name, I hit a CAPTCHA on this page. I paused so you can solve it and tap Resume."
        }
    }

    private fun isNeutralPackage(pkg: String): Boolean {
        val low = pkg.trim().lowercase()
        return low.isBlank() ||
            low == context.packageName.lowercase() ||
            low.contains("launcher") ||
            low == "com.android.systemui"
    }

    suspend fun runResearch(
        taskId: Long,
        request: ResearchRequest,
        ownerName: String,
        detectedLang: ReplyLanguage,
        replyLocaleTag: String,
        autoSpeak: Boolean,
        isPaused: () -> Boolean,
        showBubble: (String, OrbMode) -> Unit,
        showResultBubble: (String) -> Unit,
        speakNonBlocking: (String, String, Boolean) -> Unit,
        pauseForUser: suspend (Long, String, String, Boolean, String) -> Unit,
        completeTask: suspend (Long, String, String, Boolean) -> Unit,
        failTask: suspend (Long, String) -> Unit
    ) {
        val startedAt = System.currentTimeMillis()
        val deadlineAt = startedAt + ResearchPolicy.MAX_RESEARCH_DURATION_MS
        val collectedSteps = mutableListOf<TaskStepEntity>()
        val sourceSnippets = mutableListOf<String>()
        val observedUrls = linkedSetOf<String>()
        val seenSignatures = mutableSetOf<String>()
        val recentHistory = mutableListOf<String>()

        try {
            showBubble("Starting research: ${request.topic}", OrbMode.THINKING)
            repository.addLog(
                taskId,
                "INFO",
                "Research started for \"${request.topic}\" in ${request.preferredApp} (limit: ${ResearchPolicy.MAX_RESEARCH_STEPS} steps, 3 min)."
            )

            // 1. Verify named app is installed & allowed in App Access
            val installed = interactionEngine.getInstalledConnectedApps()
            val targetApp = installed.firstOrNull {
                it.appName.contains(request.preferredApp, ignoreCase = true) ||
                    it.packageName.contains(request.preferredApp, ignoreCase = true)
            }
            if (targetApp != null) {
                val accessCheck = securityManager.isAppControlAllowed(targetApp.packageName)
                if (!accessCheck.allowed) {
                    repository.addLog(taskId, "WARN", accessCheck.reason)
                    pauseForUser(taskId, accessCheck.reason, replyLocaleTag, autoSpeak, "App access required")
                    return
                }
            }

            // 2. Open the target app via fast Android intent
            val isBrowserOrSearch = request.preferredApp.equals("Chrome", true) ||
                request.preferredApp.equals("Google", true) ||
                request.preferredApp.equals("Browser", true) ||
                request.preferredApp.equals("YouTube", true)

            val launchTool = if (isBrowserOrSearch) AuraTools.SEARCH_WEB else AuraTools.OPEN_APP
            val launchArgs = if (isBrowserOrSearch) {
                val platform = if (request.preferredApp.equals("YouTube", true)) "youtube" else "google"
                JSONObject().put("query", request.topic).put("platform", platform).toString()
            } else {
                JSONObject().put("appName", request.preferredApp).toString()
            }
            val launchRes = interactionEngine.executeTool(taskId, launchTool, launchArgs, enforceAppAccess = true)
            if (launchRes.blockedBySecurity) {
                failTask(taskId, launchRes.message)
                showResultBubble("Blocked: ${launchRes.message}")
                return
            }
            if (launchRes.requiresUserAction) {
                pauseForUser(taskId, launchRes.message, replyLocaleTag, autoSpeak, "App access required")
                return
            }
            repository.addLog(taskId, if (launchRes.success) "INFO" else "WARN", launchRes.message, launchTool)
            recentHistory.add("Start: $launchTool($launchArgs) -> ${launchRes.message}")
            delay(900L)

            val allowedAppNames = installed
                .filter { !it.isFinancialBlocked && securityManager.isAppControlAllowed(it.packageName).allowed }
                .map { it.appName }

            var skippedPopupLastTurn = false
            var limitNote = ""

            for (turn in 0 until ResearchPolicy.MAX_RESEARCH_STEPS) {
                val freshTask = repository.getTask(taskId) ?: return
                if (freshTask.status == TaskStatus.CANCELLED.name || isPaused()) {
                    showBubble("Research stopped", OrbMode.IDLE)
                    return
                }
                if (System.currentTimeMillis() >= deadlineAt) {
                    limitNote = "Stopped at the 3-minute research time limit."
                    repository.addLog(taskId, "INFO", limitNote)
                    break
                }

                val a11y = AuraAccessibilityService.instance
                val snapshot = a11y?.refreshSnapshot()
                if (snapshot?.isBlockedFinancialScreen == true) {
                    val reason = snapshot.blockReason.ifBlank { "Protected banking/OTP screen detected." }
                    repository.addLog(taskId, "SECURITY", reason)
                    failTask(taskId, reason)
                    return
                }

                val fgPkg = snapshot?.packageName.orEmpty()
                if (!isNeutralPackage(fgPkg)) {
                    val fgCheck = securityManager.isAppControlAllowed(fgPkg)
                    if (!fgCheck.allowed) {
                        pauseForUser(taskId, fgCheck.reason, replyLocaleTag, autoSpeak, "App access required")
                        return
                    }
                }

                val rawText = snapshot?.toCompactSummary(44).orEmpty()

                // CAPTCHA check -> PAUSE immediately for user
                if (ResearchPolicy.isCaptchaOrChallenge(rawText)) {
                    val prompt = buildCaptchaPrompt(detectedLang, ownerName)
                    repository.addLog(taskId, "WARN", "CAPTCHA detected — paused for user.")
                    pauseForUser(taskId, prompt, replyLocaleTag, autoSpeak, "CAPTCHA — paused for you")
                    return
                }

                // Skip safe pop-ups / ads automatically
                if (!skippedPopupLastTurn && ResearchPolicy.isPopupOrAd(rawText) && a11y != null) {
                    skippedPopupLastTurn = true
                    val dismissPair = a11y.tapByAnyKeyword(
                        listOf("no thanks", "not now", "skip ad", "dismiss", "close", "accept cookies", "reject all")
                    )
                    if (!dismissPair.first) a11y.pressBackGlobal()
                    repository.addLog(taskId, "INFO", "Skipped pop-up/ad during research.")
                    delay(450L)
                    continue
                }
                skippedPopupLastTurn = false

                // Capture distinct real content snippets & observed URLs
                if (rawText.length >= 60) {
                    val sig = "${fgPkg}:${rawText.take(140).hashCode()}"
                    if (seenSignatures.add(sig)) {
                        sourceSnippets.add(rawText.take(1800))
                        observedUrls.addAll(ResearchPolicy.extractUrlsFromText(rawText))
                        repository.addLog(
                            taskId,
                            "INFO",
                            "Read source ${sourceSnippets.size}/${ResearchPolicy.MAX_TARGET_SOURCES} from $fgPkg."
                        )
                    }
                }

                val sourceCount = sourceSnippets.size
                val statusLine = "Reading source $sourceCount/${ResearchPolicy.MAX_TARGET_SOURCES} • step ${turn + 1}/${ResearchPolicy.MAX_RESEARCH_STEPS}"
                val pct = ((sourceCount.toFloat() / ResearchPolicy.MAX_TARGET_SOURCES) * 65f +
                    (turn.toFloat() / ResearchPolicy.MAX_RESEARCH_STEPS) * 20f + 10f).toInt().coerceIn(10, 92)
                showBubble(statusLine, OrbMode.WORKING)
                repository.updateTask(
                    freshTask.copy(
                        currentAction = statusLine,
                        progressPercent = pct,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
                TaskExecutionService.updateProgress(context, "AURA Researching ($pct%)", statusLine, pct)

                if (sourceCount >= ResearchPolicy.MAX_TARGET_SOURCES) {
                    repository.addLog(taskId, "INFO", "Collected $sourceCount sources; generating report.")
                    break
                }

                // Decide next read-only browsing action via Gemini
                val researchGoal = buildString {
                    append("READ-ONLY RESEARCH on \"${request.topic}\" in ${request.preferredApp}. ")
                    append("Read at least ${ResearchPolicy.MIN_TARGET_SOURCES} to ${ResearchPolicy.MAX_TARGET_SOURCES} different results (currently read $sourceCount). ")
                    if (!isBrowserOrSearch && turn == 0) {
                        append("First tap the search bar inside ${request.preferredApp} and search \"${request.topic}\". ")
                    }
                    append("RULES: Open search results, scroll to read key facts, then press_back to check another result. ")
                    append("NEVER log in, sign in, buy, post, like, comment, download, install, delete, or send messages. ")
                    append("If you already read ${ResearchPolicy.MIN_TARGET_SOURCES}+ results and no more useful results remain, set tool=\"done\" and isDone=true.")
                }

                val decision = aiBrain.decideNextAction(
                    instruction = researchGoal,
                    foregroundPackage = fgPkg,
                    screenSummary = rawText.ifBlank { "Screen unreadable; try waiting or pressing back." },
                    installedApps = allowedAppNames,
                    recentActions = recentHistory,
                    localeTag = replyLocaleTag,
                    ownerName = ownerName
                )

                if (decision.isDone || decision.tool == "done") {
                    if (sourceCount >= ResearchPolicy.MIN_TARGET_SOURCES || turn >= 4) {
                        break
                    }
                }

                // HARD read-only block during Research Mode
                val forbidden = ResearchPolicy.isForbiddenResearchAction(decision.tool, decision.argsJson, decision.narration)
                if (forbidden != null) {
                    val blockMsg = "Blocked forbidden research action ($forbidden)."
                    repository.addLog(taskId, "SECURITY", blockMsg, decision.tool)
                    recentHistory.add("BLOCKED ($forbidden): choose a safe read-only scroll, tap result, or press_back.")
                    continue
                }

                val step = TaskStepEntity(
                    taskId = taskId,
                    orderIndex = collectedSteps.size,
                    title = decision.narration.ifBlank { decision.tool },
                    toolName = decision.tool,
                    argsJson = decision.argsJson,
                    expectedOutcome = "Read research content",
                    status = StepStatus.RUNNING.name
                )
                collectedSteps.add(step)
                repository.replaceSteps(taskId, collectedSteps)

                val res = interactionEngine.executeTool(taskId, decision.tool, decision.argsJson, enforceAppAccess = true)
                delay(if (decision.tool == AuraTools.TAP_ELEMENT || decision.tool == AuraTools.OPEN_APP) 850L else 420L)

                collectedSteps[collectedSteps.lastIndex] = step.copy(
                    status = if (res.success) StepStatus.COMPLETED.name else StepStatus.FAILED.name,
                    resultMessage = res.message,
                    updatedAtMs = System.currentTimeMillis()
                )
                repository.replaceSteps(taskId, collectedSteps)
                recentHistory.add("Turn ${turn + 1}: ${decision.tool}(${decision.argsJson}) -> ${res.message.take(80)}")

                if (res.requiresUserAction) {
                    pauseForUser(taskId, res.message, replyLocaleTag, autoSpeak, "User action required")
                    return
                }
            }

            // 3. Build & save strictly grounded report
            showBubble("Writing verified report...", OrbMode.THINKING)
            val snippetsForReport = if (sourceSnippets.isNotEmpty()) {
                sourceSnippets
            } else {
                listOf("No readable webpage text could be captured. Check that Accessibility is ON and the app is allowed in the Apps tab.")
            }
            val report = aiBrain.synthesizeResearchReport(
                topic = request.topic,
                ownerName = ownerName,
                preferredApp = request.preferredApp,
                sourceSnippets = snippetsForReport,
                observedUrls = observedUrls.toList(),
                localeTag = replyLocaleTag
            )

            val allUnverified = buildList {
                if (limitNote.isNotBlank()) add(limitNote)
                if (sourceSnippets.size < ResearchPolicy.MIN_TARGET_SOURCES) {
                    add("Only ${sourceSnippets.size} readable source(s) could be captured; please verify key claims.")
                }
                addAll(report.unverifiedOrDisagreements)
            }

            val formattedBody = ResearchPolicy.formatSavedReport(
                topic = request.topic,
                preferredApp = request.preferredApp,
                sourcesCheckedCount = sourceSnippets.size,
                keyPoints = report.keyPoints,
                unverifiedOrDisagreements = allUnverified,
                observedUrls = report.verifiedSources
            )
            repository.addNote(
                title = report.title,
                body = formattedBody,
                sourceTaskId = taskId
            )
            repository.addLog(taskId, "INFO", "Saved research report to Activity → Reports: ${report.title}")

            val spokenSummary = report.spokenSummary.ifBlank {
                "Finished researching ${request.topic}, $ownerName. I read ${sourceSnippets.size} source(s) and saved the report in Activity."
            }
            completeTask(taskId, spokenSummary, replyLocaleTag, autoSpeak)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Research mode failed", e)
            val err = e.localizedMessage ?: "Research failed."
            failTask(taskId, err)
            showResultBubble("Research error: ${err.take(90)}")
        }
    }
}
