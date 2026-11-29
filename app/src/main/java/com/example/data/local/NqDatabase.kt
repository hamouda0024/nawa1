package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SkillEntity::class,
        RuleEntity::class,
        KnowledgeEntity::class,
        ExampleEntity::class,
        DocumentEntity::class,
        ChunkEntity::class,
        DialectEntity::class,
        PendingApprovalEntity::class,
        AuditLogEntity::class,
        MetricEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class NqDatabase : RoomDatabase() {
    abstract fun skillDao(): SkillDao
    abstract fun ruleDao(): RuleDao
    abstract fun knowledgeDao(): KnowledgeDao
    abstract fun exampleDao(): ExampleDao
    abstract fun documentDao(): DocumentDao
    abstract fun dialectDao(): DialectDao
    abstract fun approvalDao(): ApprovalDao
    abstract fun auditDao(): AuditDao
    abstract fun metricDao(): MetricDao

    companion object {
        @Volatile
        private var INSTANCE: NqDatabase? = null

        fun getInstance(context: Context): NqDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NqDatabase::class.java,
                    "nq_agent.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        fun createInMemory(context: Context): NqDatabase {
            return Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                NqDatabase::class.java
            ).allowMainThreadQueries().build()
        }
    }
}
