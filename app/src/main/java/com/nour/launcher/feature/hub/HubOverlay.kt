package com.nour.launcher.feature.hub

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.graphics.drawable.Icon
import android.provider.Settings
import android.util.LruCache
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.drawable.toBitmap
import com.nour.launcher.core.hub.HubContact
import com.nour.launcher.core.hub.HubConversationEntity
import com.nour.launcher.core.hub.HubLiveEntry
import com.nour.launcher.core.hub.HubMessageEntity
import com.nour.launcher.core.hub.HubSendResult
import com.nour.launcher.core.hub.HubSourceCount
import com.nour.launcher.core.hub.HubTelephony
import com.nour.launcher.core.hub.NourHub
import com.nour.launcher.core.system.LauncherNotificationListener
import com.nour.launcher.core.ui.LocalNourColorPlate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.widget.ImageView
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import kotlin.math.roundToInt

private const val KEY_TELEPHONY_CARD_DISMISSED = "telephony_card_dismissed"

private sealed interface HubFilter {
    data object All : HubFilter
    data object Priority : HubFilter
    data class Source(val packageName: String, val userId: Int) : HubFilter
}

private fun HubFilter.matches(c: HubConversationEntity): Boolean = when (this) {
    HubFilter.All -> true
    HubFilter.Priority -> c.priority
    is HubFilter.Source -> c.packageName == packageName && c.userId == userId
}

private sealed interface HubRow {
    data class Header(val key: String, val label: String) : HubRow
    data class Item(val conversation: HubConversationEntity) : HubRow
}

/** Bell on Home: opens Nour Hub and shows the unread total. */
@Composable
internal fun HubButton(accent: Color, onClick: () -> Unit) {
    val context = LocalContext.current
    val hub = remember { NourHub.get(context) }
    val now by rememberMinuteClock()
    val unread by remember(now) { hub.dao.observeUnreadTotal(now) }.collectAsState(initial = 0)
    Box {
        IconButton(onClick = onClick, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Rounded.Notifications, "Nour Hub", tint = accent, modifier = Modifier.size(21.dp))
        }
        if (unread > 0) {
            UnreadBadge(unread, Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-2).dp))
        }
    }
}

/** Nour Hub: one inbox for every app, like BlackBerry Hub. */
@Composable
fun HubOverlay(visible: Boolean, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)) + slideInHorizontally(tween(180, easing = FastOutSlowInEasing)) { -it / 5 },
        exit = fadeOut(tween(120)) + slideOutHorizontally(tween(120)) { -it / 5 },
        modifier = modifier.fillMaxSize()
    ) {
        HubPanel(onDismiss)
    }
}

