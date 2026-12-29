package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.aura.core.configureAppCheck
import com.example.aura.ui.AuraApp
import com.example.aura.ui.AuraViewModel
import com.example.ui.theme.AuraAccent
import com.example.ui.theme.AuraTheme

class MainActivity : ComponentActivity() {
    private var deepLinkRoute by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        deepLinkRoute = intent?.getStringExtra(EXTRA_NAVIGATE_TO)

        setContent {
            val auraViewModel: AuraViewModel = viewModel()
            val settings by auraViewModel.settings.collectAsStateWithLifecycle()
            AuraTheme(
                darkTheme = settings.darkThemeEnabled,
                accent = AuraAccent.fromId(settings.accentId)
            ) {
                AuraApp(
                    viewModel = auraViewModel,
                    initialRoute = deepLinkRoute,
                    onDeepLinkConsumed = { deepLinkRoute = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        deepLinkRoute = intent.getStringExtra(EXTRA_NAVIGATE_TO)
    }

    companion object {
        const val EXTRA_NAVIGATE_TO = "aura_navigate_to"
    }
}
