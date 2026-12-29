package com.example.aura.ui.screens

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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.aura.data.SecurityEventEntity
import com.example.aura.ui.components.AuraCard
import com.example.aura.ui.components.AuraSubScreenHeader
import com.example.aura.ui.components.StatusPill
import com.example.ui.theme.AuraElectricBlue
import com.example.ui.theme.AuraError
import com.example.ui.theme.AuraErrorContainer
import com.example.ui.theme.AuraSuccess
import com.example.ui.theme.AuraSuccessContainer

@Composable
fun PrivacySecurityScreen(
    permanentBlockedPackages: Set<String>,
    customBlockedPackages: Set<String>,
    securityEvents: List<SecurityEventEntity>,
    onAddCustomPackage: (String) -> Unit,
    onRemoveCustomPackage: (String) -> Unit,
    onTestFinancialBlock: () -> Unit,
    onClearEvents: () -> Unit,
    onBack: () -> Unit
) {
    var newPkg by remember { mutableStateOf("") }
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_security_shield)
    } else {
        null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AuraSubScreenHeader(
            title = "Privacy & Security",
            subtitle = "Permanent financial & OTP protection",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Shield Hero Card
            item {
                AuraCard(borderColor = AuraSuccess.copy(alpha = 0.5f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        AsyncImage(
                            model = R.drawable.img_security_shield,
                            contentDescription = "AURA Security Shield",
                            placeholder = previewPainter,
                            error = previewPainter,
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(16.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(label = "PERMANENT LOCK", color = AuraSuccess, containerColor = AuraSuccessContainer)
                            Text("Financial & OTP Shield Active", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Cannot be disabled. Blocks UPI, banking, payments, card entry, and OTP access.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onTestFinancialBlock,
                        modifier = Modifier.testTag("test_financial_block_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = AuraElectricBlue, contentColor = Color(0xFF041028)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Run Financial & OTP Block Self-Test")
                    }
                }
            }

            // Custom Denylist Entry
            item {
                AuraCard {
                    Text("Add Custom Blocked Package", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newPkg,
                            onValueChange = { newPkg = it },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_denylist_input"),
                            placeholder = { Text("com.example.wallet") },
                            singleLine = true
                        )
                        OutlinedButton(
                            onClick = {
                                if (newPkg.isNotBlank()) {
                                    onAddCustomPackage(newPkg.trim())
                                    newPkg = ""
                                }
                            },
                            modifier = Modifier.testTag("add_denylist_button")
                        ) {
                            Icon(painterResource(LucideR.drawable.lucide_ic_plus), contentDescription = "Add package to denylist", modifier = Modifier.size(18.dp))
                        }
                    }
                    if (customBlockedPackages.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        customBlockedPackages.sorted().forEach { pkg ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(pkg, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                                IconButton(onClick = { onRemoveCustomPackage(pkg) }) {
                                    Icon(painterResource(LucideR.drawable.lucide_ic_x), contentDescription = "Remove $pkg", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Permanent Denylist Summary
            item {
                AuraCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_lock), contentDescription = null, tint = AuraError, modifier = Modifier.size(18.dp))
                        Text("Permanent Denylist (${permanentBlockedPackages.size} apps)", style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = permanentBlockedPackages.sorted().take(16).joinToString(" · ") +
                            if (permanentBlockedPackages.size > 16) " · +${permanentBlockedPackages.size - 16} more" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Blocked Events Audit Log
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Blocked Events Log (${securityEvents.size})",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    if (securityEvents.isNotEmpty()) {
                        IconButton(onClick = onClearEvents) {
                            Icon(painterResource(LucideR.drawable.lucide_ic_trash_2), contentDescription = "Clear security log", modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            if (securityEvents.isEmpty()) {
                item {
                    AuraCard {
                        Text(
                            text = "No blocked events recorded yet. Tap the self-test button above to verify protection.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(securityEvents, key = { it.id }) { event ->
                    AuraCard(containerColor = AuraErrorContainer, borderColor = AuraError.copy(alpha = 0.55f)) {
                        Text(event.category, style = MaterialTheme.typography.labelMedium, color = AuraError)
                        Text(event.target, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Text(event.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Text("Action: ${event.actionTaken}", style = MaterialTheme.typography.labelSmall, color = AuraSuccess)
                    }
                }
            }
        }
    }
}
