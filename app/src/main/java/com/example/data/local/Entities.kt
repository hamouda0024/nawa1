package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "skills")
data class SkillEntity(
    @PrimaryKey val name: String,
    val version: String,
    val description: String,
    val descriptionAr: String,
    val kind: String, // "native" | "template" | "wasm"
    val permissionsJson: String,
    val inputSchemaJson: String,
    val templateBody: String = "",
    val promptGuide: String = "",
    val enabled: Boolean = true,
    val previousVersionJson: String? = null,
    val testsPassed: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "rules")
data class RuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val triggerPattern: String,
    val normalizedTrigger: String,
    val actionType: String, // "RESPOND" | "SUMMARIZE" | "TEMPLATE" | "TAG_KNOWLEDGE" | "CHAIN_SKILL"
    val actionPayload: String,
    val priority: Int = 10,
    val enabled: Boolean = true,
    val source: String = "builtin", // "builtin" | "learned" | "user"
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "knowledge")
data class KnowledgeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val tags: String,
    val source: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "examples")
data class ExampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val utterance: String,
    val normalizedUtterance: String,
    val skillName: String,
    val paramsJson: String = "{}",
    val source: String = "builtin",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "documents",
    indices = [Index(value = ["fileHash"], unique = true)]
)
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val fileHash: String,
    val wordCount: Int,
    val chunkCount: Int,
    val language: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chunks",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["documentId"])]
)
data class ChunkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val chunkIndex: Int,
    val content: String,
    val normalizedContent: String,
    val wordCount: Int,
    val termFreqJson: String // Precomputed normalized term frequencies stored in SQLite
)

@Entity(
    tableName = "dialect_map",
    indices = [Index(value = ["darijaTerm"], unique = true)]
)
data class DialectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val darijaTerm: String,
    val msaEquivalent: String,
    val enabled: Boolean = true,
    val source: String = "builtin",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "pending_approvals")
data class PendingApprovalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val proposalType: String, // "RULE" | "EXAMPLE" | "DIALECT" | "KNOWLEDGE" | "SKILL_TEMPLATE" | "SKILL_UPDATE"
    val title: String,
    val reason: String,
    val payloadJson: String,
    val conflictInfo: String? = null,
    val status: String = "PENDING", // "PENDING" | "APPROVED" | "REJECTED"
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "audit_log")
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entityType: String, // "SKILL" | "RULE" | "KNOWLEDGE" | "EXAMPLE" | "DIALECT" | "SYSTEM"
    val entityId: String,
    val action: String, // "CREATE" | "UPDATE" | "DELETE" | "TOGGLE" | "ROLLBACK"
    val beforeJson: String?,
    val afterJson: String?,
    val reason: String,
    val rolledBack: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "execution_metrics")
data class MetricEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val skillName: String,
    val latencyMs: Long,
    val fromHardRule: Boolean,
    val confidence: Float,
    val ramUsedMb: Int,
    val timestamp: Long = System.currentTimeMillis()
)
