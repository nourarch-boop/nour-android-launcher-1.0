package com.nour.launcher.feature.search

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nour.launcher.core.model.AppInfo
import com.nour.launcher.core.model.LauncherSettingsState
import com.nour.launcher.core.ui.FramelessAppIcon
import com.nour.launcher.core.ui.LocalNourColorPlate
import com.nour.launcher.feature.home.workspaceAppDrag
import kotlinx.coroutines.delay

/**
 * Swipe-Down Universal Search Overlay:
 * - Auto-focuses keyboard immediately on pull-down
 * - Ranked app matches and local contact results from the same query
 * - Press Enter/Search on keyboard to launch the top result immediately
 */
@Composable
internal fun UniversalSearchOverlay(
    visible: Boolean,
    searchIndex: LauncherAppSearchIndex,
    recentResults: RecentSearchResults,
    canSearchContacts: Boolean,
    onRequestContactsAccess: () -> Unit,
    settings: LauncherSettingsState,
    onLaunchApp: (AppInfo) -> Unit,
    dragging: Boolean,
    onAddToHome: (AppInfo) -> Unit,
    onStartDrag: (AppInfo, Offset) -> Unit,
    onMoveDrag: (Offset) -> Unit,
    onEndDrag: (Boolean?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val plate = LocalNourColorPlate.current
    val context = LocalContext.current
    val contactSearch = remember(context) { LauncherContactSearch(context.contentResolver) }
    var query by remember(visible) { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val iconPixels = with(LocalDensity.current) { 38.dp.roundToPx() }
    val dismissSearch = {
        keyboard?.hide()
        onDismiss()
    }

    fun launchFromSearch(app: AppInfo) {
        recentResults.record(SearchHistoryItem.App(app.key))
        dismissSearch()
        onLaunchApp(app)
    }

    fun addToHome(app: AppInfo) {
        recentResults.record(SearchHistoryItem.App(app.key))
        dismissSearch()
        onAddToHome(app)
    }

    fun openContact(contact: SearchContact) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, contact.lookupUri))
            recentResults.record(SearchHistoryItem.Contact(contact.lookupUri))
            dismissSearch()
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "Couldn't open contact", Toast.LENGTH_SHORT).show()
        } catch (_: SecurityException) {
            Toast.makeText(context, "Couldn't open contact", Toast.LENGTH_SHORT).show()
        }
    }

    @Composable
    fun Modifier.dragSearchApp(app: AppInfo): Modifier = workspaceAppDrag(
        app = app,
        onTap = { launchFromSearch(app) },
        onStart = { result, position ->
            focusManager.clearFocus(force = true)
            keyboard?.hide()
            onStartDrag(result, position)
        },
        onMove = onMoveDrag,
        onEnd = onEndDrag
    )

    BackHandler(enabled = visible, onBack = dismissSearch)

    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = fadeOut(tween(80)),
        // Keep the result under the pointer mounted until the drop is resolved.
        modifier = modifier.fillMaxSize().alpha(if (dragging) 0f else 1f)
    ) {
        val history = recentResults.items
        val appByKey = remember(searchIndex) { searchIndex.apps.associateBy { it.key } }
        var recentContacts by remember(visible, history, canSearchContacts) {
            mutableStateOf<Map<Uri, SearchContact>>(emptyMap())
        }
        LaunchedEffect(visible, history, canSearchContacts, query.isBlank()) {
            if (visible && canSearchContacts && query.isBlank()) {
                recentContacts = contactSearch.resolveRecentContacts(history.filterIsInstance<SearchHistoryItem.Contact>().map { it.uri })
            }
        }
        val recentItems = if (query.isBlank()) {
            history.filter { item ->
                when (item) {
                    is SearchHistoryItem.App -> item.key in appByKey
                    is SearchHistoryItem.Contact -> item.uri in recentContacts
                }
            }
        } else emptyList()
        val results = remember(query, searchIndex, history) {
            if (query.isBlank()) {
                val recentAppKeys = history.filterIsInstance<SearchHistoryItem.App>().map { it.key }.toSet()
                searchIndex.apps.asSequence().filterNot { it.key in recentAppKeys }.take(12).toList()
            } else searchIndex.search(query)
        }
        var contacts by remember(query, canSearchContacts) { mutableStateOf<List<SearchContact>>(emptyList()) }
        var searchingContacts by remember(query, canSearchContacts) {
            mutableStateOf(canSearchContacts && query.isNotBlank())
        }
        LaunchedEffect(visible, query, canSearchContacts) {
            if (visible && searchingContacts) {
                delay(90)
                contacts = contactSearch.search(query)
                searchingContacts = false
            }
        }
        val listState = rememberLazyListState()
        LaunchedEffect(visible, dragging) {
            if (visible && !dragging) {
                focusRequester.requestFocus()
                keyboard?.show()
            }
        }
        LaunchedEffect(query) {
            listState.scrollToItem(0)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xE6080E12))
                .clickable(onClick = dismissSearch)
                .statusBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search apps & contacts…", fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = plate.seed) },
                trailingIcon = {
                    IconButton(onClick = {
                        if (query.isNotEmpty()) query = "" else dismissSearch()
                    }) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = if (query.isNotEmpty()) "Clear search" else "Close search",
                            tint = Color.White
                        )
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(
                    onGo = {
                        if (query.isNotBlank()) {
                            val app = results.firstOrNull()
                            if (app != null) {
                                launchFromSearch(app)
                            } else {
                                contacts.firstOrNull()?.let(::openContact)
                            }
                        }
                    }
                ),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .clickable(enabled = false) {}
            )

            Spacer(Modifier.height(8.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
                userScrollEnabled = !dragging
            ) {
                if (recentItems.isNotEmpty()) {
                    item(key = "recent") {
                        SearchSectionLabel("Recent")
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val width = ((maxWidth - 18.dp) / RecentSearchResults.LIMIT).coerceAtLeast(0.dp)
                            val iconSize = minOf(50.dp, width)
                            val pixels = with(LocalDensity.current) { iconSize.roundToPx().coerceAtLeast(1) }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                recentItems.forEach { item ->
                                    when (item) {
                                        is SearchHistoryItem.App -> {
                                            val app = appByKey[item.key] ?: return@forEach
                                            RecentSearchTile(app.label, Modifier.width(width).dragSearchApp(app)) {
                                                FramelessAppIcon(
                                                    drawable = app.icon,
                                                    contentDescription = app.label,
                                                    widthPx = pixels,
                                                    heightPx = pixels,
                                                    iconShape = settings.iconShape,
                                                    homeStyle = settings.homeStylePreset,
                                                    accentColor = plate.seed
                                                )
                                            }
                                        }
                                        is SearchHistoryItem.Contact -> {
                                            val contact = recentContacts[item.uri] ?: return@forEach
                                            RecentSearchTile(
                                                contact.name,
                                                Modifier.width(width).clickable { openContact(contact) }
                                            ) {
                                                ContactAvatar(contact.thumbnailUri, contactSearch, iconSize)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (results.isNotEmpty()) item(key = "suggested_apps_heading") { SearchSectionLabel("Apps") }
                }
                if (!canSearchContacts && query.isNotBlank()) {
                    item(key = "contacts_permission") {
                        TextButton(onClick = onRequestContactsAccess) { Text("Allow contacts access") }
                    }
                }
                if (contacts.isNotEmpty()) {
                    item(key = "contacts_heading") { SearchSectionLabel("Contacts") }
                    items(contacts, key = { "contact:${it.lookupUri}" }) { contact ->
                        Row(
                            Modifier.fillMaxWidth().clickable { openContact(contact) }
                                .padding(start = 8.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ContactAvatar(contact.thumbnailUri, contactSearch)
                            Text(
                                contact.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (results.isNotEmpty()) item(key = "apps_heading") { SearchSectionLabel("Apps") }
                }
                if (results.isEmpty() && contacts.isEmpty() && query.isNotBlank() && !searchingContacts) {
                    item(key = "empty") {
                        Text(
                            if (canSearchContacts) "No apps or contacts found" else "No apps found",
                            color = plate.onSmokedMuted, fontSize = 14.sp
                        )
                    }
                }
                items(results, key = { "app:${it.key}" }) { app ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .dragSearchApp(app)
                            .padding(start = 8.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FramelessAppIcon(
                            drawable = app.icon,
                            contentDescription = app.label,
                            widthPx = iconPixels,
                            heightPx = iconPixels,
                            iconShape = settings.iconShape,
                            homeStyle = settings.homeStylePreset,
                            accentColor = plate.seed
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(app.category.displayName, color = plate.onSmokedMuted, fontSize = 11.sp)
                        }
                        IconButton(onClick = { addToHome(app) }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add ${app.label} to Home", tint = plate.seed)
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun ContactAvatar(thumbnailUri: Uri?, contactSearch: LauncherContactSearch, size: Dp = 38.dp) {
    val plate = LocalNourColorPlate.current
    var photo by remember(thumbnailUri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(thumbnailUri, contactSearch) {
        if (thumbnailUri != null) photo = contactSearch.loadPhoto(thumbnailUri)?.asImageBitmap()
    }

    Box(
        Modifier.size(size).clip(CircleShape).background(plate.smokedSurface),
        contentAlignment = Alignment.Center
    ) {
        val image = photo
        if (image != null) {
            Image(image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(Icons.Rounded.Person, contentDescription = null, tint = plate.onSmokedMuted)
        }
    }
}

@Composable
private fun RecentSearchTile(name: String, modifier: Modifier, icon: @Composable () -> Unit) {
    Column(
        modifier.padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        icon()
        Text(
            name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SearchSectionLabel(title: String) {
    Text(
        title,
        color = LocalNourColorPlate.current.onSmokedMuted,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
    )
}