@Composable
private fun HubPanel(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val hub = remember { NourHub.get(context) }
    val plate = LocalNourColorPlate.current
    val now by rememberMinuteClock()
    var filter by remember { mutableStateOf<HubFilter>(HubFilter.All) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    var composeTo by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<HubConversationEntity?>(null) }
    val telephony = hub.telephony
    val activity = remember(context) { context.findActivity() }

    val hasAccess = remember(now) { NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName) }

    // Texts and calls: permission state, refreshed after the user answers the permission prompt.
    var permissionTick by remember { mutableIntStateOf(0) }
    val hasTelephony = remember(permissionTick, now) { telephony.smsEnabled && telephony.callsEnabled }
    val canSendSms = remember(permissionTick, now) { telephony.canSendSms }
    val prefs = remember { context.getSharedPreferences("nour_hub", Context.MODE_PRIVATE) }
    var telephonyCardDismissed by remember { mutableStateOf(prefs.getBoolean(KEY_TELEPHONY_CARD_DISMISSED, false)) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        telephony.start()
        permissionTick++
        val blocked = result.isNotEmpty() && result.values.none { it } &&
            activity != null && result.keys.none { activity.shouldShowRequestPermissionRationale(it) }
        if (blocked) {
            Toast.makeText(context, "Allow SMS and Call logs under Permissions", Toast.LENGTH_LONG).show()
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                )
            }
        }
    }
    val requestTelephony = { permissionLauncher.launch(HubTelephony.PERMISSIONS) }
    LaunchedEffect(Unit) { telephony.requestSync() }
    val conversations by remember(now, query) {
        val q = query.trim()
        if (q.isEmpty()) hub.dao.observeConversations(now) else hub.dao.searchConversations(q, now)
    }.collectAsState(initial = emptyList())
    val sources by remember(now) { hub.dao.observeSources(now) }.collectAsState(initial = emptyList())
    val live by hub.live.collectAsState()
    val shown = remember(conversations, filter) { conversations.filter { filter.matches(it) } }

    BackHandler {
        when {
            composeTo != null -> composeTo = null
            openKey != null -> openKey = null
            searching -> { searching = false; query = "" }
            else -> onDismiss()
        }
    }

    // The launcher window uses adjustNothing; the Hub needs the keyboard to push the reply bar up.
    DisposableEffect(activity) {
        val window = activity?.window
        val previous = window?.attributes?.softInputMode
        window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        onDispose { previous?.let { window?.setSoftInputMode(it) } }
    }

    fun openApp(c: HubConversationEntity) {
        if (!hub.openInApp(c)) Toast.makeText(context, "Couldn't open this app", Toast.LENGTH_SHORT).show()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(plate.smokedSurfaceHigh.copy(alpha = 0.97f))
                .border(1.dp, plate.cardBorder, RoundedCornerShape(28.dp))
        ) {
            val threadKey = openKey
            val composeAddress = composeTo
            if (composeAddress != null) {
                HubCompose(
                    initialTo = composeAddress,
                    hub = hub,
                    canSendSms = canSendSms,
                    onRequestPermissions = requestTelephony,
                    onBack = { composeTo = null },
                    onOpenThread = { key ->
                        composeTo = null
                        openKey = key
                    }
                )
            } else if (threadKey != null) {
                HubThread(
                    key = threadKey,
                    hub = hub,
                    canSendSms = canSendSms,
                    onBack = { openKey = null },
                    onOpenApp = ::openApp,
                    onRequestDelete = { pendingDelete = it },
                    onRequestPermissions = requestTelephony,
                    onOpenThread = { openKey = it },
                    onCompose = { composeTo = it }
                )
            } else {
                HubHeader(
                    unread = sources.sumOf { it.unread },
                    searching = searching,
                    query = query,
                    onQuery = { query = it },
                    onToggleSearch = {
                        searching = !searching
                        if (!searching) query = ""
                    },
                    onCompose = { composeTo = "" },
                    onMarkAllRead = { hub.markAllRead(shown.filter { it.unreadCount > 0 }.map { it.conversationKey }) },
                    onClose = onDismiss
                )
                if (!hasAccess) HubAccessCard()
                if (!hasTelephony && !telephonyCardDismissed) {
                    HubTelephonyCard(
                        onAllow = requestTelephony,
                        onNotNow = {
                            telephonyCardDismissed = true
                            prefs.edit().putBoolean(KEY_TELEPHONY_CARD_DISMISSED, true).apply()
                        }
                    )
                }
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    HubSourceRail(
                        sources = sources,
                        priorityUnread = conversations.filter { it.priority }.sumOf { it.unreadCount },
                        filter = filter,
                        onSelect = { filter = it }
                    )
                    HubConversationList(
                        conversations = shown,
                        live = live,
                        searching = query.isNotBlank(),
                        hub = hub,
                        onOpen = { openKey = it.conversationKey },
                        onOpenApp = ::openApp,
                        onRequestDelete = { pendingDelete = it },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete history?") },
            text = { Text("This removes \"${target.title}\" and its saved messages from Nour Hub. Messages in the app itself are not touched.") },
            confirmButton = {
                TextButton(onClick = {
                    hub.deleteHistory(target.conversationKey)
                    if (openKey == target.conversationKey) openKey = null
                    pendingDelete = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun HubHeader(
    unread: Int,
    searching: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    onToggleSearch: () -> Unit,
    onCompose: () -> Unit,
    onMarkAllRead: () -> Unit,
    onClose: () -> Unit
) {
    val plate = LocalNourColorPlate.current
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 2.dp, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (searching) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = TextStyle(color = plate.onSmoked, fontSize = 16.sp),
                cursorBrush = SolidColor(plate.seed),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focus)
                    .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                decorationBox = { inner ->
                    Box {
                        if (query.isEmpty()) Text("Search people and messages", color = plate.onSmokedMuted, fontSize = 16.sp)
                        inner()
                    }
                }
            )
        } else {
            Text("Hub", color = plate.onSmoked, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            if (unread > 0) {
                Text(
                    "$unread unread",
                    color = plate.seed,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 10.dp, top = 6.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onCompose) { Icon(Icons.Rounded.Edit, "New message", tint = plate.seed) }
        }
        IconButton(onClick = onToggleSearch) {
            Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, if (searching) "Close search" else "Search", tint = plate.onSmoked)
        }
        if (!searching) {
            IconButton(onClick = onMarkAllRead, enabled = unread > 0) {
                Icon(Icons.Rounded.DoneAll, "Mark all read", tint = if (unread > 0) plate.onSmoked else plate.onSmokedMuted)
            }
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close Hub", tint = plate.onSmoked) }
        }
    }
}

@Composable
private fun HubAccessCard() {
    val context = LocalContext.current
    val plate = LocalNourColorPlate.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(plate.seed.copy(alpha = 0.14f))
            .padding(14.dp)
    ) {
        Text("Turn on notification access", color = plate.onSmoked, fontWeight = FontWeight.Bold)
        Text(
            "Nour Hub needs it to collect messages from all your apps and to reply to them.",
            color = plate.onSmokedMuted,
            fontSize = 13.sp
        )
        TextButton(onClick = {
            val component = ComponentName(context, LauncherNotificationListener::class.java).flattenToString()
            val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component)
            runCatching { context.startActivity(detail) }
                .onFailure { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        }) { Text("Open settings", color = plate.seed) }
    }
}

@Composable
private fun HubTelephonyCard(onAllow: () -> Unit, onNotNow: () -> Unit) {
    val plate = LocalNourColorPlate.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(plate.seed.copy(alpha = 0.14f))
            .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 4.dp)
    ) {
        Text("Add your texts and calls", color = plate.onSmoked, fontWeight = FontWeight.Bold)
        Text(
            "See whole SMS conversations and your call history here, and send texts without leaving the Hub.",
            color = plate.onSmokedMuted,
            fontSize = 13.sp
        )
        Row {
            TextButton(onClick = onAllow) { Text("Allow", color = plate.seed, fontWeight = FontWeight.SemiBold) }
            TextButton(onClick = onNotNow) { Text("Not now", color = plate.onSmokedMuted) }
        }
    }
}

