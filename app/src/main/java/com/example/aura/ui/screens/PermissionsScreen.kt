package com.example.aura.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import com.composables.icons.lucide.R as LucideR
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.aura.core.PermissionItem
import com.example.aura.core.PermissionKind
import com.example.aura.permissions.PermissionManager
import com.example.aura.ui.components.AuraCard
import com.example.aura.ui.components.AuraSubScreenHeader
import com.example.aura.ui.components.StatusPill
import com.example.ui.theme.AuraElectricBlue
import com.example.ui.theme.AuraSuccess
import com.example.ui.theme.AuraSuccessContainer
import com.example.ui.theme.AuraWarning
import com.example.ui.theme.AuraWarningContainer

@Composable
fun PermissionsScreen(
    permissions: List<PermissionItem>,
    permissionManager: PermissionManager,
    isScreenCaptureActive: Boolean,
    onRefresh: () -> Unit,
    onScreenCaptureGranted: (Int, Intent) -> Unit,
    onStopScreenCapture: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) onRefresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onRefresh() }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onRefresh() }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onRefresh() }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            onScreenCaptureGranted(result.resultCode, data)
        }
        onRefresh()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AuraSubScreenHeader(
            title = "App Permissions",
            subtitle = "${permissions.count { it.isGranted }} of ${permissions.size} ready",
            onBack = onBack,
            trailing = {
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_permissions_button")
                ) {
                    Icon(
                        painter = painterResource(LucideR.drawable.lucide_ic_refresh_cw),
                        contentDescription = "Refresh permission status",
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                AuraCard(borderColor = AuraElectricBlue.copy(alpha = 0.35f)) {
                    Text(
                        text = "Transparent Control",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "AURA never assumes a permission is granted and never monitors in secret. Enable only the capabilities you want to use.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(permissions, key = { it.kind.name }) { item ->
                AuraCard(
                    borderColor = if (item.isGranted) AuraSuccess.copy(alpha = 0.4f) else AuraWarning.copy(alpha = 0.35f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(if (item.isGranted) LucideR.drawable.lucide_ic_circle_check else LucideR.drawable.lucide_ic_triangle_alert),
                            contentDescription = if (item.isGranted) "Granted" else "Not granted",
                            tint = if (item.isGranted) AuraSuccess else AuraWarning,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(
                            label = if (item.isGranted) "ACTIVE" else if (item.isOptional) "OPTIONAL" else "MISSING",
                            color = if (item.isGranted) AuraSuccess else AuraWarning,
                            containerColor = if (item.isGranted) AuraSuccessContainer else AuraWarningContainer
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = item.rationale,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = item.howToEnable,
                        style = MaterialTheme.typography.labelSmall,
                        color = AuraElectricBlue
                    )

                    if (item.kind != PermissionKind.MEDIA_PICKER) {
                        Spacer(Modifier.height(10.dp))
                        if (item.kind == PermissionKind.SCREEN_CAPTURE && isScreenCaptureActive) {
                            OutlinedButton(
                                onClick = onStopScreenCapture,
                                modifier = Modifier.testTag("perm_stop_capture"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Stop Capture Session")
                            }
                        } else if (!item.isGranted || item.kind == PermissionKind.ACCESSIBILITY || item.kind == PermissionKind.OVERLAY) {
                            Button(
                                onClick = {
                                    when (item.kind) {
                                        PermissionKind.MICROPHONE -> micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        PermissionKind.NOTIFICATIONS -> {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            } else {
                                                permissionManager.openIntentSafely(permissionManager.appNotificationSettingsIntent())
                                            }
                                        }
                                        PermissionKind.CAMERA -> cameraLauncher.launch(Manifest.permission.CAMERA)
                                        PermissionKind.ACCESSIBILITY -> permissionManager.openIntentSafely(permissionManager.accessibilitySettingsIntent())
                                        PermissionKind.OVERLAY -> permissionManager.openIntentSafely(permissionManager.overlaySettingsIntent())
                                        PermissionKind.BATTERY_OPTIMIZATION -> permissionManager.openIntentSafely(permissionManager.batteryOptimizationSettingsIntent())
                                        PermissionKind.SCREEN_CAPTURE -> {
                                            val mpm = context.getSystemService(MediaProjectionManager::class.java)
                                            if (mpm != null) {
                                                runCatching { mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent()) }
                                            }
                                        }
                                        PermissionKind.MEDIA_PICKER -> Unit
                                    }
                                },
                                modifier = Modifier.testTag("perm_action_${item.kind.name.lowercase()}"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AuraElectricBlue,
                                    contentColor = Color(0xFF041028)
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    when (item.kind) {
                                        PermissionKind.ACCESSIBILITY -> "Open Accessibility Settings"
                                        PermissionKind.OVERLAY -> "Open Overlay Settings"
                                        PermissionKind.BATTERY_OPTIMIZATION -> "Open Battery Settings"
                                        PermissionKind.SCREEN_CAPTURE -> "Enable Capture Session"
                                        else -> if (item.isGranted) "Manage" else "Grant Permission"
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
