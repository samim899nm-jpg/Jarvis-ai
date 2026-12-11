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

@Entity(tableName = "conversation_messages")
data class ConversationMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val role: String, // "user" | "assistant" | "system"
    val content: String,
    val languageCode: String = "en",
    val providerName: String = "Local",
    val modelName: String = "",
    val hasImageAttachment: Boolean = false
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
    @Query("SELECT * FROM conversation_messages ORDER BY timestamp ASC")
    fun observeAll(): Flow<List<ConversationMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(msg: ConversationMessageEntity): Long

    @Query("DELETE FROM conversation_messages")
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

@Database(
    entities = [
        ActionLogEntity::class,
        ConversationMessageEntity::class,
        CodingProjectEntity::class,
        ProjectFileEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class JarvisDatabase : RoomDatabase() {
    abstract fun actionLogDao(): ActionLogDao
    abstract fun conversationDao(): ConversationDao
    abstract fun codingProjectDao(): CodingProjectDao

    companion object {
        @Volatile
        private var INSTANCE: JarvisDatabase? = null

        fun getInstance(context: Context): JarvisDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    JarvisDatabase::class.java,
                    "jarvis_control.db"
                )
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
