package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Rule
import androidx.compose.material.icons.filled.Upgrade
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.AuditLogEntity
import com.example.data.local.DialectEntity
import com.example.data.local.DocumentEntity
import com.example.data.local.ExampleEntity
import com.example.data.local.KnowledgeEntity
import com.example.data.local.RuleEntity
import com.example.data.local.SkillEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MemoryAuditScreen(
    skills: List<SkillEntity>,
    rules: List<RuleEntity>,
    knowledge: List<KnowledgeEntity>,
    examples: List<ExampleEntity>,
    dialects: List<DialectEntity>,
    documents: List<DocumentEntity>,
    auditLogs: List<AuditLogEntity>,
    isArabic: Boolean,
    onToggleRule: (RuleEntity) -> Unit,
    onProposeSkillBump: (SkillEntity) -> Unit,
    onRollbackSkill: (SkillEntity) -> Unit,
    onRollbackAudit: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = if (isArabic) {
        listOf("المهارات", "القواعد", "المعرفة والدارجة", "سجل التدقيق")
    } else {
        listOf("Skills", "Rules", "Knowledge & Dialect", "Audit Log")
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 12.dp
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier.testTag("memory_tab_$index")
                )
            }
        }

        when (selectedTab) {
            0 -> SkillsListTab(skills, isArabic, onProposeSkillBump, onRollbackSkill)
            1 -> RulesListTab(rules, isArabic, onToggleRule)
            2 -> KnowledgeDialectTab(knowledge, examples, dialects, documents, isArabic)
            3 -> AuditLogTab(auditLogs, isArabic, onRollbackAudit)
        }
    }
}

@Composable
private fun SkillsListTab(
    skills: List<SkillEntity>,
    isArabic: Boolean,
    onProposeBump: (SkillEntity) -> Unit,
    onRollbackSkill: (SkillEntity) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(skills, key = { it.name }) { skill ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(skill.name, style = MaterialTheme.typography.titleMedium)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "v${skill.version}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                            Text(
                                text = skill.kind,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = if (isArabic) skill.descriptionAr else skill.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onProposeBump(skill) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Upgrade, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isArabic) "ترقية إصدار" else "Propose Bump")
                        }
                        if (skill.previousVersionJson != null) {
                            TextButton(
                                onClick = { onRollbackSkill(skill) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("rollback_skill_${skill.name}")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isArabic) "تراجع" else "Rollback")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RulesListTab(
    rules: List<RuleEntity>,
    isArabic: Boolean,
    onToggleRule: (RuleEntity) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(rules, key = { it.id }) { rule ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Rule, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                            Text(rule.name, style = MaterialTheme.typography.titleSmall)
                        }
                        Text(
                            text = "${if (isArabic) "إذا:" else "IF:"} ${rule.triggerPattern}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${if (isArabic) "فـ:" else "THEN:"} ${rule.actionPayload}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = rule.enabled,
                        onCheckedChange = { onToggleRule(rule) },
                        modifier = Modifier.testTag("rule_switch_${rule.id}")
                    )
                }
            }
        }
    }
}

@Composable
private fun KnowledgeDialectTab(
    knowledge: List<KnowledgeEntity>,
    examples: List<ExampleEntity>,
    dialects: List<DialectEntity>,
    documents: List<DocumentEntity>,
    isArabic: Boolean
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(if (isArabic) "المستندات المفهرسة (${documents.size})" else "Indexed Documents (${documents.size})")
        }
        items(documents, key = { "doc_${it.id}" }) { doc ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(doc.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${doc.chunkCount} chunks • ${doc.wordCount} words • SHA256: ${doc.fileHash.take(12)}...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            SectionHeader(if (isArabic) "المعرفة المخزّنة (${knowledge.size})" else "Knowledge Base (${knowledge.size})")
        }
        items(knowledge, key = { "know_${it.id}" }) { k ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(k.title, style = MaterialTheme.typography.titleSmall)
                    }
                    Text(k.content, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item {
            SectionHeader(if (isArabic) "قاموس الدارجة الجزائرية (${dialects.size})" else "Algerian Darija Map (${dialects.size})")
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    dialects.forEach { d ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(d.darijaTerm, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                            Text("← ${d.msaEquivalent}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(if (isArabic) "أمثلة التوجيه بالتشابه (${examples.size})" else "Similarity Learning Examples (${examples.size})")
        }
        items(examples.take(15), key = { "ex_${it.id}" }) { ex ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(ex.utterance, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Text(ex.skillName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                }
            }
        }
    }
}

@Composable
private fun AuditLogTab(
    auditLogs: List<AuditLogEntity>,
    isArabic: Boolean,
    onRollbackAudit: (Long) -> Unit
) {
    val formatter = remember { SimpleDateFormat("HH:mm:ss • dd/MM", Locale.getDefault()) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (auditLogs.isEmpty()) {
            item {
                Text(
                    text = if (isArabic) "لا توجد تغييرات مسجّلة بعد." else "No audit entries recorded yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
        items(auditLogs, key = { it.id }) { entry ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("${entry.action} • ${entry.entityType} #${entry.entityId}", style = MaterialTheme.typography.labelMedium)
                        }
                        Text(
                            text = formatter.format(Date(entry.timestamp)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(entry.reason, style = MaterialTheme.typography.bodySmall)

                    if (!entry.rolledBack && entry.action != "ROLLBACK" && entry.entityType in setOf("RULE", "EXAMPLE", "DIALECT", "KNOWLEDGE", "SKILL")) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            OutlinedButton(
                                onClick = { onRollbackAudit(entry.id) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("rollback_audit_${entry.id}")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isArabic) "تراجع ذري (Rollback)" else "Atomic Rollback")
                            }
                        }
                    } else if (entry.rolledBack) {
                        Text(
                            text = if (isArabic) "✓ تم التراجع عن هذا السجل" else "✓ Rolled back",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp)
    )
}
