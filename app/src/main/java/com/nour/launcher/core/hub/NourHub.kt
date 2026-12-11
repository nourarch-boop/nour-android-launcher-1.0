package com.nour.launcher.core.hub

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.UserHandle
import android.os.UserManager
import android.util.Log
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.nour.launcher.core.system.LauncherNotificationListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

/**
 * What the Hub can still do with a conversation's latest notification.
 * Pending intents stay usable after the notification leaves the status bar,
 * so replies keep working until the launcher process is restarted.
 */
data class HubLiveEntry(
    val notificationKey: String,
    val packageName: String,
    val user: UserHandle,
    val contentIntent: PendingIntent?,
    val replyAction: Notification.Action?,
    val actions: List<Notification.Action>,
    val markReadAction: Notification.Action?,
    val clearable: Boolean,
    val avatar: Icon?,
    val active: Boolean
)

sealed interface HubSendResult {
    data object Sent : HubSendResult
    data object NoReply : HubSendResult
    data object Expired : HubSendResult
}

/**
 * Nour Hub: one inbox for every app's notifications.
 * Records each notification into threads, keeps reply and action buttons alive,
 * and runs them on the user's behalf from inside the launcher.
 */
class NourHub private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val database = HubDatabase.create(appContext)
    val dao: HubDao = database.hubDao()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Mutex()
    private val keyToConversation = ConcurrentHashMap<String, String>()

    private val _live = MutableStateFlow<Map<String, HubLiveEntry>>(emptyMap())
    val live: StateFlow<Map<String, HubLiveEntry>> = _live.asStateFlow()

    /** The phone's own texts and call log. */
    val telephony = HubTelephony(appContext, database, dao, writeLock, scope)

    /** Photos and stickers kept from notifications. */
    val media = HubMediaStore(appContext)

    init {
        scope.launch {
            writeLock.withLock {
                val cutoff = System.currentTimeMillis() - HUB_RETENTION_MS
                dao.pruneMessages(cutoff)
                dao.pruneConversations(cutoff)
                media.sweep(dao.mediaPaths().toSet())
            }
        }
        telephony.start()
    }

    // ---- Recording (called by LauncherNotificationListener) ----

    fun onPosted(sbn: StatusBarNotification) {
        // Runs on the listener's main thread: an odd notification from any app must never crash the launcher.
        val extracted = try {
            if (!shouldRecord(sbn)) return
            extract(sbn)?.also { rememberLive(it.conversationKey, sbn, active = true) } ?: return
        } catch (e: RuntimeException) {
            Log.w(TAG, "Skipped a notification from ${sbn.packageName}", e)
            return
        }
        scope.launch {
            // Copy pictures first, outside the lock: the app lends them only while its notification is showing.
            val saved = extracted.messages.mapNotNull { message ->
                message.media?.let { source -> media.save(message.dedupeKey, source)?.let { message.dedupeKey to it } }
            }.toMap()
            writeLock.withLock {
                runCatching { store(sbn, extracted, saved) }.onFailure { Log.w(TAG, "Couldn't save a Hub message", it) }
            }
        }
    }

    fun onSnapshot(active: List<StatusBarNotification>) {
        active.forEach(::onPosted)
    }

    fun onRemoved(sbn: StatusBarNotification, reason: Int) {
        val conversationKey = keyToConversation.remove(sbn.key) ?: return
        _live.update { map ->
            val entry = map[conversationKey]
            if (entry == null || entry.notificationKey != sbn.key) map
            else map + (conversationKey to entry.copy(active = false))
        }
        // Read or dismissed in the app or shade: keep the Hub in step, like BlackBerry Hub sync.
        if (reason in readReasons) {
            scope.launch { writeLock.withLock { dao.markRead(conversationKey, System.currentTimeMillis()) } }
        }
    }

    private fun shouldRecord(sbn: StatusBarNotification): Boolean {
        if (sbn.packageName == appContext.packageName) return false
        val n = sbn.notification ?: return false
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return false
        if (sbn.isOngoing || n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0) return false
        val extras = n.extras ?: return false
        if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return false
        if (extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0) > 0 ||
            extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        ) return false
        if (n.category in skippedCategories) return false
        // Missed calls come straight from the call log instead, with the caller's whole history.
        val missedCall = n.category == CATEGORY_MISSED_CALL || n.channelId?.contains("missed", ignoreCase = true) == true
        return !(missedCall && telephony.callsEnabled && sbn.packageName == telephony.dialerPackage)
    }

    private data class ExtractedMessage(
        val sender: String?,
        val text: String,
        val timestamp: Long,
        val outgoing: Boolean,
        val dedupeKey: String,
        val media: HubMediaSource? = null
    )

    private data class Extracted(
        val conversationKey: String,
        val title: String,
        val isGroup: Boolean,
        val isMessaging: Boolean,
        val category: String?,
        val messages: List<ExtractedMessage>
    )

    private fun extract(sbn: StatusBarNotification): Extracted? {
        val n = sbn.notification
        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val style = runCatching { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n) }.getOrNull()
        val conversationTitle = (style?.conversationTitle
            ?: extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE))?.toString()?.trim()
        val isMessaging = style != null || n.category == Notification.CATEGORY_MESSAGE || findReplyAction(n) != null
        val isGroup = style?.isGroupConversation == true

        val threadId = when {
            !n.shortcutId.isNullOrBlank() -> "s:${n.shortcutId}"
            isMessaging && !conversationTitle.isNullOrBlank() -> "c:${cleanTitle(conversationTitle)}"
            isMessaging && title.isNotBlank() -> "t:${cleanTitle(title)}"
            else -> "k:${sbn.tag.orEmpty()}#${sbn.id}"
        }
        val conversationKey = "${sbn.packageName}|${sbn.user.hashCode()}|$threadId"

        val messages = if (style != null && style.messages.isNotEmpty()) {
            val user = style.user
            style.messages.mapNotNull { message ->
                val text = message.text?.toString()?.trim().orEmpty()
                // Photos and stickers ride along as an image the app shares with the notification.
                val picture = message.dataUri?.takeIf { message.dataMimeType?.startsWith("image/") == true }
                if (text.isEmpty() && picture == null) return@mapNotNull null
                val person = message.person
                val outgoing = person == null ||
                    (user.key != null && person.key == user.key) ||
                    (user.name != null && person.name?.toString() == user.name.toString())
                val sender = if (outgoing) null else person?.name?.toString()
                val timestamp = message.timestamp.takeIf { it > 0 } ?: sbn.postTime
                val identity = text.ifEmpty { picture.toString() }
                ExtractedMessage(
                    sender, text, timestamp, outgoing,
                    "$conversationKey|m|$timestamp|${(sender.orEmpty() + '\u0000' + identity).hashCode()}|${text.length}",
                    picture?.let { HubMediaSource(uri = it) }
                )
            }
        } else {
            val body = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim()
                ?: extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n")?.trim()
                ?: ""
            val text = body.ifEmpty { title }
            if (text.isEmpty()) return null
            val sender = title.takeIf { it.isNotEmpty() && it != text }
            val timestamp = n.`when`.takeIf { it > 0 } ?: sbn.postTime
            listOf(
                ExtractedMessage(
                    sender, text, timestamp, outgoing = false,
                    dedupeKey = "$conversationKey|n|$timestamp|${(sender.orEmpty() + '\u0000' + text).hashCode()}|${text.length}",
                    media = bigPicture(extras)
                )
            )
        }
        if (messages.isEmpty()) return null

        val displayTitle = when {
            !conversationTitle.isNullOrBlank() -> cleanTitle(conversationTitle)
            title.isNotBlank() -> cleanTitle(title)
            else -> messages.lastOrNull { !it.outgoing }?.sender.orEmpty()
        }
        return Extracted(conversationKey, displayTitle, isGroup, isMessaging, n.category, messages)
    }

    private suspend fun store(sbn: StatusBarNotification, extracted: Extracted, saved: Map<String, HubSavedMedia>) {
        var messages = extracted.messages
        if (telephony.smsEnabled && sbn.packageName == telephony.smsPackage) {
            // Plain texts already come from the SMS store as full threads; keep only what isn't there (RCS chats).
            val smsThreads = mutableSetOf<Long>()
            messages = messages.filter { message ->
                val plainText = message.media == null && message.text.isNotBlank()
                val thread = if (plainText) telephony.findSmsThread(message.text, message.timestamp) else null
                if (thread != null) smsThreads += thread
                thread == null
            }
            smsThreads.firstOrNull()?.let { thread ->
                // Reading the SMS thread in the Hub clears this notification, and clearing it marks the thread read.
                val smsKey = "$HUB_SMS_PREFIX$thread"
                keyToConversation[sbn.key] = smsKey
                _live.update { map -> map[extracted.conversationKey]?.let { map + (smsKey to it) } ?: map }
                telephony.requestSync()
            }
            if (messages.isEmpty()) return
        }

        var newIncoming = 0
        var newest: ExtractedMessage? = null
        for (message in messages) {
            // Our own Hub replies are stored when sent; skip the app's echo of them.
            if (message.outgoing &&
                dao.countRecentOutgoing(extracted.conversationKey, message.text, message.timestamp - ECHO_WINDOW_MS) > 0
            ) continue
            val picture = saved[message.dedupeKey]
            val id = dao.insertMessage(
                HubMessageEntity(
                    conversationKey = extracted.conversationKey,
                    sender = message.sender,
                    text = message.text,
                    timestamp = message.timestamp,
                    outgoing = message.outgoing,
                    dedupeKey = message.dedupeKey,
                    mediaPath = picture?.name,
                    mediaKind = picture?.kind,
                    mediaWidth = picture?.width ?: 0,
                    mediaHeight = picture?.height ?: 0
                )
            )
            if (id != -1L) {
                if (!message.outgoing) newIncoming++
                if (newest == null || message.timestamp >= newest.timestamp) newest = message
            } else if (picture != null) {
                // Already saved, often as "📷 Photo" before the picture finished downloading.
                dao.attachMedia(message.dedupeKey, picture.name, picture.kind, picture.width, picture.height)
            }
        }

        val existing = dao.conversation(extracted.conversationKey)
        if (existing != null && newest == null) {
            if (existing.title != extracted.title && extracted.title.isNotBlank()) {
                dao.upsertConversation(existing.copy(title = extracted.title))
            }
            return
        }
        val latest = newest ?: messages.maxBy { it.timestamp }
        val isNewer = existing == null || latest.timestamp >= existing.lastTimestamp
        dao.upsertConversation(
            HubConversationEntity(
                conversationKey = extracted.conversationKey,
                packageName = sbn.packageName,
                userId = sbn.user.hashCode(),
                title = extracted.title.ifBlank { existing?.title.orEmpty() },
                lastText = if (isNewer) latest.text.ifEmpty { PICTURE_PREVIEW } else existing!!.lastText,
                lastSender = if (isNewer) latest.sender else existing!!.lastSender,
                lastTimestamp = if (isNewer) latest.timestamp else existing!!.lastTimestamp,
                unreadCount = (existing?.unreadCount ?: 0) + newIncoming,
                isGroup = extracted.isGroup,
                isMessaging = extracted.isMessaging,
                category = extracted.category,
                archived = if (newIncoming > 0) false else existing?.archived ?: false,
                snoozedUntil = existing?.snoozedUntil ?: 0L,
                priority = existing?.priority ?: false,
                readUpTo = existing?.readUpTo ?: 0L,
                address = existing?.address
            )
        )
    }

    private fun rememberLive(conversationKey: String, sbn: StatusBarNotification, active: Boolean) {
        val n = sbn.notification
        val reply = findReplyAction(n)
        val others = n.actions.orEmpty().filter { action ->
            action !== reply && action.actionIntent != null &&
                action.remoteInputs.isNullOrEmpty() && !action.isContextual
        }
        val markRead = others.firstOrNull { it.semanticAction == Notification.Action.SEMANTIC_ACTION_MARK_AS_READ }
            ?: others.firstOrNull { action ->
                val label = action.title?.toString()?.lowercase().orEmpty()
                "mark as read" in label || "mark read" in label
            }
        keyToConversation[sbn.key] = conversationKey
        _live.update { map ->
            val trimmed = if (map.size >= MAX_LIVE) map.entries.drop(map.size - MAX_LIVE + 1).associate { it.toPair() } else map
            (trimmed - conversationKey) + (conversationKey to HubLiveEntry(
                notificationKey = sbn.key,
                packageName = sbn.packageName,
                user = sbn.user,
                contentIntent = n.contentIntent,
                replyAction = reply ?: map[conversationKey]?.replyAction,
                actions = others,
                markReadAction = markRead,
                clearable = sbn.isClearable,
                avatar = n.getLargeIcon(),
                active = active
            ))
        }
    }

    // ---- User actions (called from the Hub screen) ----

    fun reply(conversationKey: String, text: String): HubSendResult {
        val message = text.trim()
        if (message.isEmpty()) return HubSendResult.NoReply
        val action = _live.value[conversationKey]?.replyAction ?: return HubSendResult.NoReply
        val inputs = action.remoteInputs ?: return HubSendResult.NoReply
        val fillIn = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        val results = Bundle()
        inputs.filter { it.allowFreeFormInput }.forEach { results.putCharSequence(it.resultKey, message) }
        RemoteInput.addResultsToIntent(inputs, fillIn, results)
        RemoteInput.setResultsSource(fillIn, RemoteInput.SOURCE_FREE_FORM_INPUT)
        val sent = sendPendingIntent(action.actionIntent, fillIn)
        if (!sent) {
            _live.update { map -> map[conversationKey]?.let { map + (conversationKey to it.copy(replyAction = null)) } ?: map }
            return HubSendResult.Expired
        }
        val now = System.currentTimeMillis()
        scope.launch {
            writeLock.withLock {
                dao.insertMessage(
                    HubMessageEntity(
                        conversationKey = conversationKey,
                        sender = null,
                        text = message,
                        timestamp = now,
                        outgoing = true,
                        dedupeKey = "$conversationKey|out|$now|${message.hashCode()}"
                    )
                )
                dao.conversation(conversationKey)?.let {
                    dao.upsertConversation(it.copy(lastText = message, lastSender = null, lastTimestamp = now, unreadCount = 0))
                }
            }
        }
        return HubSendResult.Sent
    }

    fun runAction(action: Notification.Action): Boolean = sendPendingIntent(action.actionIntent, null)

    /** Opens the conversation in its own app; returns false when nothing could be opened. */
    fun openInApp(conversation: HubConversationEntity): Boolean {
        val address = conversation.address
        if (conversation.isSms && address != null && telephony.openSmsApp(address)) return true
        if (conversation.isCall) return telephony.openCallHistory()
        val entry = _live.value[conversation.conversationKey]
        if (entry?.contentIntent != null && sendPendingIntent(entry.contentIntent, null)) return true
        val user = entry?.user ?: userFor(conversation.userId) ?: return false
        val launcherApps = appContext.getSystemService(LauncherApps::class.java) ?: return false
        val activity = runCatching { launcherApps.getActivityList(conversation.packageName, user).firstOrNull() }.getOrNull()
            ?: return false
        return runCatching { launcherApps.startMainActivity(activity.componentName, user, null, null) }.isSuccess
    }

    /** The user opened the thread in the Hub: mark it read and clear it from the status bar. */
    fun onThreadOpened(conversationKey: String) {
        scope.launch { writeLock.withLock { dao.markRead(conversationKey, System.currentTimeMillis()) } }
        clearFromShade(conversationKey)
    }

    /** Mark read here and, where the app offers it, in the app itself. */
    fun markRead(conversationKey: String) {
        _live.value[conversationKey]?.markReadAction?.let { runAction(it) }
        scope.launch { writeLock.withLock { dao.markRead(conversationKey, System.currentTimeMillis()) } }
        clearFromShade(conversationKey)
    }

    fun markAllRead(conversationKeys: List<String>) {
        scope.launch { writeLock.withLock { val now = System.currentTimeMillis(); conversationKeys.forEach { dao.markRead(it, now) } } }
        conversationKeys.forEach(::clearFromShade)
    }

    fun markUnread(conversationKey: String) {
        scope.launch { writeLock.withLock { dao.markUnread(conversationKey) } }
    }

    fun setPriority(conversationKey: String, priority: Boolean) {
        scope.launch { writeLock.withLock { dao.setPriority(conversationKey, priority) } }
    }

    fun snooze(conversationKey: String, until: Long) {
        val entry = _live.value[conversationKey]
        if (entry != null && entry.active) {
            LauncherNotificationListener.snooze(entry.notificationKey, until - System.currentTimeMillis())
        }
        scope.launch { writeLock.withLock { dao.snooze(conversationKey, until) } }
    }

    /** Hide from the Hub until something new arrives; history is kept. */
    fun archive(conversationKey: String) {
        clearFromShade(conversationKey)
        scope.launch { writeLock.withLock { dao.archive(conversationKey) } }
    }

    /** Remove the thread and its saved history from the Hub. */
    fun deleteHistory(conversationKey: String) {
        clearFromShade(conversationKey)
        _live.update { it - conversationKey }
        scope.launch {
            writeLock.withLock {
                dao.deleteMessages(conversationKey)
                dao.deleteConversation(conversationKey)
                media.sweep(dao.mediaPaths().toSet())
            }
        }
    }

    private fun clearFromShade(conversationKey: String) {
        val entry = _live.value[conversationKey] ?: return
        if (entry.active && entry.clearable) LauncherNotificationListener.dismissNotification(entry.notificationKey)
    }

    private fun sendPendingIntent(pendingIntent: PendingIntent, fillIn: Intent?): Boolean {
        val options = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ActivityOptions.makeBasic().apply {
                setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            }.toBundle()
        } else null
        return try {
            pendingIntent.send(appContext, 0, fillIn, null, null, null, options)
            true
        } catch (_: PendingIntent.CanceledException) {
            false
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun userFor(userId: Int): UserHandle? =
        appContext.getSystemService(UserManager::class.java)?.userProfiles?.firstOrNull { it.hashCode() == userId }

    companion object {
        private const val TAG = "NourHub"
        private const val CATEGORY_MISSED_CALL = "missed_call"
        private const val ECHO_WINDOW_MS = 5L * 60 * 1000
        private const val PICTURE_PREVIEW = "📷 Photo"
        private const val MAX_LIVE = 300

        private val skippedCategories = setOf(
            Notification.CATEGORY_TRANSPORT,
            Notification.CATEGORY_SERVICE,
            Notification.CATEGORY_PROGRESS,
            Notification.CATEGORY_NAVIGATION,
            Notification.CATEGORY_LOCATION_SHARING,
            Notification.CATEGORY_STOPWATCH
        )

        private val readReasons = setOf(
            NotificationListenerService.REASON_CLICK,
            NotificationListenerService.REASON_CANCEL,
            NotificationListenerService.REASON_CANCEL_ALL,
            NotificationListenerService.REASON_APP_CANCEL
        )

        private val countSuffix = Regex("""\s*[(\[]\d+\s+[^)\]]*[)\]]\s*$""")

        private fun cleanTitle(title: String): String = title.replace(countSuffix, "").trim()

        /** The large picture of an expanded notification (news, social posts, a single photo message). */
        private fun bigPicture(extras: Bundle): HubMediaSource? = runCatching {
            @Suppress("DEPRECATION")
            (extras.getParcelable(Notification.EXTRA_PICTURE) as? Bitmap)?.let { return@runCatching HubMediaSource(bitmap = it) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                @Suppress("DEPRECATION")
                (extras.getParcelable(Notification.EXTRA_PICTURE_ICON) as? Icon)?.let { return@runCatching HubMediaSource(icon = it) }
            }
            null
        }.getOrNull()

        fun findReplyAction(n: Notification): Notification.Action? {
            val candidates = (n.actions.orEmpty().toList() + Notification.WearableExtender(n).actions)
                .filter { action -> action.actionIntent != null && action.remoteInputs?.any { it.allowFreeFormInput } == true }
            return candidates.firstOrNull { it.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY }
                ?: candidates.firstOrNull()
        }

        @Volatile private var instance: NourHub? = null

        fun get(context: Context): NourHub =
            instance ?: synchronized(this) { instance ?: NourHub(context).also { instance = it } }
    }
}