@Composable
private fun HubSourceRail(
    sources: List<HubSourceCount>,
    priorityUnread: Int,
    filter: HubFilter,
    onSelect: (HubFilter) -> Unit
) {
    val plate = LocalNourColorPlate.current
    LazyColumn(
        Modifier.width(66.dp).fillMaxHeight(),
        contentPadding = PaddingValues(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item(key = "all") {
            RailItem(filter == HubFilter.All, sources.sumOf { it.unread }, { onSelect(HubFilter.All) }) {
                Icon(Icons.Rounded.Inbox, "All messages", tint = plate.onSmoked, modifier = Modifier.size(26.dp))
            }
        }
        item(key = "priority") {
            RailItem(filter == HubFilter.Priority, priorityUnread, { onSelect(HubFilter.Priority) }) {
                Icon(Icons.Rounded.Star, "Priority", tint = plate.seed, modifier = Modifier.size(26.dp))
            }
        }
        items(sources, key = { "${it.packageName}|${it.userId}" }) { source ->
            val target = HubFilter.Source(source.packageName, source.userId)
            RailItem(filter == target, source.unread, { onSelect(target) }) {
                HubAppIcon(source.packageName, 34.dp, rememberAppLabel(source.packageName))
            }
        }
    }
}

@Composable
private fun RailItem(selected: Boolean, badge: Int, onClick: () -> Unit, content: @Composable () -> Unit) {
    val plate = LocalNourColorPlate.current
    Box(Modifier.size(52.dp)) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp))
                .background(if (selected) plate.seed.copy(alpha = 0.24f) else Color.Transparent)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) { content() }
        if (badge > 0) UnreadBadge(badge, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun UnreadBadge(count: Int, modifier: Modifier = Modifier) {
    val plate = LocalNourColorPlate.current
    Box(
        modifier
            .clip(CircleShape)
            .background(plate.seed)
            .padding(horizontal = 5.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(if (count > 99) "99+" else count.toString(), color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun HubConversationList(
    conversations: List<HubConversationEntity>,
    live: Map<String, HubLiveEntry>,
    searching: Boolean,
    hub: NourHub,
    onOpen: (HubConversationEntity) -> Unit,
    onOpenApp: (HubConversationEntity) -> Unit,
    onRequestDelete: (HubConversationEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val plate = LocalNourColorPlate.current
    if (conversations.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(
                if (searching) "Nothing matches your search" else "You're all caught up",
                color = plate.onSmokedMuted,
                fontSize = 15.sp
            )
        }
        return
    }
    val rows = remember(conversations) {
        buildList {
            var header: String? = null
            conversations.forEachIndexed { index, c ->
                val label = if (c.priority && !searching) "Priority" else dayLabel(c.lastTimestamp)
                if (label != header) {
                    add(HubRow.Header("h:$index:$label", label))
                    header = label
                }
                add(HubRow.Item(c))
            }
        }
    }
    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 12.dp)) {
        items(rows, key = { row ->
            when (row) {
                is HubRow.Header -> row.key
                is HubRow.Item -> row.conversation.conversationKey
            }
        }) { row ->
            when (row) {
                is HubRow.Header -> Text(
                    row.label.uppercase(),
                    color = plate.seed,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp)
                )
                is HubRow.Item -> HubConversationRow(
                    c = row.conversation,
                    entry = live[row.conversation.conversationKey],
                    hub = hub,
                    onOpen = { onOpen(row.conversation) },
                    onOpenApp = { onOpenApp(row.conversation) },
                    onRequestDelete = { onRequestDelete(row.conversation) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HubConversationRow(
    c: HubConversationEntity,
    entry: HubLiveEntry?,
    hub: NourHub,
    onOpen: () -> Unit,
    onOpenApp: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val context = LocalContext.current
    val plate = LocalNourColorPlate.current
    val appLabel = rememberAppLabel(c.packageName)
    var menuOpen by remember { mutableStateOf(false) }
    val unread = c.unreadCount > 0
    val prefix = when {
        c.isMessaging && c.lastSender == null -> "You: "
        c.isGroup && !c.lastSender.isNullOrBlank() -> "${c.lastSender}: "
        else -> ""
    }
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onOpen, onLongClick = { menuOpen = true })
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HubAvatar(c.packageName, entry?.avatar, 44.dp, appLabel)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (c.priority) {
                        Icon(Icons.Rounded.Star, null, tint = plate.seed, modifier = Modifier.size(14.dp).padding(end = 2.dp))
                    }
                    Text(
                        c.title.ifBlank { appLabel },
                        color = plate.onSmoked,
                        fontSize = 15.sp,
                        fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        hubTime(context, c.lastTimestamp),
                        color = if (unread) plate.seed else plate.onSmokedMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        prefix + c.lastText,
                        color = if (unread) plate.onSmoked else plate.onSmokedMuted,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    when {
                        unread -> UnreadBadge(c.unreadCount, Modifier.padding(start = 6.dp))
                        entry?.replyAction != null -> Icon(
                            Icons.AutoMirrored.Rounded.Reply, "Can reply",
                            tint = plate.onSmokedMuted, modifier = Modifier.size(16.dp).padding(start = 4.dp)
                        )
                    }
                }
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            HubMenuItems(c, hub, onDone = { menuOpen = false }, onLeave = {}, onOpenApp = onOpenApp, onRequestDelete = onRequestDelete)
        }
    }
    HorizontalDivider(color = plate.cardBorder, modifier = Modifier.padding(start = 64.dp))
}

@Composable
private fun HubMenuItems(
    c: HubConversationEntity,
    hub: NourHub,
    onDone: () -> Unit,
    onLeave: () -> Unit,
    onOpenApp: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val key = c.conversationKey
    // Texts and calls live in the phone's own SMS store and call log: their read state and history follow it.
    val fromPhone = c.isSms || c.isCall
    if (c.unreadCount > 0 || !fromPhone) {
        DropdownMenuItem(
            text = { Text(if (c.unreadCount > 0) "Mark read" else "Mark unread") },
            onClick = {
                if (c.unreadCount > 0) hub.markRead(key) else hub.markUnread(key)
                onDone()
            }
        )
    }
    DropdownMenuItem(
        text = { Text(if (c.priority) "Remove from Priority" else "Add to Priority") },
        onClick = { hub.setPriority(key, !c.priority); onDone() }
    )
    DropdownMenuItem(
        text = { Text("Snooze 1 hour") },
        onClick = { hub.snooze(key, System.currentTimeMillis() + 60 * 60 * 1000L); onDone(); onLeave() }
    )
    DropdownMenuItem(
        text = { Text("Snooze until tomorrow 8:00") },
        onClick = { hub.snooze(key, tomorrowMorning()); onDone(); onLeave() }
    )
    DropdownMenuItem(text = { Text("Open in app") }, onClick = { onDone(); onOpenApp() })
    DropdownMenuItem(
        text = { Text("Remove from Hub") },
        onClick = { hub.archive(key); onDone(); onLeave() }
    )
    if (!fromPhone) {
        DropdownMenuItem(text = { Text("Delete history…") }, onClick = { onDone(); onRequestDelete() })
    }
}

@Composable
private fun ColumnScope.HubThread(
    key: String,
    hub: NourHub,
    canSendSms: Boolean,
    onBack: () -> Unit,
    onOpenApp: (HubConversationEntity) -> Unit,
    onRequestDelete: (HubConversationEntity) -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenThread: (String) -> Unit,
    onCompose: (String) -> Unit
) {
    val context = LocalContext.current
    val plate = LocalNourColorPlate.current
    val conversation by remember(key) { hub.dao.observeConversation(key) }.collectAsState(initial = null)
    val messages by remember(key) { hub.dao.observeMessages(key) }.collectAsState(initial = emptyList())
    val live by hub.live.collectAsState()
    val entry = live[key]
    var menuOpen by remember { mutableStateOf(false) }
    var viewing by remember(key) { mutableStateOf<HubMessageEntity?>(null) }
    val scope = rememberCoroutineScope()

    // Reading in the Hub marks the thread read and clears it from the status bar.
    LaunchedEffect(key, conversation?.unreadCount, entry?.notificationKey) { hub.onThreadOpened(key) }

    val c = conversation
    val appLabel = rememberAppLabel(c?.packageName ?: key.substringBefore('|'))
    viewing?.mediaPath?.let { name ->
        val shown = viewing
        HubMediaViewer(
            file = hub.media.file(name),
            title = shown?.sender ?: if (shown?.outgoing == true) "You" else c?.title?.ifBlank { appLabel } ?: appLabel,
            onOpenApp = c?.let { { onOpenApp(it) } },
            onDismiss = { viewing = null }
        )
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to Hub", tint = plate.onSmoked)
        }
        HubAvatar(c?.packageName ?: key.substringBefore('|'), entry?.avatar, 40.dp, appLabel)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(
                c?.title?.ifBlank { appLabel } ?: "",
                color = plate.onSmoked,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                appLabel + if (c?.isGroup == true) " · Group" else "",
                color = plate.onSmokedMuted,
                fontSize = 12.sp,
                maxLines = 1
            )
        }
        if (c != null) {
            IconButton(onClick = { onOpenApp(c) }) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open in $appLabel", tint = plate.onSmoked)
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, "More", tint = plate.onSmoked)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    HubMenuItems(
                        c, hub,
                        onDone = { menuOpen = false },
                        onLeave = onBack,
                        onOpenApp = { onOpenApp(c) },
                        onRequestDelete = { onRequestDelete(c) }
                    )
                }
            }
        }
    }
    HorizontalDivider(color = plate.cardBorder)

    val showSender = c != null && (c.isGroup || !c.isMessaging)
    val rows = remember(messages) {
        buildList<Any> {
            var day: LocalDate? = null
            messages.forEach { m ->
                val d = Instant.ofEpochMilli(m.timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
                if (d != day) {
                    add(d)
                    day = d
                }
                add(m)
            }
        }.asReversed()
    }
    LazyColumn(
        Modifier.weight(1f).fillMaxWidth(),
        reverseLayout = true,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(rows, key = { row ->
            when (row) {
                is HubMessageEntity -> "m:${row.id}"
                is LocalDate -> "d:$row"
                else -> row.hashCode()
            }
        }) { row ->
            when (row) {
                is HubMessageEntity -> HubBubble(
                    row, showSender, context,
                    mediaFile = row.mediaPath?.let(hub.media::file),
                    onOpenMedia = { viewing = row }
                )
                is LocalDate -> Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                    Text(
                        dayLabel(row.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()),
                        color = plate.onSmokedMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    val chips = entry?.actions.orEmpty()
    if (chips.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            chips.forEach { action ->
                Text(
                    action.title?.toString().orEmpty(),
                    color = plate.seed,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, plate.seed.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .clickable {
                            if (!hub.runAction(action)) {
                                Toast.makeText(context, "This action is no longer available", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }

    val reply = entry?.replyAction
    val address = c?.address
    if (c != null && c.isCall) {
        HubCallBar(
            number = address,
            onCall = { number ->
                if (!hub.telephony.dial(number)) Toast.makeText(context, "Couldn't open the phone app", Toast.LENGTH_SHORT).show()
            },
            onText = { number ->
                scope.launch {
                    // Open the existing text conversation with this caller, or start a new message.
                    val smsKey = withContext(Dispatchers.IO) {
                        hub.telephony.smsThreadKey(number)?.takeIf { hub.dao.conversation(it) != null }
                    }
                    if (smsKey != null) onOpenThread(smsKey) else onCompose(number)
                }
            }
        )
    } else if (c != null && c.isSms && address != null && canSendSms) {
        HubReplyBar("Text message") { text ->
            hub.telephony.sendSms(address, text).sent.also { sent ->
                if (!sent) Toast.makeText(context, "Couldn't send this text", Toast.LENGTH_SHORT).show()
            }
        }
    } else if (c != null && c.isSms && reply == null) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Allow Nour to send texts to reply here",
                color = plate.onSmokedMuted,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onRequestPermissions) { Text("Allow", color = plate.seed) }
        }
    } else if (reply != null) {
        val hint = reply.remoteInputs?.firstOrNull { it.allowFreeFormInput }?.label?.toString()
        HubReplyBar(hint ?: "Reply in $appLabel") { text ->
            when (hub.reply(key, text)) {
                HubSendResult.Sent -> true
                HubSendResult.Expired -> {
                    Toast.makeText(context, "$appLabel no longer accepts replies to this message. Opening the app.", Toast.LENGTH_LONG).show()
                    c?.let(onOpenApp)
                    false
                }
                HubSendResult.NoReply -> false
            }
        }
    } else if (c != null) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (c.isMessaging) "Replying needs a new message from $appLabel" else "Opens in $appLabel",
                color = plate.onSmokedMuted,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { onOpenApp(c) }) { Text("Open $appLabel", color = plate.seed) }
        }
    }
}

@Composable
private fun HubCallBar(number: String?, onCall: (String) -> Unit, onText: (String) -> Unit) {
    val plate = LocalNourColorPlate.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (number == null) {
            Text("Private number", color = plate.onSmokedMuted, fontSize = 13.sp, modifier = Modifier.padding(4.dp))
            return@Row
        }
        HubPill("Call", Icons.Rounded.Call, filled = true, modifier = Modifier.weight(1f)) { onCall(number) }
        HubPill("Text", Icons.Rounded.Sms, filled = false, modifier = Modifier.weight(1f)) { onText(number) }
    }
}

@Composable
private fun HubPill(
    label: String,
    icon: ImageVector?,
    filled: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val plate = LocalNourColorPlate.current
    val content = if (filled) Color.Black else plate.seed
    Row(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (filled) plate.seed else Color.Transparent)
            .border(1.dp, plate.seed.copy(alpha = if (filled) 0f else 0.6f), RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .alpha(if (enabled) 1f else 0.4f),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = content, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, color = content, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** New message: pick a contact or type a number or email, then send as a text, on WhatsApp, by email or with any app. */
@Composable
private fun ColumnScope.HubCompose(
    initialTo: String,
    hub: NourHub,
    canSendSms: Boolean,
    onRequestPermissions: () -> Unit,
    onBack: () -> Unit,
    onOpenThread: (String) -> Unit
) {
    val context = LocalContext.current
    val plate = LocalNourColorPlate.current
    val telephony = hub.telephony
    var to by rememberSaveable { mutableStateOf(initialTo) }
    var picked by remember { mutableStateOf<HubContact?>(null) }
    var text by rememberSaveable { mutableStateOf("") }
    val suggestions by produceState(emptyList<HubContact>(), to, picked) {
        value = if (picked == null && to.trim().length >= 2) {
            delay(150L)
            telephony.suggestContacts(to)
        } else emptyList()
    }
    val whatsApp = remember { telephony.whatsAppPackage != null }
    val address = picked?.number ?: to.trim()
    val isPhone = address.count(Char::isDigit) >= 3 && address.all { it.isDigit() || it in "+-() ." }
    val isEmail = '@' in address && '.' in address.substringAfter('@')
    val hasText = text.isNotBlank()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (initialTo.isEmpty()) focus.requestFocus() }

    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to Hub", tint = plate.onSmoked)
        }
        Text("New message", color = plate.onSmoked, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
    HorizontalDivider(color = plate.cardBorder)

    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("To", color = plate.onSmokedMuted, fontSize = 15.sp, modifier = Modifier.width(34.dp))
        val chosen = picked
        if (chosen != null) {
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(plate.seed.copy(alpha = 0.18f))
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                    Text(chosen.name, color = plate.onSmoked, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(chosen.number, color = plate.onSmokedMuted, fontSize = 12.sp, maxLines = 1)
                }
                IconButton(onClick = { picked = null; to = "" }) {
                    Icon(Icons.Rounded.Close, "Change recipient", tint = plate.onSmokedMuted, modifier = Modifier.size(18.dp))
                }
            }
        } else {
            BasicTextField(
                value = to,
                onValueChange = { to = it },
                singleLine = true,
                textStyle = TextStyle(color = plate.onSmoked, fontSize = 16.sp),
                cursorBrush = SolidColor(plate.seed),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focus)
                    .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                decorationBox = { inner ->
                    Box {
                        if (to.isEmpty()) Text("Name, number or email", color = plate.onSmokedMuted, fontSize = 16.sp)
                        inner()
                    }
                }
            )
        }
    }

    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        items(suggestions, key = { "${it.name}|${it.number}" }) { contact ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { picked = contact; to = contact.name }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(plate.seed.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(contact.name.take(1).uppercase(), color = plate.seed, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.padding(start = 12.dp)) {
                    Text(contact.name, color = plate.onSmoked, fontSize = 15.sp, maxLines = 1)
                    Text(contact.number, color = plate.onSmokedMuted, fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }

    BasicTextField(
        value = text,
        onValueChange = { text = it },
        maxLines = 6,
        textStyle = TextStyle(color = plate.onSmoked, fontSize = 15.sp),
        cursorBrush = SolidColor(plate.seed),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        decorationBox = { inner ->
            Box {
                if (text.isEmpty()) Text("Message", color = plate.onSmokedMuted, fontSize = 15.sp)
                inner()
            }
        }
    )
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HubPill("Text message", Icons.Rounded.Sms, filled = true, enabled = isPhone && hasText) {
            if (!canSendSms) {
                onRequestPermissions()
                return@HubPill
            }
            val result = telephony.sendSms(address, text)
            when {
                !result.sent -> Toast.makeText(context, "Couldn't send this text", Toast.LENGTH_SHORT).show()
                result.conversationKey != null -> onOpenThread(result.conversationKey)
                else -> {
                    Toast.makeText(context, "Text sent", Toast.LENGTH_SHORT).show()
                    onBack()
                }
            }
        }
        if (whatsApp) {
            HubPill("WhatsApp", null, filled = false, enabled = isPhone) {
                if (!telephony.openWhatsApp(address, text)) Toast.makeText(context, "Couldn't open WhatsApp", Toast.LENGTH_SHORT).show()
            }
        }
        HubPill("Email", null, filled = false, enabled = isEmail) {
            if (!telephony.openEmail(address, text)) Toast.makeText(context, "No email app found", Toast.LENGTH_SHORT).show()
        }
        HubPill("Other app", null, filled = false, enabled = hasText) { telephony.share(text) }
    }
}

@Composable
private fun HubBubble(
    m: HubMessageEntity,
    showSender: Boolean,
    context: Context,
    mediaFile: File?,
    onOpenMedia: () -> Unit
) {
    val plate = LocalNourColorPlate.current
    val time = android.text.format.DateFormat.getTimeFormat(context).format(Date(m.timestamp))
    val showName = showSender && !m.outgoing && !m.sender.isNullOrBlank()

    // Stickers float on their own, without a bubble, like in the chat apps.
    if (mediaFile != null && m.isSticker) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = if (m.outgoing) Alignment.End else Alignment.Start) {
            if (showName) Text(m.sender.orEmpty(), color = plate.seed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            HubMediaImage(
                mediaFile,
                ContentScale.Fit,
                Modifier.size(150.dp).clickable(onClick = onOpenMedia),
                description = "Sticker"
            )
            Text(time, color = plate.onSmokedMuted, fontSize = 10.sp)
        }
        return
    }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (m.outgoing) Alignment.End else Alignment.Start) {
        Column(
            Modifier
                .widthIn(max = 300.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 18.dp, topEnd = 18.dp,
                        bottomStart = if (m.outgoing) 18.dp else 6.dp,
                        bottomEnd = if (m.outgoing) 6.dp else 18.dp
                    )
                )
                .background(if (m.outgoing) plate.seed.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.09f))
                .padding(horizontal = if (mediaFile != null) 4.dp else 12.dp, vertical = if (mediaFile != null) 4.dp else 8.dp)
        ) {
            if (showName) {
                Text(
                    m.sender.orEmpty(),
                    color = plate.seed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = if (mediaFile != null) Modifier.padding(start = 8.dp, top = 4.dp, bottom = 4.dp) else Modifier
                )
            }
            if (mediaFile != null) {
                // Keep the photo's shape, within sensible limits for a chat bubble.
                val ratio = if (m.mediaWidth > 0 && m.mediaHeight > 0) {
                    (m.mediaWidth.toFloat() / m.mediaHeight).coerceIn(0.6f, 2.2f)
                } else 4f / 3f
                HubMediaImage(
                    mediaFile,
                    ContentScale.Crop,
                    Modifier
                        .width(240.dp)
                        .aspectRatio(ratio)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenMedia),
                    description = "Photo"
                )
            }
            val caption = if (mediaFile != null) m.text.takeUnless(::isPicturePlaceholder) else m.text
            if (!caption.isNullOrBlank()) {
                SelectionContainer {
                    Text(
                        caption,
                        color = plate.onSmoked,
                        fontSize = 15.sp,
                        modifier = if (mediaFile != null) Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp) else Modifier
                    )
                }
            }
            Text(
                time,
                color = plate.onSmokedMuted,
                fontSize = 10.sp,
                modifier = Modifier.align(Alignment.End).padding(end = if (mediaFile != null) 8.dp else 0.dp, top = 2.dp)
            )
        }
    }
}

