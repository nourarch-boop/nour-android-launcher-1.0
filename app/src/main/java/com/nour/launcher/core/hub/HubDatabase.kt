package com.nour.launcher.core.hub

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * Nour Hub keeps its own database (nour_hub.db), separate from the workspace layout,
 * so the Hub can be cleared or excluded from backups without touching Home.
 */

/** Conversation keys for threads read straight from the phone's SMS and call log. */
const val HUB_SMS_PREFIX = "sms|"
const val HUB_CALL_PREFIX = "call|"

/** How long the Hub keeps messages, calls and notifications. */
const val HUB_RETENTION_MS = 30L * 24 * 60 * 60 * 1000

/**
 * One thread in the Hub: a chat, an SMS thread, a caller's call history,
 * an email sender, or a single app notification.
 */
@Entity(tableName = "hub_conversations", indices = [Index("lastTimestamp"), Index("packageName")])
data class HubConversationEntity(
    @PrimaryKey val conversationKey: String,
    val packageName: String,
    val userId: Int,
    val title: String,
    val lastText: String,
    val lastSender: String?,
    val lastTimestamp: Long,
    val unreadCount: Int = 0,
    val isGroup: Boolean = false,
    val isMessaging: Boolean = false,
    val category: String? = null,
    /** Hidden from the list until a new message arrives. */
    val archived: Boolean = false,
    /** Hidden from the list until this time (epoch ms). */
    val snoozedUntil: Long = 0L,
    /** Shown under the Priority filter and pinned above others. */
    val priority: Boolean = false,
    /** Messages and calls up to this time (epoch ms) were read in the Hub. */
    @ColumnInfo(defaultValue = "0") val readUpTo: Long = 0L,
    /** Phone number for SMS and call threads. */
    val address: String? = null
) {
    val isSms: Boolean get() = conversationKey.startsWith(HUB_SMS_PREFIX)
    val isCall: Boolean get() = conversationKey.startsWith(HUB_CALL_PREFIX)
}

/** One message or notification update inside a thread. */
@Entity(
    tableName = "hub_messages",
    indices = [Index(value = ["dedupeKey"], unique = true), Index(value = ["conversationKey", "timestamp"])]
)
data class HubMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationKey: String,
    val sender: String?,
    val text: String,
    val timestamp: Long,
    val outgoing: Boolean,
    val dedupeKey: String,
    /** File name of the attached photo or sticker in the Hub's media folder (see [HubMediaStore]). */
    val mediaPath: String? = null,
    /** [HUB_MEDIA_IMAGE] or [HUB_MEDIA_STICKER]. */
    val mediaKind: String? = null,
    val mediaWidth: Int = 0,
    val mediaHeight: Int = 0
) {
    val isSticker: Boolean get() = mediaKind == HUB_MEDIA_STICKER
}

/** Unread total per app, for the source rail. */
data class HubSourceCount(
    val packageName: String,
    val userId: Int,
    val unread: Int,
    val latest: Long
)

@Dao
interface HubDao {
    @Query(
        """SELECT * FROM hub_conversations
           WHERE archived = 0 AND snoozedUntil <= :now
           ORDER BY priority DESC, lastTimestamp DESC LIMIT 500"""
    )
    fun observeConversations(now: Long): Flow<List<HubConversationEntity>>

    @Query(
        """SELECT * FROM hub_conversations
           WHERE archived = 0 AND snoozedUntil <= :now AND (
               title LIKE '%' || :query || '%' OR lastText LIKE '%' || :query || '%' OR
               conversationKey IN (SELECT conversationKey FROM hub_messages WHERE text LIKE '%' || :query || '%'
                                   OR sender LIKE '%' || :query || '%'))
           ORDER BY lastTimestamp DESC LIMIT 200"""
    )
    fun searchConversations(query: String, now: Long): Flow<List<HubConversationEntity>>

    @Query(
        """SELECT packageName, userId, SUM(unreadCount) AS unread, MAX(lastTimestamp) AS latest
           FROM hub_conversations WHERE archived = 0 AND snoozedUntil <= :now
           GROUP BY packageName, userId ORDER BY latest DESC"""
    )
    fun observeSources(now: Long): Flow<List<HubSourceCount>>

    @Query("SELECT COALESCE(SUM(unreadCount), 0) FROM hub_conversations WHERE archived = 0 AND snoozedUntil <= :now")
    fun observeUnreadTotal(now: Long): Flow<Int>

