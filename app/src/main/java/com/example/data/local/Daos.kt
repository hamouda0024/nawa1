package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SkillDao {
    @Query("SELECT * FROM skills ORDER BY name ASC")
    fun observeAll(): Flow<List<SkillEntity>>

    @Query("SELECT * FROM skills ORDER BY name ASC")
    suspend fun getAll(): List<SkillEntity>

    @Query("SELECT * FROM skills WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): SkillEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(skill: SkillEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(skills: List<SkillEntity>)

    @Query("DELETE FROM skills WHERE name = :name")
    suspend fun deleteByName(name: String)

    @Query("DELETE FROM skills")
    suspend fun clearAll()
}

@Dao
interface RuleDao {
    @Query("SELECT * FROM rules ORDER BY priority ASC, id DESC")
    fun observeAll(): Flow<List<RuleEntity>>

    @Query("SELECT * FROM rules WHERE enabled = 1 ORDER BY priority ASC, id ASC")
    suspend fun getEnabled(): List<RuleEntity>

    @Query("SELECT * FROM rules ORDER BY priority ASC, id DESC")
    suspend fun getAll(): List<RuleEntity>

    @Query("SELECT * FROM rules WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): RuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: RuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: RuleEntity)

    @Update
    suspend fun update(rule: RuleEntity)

    @Query("DELETE FROM rules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM rules")
    suspend fun clearAll()
}

@Dao
interface KnowledgeDao {
    @Query("SELECT * FROM knowledge ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<KnowledgeEntity>>

    @Query("SELECT * FROM knowledge ORDER BY createdAt DESC")
    suspend fun getAll(): List<KnowledgeEntity>

    @Query("SELECT * FROM knowledge WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): KnowledgeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: KnowledgeEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: KnowledgeEntity)

    @Query("DELETE FROM knowledge WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM knowledge")
    suspend fun clearAll()
}

@Dao
interface ExampleDao {
    @Query("SELECT * FROM examples ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ExampleEntity>>

    @Query("SELECT * FROM examples ORDER BY createdAt DESC")
    suspend fun getAll(): List<ExampleEntity>

    @Query("SELECT * FROM examples WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ExampleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(example: ExampleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(example: ExampleEntity)

    @Query("DELETE FROM examples WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM examples")
    suspend fun clearAll()
}

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents ORDER BY createdAt DESC")
    suspend fun getAll(): List<DocumentEntity>

    @Query("SELECT * FROM documents WHERE fileHash = :hash LIMIT 1")
    suspend fun getByHash(hash: String): DocumentEntity?

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(doc: DocumentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChunks(chunks: List<ChunkEntity>)

    @Query("SELECT * FROM chunks WHERE documentId = :docId ORDER BY chunkIndex ASC")
    suspend fun getChunksForDocument(docId: Long): List<ChunkEntity>

    @Query("SELECT * FROM chunks")
    suspend fun getAllChunks(): List<ChunkEntity>

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteDocument(id: Long)

    @Query("DELETE FROM documents")
    suspend fun clearAll()
}

@Dao
interface DialectDao {
    @Query("SELECT * FROM dialect_map ORDER BY darijaTerm ASC")
    fun observeAll(): Flow<List<DialectEntity>>

    @Query("SELECT * FROM dialect_map WHERE enabled = 1")
    suspend fun getEnabled(): List<DialectEntity>

    @Query("SELECT * FROM dialect_map ORDER BY darijaTerm ASC")
    suspend fun getAll(): List<DialectEntity>

    @Query("SELECT * FROM dialect_map WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DialectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: DialectEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(entries: List<DialectEntity>)

    @Query("DELETE FROM dialect_map WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM dialect_map")
    suspend fun clearAll()
}

@Dao
interface ApprovalDao {
    @Query("SELECT * FROM pending_approvals WHERE status = 'PENDING' ORDER BY createdAt DESC")
    fun observePending(): Flow<List<PendingApprovalEntity>>

    @Query("SELECT * FROM pending_approvals ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PendingApprovalEntity>>

    @Query("SELECT * FROM pending_approvals WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PendingApprovalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: PendingApprovalEntity): Long

    @Update
    suspend fun update(item: PendingApprovalEntity)

    @Query("DELETE FROM pending_approvals")
    suspend fun clearAll()
}

@Dao
interface AuditDao {
    @Query("SELECT * FROM audit_log ORDER BY timestamp DESC, id DESC")
    fun observeAll(): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_log ORDER BY timestamp DESC, id DESC")
    suspend fun getAll(): List<AuditLogEntity>

    @Query("SELECT * FROM audit_log WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AuditLogEntity?

    @Insert
    suspend fun insert(entry: AuditLogEntity): Long

    @Update
    suspend fun update(entry: AuditLogEntity)

    @Query("DELETE FROM audit_log")
    suspend fun clearAll()
}

@Dao
interface MetricDao {
    @Query("SELECT * FROM execution_metrics ORDER BY timestamp DESC LIMIT 50")
    fun observeRecent(): Flow<List<MetricEntity>>

    @Query("SELECT * FROM execution_metrics ORDER BY timestamp DESC LIMIT 50")
    suspend fun getRecent(): List<MetricEntity>

    @Insert
    suspend fun insert(metric: MetricEntity)

    @Query("DELETE FROM execution_metrics")
    suspend fun clearAll()
}