/** "📷 Photo", "💟 Sticker", "📷 صورة": the app's stand-in text for a picture, hidden once the picture itself shows. */
private fun isPicturePlaceholder(text: String): Boolean {
    val words = text.split(Regex("\\s+")).filter { word -> word.any(Char::isLetterOrDigit) }
    return words.size <= 1
}

private object HubMediaFailed

/** Decoded pictures, so scrolling back through a chat doesn't decode them again. Animated ones aren't kept. */
private val hubPictureCache = object : LruCache<String, Bitmap>(32 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
}

private fun decodeHubMedia(file: File, maxEdge: Int): Any {
    val cacheKey = "${file.name}@$maxEdge"
    hubPictureCache.get(cacheKey)?.let { return it }
    return runCatching {
        val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
            val edge = maxOf(info.size.width, info.size.height)
            if (edge > maxEdge) {
                val scale = maxEdge.toFloat() / edge
                decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1), (info.size.height * scale).roundToInt().coerceAtLeast(1))
            }
        }
        when (drawable) {
            is AnimatedImageDrawable -> drawable.apply { repeatCount = AnimatedImageDrawable.REPEAT_INFINITE }
            is BitmapDrawable -> drawable.bitmap.also { hubPictureCache.put(cacheKey, it) }
            else -> drawable.toBitmap().also { hubPictureCache.put(cacheKey, it) }
        }
    }.getOrElse { HubMediaFailed }
}

