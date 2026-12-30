package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "action_logs")
data class ActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val source: String,
    val commandText: String,
    val actionId: String,
    val status: String,
    val detail: String,
    val verifiedValue: String? = null,
    val isSampleAi: Boolean = false
)

@Entity(tableName = "conversation_sessions")
data class ConversationSessionEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val toolId: String = "general",
    val modelId: String = "Gemini Auto",
    val isPinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "conversation_messages")
data class ConversationMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long = 0L,
    val subject: String = "General",
    val timestamp: Long = System.currentTimeMillis(),
    val role: String, // "user" | "assistant" | "system"
    val content: String,
    val languageCode: String = "en",
    val providerName: String = "Gemini",
    val modelName: String = "",
    val hasImageAttachment: Boolean = false,
    val attachmentLabel: String = "",
    val isError: Boolean = false
)

@Entity(tableName = "assistant_memories")
data class JarvisMemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val category: String = "fact", // "profile" | "preference" | "project" | "goal" | "fact"
    val content: String,
    val sourceSessionId: Long = 0L,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "coding_projects")
data class CodingProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "project_files")
data class ProjectFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val projectId: Long,
    val fileName: String,
    val languageId: String,
    val content: String,
    val previousContent: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "usage_sessions")
data class UsageSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val startedAtMs: Long,
    val durationMs: Long,
    val requestCount: Int,
    val subject: String = "General"
)

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val message: String = "",
    val triggerAtMs: Long,
    val sessionId: Long = 0L,
    val isCompleted: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val content: String,
    val isPinned: Boolean = false,
    val isChecklistDone: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val createdAtMs: Long = System.currentTimeMillis()
)

@Dao
interface ActionLogDao {
    @Query("SELECT * FROM action_logs ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecentActions(limit: Int = 50): Flow<List<ActionLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: ActionLogEntity)

    @Query("DELETE FROM action_logs")
    suspend fun clearAll()
}

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversation_sessions ORDER BY isPinned DESC, updatedAt DESC")
    fun observeSessions(): Flow<List<ConversationSessionEntity>>

