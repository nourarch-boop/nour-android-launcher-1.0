package com.nour.launcher.core.hub

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Telephony
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.util.Log
import android.widget.Toast
import androidx.room.withTransaction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class HubContact(val name: String, val number: String)

data class HubSmsResult(val sent: Boolean, val conversationKey: String?)

/**
 * The phone's own texts and calls in Nour Hub, like BlackBerry Hub's SMS and phone accounts.
 * Reads the SMS store and call log (last 30 days) into Hub threads, keeps them in step,
 * and sends texts directly. Nour stays a normal app: Google Messages and Phone keep their roles.
 */
class HubTelephony internal constructor(
    private val context: Context,
    private val database: HubDatabase,
    private val dao: HubDao,
    private val writeLock: Mutex,
    private val scope: CoroutineScope
) {
    private val resolver = context.contentResolver
    private val nameCache = ConcurrentHashMap<String, String>()
    private val sentRequest = AtomicInteger(0)
    private var smsObserved = false
    private var callsObserved = false
    private var syncJob: Job? = null

    val smsEnabled: Boolean get() = granted(Manifest.permission.READ_SMS)
    val canSendSms: Boolean get() = granted(Manifest.permission.SEND_SMS)
    val callsEnabled: Boolean get() = granted(Manifest.permission.READ_CALL_LOG)
    val contactsEnabled: Boolean get() = granted(Manifest.permission.READ_CONTACTS)

    val smsPackage: String? get() = runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
    val dialerPackage: String? get() = runCatching {
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
    }.getOrNull()

    private val countryIso: String by lazy {
        val tm = context.getSystemService(TelephonyManager::class.java)
        (tm?.simCountryIso?.takeIf { it.isNotBlank() }
            ?: tm?.networkCountryIso?.takeIf { it.isNotBlank() }
            ?: Locale.getDefault().country).uppercase(Locale.ROOT)
    }

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = requestSync()
    }

    /** Watch whatever the user has allowed (texts, calls) and sync it. Safe to call again after a permission change. */
    @Synchronized
    fun start() {
        if (smsEnabled && !smsObserved) {
            smsObserved = observe(Telephony.Sms.CONTENT_URI) or observe(Telephony.MmsSms.CONTENT_URI)
        }
        if (callsEnabled && !callsObserved) {
            callsObserved = observe(CallLog.Calls.CONTENT_URI)
        }
        requestSync()
    }

    @Synchronized
    fun requestSync() {
        if (!smsEnabled && !callsEnabled) return
        syncJob?.cancel()
        syncJob = scope.launch {
            delay(SYNC_DELAY_MS)
            if (smsEnabled) runCatching { syncSms() }.onFailure { Log.w(TAG, "SMS sync failed", it) }
            if (callsEnabled) runCatching { syncCalls() }.onFailure { Log.w(TAG, "Call log sync failed", it) }
        }
    }

    private fun observe(uri: Uri): Boolean =
        runCatching { resolver.registerContentObserver(uri, true, observer) }.isSuccess

    private fun granted(permission: String) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    // ---- SMS ----

    private class SmsRow(
        val id: Long,
        val threadId: Long,
        val address: String?,
        val body: String,
        val date: Long,
        val type: Int,
        val read: Boolean
    ) {
        val outgoing: Boolean get() = type != Telephony.Sms.MESSAGE_TYPE_INBOX
    }

    private suspend fun syncSms() {
        val now = System.currentTimeMillis()
        val rows = mutableListOf<SmsRow>()
        resolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(
                Telephony.Sms._ID, Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY,
                Telephony.Sms.DATE, Telephony.Sms.TYPE, Telephony.Sms.READ
            ),
            "${Telephony.Sms.DATE} > ? AND ${Telephony.Sms.TYPE} != ?",
            arrayOf((now - HUB_RETENTION_MS).toString(), Telephony.Sms.MESSAGE_TYPE_DRAFT.toString()),
            "${Telephony.Sms.DATE} ASC"
        )?.use { c ->
            while (c.moveToNext()) {
                val body = c.getString(3) ?: continue
                rows += SmsRow(c.getLong(0), c.getLong(1), c.getString(2), body, c.getLong(4), c.getInt(5), c.getInt(6) != 0)
            }
        }
        if (rows.isEmpty()) return

        val packageName = smsPackage ?: FALLBACK_SMS_PACKAGE
        val userId = Process.myUserHandle().hashCode()
        val threads = rows.groupBy { it.threadId }
        val addresses = threads.mapValues { (_, list) -> list.lastOrNull { !it.address.isNullOrBlank() }?.address }
        val titles = addresses.mapValues { (_, address) ->
            address?.let { contactName(it) ?: formatNumber(it) } ?: "Unknown"
        }

        writeLock.withLock {
            database.withTransaction {
                for ((threadId, list) in threads) {
                    val key = "$HUB_SMS_PREFIX$threadId"
                    val title = titles.getValue(threadId)
                    var newIncoming = 0
                    for (row in list) {
                        if (row.outgoing && row.date > now - RECENT_MS) {
                            dao.deleteLocalEcho(key, row.body, row.date - ECHO_WINDOW_MS)
                        }
                        val id = dao.insertMessage(
                            HubMessageEntity(
                                conversationKey = key,
                                sender = if (row.outgoing) null else title,
                                text = row.body,
                                timestamp = row.date,
                                outgoing = row.outgoing,
                                dedupeKey = "sms|${row.id}"
                            )
                        )
                        if (id != -1L && !row.outgoing) newIncoming++
                    }
                    val existing = dao.conversation(key)
                    val readUpTo = existing?.readUpTo ?: 0L
                    val last = list.last()
                    val updated = HubConversationEntity(
                        conversationKey = key,
                        packageName = packageName,
                        userId = userId,
                        title = title,
                        lastText = last.body,
                        lastSender = if (last.outgoing) null else title,
                        lastTimestamp = last.date,
                        // Unread until read here (readUpTo) or in the SMS app (read flag).
                        unreadCount = list.count { !it.outgoing && !it.read && it.date > readUpTo },
                        isGroup = false,
                        isMessaging = true,
                        category = "sms",
                        archived = if (newIncoming > 0) false else existing?.archived ?: false,
                        snoozedUntil = existing?.snoozedUntil ?: 0L,
                        priority = existing?.priority ?: false,
                        readUpTo = readUpTo,
                        address = addresses[threadId]
                    )
                    if (updated != existing) dao.upsertConversation(updated)
                }
            }
        }
    }

    /** The SMS thread holding this text, if the SMS store has it (used to avoid listing a text twice). */
    fun findSmsThread(text: String, timestamp: Long): Long? {
        if (!smsEnabled || text.isBlank()) return null
        val since = (timestamp - ECHO_WINDOW_MS).toString()
        return runCatching {
            resolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.THREAD_ID),
                "TRIM(${Telephony.Sms.BODY}) = ? AND (${Telephony.Sms.DATE} > ? OR ${Telephony.Sms.DATE_SENT} > ?)",
                arrayOf(text, since, since),
                "${Telephony.Sms.DATE} DESC"
            )?.use { if (it.moveToFirst()) it.getLong(0) else null }
        }.getOrNull()
    }

    fun smsThreadKey(address: String): String? {
        if (!smsEnabled || address.isBlank()) return null
        return runCatching { "$HUB_SMS_PREFIX${Telephony.Threads.getOrCreateThreadId(context, address)}" }.getOrNull()
    }

    fun sendSms(address: String, text: String): HubSmsResult {
        val body = text.trim()
        if (!canSendSms || address.isBlank() || body.isEmpty()) return HubSmsResult(false, null)
        val manager = smsManager() ?: return HubSmsResult(false, null)
        val sentIntent = PendingIntent.getBroadcast(
            context,
            sentRequest.incrementAndGet(),
            Intent(context, HubSmsSentReceiver::class.java).putExtra(HubSmsSentReceiver.EXTRA_ADDRESS, address),
            PendingIntent.FLAG_IMMUTABLE
        )
        try {
            val parts = manager.divideMessage(body)
            manager.sendMultipartTextMessage(address, null, parts, ArrayList(List(parts.size) { sentIntent }), null)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Couldn't send SMS", e)
            return HubSmsResult(false, null)
        }
        val key = smsThreadKey(address)
        if (key != null) {
            val now = System.currentTimeMillis()
            scope.launch {
                writeLock.withLock {
                    dao.insertMessage(
                        HubMessageEntity(
                            conversationKey = key,
                            sender = null,
                            text = body,
                            timestamp = now,
                            outgoing = true,
                            dedupeKey = "local|$key|$now|${body.hashCode()}"
                        )
                    )
                    val existing = dao.conversation(key)
                    dao.upsertConversation(
                        existing?.copy(lastText = body, lastSender = null, lastTimestamp = now, unreadCount = 0, readUpTo = now, archived = false)
                            // First text to this number: show the thread right away; the next sync fills in the rest.
                            ?: HubConversationEntity(
                                conversationKey = key,
                                packageName = smsPackage ?: FALLBACK_SMS_PACKAGE,
                                userId = Process.myUserHandle().hashCode(),
                                title = contactName(address) ?: formatNumber(address),
                                lastText = body,
                                lastSender = null,
                                lastTimestamp = now,
                                isMessaging = true,
                                category = "sms",
                                readUpTo = now,
                                address = address
                            )
                    )
                }
            }
        }
        requestSync()
        return HubSmsResult(true, key)
    }

    private fun smsManager(): SmsManager? {
        val subscription = SubscriptionManager.getDefaultSmsSubscriptionId()
        val valid = subscription != SubscriptionManager.INVALID_SUBSCRIPTION_ID
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = context.getSystemService(SmsManager::class.java) ?: return null
            if (valid) base.createForSubscriptionId(subscription) else base
        } else {
            @Suppress("DEPRECATION")
            if (valid) SmsManager.getSmsManagerForSubscriptionId(subscription) else SmsManager.getDefault()
        }
    }

    // ---- Calls ----

    private class CallRow(
        val id: Long,
        val number: String,
        val cachedName: String?,
        val type: Int,
        val date: Long,
        val duration: Long,
        val isNew: Boolean
    )

    private suspend fun syncCalls() {
        val now = System.currentTimeMillis()
        val rows = mutableListOf<CallRow>()
        resolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(
                CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE,
                CallLog.Calls.DATE, CallLog.Calls.DURATION, CallLog.Calls.NEW
            ),
            "${CallLog.Calls.DATE} > ?",
            arrayOf((now - HUB_RETENTION_MS).toString()),
            "${CallLog.Calls.DATE} ASC"
        )?.use { c ->
            while (c.moveToNext()) {
                rows += CallRow(
                    c.getLong(0), c.getString(1).orEmpty(), c.getString(2)?.takeIf { it.isNotBlank() },
                    c.getInt(3), c.getLong(4), c.getLong(5), c.getInt(6) != 0
                )
            }
        }
        if (rows.isEmpty()) return

        val packageName = dialerPackage ?: FALLBACK_DIALER_PACKAGE
        val userId = Process.myUserHandle().hashCode()
        val callers = rows.groupBy { callKey(it.number) }
        val titles = callers.mapValues { (_, list) ->
            val number = list.last().number
            list.lastOrNull { it.cachedName != null }?.cachedName
                ?: contactName(number)
                ?: number.takeIf { it.isNotBlank() }?.let(::formatNumber)
                ?: "Private number"
        }

        writeLock.withLock {
            database.withTransaction {
                for ((key, list) in callers) {
                    var newMissed = 0
                    for (row in list) {
                        val id = dao.insertMessage(
                            HubMessageEntity(
                                conversationKey = key,
                                sender = null,
                                text = callText(row.type, row.duration),
                                timestamp = row.date,
                                outgoing = row.type == CallLog.Calls.OUTGOING_TYPE,
                                dedupeKey = "call|${row.id}"
                            )
                        )
                        if (id != -1L && row.type == CallLog.Calls.MISSED_TYPE) newMissed++
                    }
                    val existing = dao.conversation(key)
                    val readUpTo = existing?.readUpTo ?: 0L
                    val last = list.last()
                    val updated = HubConversationEntity(
                        conversationKey = key,
                        packageName = packageName,
                        userId = userId,
                        title = titles.getValue(key),
                        lastText = callText(last.type, last.duration),
                        lastSender = null,
                        lastTimestamp = last.date,
                        unreadCount = list.count { it.type == CallLog.Calls.MISSED_TYPE && it.isNew && it.date > readUpTo },
                        isGroup = false,
                        isMessaging = false,
                        category = "call",
                        archived = if (newMissed > 0) false else existing?.archived ?: false,
                        snoozedUntil = existing?.snoozedUntil ?: 0L,
                        priority = existing?.priority ?: false,
                        readUpTo = readUpTo,
                        address = last.number.takeIf { it.isNotBlank() }
                    )
                    if (updated != existing) dao.upsertConversation(updated)
                }
            }
        }
    }

    private fun callKey(number: String): String {
        if (number.isBlank()) return "${HUB_CALL_PREFIX}private"
        val e164 = runCatching { PhoneNumberUtils.formatNumberToE164(number, countryIso) }.getOrNull()
        return HUB_CALL_PREFIX + (e164 ?: PhoneNumberUtils.normalizeNumber(number).ifBlank { number })
    }

    private fun callText(type: Int, durationSeconds: Long): String = when (type) {
        CallLog.Calls.MISSED_TYPE -> "Missed call"
        CallLog.Calls.INCOMING_TYPE -> "Incoming call · ${duration(durationSeconds)}"
        CallLog.Calls.OUTGOING_TYPE ->
            if (durationSeconds > 0) "Outgoing call · ${duration(durationSeconds)}" else "Outgoing call · no answer"
        CallLog.Calls.REJECTED_TYPE -> "Declined call"
        CallLog.Calls.BLOCKED_TYPE -> "Blocked call"
        CallLog.Calls.VOICEMAIL_TYPE -> "Voicemail"
        CallLog.Calls.ANSWERED_EXTERNALLY_TYPE -> "Answered on another device"
        else -> "Call"
    }

    private fun duration(seconds: Long): String =
        if (seconds >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds % 3600 / 60, seconds % 60)
        else String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)

    // ---- Contacts and opening other apps ----

    fun contactName(number: String): String? {
        if (!contactsEnabled || number.isBlank()) return null
        nameCache[number]?.let { return it.ifEmpty { null } }
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        val name = runCatching {
            resolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
        nameCache[number] = name.orEmpty()
        return name
    }

    fun formatNumber(number: String): String =
        runCatching { PhoneNumberUtils.formatNumber(number, countryIso) }.getOrNull() ?: number

    suspend fun suggestContacts(query: String): List<HubContact> = withContext(Dispatchers.IO) {
        val term = query.trim()
        if (!contactsEnabled || term.isEmpty()) return@withContext emptyList()
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI.buildUpon().appendPath(term).build()
        runCatching {
            resolver.query(
                uri,
                arrayOf(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY, ContactsContract.CommonDataKinds.Phone.NUMBER),
                null, null, null
            )?.use { c ->
                buildList {
                    while (c.moveToNext() && size < 12) {
                        val name = c.getString(0) ?: continue
                        val number = c.getString(1) ?: continue
                        add(HubContact(name, number))
                    }
                }.distinctBy { PhoneNumberUtils.normalizeNumber(it.number) }.take(8)
            }.orEmpty()
        }.getOrDefault(emptyList())
    }

    fun dial(number: String): Boolean = start(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))

    fun openSmsApp(address: String): Boolean = start(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", address, null)))

    fun openCallHistory(): Boolean =
        start(Intent(Intent.ACTION_VIEW).setType(CallLog.Calls.CONTENT_TYPE)) || start(Intent(Intent.ACTION_DIAL))

    val whatsAppPackage: String?
        get() = WHATSAPP_PACKAGES.firstOrNull { context.packageManager.getLaunchIntentForPackage(it) != null }

    fun openWhatsApp(number: String, text: String): Boolean {
        val pkg = whatsAppPackage ?: return false
        val e164 = runCatching { PhoneNumberUtils.formatNumberToE164(number, countryIso) }.getOrNull() ?: number
        val digits = e164.filter(Char::isDigit)
        if (digits.isEmpty()) return false
        val uri = Uri.parse("https://api.whatsapp.com/send?phone=$digits&text=${Uri.encode(text)}")
        return start(Intent(Intent.ACTION_VIEW, uri).setPackage(pkg))
    }

    fun openEmail(address: String, text: String): Boolean =
        start(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$address")).putExtra(Intent.EXTRA_TEXT, text))

    fun share(text: String): Boolean = start(
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Send with")
    )

    private fun start(intent: Intent): Boolean =
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

    companion object {
        private const val TAG = "NourHub"
        private const val SYNC_DELAY_MS = 600L
        private const val ECHO_WINDOW_MS = 10L * 60 * 1000
        private const val RECENT_MS = 60L * 60 * 1000
        private const val FALLBACK_SMS_PACKAGE = "com.google.android.apps.messaging"
        private const val FALLBACK_DIALER_PACKAGE = "com.google.android.dialer"
        private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

        val PERMISSIONS = arrayOf(
            Manifest.permission.READ_SMS,
            Manifest.permission.SEND_SMS,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.READ_CONTACTS
        )
    }
}

/** Tells the user when a text sent from the Hub didn't go out. */
class HubSmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (resultCode == Activity.RESULT_OK) return
        val address = intent.getStringExtra(EXTRA_ADDRESS).orEmpty()
        Toast.makeText(context.applicationContext, "Text to $address wasn't sent. Check signal and try again.", Toast.LENGTH_LONG).show()
    }

    companion object {
        const val EXTRA_ADDRESS = "address"
    }
}