/** Shows a kept photo or sticker. Animated stickers and GIFs play. */
@Composable
private fun HubMediaImage(
    file: File,
    contentScale: ContentScale,
    modifier: Modifier,
    description: String,
    maxEdge: Int = 1080
) {
    val plate = LocalNourColorPlate.current
    val picture by produceState<Any?>(hubPictureCache.get("${file.name}@$maxEdge"), file, maxEdge) {
        if (value == null) value = withContext(Dispatchers.IO) { decodeHubMedia(file, maxEdge) }
    }
    when (val p = picture) {
        is Bitmap -> Image(p.asImageBitmap(), description, modifier, contentScale = contentScale)
        is AnimatedImageDrawable -> AndroidView(
            factory = { context ->
                ImageView(context).apply {
                    contentDescription = description
                    scaleType = if (contentScale == ContentScale.Crop) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
                }
            },
            update = { view ->
                if (view.drawable !== p) view.setImageDrawable(p)
                p.start()
            },
            modifier = modifier
        )
        HubMediaFailed -> Box(modifier.background(Color.White.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.BrokenImage, "Picture no longer available", tint = plate.onSmokedMuted)
        }
        else -> Box(modifier.background(Color.White.copy(alpha = 0.06f)))
    }
}

/** Full-screen picture: pinch or double-tap to zoom, tap the background bar to close. */
@Composable
private fun HubMediaViewer(file: File, title: String, onOpenApp: (() -> Unit)?, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(file) {
                    detectTapGestures(onDoubleTap = {
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else scale = 2.5f
                    })
                }
                .pointerInput(file) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 6f)
                        offset = if (scale == 1f) Offset.Zero else offset + pan
                    }
                }
        ) {
            HubMediaImage(
                file,
                ContentScale.Fit,
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
                description = title,
                maxEdge = 2048
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Close picture", tint = Color.White) }
                Text(
                    title,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onOpenApp != null) {
                    TextButton(onClick = { onDismiss(); onOpenApp() }) { Text("Open in app", color = Color.White) }
                }
            }
        }
    }
}