    @Query("SELECT * FROM conversation_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: Long): ConversationSessionEntity?

    @Query("SELECT * FROM conversation_sessions ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getMostRecentSession(): ConversationSessionEntity?

    @Query("SELECT * FROM conversation_sessions ORDER BY updatedAt DESC LIMIT :limit")
    suspend fun getRecentSessionsSnapshot(limit: Int = 10): List<ConversationSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: ConversationSessionEntity)

    @Query("UPDATE conversation_sessions SET title = :title, updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun renameSession(sessionId: Long, title: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE conversation_sessions SET title = :title, modelId = :modelId, updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun updateTitleAndTouch(
        sessionId: Long,
        title: String,
        modelId: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE conversation_sessions SET isPinned = :pinned WHERE id = :sessionId")
    suspend fun setSessionPinned(sessionId: Long, pinned: Boolean)

    @Query("UPDATE conversation_sessions SET updatedAt = :updatedAt, modelId = :modelId WHERE id = :sessionId")
    suspend fun touchSession(sessionId: Long, modelId: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM conversation_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)

    @Query("SELECT * FROM conversation_messages ORDER BY timestamp ASC, id ASC")
    fun observeAll(): Flow<List<ConversationMessageEntity>>

    @Query("SELECT * FROM conversation_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC, id ASC")
    fun observeMessagesForSession(sessionId: Long): Flow<List<ConversationMessageEntity>>

    @Query("SELECT * FROM conversation_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC, id ASC")
    suspend fun getMessagesSnapshot(sessionId: Long): List<ConversationMessageEntity>

    @Query("SELECT * FROM conversation_messages WHERE isError = 0 ORDER BY timestamp DESC, id DESC LIMIT :limit")
    suspend fun getRecentMessagesAcrossAllSessions(limit: Int = 80): List<ConversationMessageEntity>

    @Query("SELECT * FROM conversation_messages WHERE content LIKE '%' || :query || '%' ORDER BY timestamp DESC LIMIT 50")
    fun searchMessages(query: String): Flow<List<ConversationMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(msg: ConversationMessageEntity): Long

    @Query("UPDATE conversation_messages SET content = :content WHERE id = :id")
    suspend fun updateMessageContent(id: Long, content: String)

    @Query("DELETE FROM conversation_messages WHERE id = :id")
    suspend fun deleteMessageById(id: Long)

    @Query("DELETE FROM conversation_messages WHERE sessionId = :sessionId AND timestamp > :afterTimestamp")
    suspend fun deleteMessagesAfter(sessionId: Long, afterTimestamp: Long)

    @Query("DELETE FROM conversation_messages WHERE sessionId = :sessionId")
    suspend fun deleteMessagesForSession(sessionId: Long)

    @Query("DELETE FROM conversation_messages")
    suspend fun clearAllMessages()

    @Query("DELETE FROM conversation_sessions")
    suspend fun clearAllSessions()
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM assistant_memories ORDER BY updatedAtMs DESC, id DESC")
    fun observeMemories(): Flow<List<JarvisMemoryEntity>>

    @Query("SELECT * FROM assistant_memories ORDER BY updatedAtMs DESC, id DESC LIMIT :limit")
    suspend fun getMemoriesSnapshot(limit: Int = 120): List<JarvisMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(memory: JarvisMemoryEntity): Long

    @Query("UPDATE assistant_memories SET content = :content, category = :category, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun updateMemory(id: Long, content: String, category: String, updatedAtMs: Long = System.currentTimeMillis())

    @Query("DELETE FROM assistant_memories WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM assistant_memories")
    suspend fun clearAll()
}

@Dao
interface CodingProjectDao {
    @Query("SELECT * FROM coding_projects ORDER BY updatedAt DESC")
    fun observeProjects(): Flow<List<CodingProjectEntity>>

    @Query("SELECT * FROM project_files WHERE projectId = :projectId ORDER BY fileName ASC")
    fun observeFiles(projectId: Long): Flow<List<ProjectFileEntity>>

    @Query("SELECT * FROM project_files WHERE projectId = :projectId ORDER BY fileName ASC")
    suspend fun getFilesSnapshot(projectId: Long): List<ProjectFileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: CodingProjectEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFile(file: ProjectFileEntity): Long

    @Query("DELETE FROM project_files WHERE id = :fileId")
    suspend fun deleteFile(fileId: Long)

    @Query("DELETE FROM coding_projects WHERE id = :projectId")
    suspend fun deleteProject(projectId: Long)

    @Query("DELETE FROM project_files WHERE projectId = :projectId")
    suspend fun deleteProjectFiles(projectId: Long)
}

@Dao
interface UsageSessionDao {
    @Query("SELECT * FROM usage_sessions ORDER BY startedAtMs ASC")
    fun observeAll(): Flow<List<UsageSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: UsageSessionEntity): Long

    @Query("DELETE FROM usage_sessions")
    suspend fun clearAll()
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY isCompleted ASC, triggerAtMs ASC")
    fun observeReminders(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE isCompleted = 0 ORDER BY triggerAtMs ASC")
    fun observePendingReminders(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE isCompleted = 0 ORDER BY triggerAtMs ASC")
    suspend fun getPendingRemindersSnapshot(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(reminder: ReminderEntity): Long

    @Query("UPDATE reminders SET isCompleted = 1 WHERE id = :id")
    suspend fun markCompleted(id: Long)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM reminders")
    suspend fun clearAll()
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY isPinned DESC, updatedAtMs DESC")
    fun observeNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%' ORDER BY isPinned DESC, updatedAtMs DESC")
    fun searchNotes(query: String): Flow<List<NoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: NoteEntity): Long

    @Query("UPDATE notes SET isPinned = :pinned, updatedAtMs = :now WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE notes SET isChecklistDone = :done, updatedAtMs = :now WHERE id = :id")
    suspend fun setChecklistDone(id: Long, done: Boolean, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM notes")
    suspend fun clearAll()
}

@Database(
    entities = [
        ActionLogEntity::class,
        ConversationSessionEntity::class,
        ConversationMessageEntity::class,
        JarvisMemoryEntity::class,
        CodingProjectEntity::class,
        ProjectFileEntity::class,
        UsageSessionEntity::class,
        ReminderEntity::class,
        NoteEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class JarvisDatabase : RoomDatabase() {
    abstract fun actionLogDao(): ActionLogDao
    abstract fun conversationDao(): ConversationDao
    abstract fun memoryDao(): MemoryDao
    abstract fun codingProjectDao(): CodingProjectDao
    abstract fun usageSessionDao(): UsageSessionDao
    abstract fun reminderDao(): ReminderDao
    abstract fun noteDao(): NoteDao

    companion object {
        @Volatile
        private var INSTANCE: JarvisDatabase? = null

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `assistant_memories` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `category` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `sourceSessionId` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `notes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `isPinned` INTEGER NOT NULL,
                        `isChecklistDone` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): JarvisDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    JarvisDatabase::class.java,
                    "jarvis_control.db"
                )
                    .addMigrations(MIGRATION_5_6, MIGRATION_6_7)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

class ActionLogRepository(private val dao: ActionLogDao) {
    val recentActions: Flow<List<ActionLogEntity>> = dao.observeRecentActions(50)

    suspend fun record(log: ActionLogEntity) {
        dao.insert(log)
    }

    suspend fun clear() {
        dao.clearAll()
    }
}
