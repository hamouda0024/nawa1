package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.nq.core.ExplainMetadata
import com.example.nq.core.ModelRuntimeState
import com.example.nq.core.ModelTelemetry
import com.example.ui.theme.OnlineGlow

@Composable
fun PersistentControlBar(
    webEnabled: Boolean,
    telemetry: ModelTelemetry,
    isArabic: Boolean,
    onToggleInternet: (Boolean) -> Unit,
    onToggleModel: () -> Unit,
    onMemoryTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val netContainerColor by animateColorAsState(
        targetValue = if (webEnabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "net_bg"
    )
    val netBorderColor by animateColorAsState(
        targetValue = if (webEnabled) OnlineGlow else MaterialTheme.colorScheme.outline,
        label = "net_border"
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(
                                when (telemetry.runtimeState) {
                                    ModelRuntimeState.LOADED -> MaterialTheme.colorScheme.primary
                                    ModelRuntimeState.LOADING -> MaterialTheme.colorScheme.tertiary
                                    ModelRuntimeState.UNLOADED -> MaterialTheme.colorScheme.outline
                                }
                            )
                    )
                    Text(
                        text = "NQ-Agent",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isArabic) "محلي 100%" else "100% Local",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                // Opt-in Internet Kill-Switch Pill
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(20.dp))
                        .background(netContainerColor)
                        .border(1.dp, netBorderColor, RoundedCornerShape(20.dp))
                        .clickable { onToggleInternet(!webEnabled) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("internet_toggle_chip"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (webEnabled) Icons.Filled.Language else Icons.Filled.CloudOff,
                        contentDescription = stringResource(R.string.cd_internet_toggle),
                        modifier = Modifier.size(16.dp),
                        tint = if (webEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = when {
                            webEnabled && isArabic -> "الإنترنت: مفعّل"
                            webEnabled -> "Net: ON"
                            isArabic -> "الإنترنت: مغلق"
                            else -> "Net: OFF"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (webEnabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Telemetry Strip: Model state + KV Cache + Live RAM meter
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val modelLabel = when (telemetry.runtimeState) {
                    ModelRuntimeState.LOADED -> if (isArabic) "محمّل" else "Loaded"
                    ModelRuntimeState.LOADING -> if (isArabic) "يُحمّل..." else "Loading"
                    ModelRuntimeState.UNLOADED -> if (isArabic) "مفرّغ" else "Unloaded"
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable { onToggleModel() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("model_status_chip"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Psychology,
                        contentDescription = stringResource(R.string.cd_model_status),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "${telemetry.activeProfile.displayName.substringBefore(" (")} • $modelLabel (${telemetry.kvQuantization})",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable { onMemoryTap() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("ram_meter_chip"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Memory,
                        contentDescription = "RAM",
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${telemetry.appHeapUsedMb}/${telemetry.modelBudgetMb} MB",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
fun ExplainDialog(
    explain: ExplainMetadata,
    isArabic: Boolean,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (isArabic) "لماذا تم اختيار هذه النتيجة؟" else "Why was this skill chosen?",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExplainRow(
                    label = if (isArabic) "المهارة المختارة" else "Selected Skill",
                    value = explain.selectedSkill
                )
                ExplainRow(
                    label = if (isArabic) "درجة الثقة" else "Confidence",
                    value = "${(explain.confidence * 100).toInt()}%"
                )
                ExplainRow(
                    label = if (isArabic) "زمن التنفيذ" else "Latency",
                    value = "${explain.latencyMs} ms"
                )
                ExplainRow(
                    label = if (isArabic) "مسار التنفيذ" else "Execution Path",
                    value = if (explain.fromHardRule) {
                        if (isArabic) "قاعدة صلبة مباشرة (بدون نموذج)" else "Direct Hard Rule (Bypassed Router)"
                    } else {
                        if (isArabic) "توجيه ذكي (Intent Router)" else "Intent Router + Similarity"
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                Text(
                    text = if (isArabic) "النص بعد التطبيع العربي:" else "Normalized Text:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = explain.normalizedInput,
                    style = MaterialTheme.typography.bodySmall
                )
                if (explain.dialectMappings.isNotEmpty()) {
                    Text(
                        text = if (isArabic) "توحيد الدارجة المطبّق:" else "Applied Dialect Mappings:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = explain.dialectMappings.joinToString("  •  ") { "${it.first} ← ${it.second}" },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (explain.matchedExamples.isNotEmpty()) {
                    Text(
                        text = if (isArabic) "أقرب الأمثلة المخزّنة:" else "Closest Learned Examples:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    explain.matchedExamples.forEach { (utt, pct) ->
                        Text(
                            text = "• \"$utt\" ($pct%)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                Text(
                    text = explain.reasoning,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isArabic) "إغلاق" else "Close")
            }
        }
    )
}

@Composable
private fun ExplainRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun VaultLockOverlay(
    isArabic: Boolean,
    error: String?,
    onUnlock: (String) -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceContainer
                    )
                )
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
            shape = MaterialTheme.shapes.extraLarge
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (isArabic) "الوكيل مقفل بالتشفير المحلي" else "Local Encrypted Vault",
                    style = MaterialTheme.typography.headlineSmall
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text(if (isArabic) "أدخل عبارة المرور" else "Enter Passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Button(
                    onClick = { onUnlock(passphrase) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Outlined.Bolt, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isArabic) "فتح الجلسة" else "Unlock")
                }
            }
        }
    }
}
