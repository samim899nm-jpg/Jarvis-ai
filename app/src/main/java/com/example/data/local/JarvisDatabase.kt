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

@Dao
interface ActionLogDao {
    @Query("SELECT * FROM action_logs ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecentActions(limit: Int = 50): Flow<List<ActionLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: ActionLogEntity)

    @Query("DELETE FROM action_logs")
    suspend fun clearAll()
}

@Database(entities = [ActionLogEntity::class], version = 1, exportSchema = false)
abstract class JarvisDatabase : RoomDatabase() {
    abstract fun actionLogDao(): ActionLogDao

    companion object {
        @Volatile
        private var INSTANCE: JarvisDatabase? = null

        fun getInstance(context: Context): JarvisDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    JarvisDatabase::class.java,
                    "jarvis_control.db"
                ).build().also { INSTANCE = it }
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
