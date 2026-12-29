package com.example.aura.core

import android.content.Context
import com.example.aura.accessibility.ScreenUnderstandingEngine
import com.example.aura.ai.AuraAiBrain
import com.example.aura.data.AuraDatabase
import com.example.aura.data.AuraPreferences
import com.example.aura.data.AuraRepository
import com.example.aura.execution.TaskExecutor
import com.example.aura.interaction.AndroidInteractionEngine
import com.example.aura.permissions.PermissionManager
import com.example.aura.security.EncryptedKeyStore
import com.example.aura.security.SecurityManager
import com.example.aura.voice.VoiceEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AuraContainer(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: AuraDatabase = AuraDatabase.getInstance(appContext)
    val repository: AuraRepository = AuraRepository(database.auraDao())
    val preferences: AuraPreferences = AuraPreferences(appContext)
    val securityManager: SecurityManager = SecurityManager()
    val encryptedKeyStore: EncryptedKeyStore = EncryptedKeyStore(appContext)
    val permissionManager: PermissionManager = PermissionManager(appContext)
    val aiBrain: AuraAiBrain = AuraAiBrain()
    val voiceEngine: VoiceEngine = VoiceEngine(appContext)
    val screenEngine: ScreenUnderstandingEngine = ScreenUnderstandingEngine(aiBrain, securityManager)
    val interactionEngine: AndroidInteractionEngine = AndroidInteractionEngine(
        context = appContext,
        securityManager = securityManager,
        screenEngine = screenEngine,
        repository = repository
    )
    val taskExecutor: TaskExecutor = TaskExecutor(
        context = appContext,
        repository = repository,
        preferences = preferences,
        aiBrain = aiBrain,
        interactionEngine = interactionEngine,
        securityManager = securityManager
    )

    init {
        scope.launch {
            preferences.settingsFlow.collect { settings ->
                securityManager.updateCustomBlockedPackages(settings.customBlockedPackages)
                securityManager.updateAllowedAgentPackages(settings.allowedAgentPackages)
            }
        }
    }

    companion object {
        @Volatile
        private var instance: AuraContainer? = null

        fun getOrInit(context: Context): AuraContainer {
            return instance ?: synchronized(this) {
                instance ?: AuraContainer(context.applicationContext).also {
                    instance = it
                }
            }
        }

        fun getOrNull(): AuraContainer? = instance
    }
}
