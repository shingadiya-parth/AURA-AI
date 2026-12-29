package com.example.aura.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.composables.icons.lucide.R as LucideR
import com.example.aura.core.PermissionItem
import com.example.aura.core.PermissionKind
import com.example.aura.permissions.PermissionManager
import com.example.aura.ui.components.AuraAmbientBackground
import com.example.aura.ui.components.AuraCard
import com.example.aura.ui.components.AuraHeroOrb
import com.example.aura.ui.components.AuraOrbState
import com.example.aura.ui.components.JarvisPrimaryButton
import com.example.aura.ui.components.StatusPill
import com.example.ui.theme.AuraThemeTokens
import com.example.ui.theme.fontFamilyForText

private val onboardingPermissionOrder = listOf(
    PermissionKind.ACCESSIBILITY,
    PermissionKind.MICROPHONE,
    PermissionKind.OVERLAY,
    PermissionKind.NOTIFICATIONS,
    PermissionKind.BATTERY_OPTIMIZATION
)

@Composable
fun OnboardingScreen(
    permissions: List<PermissionItem>,
    permissionManager: PermissionManager,
    onRefreshPermissions: () -> Unit,
    onComplete: () -> Unit
) {
    val aura = AuraThemeTokens.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var page by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) onRefreshPermissions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onRefreshPermissions() }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onRefreshPermissions() }

    val guidedPermissions = remember(permissions) {
        onboardingPermissionOrder.mapNotNull { kind -> permissions.firstOrNull { it.kind == kind } }
    }

    AuraAmbientBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            // Top bar with Skip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(3) { idx ->
                        val active = idx == page
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (active) 24.dp else 8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) aura.primaryGradient
                                    else androidx.compose.ui.graphics.Brush.horizontalGradient(
                                        listOf(aura.cardHighest, aura.cardHighest)
                                    )
                                )
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = onComplete,
                    modifier = Modifier.testTag("onboarding_skip_button")
                ) {
                    Text(
                        text = if (page == 2) "Later" else "Skip",
                        style = MaterialTheme.typography.labelLarge,
                        color = aura.textSecondary
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Animated Page Body
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    (fadeIn(tween(260)) + slideInHorizontally { it / 5 }) togetherWith
                        (fadeOut(tween(200)) + slideOutHorizontally { -it / 5 })
                },
                modifier = Modifier.weight(1f),
                label = "onboarding_page"
            ) { targetPage ->
                when (targetPage) {
                    0 -> OnboardingIntroPage()
                    1 -> OnboardingSafetyPage()
                    else -> OnboardingPermissionsPage(
                        permissions = guidedPermissions,
                        onGrant = { kind ->
                            when (kind) {
                                PermissionKind.MICROPHONE -> micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                PermissionKind.NOTIFICATIONS -> {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        permissionManager.openIntentSafely(permissionManager.appNotificationSettingsIntent())
                                    }
                                }
                                PermissionKind.ACCESSIBILITY -> permissionManager.openIntentSafely(permissionManager.accessibilitySettingsIntent())
                                PermissionKind.OVERLAY -> permissionManager.openIntentSafely(permissionManager.overlaySettingsIntent())
                                PermissionKind.BATTERY_OPTIMIZATION -> permissionManager.openIntentSafely(permissionManager.batteryOptimizationSettingsIntent())
                                else -> Unit
                            }
                        }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Bottom CTA row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (page > 0) {
                    Surface(
                        onClick = { page -= 1 },
                        modifier = Modifier
                            .size(50.dp)
                            .testTag("onboarding_back_button"),
                        shape = CircleShape,
                        color = aura.glass,
                        border = androidx.compose.foundation.BorderStroke(1.dp, aura.border)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(LucideR.drawable.lucide_ic_arrow_left),
                                contentDescription = "Previous step",
                                tint = aura.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                JarvisPrimaryButton(
                    text = when (page) {
                        0 -> "Continue"
                        1 -> "Set Up Permissions"
                        else -> "Enter AURA"
                    },
                    iconRes = if (page == 2) LucideR.drawable.lucide_ic_check else LucideR.drawable.lucide_ic_arrow_right,
                    onClick = {
                        if (page < 2) page += 1 else onComplete()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("onboarding_next_button")
                )
            }
        }
    }
}

@Composable
private fun OnboardingIntroPage() {
    val aura = AuraThemeTokens.colors
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AuraHeroOrb(state = AuraOrbState.LISTENING, size = 210.dp, showCenterLabel = false)
        Spacer(Modifier.height(26.dp))
        Text(
            text = "Speak naturally.\nAURA handles the rest.",
            style = MaterialTheme.typography.displaySmall,
            color = aura.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Understands Gujarati, Hindi, English, and mixed speech — by meaning, not exact words.",
            style = MaterialTheme.typography.bodyLarge,
            color = aura.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Spacer(Modifier.height(20.dp))
        AuraCard {
            val sample = "“પાર્થ, તમારું કામ થઈ ગયું છે.”"
            Text(
                text = "“Aura, YouTube chalu kar ne kaik lofi music vagad”",
                style = MaterialTheme.typography.titleSmall,
                color = aura.accentEnd
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Opens YouTube, plays lofi music, checks the screen, then replies:",
                style = MaterialTheme.typography.bodySmall,
                color = aura.textSecondary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = sample,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = fontFamilyForText(sample)),
                color = aura.textPrimary,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun OnboardingSafetyPage() {
    val aura = AuraThemeTokens.colors
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(86.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(aura.success.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(LucideR.drawable.lucide_ic_shield_check),
                contentDescription = "Safety Shield",
                tint = aura.success,
                modifier = Modifier.size(44.dp)
            )
        }
        Spacer(Modifier.height(22.dp))
        Text(
            text = "Built for strict safety",
            style = MaterialTheme.typography.displaySmall,
            color = aura.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "You stay in full control of every sensitive action on your phone.",
            style = MaterialTheme.typography.bodyLarge,
            color = aura.textSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(22.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SafetyFeatureRow(LucideR.drawable.lucide_ic_ban, aura.error, "Banking & UPI locked", "Payment, banking, and wallet apps are permanently blocked.")
            SafetyFeatureRow(LucideR.drawable.lucide_ic_lock, aura.accentStart, "Zero password reading", "AURA pauses before PINs, passwords, and OTP fields.")
            SafetyFeatureRow(LucideR.drawable.lucide_ic_bell, aura.accentPink, "Confirm critical actions", "Always asks before sending, posting, deleting, or buying.")
        }
    }
}

@Composable
private fun SafetyFeatureRow(iconRes: Int, tint: Color, title: String, desc: String) {
    val aura = AuraThemeTokens.colors
    AuraCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tint.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = aura.textPrimary)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = aura.textSecondary)
            }
        }
    }
}