@Composable
private fun HubReplyBar(hint: String, onSend: (String) -> Boolean) {
    val plate = LocalNourColorPlate.current
    var text by rememberSaveable { mutableStateOf("") }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            maxLines = 5,
            textStyle = TextStyle(color = plate.onSmoked, fontSize = 15.sp),
            cursorBrush = SolidColor(plate.seed),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .weight(1f)
                .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            decorationBox = { inner ->
                Box {
                    if (text.isEmpty()) Text(hint, color = plate.onSmokedMuted, fontSize = 15.sp, maxLines = 1)
                    inner()
                }
            }
        )
        Spacer(Modifier.width(8.dp))
        FilledIconButton(
            onClick = { if (onSend(text)) text = "" },
            enabled = text.isNotBlank(),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = plate.seed, contentColor = Color.Black)
        ) {
            Icon(Icons.AutoMirrored.Rounded.Send, "Send")
        }
    }
}

@Composable
private fun HubAvatar(packageName: String, avatar: Icon?, size: Dp, appLabel: String) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val person by produceState<ImageBitmap?>(null, avatar, px) {
        value = avatar?.let { icon ->
            withContext(Dispatchers.IO) {
                runCatching { icon.loadDrawable(context)?.toBitmap(px, px)?.asImageBitmap() }.getOrNull()
            }
        }
    }
    Box(Modifier.size(size)) {
        val photo = person
        if (photo != null) {
            Image(photo, appLabel, Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
            Box(
                Modifier.size(size * 0.42f).align(Alignment.BottomEnd).clip(CircleShape).background(Color.Black),
                contentAlignment = Alignment.Center
            ) { HubAppIcon(packageName, size * 0.38f, null) }
        } else {
            HubAppIcon(packageName, size, appLabel)
        }
    }
}

