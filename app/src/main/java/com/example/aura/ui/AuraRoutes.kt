package com.example.aura.ui

object AuraRoutes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val CHAT = "chat"
    const val VOICE = "voice"
    const val MONITOR = "monitor"
    const val HISTORY = "history"
    const val PERMISSIONS = "permissions"
    const val APPS = "apps"
    const val SETTINGS = "settings"
    const val SECURITY = "security"

    val bottomNavRoutes = setOf(HOME, HISTORY, APPS, SETTINGS)
    val allRoutes = setOf(
        SPLASH, ONBOARDING, HOME, CHAT, VOICE, MONITOR,
        HISTORY, PERMISSIONS, APPS, SETTINGS, SECURITY
    )
}
