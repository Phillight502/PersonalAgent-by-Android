package org.example.personalagent.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import org.example.personalagent.data.local.dao.AuditLogDao
import org.example.personalagent.data.local.dao.EntryDao
import org.example.personalagent.data.local.dao.MemoryDao
import org.example.personalagent.data.local.dao.MessageDao
import org.example.personalagent.data.local.dao.ProviderProfileDao
import org.example.personalagent.data.local.dao.RejectedFingerprintDao
import org.example.personalagent.data.local.entity.AuditLogEntity
import org.example.personalagent.data.local.entity.EntryEntity
import org.example.personalagent.data.local.entity.MemoryEntity
import org.example.personalagent.data.local.entity.MessageEntity
import org.example.personalagent.data.local.entity.ProviderProfileEntity
import org.example.personalagent.data.local.entity.RejectedFingerprintEntity

@Database(
    entities = [
        EntryEntity::class,
        MessageEntity::class,
        MemoryEntity::class,
        AuditLogEntity::class,
        RejectedFingerprintEntity::class,
        ProviderProfileEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class PersonalAgentDatabase : RoomDatabase() {
    abstract fun entryDao(): EntryDao
    abstract fun messageDao(): MessageDao
    abstract fun memoryDao(): MemoryDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun rejectedFingerprintDao(): RejectedFingerprintDao
    abstract fun providerProfileDao(): ProviderProfileDao

    companion object {
        private const val DATABASE_NAME = "personal-agent.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `provider_profiles` (" +
                        "`id` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`preset_key` TEXT, " +
                        "`base_url` TEXT NOT NULL, " +
                        "`api_key_cipher` TEXT NOT NULL, " +
                        "`text_model` TEXT NOT NULL, " +
                        "`image_model` TEXT, " +
                        "`is_current` INTEGER NOT NULL, " +
                        "`created_at` INTEGER NOT NULL, " +
                        "`updated_at` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE `messages` ADD COLUMN `trace` TEXT")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE `messages` ADD COLUMN `attachment_kind` TEXT")
                database.execSQL("ALTER TABLE `messages` ADD COLUMN `attachment_uri` TEXT")
                database.execSQL("ALTER TABLE `messages` ADD COLUMN `attachment_name` TEXT")
                database.execSQL("ALTER TABLE `messages` ADD COLUMN `attachment_digest` TEXT")
            }
        }

        fun build(context: Context): PersonalAgentDatabase =
            Room.databaseBuilder(context, PersonalAgentDatabase::class.java, DATABASE_NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
    }
}