private val iconCache = LruCache<String, ImageBitmap>(96)
private val labelCache = ConcurrentHashMap<String, String>()

@Composable
private fun HubAppIcon(packageName: String, size: Dp, description: String?) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val cacheKey = "$packageName@$px"
    val icon by produceState<ImageBitmap?>(iconCache.get(cacheKey), cacheKey) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    context.packageManager.getApplicationIcon(packageName).toBitmap(px, px).asImageBitmap()
                }.getOrNull()
            }?.also { iconCache.put(cacheKey, it) }
        }
    }
    icon?.let { Image(it, description, Modifier.size(size)) } ?: Box(Modifier.size(size))
}

@Composable
private fun rememberAppLabel(packageName: String): String {
    val context = LocalContext.current
    return remember(packageName) {
        labelCache.getOrPut(packageName) {
            runCatching {
                val pm = context.packageManager
                pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
            }.getOrDefault(packageName)
        }
    }
}

@Composable
private fun rememberMinuteClock() = produceState(System.currentTimeMillis()) {
    while (true) {
        delay(30_000L)
        value = System.currentTimeMillis()
    }
}

private fun hubTime(context: Context, timestamp: Long): String {
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when {
        date == today -> android.text.format.DateFormat.getTimeFormat(context).format(Date(timestamp))
        date == today.minusDays(1) -> "Yesterday"
        date.isAfter(today.minusDays(7)) -> date.format(DateTimeFormatter.ofPattern("EEE"))
        else -> date.format(DateTimeFormatter.ofPattern("d MMM"))
    }
}

private fun dayLabel(timestamp: Long): String {
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM"))
    }
}

private fun tomorrowMorning(): Long =
    LocalDate.now().plusDays(1).atTime(8, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
