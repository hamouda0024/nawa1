package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DocumentEntity
import com.example.data.local.SkillEntity
import com.example.nq.core.ExecutionResponse
import com.example.nq.core.ExplainMetadata
import com.example.ui.components.ExplainDialog

@Composable
fun CommandHubScreen(
    inputText: String,
    isExecuting: Boolean,
    responses: List<ExecutionResponse>,
    skills: List<SkillEntity>,
    documents: List<DocumentEntity>,
    isArabic: Boolean,
    onInputChange: (String) -> Unit,
    onSendCommand: (String?, String?) -> Unit,
    onOverrideSkill: (ExecutionResponse, String) -> Unit,
    onUpdateTemplateVar: (Long, String, String) -> Unit,
    onPickDocument: () -> Unit,
    onLoadSampleDoc: () -> Unit,
    onExportBundle: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeExplain by remember { mutableStateOf<ExplainMetadata?>(null) }
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Indexed documents status ribbon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Description,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (isArabic) {
                        "ملفات مفهرسة محلياً: ${documents.size}"
                    } else {
                        "Local Indexed Docs: ${documents.size}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (documents.isEmpty()) {
                    TextButton(
                        onClick = onLoadSampleDoc,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("load_sample_doc_btn")
                    ) {
                        Text(
                            text = if (isArabic) "+ مستند تجريبي" else "+ Sample Doc",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
                TextButton(
                    onClick = onPickDocument,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (isArabic) "رفع ملف" else "Attach File",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        // Main feed
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            reverseLayout = false
        ) {
            if (responses.isEmpty()) {
                item {
                    WelcomeHeroCard(
                        isArabic = isArabic,
                        onPromptClick = { prompt -> onSendCommand(prompt, null) }
                    )
                }
            }

            items(responses, key = { it.id }) { resp ->
                ExecutionResponseCard(
                    response = resp,
                    skills = skills,
                    isArabic = isArabic,
                    onOverrideSkill = { newSkill -> onOverrideSkill(resp, newSkill) },
                    onUpdateTemplateVar = { k, v -> onUpdateTemplateVar(resp.id, k, v) },
                    onExplainClick = { activeExplain = resp.explain },
                    onCopyClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("NQ-Agent", resp.outputText))
                        onShowMessage(if (isArabic) "تم نسخ المخرجات" else "Output copied")
                    },
                    onExportBundle = { onExportBundle(resp.outputText) }
                )
            }
        }

        AnimatedVisibility(visible = isExecuting) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary
            )
        }

        // Quick Suggestion Strip
        QuickPromptChipsRow(
            isArabic = isArabic,
            onPromptSelected = { onSendCommand(it, null) }
        )

        // Bottom Command Input Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onPickDocument,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("attach_doc_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AttachFile,
                        contentDescription = stringResource(R.string.cd_attach_file),
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    placeholder = {
                        Text(
                            text = if (isArabic) "اكتب أمراً (فصحى، دارجة، أو English)..." else "Type a command (Arabic, Darija, or English)...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("command_input")
                )

                FilledIconButton(
                    onClick = { onSendCommand(null, null) },
                    enabled = inputText.isNotBlank() && !isExecuting,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("send_command_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.cd_send_command)
                    )
                }
            }
        }
    }

    activeExplain?.let { explain ->
        ExplainDialog(
            explain = explain,
            isArabic = isArabic,
            onDismiss = { activeExplain = null }
        )
    }
}

@Composable
private fun WelcomeHeroCard(
    isArabic: Boolean,
    onPromptClick: (String) -> Unit
) {
    val gradient = Brush.linearGradient(
        listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        )
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(gradient)
            .border(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                MaterialTheme.shapes.large
            )
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = if (isArabic) "مركز الأوامر الذكي (NQ-Agent)" else "NQ-Agent Command Hub",
                style = MaterialTheme.typography.titleLarge
            )
        }
        Text(
            text = if (isArabic) {
                "وكيل منطقي-لغوي يعمل بالكامل داخل جهازك: يفهم الفصحى والدارجة الجزائرية والإنجليزية، يطبق قواعد الأتمتة الحتمية، ويفهرس الملفات محلياً عبر BM25."
            } else {
                "100% on-device neuro-symbolic agent: understands Arabic (MSA & Algerian Darija) and English, executes hard automation rules, and queries local documents via BM25."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = if (isArabic) "جرّب أحد الأوامر الفورية:" else "Try an instant command:",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        val starters = if (isArabic) {
            listOf(
                "حالة الخصوصية",
                "لخصلي هاد النص: يعتمد وكيل NQ-Agent على فصل المنطق البرمجي الصلب عن نموذج اللغة لضمان الخصوصية الكاملة. يتم تطبيع النصوص العربية والدارجة محلياً. وتمر كل القواعد الجديدة عبر مركز الموافقة.",
                "إذا كتبت موعد فأجب تذكير اجتماع الساعة 10 صباحاً",
                "اصنع قالب شاشة Compose مع ViewModel",
                "جهز حزمة تطوير ميزة الملاحظات الصوتية"
            )
        } else {
            listOf(
                "privacy status",
                "Summarize: Local agents separate deterministic execution from language understanding. Arabic normalization runs in under 5ms. Every learned rule goes through user approval.",
                "if I type standup then show daily checklist",
                "Generate a Kotlin ViewModel template",
                "Build an app feature bundle for Habit Tracker"
            )
        }
        starters.forEach { sample ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPromptClick(sample) },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
            ) {
                Text(
                    text = sample,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                )
            }
        }
    }
}

