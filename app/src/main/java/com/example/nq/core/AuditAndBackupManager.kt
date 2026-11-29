package com.example.nq.core

import androidx.room.withTransaction
import com.example.data.local.AuditLogEntity
import com.example.data.local.CryptoHelper
import com.example.data.local.DialectEntity
import com.example.data.local.ExampleEntity
import com.example.data.local.KnowledgeEntity
import com.example.data.local.NqDatabase
import com.example.data.local.RuleEntity
import com.example.data.local.SkillEntity
import org.json.JSONArray
import org.json.JSONObject

/**
 * Manages Audit Log recording, atomic SQLite transaction Rollback (Spec Section 9.3),
 * and full JSON Export / Import (with optional AES-256-GCM encryption).
 */
class AuditAndBackupManager(
    private val db: NqDatabase,
    private val normalizer: ArabicNormalizer
) {
    suspend fun recordAudit(
        entityType: String,
        entityId: String,
        action: String,
        beforeJson: String?,
        afterJson: String?,
        reason: String
    ): Long {
        return db.auditDao().insert(
            AuditLogEntity(
                entityType = entityType,
                entityId = entityId,
                action = action,
                beforeJson = beforeJson,
                afterJson = afterJson,
                reason = reason
            )
        )
    }

    /**
     * Atomically restores the affected table row to its state prior to `auditId` inside a Room transaction.
     */
    suspend fun rollbackTo(auditId: Long): Result<String> {
        val entry = db.auditDao().getById(auditId)
            ?: return Result.failure(IllegalArgumentException("Audit entry #$auditId not found"))
        if (entry.rolledBack) {
            return Result.failure(IllegalStateException("تم التراجع عن هذا التغيير مسبقاً"))
        }

        return try {
            db.withTransaction {
                when (entry.entityType) {
                    "RULE" -> rollbackRule(entry)
                    "EXAMPLE" -> rollbackExample(entry)
                    "DIALECT" -> rollbackDialect(entry)
                    "KNOWLEDGE" -> rollbackKnowledge(entry)
                    "SKILL" -> rollbackSkill(entry)
                    else -> throw IllegalStateException("Unsupported rollback type: ${entry.entityType}")
                }
                db.auditDao().update(entry.copy(rolledBack = true))
                db.auditDao().insert(
                    AuditLogEntity(
                        entityType = entry.entityType,
                        entityId = entry.entityId,
                        action = "ROLLBACK",
                        beforeJson = entry.afterJson,
                        afterJson = entry.beforeJson,
                        reason = "تراجع ذري عن السجل #${entry.id}: ${entry.reason}"
                    )
                )
            }
            if (entry.entityType == "DIALECT") {
                normalizer.updateDialectMap(db.dialectDao().getEnabled())
            }
            Result.success("تم التراجع بنجاح وإعادة الحالة السابقة (${entry.entityType} #${entry.entityId})")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun rollbackRule(entry: AuditLogEntity) {
        val id = entry.entityId.toLongOrNull()
        if (entry.beforeJson == null) {
            if (id != null) db.ruleDao().deleteById(id)
        } else {
            db.ruleDao().upsert(ruleFromJson(JSONObject(entry.beforeJson)))
        }
    }

    private suspend fun rollbackExample(entry: AuditLogEntity) {
        val id = entry.entityId.toLongOrNull()
        if (entry.beforeJson == null) {
            if (id != null) db.exampleDao().deleteById(id)
        } else {
            db.exampleDao().upsert(exampleFromJson(JSONObject(entry.beforeJson)))
        }
    }

    private suspend fun rollbackDialect(entry: AuditLogEntity) {
        val id = entry.entityId.toLongOrNull()
        if (entry.beforeJson == null) {
            if (id != null) db.dialectDao().deleteById(id)
        } else {
            db.dialectDao().upsert(dialectFromJson(JSONObject(entry.beforeJson)))
        }
    }

    private suspend fun rollbackKnowledge(entry: AuditLogEntity) {
        val id = entry.entityId.toLongOrNull()
        if (entry.beforeJson == null) {
            if (id != null) db.knowledgeDao().deleteById(id)
        } else {
            db.knowledgeDao().upsert(knowledgeFromJson(JSONObject(entry.beforeJson)))
        }
    }

    private suspend fun rollbackSkill(entry: AuditLogEntity) {
        if (entry.beforeJson == null) {
            db.skillDao().deleteByName(entry.entityId)
        } else {
            db.skillDao().upsert(skillFromJson(JSONObject(entry.beforeJson)))
        }
    }

    suspend fun exportSnapshotJson(passphrase: String? = null): String {
        val root = JSONObject()
        root.put("schema_version", 1)
        root.put("exported_at", System.currentTimeMillis())

        root.put("skills", JSONArray().apply { db.skillDao().getAll().forEach { put(skillToJson(it)) } })
        root.put("rules", JSONArray().apply { db.ruleDao().getAll().forEach { put(ruleToJson(it)) } })
        root.put("knowledge", JSONArray().apply { db.knowledgeDao().getAll().forEach { put(knowledgeToJson(it)) } })
        root.put("examples", JSONArray().apply { db.exampleDao().getAll().forEach { put(exampleToJson(it)) } })
        root.put("dialect_map", JSONArray().apply { db.dialectDao().getAll().forEach { put(dialectToJson(it)) } })

        val plain = root.toString(2)
        return if (!passphrase.isNullOrBlank()) {
            CryptoHelper.encryptText(plain, passphrase)
        } else {
            plain
        }
    }

    suspend fun importSnapshotJson(rawPayload: String, passphrase: String? = null): Result<String> {
        return try {
            val plain = if (rawPayload.trim().startsWith("NQENC_V1")) {
                if (passphrase.isNullOrBlank()) {
                    return Result.failure(IllegalArgumentException("الملف مشفّر: أدخل عبارة المرور لفك التشفير"))
                }
                CryptoHelper.decryptText(rawPayload.trim(), passphrase)
            } else {
                rawPayload
            }
            val root = JSONObject(plain)
            var count = 0
            db.withTransaction {
                root.optJSONArray("skills")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        db.skillDao().upsert(skillFromJson(arr.getJSONObject(i)))
                        count++
                    }
                }
                root.optJSONArray("rules")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        db.ruleDao().upsert(ruleFromJson(arr.getJSONObject(i)))
                        count++
                    }
                }
                root.optJSONArray("knowledge")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        db.knowledgeDao().upsert(knowledgeFromJson(arr.getJSONObject(i)))
                        count++
                    }
                }
                root.optJSONArray("examples")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        db.exampleDao().upsert(exampleFromJson(arr.getJSONObject(i)))
                        count++
                    }
                }
                root.optJSONArray("dialect_map")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        db.dialectDao().upsert(dialectFromJson(arr.getJSONObject(i)))
                        count++
                    }
                }
                recordAudit(
                    entityType = "SYSTEM",
                    entityId = "import",
                    action = "UPDATE",
                    beforeJson = null,
                    afterJson = """{"imported_records":$count}""",
                    reason = "استيراد نسخة احتياطية JSON ($count سجل)"
                )
            }
            normalizer.updateDialectMap(db.dialectDao().getEnabled())
            Result.success("تم استيراد $count سجل بنجاح")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        fun skillToJson(s: SkillEntity) = JSONObject().apply {
            put("name", s.name)
            put("version", s.version)
            put("description", s.description)
            put("descriptionAr", s.descriptionAr)
            put("kind", s.kind)
            put("permissionsJson", s.permissionsJson)
            put("inputSchemaJson", s.inputSchemaJson)
            put("templateBody", s.templateBody)
            put("promptGuide", s.promptGuide)
            put("enabled", s.enabled)
            put("previousVersionJson", s.previousVersionJson ?: JSONObject.NULL)
            put("testsPassed", s.testsPassed)
            put("updatedAt", s.updatedAt)
        }

        fun skillFromJson(o: JSONObject) = SkillEntity(
            name = o.getString("name"),
            version = o.getString("version"),
            description = o.getString("description"),
            descriptionAr = o.optString("descriptionAr", o.getString("description")),
            kind = o.getString("kind"),
            permissionsJson = o.optString("permissionsJson", "[]"),
            inputSchemaJson = o.optString("inputSchemaJson", "{}"),
            templateBody = o.optString("templateBody", ""),
            promptGuide = o.optString("promptGuide", ""),
            enabled = o.optBoolean("enabled", true),
            previousVersionJson = if (o.isNull("previousVersionJson")) null else o.optString("previousVersionJson"),
            testsPassed = o.optBoolean("testsPassed", true),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
        )

        fun ruleToJson(r: RuleEntity) = JSONObject().apply {
            put("id", r.id)
            put("name", r.name)
            put("triggerPattern", r.triggerPattern)
            put("normalizedTrigger", r.normalizedTrigger)
            put("actionType", r.actionType)
            put("actionPayload", r.actionPayload)
            put("priority", r.priority)
            put("enabled", r.enabled)
            put("source", r.source)
            put("createdAt", r.createdAt)
        }

        fun ruleFromJson(o: JSONObject) = RuleEntity(
            id = o.optLong("id", 0),
            name = o.getString("name"),
            triggerPattern = o.getString("triggerPattern"),
            normalizedTrigger = o.getString("normalizedTrigger"),
            actionType = o.getString("actionType"),
            actionPayload = o.getString("actionPayload"),
            priority = o.optInt("priority", 10),
            enabled = o.optBoolean("enabled", true),
            source = o.optString("source", "user"),
            createdAt = o.optLong("createdAt", System.currentTimeMillis())
        )

        fun knowledgeToJson(k: KnowledgeEntity) = JSONObject().apply {
            put("id", k.id)
            put("title", k.title)
            put("content", k.content)
            put("tags", k.tags)
            put("source", k.source)
            put("createdAt", k.createdAt)
        }

        fun knowledgeFromJson(o: JSONObject) = KnowledgeEntity(
            id = o.optLong("id", 0),
            title = o.getString("title"),
            content = o.getString("content"),
            tags = o.optString("tags", ""),
            source = o.optString("source", "user"),
            createdAt = o.optLong("createdAt", System.currentTimeMillis())
        )

        fun exampleToJson(e: ExampleEntity) = JSONObject().apply {
            put("id", e.id)
            put("utterance", e.utterance)
            put("normalizedUtterance", e.normalizedUtterance)
            put("skillName", e.skillName)
            put("paramsJson", e.paramsJson)
            put("source", e.source)
            put("createdAt", e.createdAt)
        }

        fun exampleFromJson(o: JSONObject) = ExampleEntity(
            id = o.optLong("id", 0),
            utterance = o.getString("utterance"),
            normalizedUtterance = o.getString("normalizedUtterance"),
            skillName = o.getString("skillName"),
            paramsJson = o.optString("paramsJson", "{}"),
            source = o.optString("source", "user"),
            createdAt = o.optLong("createdAt", System.currentTimeMillis())
        )

        fun dialectToJson(d: DialectEntity) = JSONObject().apply {
            put("id", d.id)
            put("darijaTerm", d.darijaTerm)
            put("msaEquivalent", d.msaEquivalent)
            put("enabled", d.enabled)
            put("source", d.source)
            put("createdAt", d.createdAt)
        }

        fun dialectFromJson(o: JSONObject) = DialectEntity(
            id = o.optLong("id", 0),
            darijaTerm = o.getString("darijaTerm"),
            msaEquivalent = o.getString("msaEquivalent"),
            enabled = o.optBoolean("enabled", true),
            source = o.optString("source", "user"),
            createdAt = o.optLong("createdAt", System.currentTimeMillis())
        )
    }
}