    @Query("SELECT * FROM hub_conversations WHERE conversationKey = :key")
    fun observeConversation(key: String): Flow<HubConversationEntity?>

    @Query("SELECT * FROM hub_conversations WHERE conversationKey = :key")
    suspend fun conversation(key: String): HubConversationEntity?

    @Query("SELECT * FROM hub_messages WHERE conversationKey = :key ORDER BY timestamp ASC, id ASC")
    fun observeMessages(key: String): Flow<List<HubMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMessage(message: HubMessageEntity): Long

    /** Apps often post "📷 Photo" first and add the picture in a later update of the same message. */
    @Query(
        """UPDATE hub_messages SET mediaPath = :path, mediaKind = :kind, mediaWidth = :width, mediaHeight = :height
           WHERE dedupeKey = :dedupeKey AND mediaPath IS NULL"""
    )
    suspend fun attachMedia(dedupeKey: String, path: String, kind: String, width: Int, height: Int)

    @Query("SELECT mediaPath FROM hub_messages WHERE mediaPath IS NOT NULL")
    suspend fun mediaPaths(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(conversation: HubConversationEntity)

    @Query(
        """SELECT COUNT(*) FROM hub_messages WHERE conversationKey = :key AND outgoing = 1
           AND text = :text AND timestamp >= :since"""
    )
    suspend fun countRecentOutgoing(key: String, text: String, since: Long): Int

    /** Removes the Hub's own copy of a text it sent, once the phone's SMS store has the real one. */
    @Query(
        """DELETE FROM hub_messages WHERE conversationKey = :key AND outgoing = 1
           AND text = :text AND timestamp >= :since AND dedupeKey LIKE 'local|%'"""
    )
    suspend fun deleteLocalEcho(key: String, text: String, since: Long)

    @Query("UPDATE hub_conversations SET unreadCount = 0, readUpTo = :now WHERE conversationKey = :key")
    suspend fun markRead(key: String, now: Long)

    @Query("UPDATE hub_conversations SET unreadCount = CASE WHEN unreadCount = 0 THEN 1 ELSE unreadCount END WHERE conversationKey = :key")
    suspend fun markUnread(key: String)

    @Query("UPDATE hub_conversations SET archived = 1, unreadCount = 0 WHERE conversationKey = :key")
    suspend fun archive(key: String)

    @Query("UPDATE hub_conversations SET snoozedUntil = :until WHERE conversationKey = :key")
    suspend fun snooze(key: String, until: Long)

    @Query("UPDATE hub_conversations SET priority = :priority WHERE conversationKey = :key")
    suspend fun setPriority(key: String, priority: Boolean)

    @Query("DELETE FROM hub_messages WHERE conversationKey = :key")
    suspend fun deleteMessages(key: String)

    @Query("DELETE FROM hub_conversations WHERE conversationKey = :key")
    suspend fun deleteConversation(key: String)

    @Query("DELETE FROM hub_messages WHERE timestamp < :before")
    suspend fun pruneMessages(before: Long)

    @Query(
        """DELETE FROM hub_conversations WHERE priority = 0 AND lastTimestamp < :before
           AND conversationKey NOT IN (SELECT DISTINCT conversationKey FROM hub_messages)"""
    )
    suspend fun pruneConversations(before: Long)
}

@Database(
    entities = [HubConversationEntity::class, HubMessageEntity::class],
    version = 3,
    exportSchema = false
)
abstract class HubDatabase : RoomDatabase() {
    abstract fun hubDao(): HubDao

    companion object {
        const val FILE_NAME = "nour_hub.db"

        /** v2: SMS and call threads (read marker and phone number). Keeps existing Hub history. */
        private val addTelephonyColumns = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE hub_conversations ADD COLUMN readUpTo INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE hub_conversations ADD COLUMN address TEXT")
            }
        }

        /** v3: photos and stickers attached to messages. */
        private val addMediaColumns = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE hub_messages ADD COLUMN mediaPath TEXT")
                db.execSQL("ALTER TABLE hub_messages ADD COLUMN mediaKind TEXT")
                db.execSQL("ALTER TABLE hub_messages ADD COLUMN mediaWidth INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE hub_messages ADD COLUMN mediaHeight INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun create(context: Context): HubDatabase =
            Room.databaseBuilder(context.applicationContext, HubDatabase::class.java, FILE_NAME)
                .addMigrations(addTelephonyColumns, addMediaColumns)
                .fallbackToDestructiveMigration()
                .build()
    }
}
