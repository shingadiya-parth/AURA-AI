package com.example.aura.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.R as LucideR
import com.example.aura.core.ConnectedAppInfo
import com.example.aura.ui.components.AuraAmbientBackground
import com.example.aura.ui.components.AuraCard
import com.example.aura.ui.components.AuraSwitch
import com.example.aura.ui.components.StatusPill
import com.example.ui.theme.AuraThemeTokens

private enum class AppFilter(val label: String) {
    ALL("All"),
    ALLOWED("Allowed"),
    BLOCKED("Off"),
    LOCKED("Locked")
}

@Composable
fun ConnectedAppsScreen(
    apps: List<ConnectedAppInfo>,
    allowedAgentPackages: Set<String> = emptySet(),
    customBlockedPackages: Set<String> = emptySet(),
    onToggleAppAllowed: (String, Boolean) -> Unit = { _, _ -> },
    onLaunchApp: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val aura = AuraThemeTokens.colors
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(AppFilter.ALL) }

    val filtered = remember(apps, query, filter, allowedAgentPackages, customBlockedPackages) {
        apps.filter { app ->
            val pkg = app.packageName.lowercase()
            val matchesQuery = query.isBlank() ||
                app.appName.contains(query, ignoreCase = true) ||
                app.packageName.contains(query, ignoreCase = true) ||
                app.category.contains(query, ignoreCase = true)
            val isAllowed = !app.isFinancialBlocked &&
                !customBlockedPackages.contains(pkg) &&
                allowedAgentPackages.contains(pkg)
            val matchesFilter = when (filter) {
                AppFilter.ALL -> true
                AppFilter.ALLOWED -> isAllowed
                AppFilter.BLOCKED -> !app.isFinancialBlocked && !isAllowed
                AppFilter.LOCKED -> app.isFinancialBlocked
            }
            matchesQuery && matchesFilter
        }
    }

    val lockedCount = apps.count { it.isFinancialBlocked }
    val allowedCount = apps.count {
        val pkg = it.packageName.lowercase()
        !it.isFinancialBlocked && !customBlockedPackages.contains(pkg) && allowedAgentPackages.contains(pkg)
    }

    AuraAmbientBackground(showNebulaImage = false) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "App Access",
                        style = MaterialTheme.typography.headlineLarge,
                        color = aura.textPrimary
                    )
                    Text(
                        text = "$allowedCount ON • $lockedCount locked • Turn ON apps AURA can control",
                        style = MaterialTheme.typography.bodySmall,
                        color = aura.textSecondary
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_apps_button")
                ) {
                    Icon(
                        painter = painterResource(LucideR.drawable.lucide_ic_refresh_cw),
                        contentDescription = "Refresh installed apps",
                        tint = aura.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Search bar
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .testTag("apps_search_input"),
                leadingIcon = {
                    Icon(
                        painterResource(LucideR.drawable.lucide_ic_search),
                        contentDescription = null,
                        tint = aura.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                },
                placeholder = { Text("Search apps...", color = aura.textMuted) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = aura.accentEnd,
                    unfocusedBorderColor = aura.border,
                    focusedContainerColor = aura.card,
                    unfocusedContainerColor = aura.card,
                    focusedTextColor = aura.textPrimary,
                    unfocusedTextColor = aura.textPrimary
                )
            )

            Spacer(Modifier.height(10.dp))

            // Filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppFilter.entries.forEach { option ->
                    val selected = filter == option
                    Surface(
                        onClick = { filter = option },
                        shape = RoundedCornerShape(50.dp),
                        color = if (selected) aura.accentStart.copy(alpha = if (aura.isDark) 0.24f else 0.14f) else aura.card,
                        border = BorderStroke(1.dp, if (selected) aura.accentEnd else aura.border)
                    ) {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) (if (aura.isDark) Color.White else aura.accentStart) else aura.textSecondary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filtered.isEmpty()) {
                    item {
                        AuraCard {
                            Text(
                                text = "No matching apps found.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = aura.textSecondary
                            )
                        }
                    }
                } else {
                    items(filtered, key = { it.packageName }) { app ->
                        val pkg = app.packageName.lowercase()
                        val isAllowed = !app.isFinancialBlocked &&
                            !customBlockedPackages.contains(pkg) &&
                            allowedAgentPackages.contains(pkg)
                        Surface(
                            onClick = { onLaunchApp(app.packageName) },
                            shape = RoundedCornerShape(20.dp),
                            color = aura.glass,
                            border = BorderStroke(
                                1.dp,
                                if (app.isFinancialBlocked) aura.error.copy(alpha = 0.42f) else aura.border
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            when {
                                                app.isFinancialBlocked -> aura.error.copy(alpha = 0.16f)
                                                isAllowed -> aura.accentStart.copy(alpha = 0.16f)
                                                else -> aura.cardHighest
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(
                                            when {
                                                app.isFinancialBlocked -> LucideR.drawable.lucide_ic_lock
                                                else -> LucideR.drawable.lucide_ic_layout_grid
                                            }
                                        ),
                                        contentDescription = null,
                                        tint = when {
                                            app.isFinancialBlocked -> aura.error
                                            isAllowed -> aura.accentEnd
                                            else -> aura.textMuted
                                        },
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = aura.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = app.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = aura.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    StatusPill(
                                        label = if (app.isFinancialBlocked) "LOCKED" else app.category,
                                        color = if (app.isFinancialBlocked) aura.error else aura.accentEnd,
                                        containerColor = if (app.isFinancialBlocked) aura.errorContainer else aura.accentEnd.copy(alpha = 0.12f)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                if (app.isFinancialBlocked) {
                                    Icon(
                                        painter = painterResource(LucideR.drawable.lucide_ic_ban),
                                        contentDescription = "Permanently blocked banking or payment app",
                                        tint = aura.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    AuraSwitch(
                                        checked = isAllowed,
                                        onCheckedChange = { enabled -> onToggleAppAllowed(app.packageName, enabled) },
                                        modifier = Modifier.testTag("app_switch_${app.packageName}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
