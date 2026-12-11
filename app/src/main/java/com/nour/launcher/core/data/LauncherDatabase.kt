package com.nour.launcher.core.data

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

object WorkspaceContainer {
    const val HOME = -100
    const val DOCK = -101
    const val PRE_HOME_00 = -102
    const val HOME_WIDGET = -103
    const val FAVORITES = -104
}

@Entity(tableName = "workspace_items")
data class WorkspaceItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // APP | WIDGET | BUILTIN_DATA_CYCLE
    val container: Int,
    val pageIndex: Int, // For PRE_HOME_00 acts as sortOrder
    val cellX: Int,
    val cellY: Int,
    val spanX: Int = 1,
    val spanY: Int = 1,
    val componentKey: String? = null,
    val appWidgetId: Int? = null,
    val heightDp: Int = 180,
    val dockGroupId: Long? = null
)

const val DOCK_GROUP_ITEM = "DOCK_GROUP"
internal const val RAM_WIDGET_KEY = "builtin:nour-ram-widget"

@Entity(tableName = "app_category_overrides")
data class AppCategoryOverrideEntity(
    @PrimaryKey val componentKey: String,
    val categoryName: String,
    val launchCount: Int = 0,
    val lastLaunchedMillis: Long = 0L
)

@Dao
interface WorkspaceDao {
    @Query("SELECT * FROM workspace_items WHERE container = :container ORDER BY pageIndex ASC, cellY ASC, cellX ASC")
    fun observeByContainer(container: Int): Flow<List<WorkspaceItemEntity>>

    @Query("SELECT * FROM workspace_items WHERE container = :container ORDER BY pageIndex ASC, cellY ASC, cellX ASC")
    suspend fun listByContainer(container: Int): List<WorkspaceItemEntity>

    @Query("DELETE FROM workspace_items WHERE container = :container AND componentKey = :key")
    suspend fun deleteEntryByKey(container: Int, key: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: WorkspaceItemEntity): Long

    @Insert
    suspend fun insertAll(items: List<WorkspaceItemEntity>)

    @Query("UPDATE workspace_items SET cellX = :cellX, cellY = :cellY, pageIndex = :pageIndex WHERE id = :id")
    suspend fun moveItem(id: Long, pageIndex: Int, cellX: Int, cellY: Int)

    @Query("UPDATE workspace_items SET pageIndex = :pageIndex, cellX = :cellX, cellY = :cellY WHERE id = :id AND type = 'WIDGET'")
    suspend fun moveWidget(id: Long, pageIndex: Int, cellX: Int, cellY: Int): Int

    @Query("UPDATE workspace_items SET spanX = :widthPercent, heightDp = :heightDp WHERE id = :id AND type = 'WIDGET'")
    suspend fun resizeWidget(id: Long, widthPercent: Int, heightDp: Int)

    @Query("DELETE FROM workspace_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM workspace_items WHERE container = :container AND componentKey = :key AND id != :excludedId)")
    suspend fun containsApp(container: Int, key: String, excludedId: Long): Boolean

    @Query("SELECT MAX(pageIndex) FROM workspace_items WHERE container = :container")
    suspend fun lastPosition(container: Int): Int?

    @Query("SELECT COUNT(*) FROM workspace_items WHERE container = :container")
    suspend fun countInContainer(container: Int): Int
}

@Dao
interface AppCategoryDao {
    @Query("SELECT * FROM app_category_overrides")
    fun observeAll(): Flow<List<AppCategoryOverrideEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AppCategoryOverrideEntity)
}

@Database(
    entities = [WorkspaceItemEntity::class, AppCategoryOverrideEntity::class],
    version = 2,
    exportSchema = false
)
abstract class LauncherDatabase : RoomDatabase() {
    abstract fun workspaceDao(): WorkspaceDao
    abstract fun appCategoryDao(): AppCategoryDao

    companion object {
        @Volatile private var INSTANCE: LauncherDatabase? = null
        private val dockGroupMigration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE workspace_items ADD COLUMN dockGroupId INTEGER DEFAULT NULL")
            }
        }

        fun getInstance(context: Context): LauncherDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LauncherDatabase::class.java,
                    "nour_launcher.db"
                ).addMigrations(dockGroupMigration).build().also { INSTANCE = it }
            }
    }
}