@Composable
private fun OnboardingPermissionsPage(
    permissions: List<PermissionItem>,
    onGrant: (PermissionKind) -> Unit
) {
    val aura = AuraThemeTokens.colors
    val ready = permissions.count { it.isGranted }
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "Quick setup",
            style = MaterialTheme.typography.displaySmall,
            color = aura.textPrimary
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "$ready of ${permissions.size} permissions ready. You can change these anytime in Settings.",
            style = MaterialTheme.typography.bodyMedium,
            color = aura.textSecondary
        )
        Spacer(Modifier.height(14.dp))
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(permissions, key = { it.kind.name }) { item ->
                val iconRes = when (item.kind) {
                    PermissionKind.ACCESSIBILITY -> LucideR.drawable.lucide_ic_smartphone
                    PermissionKind.MICROPHONE -> LucideR.drawable.lucide_ic_mic
                    PermissionKind.OVERLAY -> LucideR.drawable.lucide_ic_layers
                    PermissionKind.NOTIFICATIONS -> LucideR.drawable.lucide_ic_bell
                    PermissionKind.BATTERY_OPTIMIZATION -> LucideR.drawable.lucide_ic_battery_charging
                    else -> LucideR.drawable.lucide_ic_shield
                }
                AuraCard(
                    padding = 14.dp,
                    borderColor = if (item.isGranted) aura.success.copy(alpha = 0.5f) else null
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    (if (item.isGranted) aura.success else aura.accentStart).copy(alpha = 0.16f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(if (item.isGranted) LucideR.drawable.lucide_ic_check else iconRes),
                                contentDescription = null,
                                tint = if (item.isGranted) aura.success else aura.accentStart,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleSmall, color = aura.textPrimary)
                            Text(item.rationale, style = MaterialTheme.typography.bodySmall, color = aura.textSecondary)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(
                            label = if (item.isGranted) "READY" else "NEEDED",
                            color = if (item.isGranted) aura.success else aura.warning,
                            containerColor = if (item.isGranted) aura.successContainer else aura.warningContainer
                        )
                        Spacer(Modifier.weight(1f))
                        if (!item.isGranted) {
                            Surface(
                                onClick = { onGrant(item.kind) },
                                modifier = Modifier.testTag("onboarding_grant_${item.kind.name.lowercase()}"),
                                shape = RoundedCornerShape(50.dp),
                                color = aura.accentStart.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = "Enable",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = aura.accentEnd,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