@Composable
private fun QuickPromptChipsRow(
    isArabic: Boolean,
    onPromptSelected: (String) -> Unit
) {
    val chips = if (isArabic) {
        listOf(
            "لخص النص" to "لخص هذا النص: يعمل نظام استرجاع الملفات على تقسيم المستندات لمقاطع متداخلة مع حساب أوزان BM25 محلياً. تُحفظ الفهارس في SQLite بدون إرسال أي بيانات للخارج. كما يتوفر التراجع الذري عن أي تعديل.",
            "قاعدة جديدة" to "إذا كتبت تذكير فافعل مراجعة قائمة المهام",
            "قالب Room" to "ديرلي كود Room DAO لجدول المهام",
            "سؤال ملف" to "واش كاين في المستند على الأمان والذاكرة؟",
            "تعلّم دارجة" to "تعلم أن كلمة برك تعني فقط",
            "ويكيبيديا" to "ابحث في ويكيبيديا عن الخوارزمي"
        )
    } else {
        listOf(
            "Summarize" to "Summarize: NQ-Agent combines fast Arabic and English text normalization with deterministic skill execution. Documents are chunked locally in SQLite.",
            "New Rule" to "if I type ping then respond pong local OK",
            "Room DAO" to "Generate a Room DAO template",
            "File Q&A" to "Search uploaded document for BM25 and memory",
            "Learn Term" to "Learn that word 'bark' means 'only'",
            "Wikipedia" to "Fetch Wikipedia summary for Al-Khwarizmi"
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        chips.forEach { (label, prompt) ->
            AssistChip(
                onClick = { onPromptSelected(prompt) },
                label = { Text(label, style = MaterialTheme.typography.labelLarge) }
            )
        }
    }
}

@Composable
private fun ExecutionResponseCard(
    response: ExecutionResponse,
    skills: List<SkillEntity>,
    isArabic: Boolean,
    onOverrideSkill: (String) -> Unit,
    onUpdateTemplateVar: (String, String) -> Unit,
    onExplainClick: () -> Unit,
    onCopyClick: () -> Unit,
    onExportBundle: () -> Unit
) {
    var skillMenuExpanded by remember { mutableStateOf(false) }
    var showVarEditor by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // User Prompt Header
            Text(
                text = response.userInput,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )

            // Skill badge (tappable to manually override) + confidence + latency
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                            .clickable { skillMenuExpanded = true }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("skill_override_chip"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = response.selectedSkill,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Icon(
                            imageVector = Icons.Filled.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    DropdownMenu(
                        expanded = skillMenuExpanded,
                        onDismissRequest = { skillMenuExpanded = false }
                    ) {
                        skills.filter { it.enabled }.forEach { sk ->
                            DropdownMenuItem(
                                text = { Text("${sk.name} (v${sk.version})") },
                                onClick = {
                                    skillMenuExpanded = false
                                    onOverrideSkill(sk.name)
                                }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${(response.confidence * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (response.confidence >= 0.6f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                    Text(
                        text = "${response.latencyMs} ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            // Clarification Gate (Section 13 #5)
            if (response.needsClarification) {
                Text(
                    text = response.outputText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    response.candidateSkills.take(3).forEach { (skillName, score) ->
                        OutlinedButton(
                            onClick = { onOverrideSkill(skillName) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("$skillName (${(score * 100).toInt()}%)")
                        }
                    }
                }
            } else {
                // Result body
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Text(
                        text = response.outputText,
                        style = if (response.selectedSkill == "code_template" || response.selectedSkill == "build_app_bundle") {
                            MaterialTheme.typography.labelMedium
                        } else {
                            MaterialTheme.typography.bodyMedium
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    )
                }
            }

            // Interactive Template Variable Editor (Scenario 3)
            if (response.templateBody != null && response.templateVariables.isNotEmpty()) {
                TextButton(
                    onClick = { showVarEditor = !showVarEditor },
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) {
                    Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isArabic) {
                            if (showVarEditor) "إخفاء محرر المتغيرات" else "تعديل متغيرات القالب"
                        } else {
                            if (showVarEditor) "Hide Variables" else "Edit Template Variables"
                        }
                    )
                }
                AnimatedVisibility(visible = showVarEditor) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        response.templateVariables.forEach { (key, value) ->
                            OutlinedTextField(
                                value = value,
                                onValueChange = { onUpdateTemplateVar(key, it) },
                                label = { Text(key) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // Action bar: Copy, Bundle Export, Why?
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (response.selectedSkill == "build_app_bundle") {
                    TextButton(
                        onClick = onExportBundle,
                        modifier = Modifier.testTag("export_bundle_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isArabic) "تصدير الحزمة" else "Export")
                    }
                }
                IconButton(
                    onClick = onCopyClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("copy_output_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = stringResource(R.string.cd_copy_output),
                        modifier = Modifier.size(18.dp)
                    )
                }
                TextButton(
                    onClick = onExplainClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("explain_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.HelpOutline,
                        contentDescription = stringResource(R.string.cd_explain_result),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (isArabic) "لماذا؟" else "Why?")
                }
            }
        }
    }
}
