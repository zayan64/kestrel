package io.github.zayan64.kestrel.ui

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.zayan64.kestrel.KestrelApp
import io.github.zayan64.kestrel.PrivacyConfig
import io.github.zayan64.kestrel.R
import io.github.zayan64.kestrel.data.DohProvider
import io.github.zayan64.kestrel.data.SearchEngine
import io.github.zayan64.kestrel.data.UrlSanitizer
import io.github.zayan64.kestrel.engine.BrowserTab
import io.github.zayan64.kestrel.engine.TabManager
import org.mozilla.geckoview.GeckoView

private val BgDeep = Color(0xFF0B111A)
private val BarBg = Color(0xFF121A26)
private val PillBg = Color(0xFF1B2738)
private val CardBg = Color(0xFF151F2E)
private val AccentBlue = Color(0xFF38BDF8)
private val AccentPrivate = Color(0xFFB388FF)
private val TextPrimary = Color(0xFFE2E8F0)
private val TextMuted = Color(0xFF94A3B8)

private data class QuickLink(val label: String, val url: String)

private val DEFAULT_QUICK_LINKS = listOf(
    QuickLink("DuckDuckGo", "https://duckduckgo.com"),
    QuickLink("Wikipedia", "https://en.wikipedia.org"),
    QuickLink("GitHub", "https://github.com"),
    QuickLink("Reddit", "https://old.reddit.com"),
    QuickLink("YouTube", "https://m.youtube.com"),
    QuickLink("Proton", "https://proton.me")
)

@Composable
fun BrowserScreen(
    app: KestrelApp,
    tabManager: TabManager,
    activeTab: BrowserTab,
    lastCrashLog: String? = null,
    onClearCrashLog: () -> Unit = {},
    onClearAndExit: () -> Unit = {}
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val dataStore = tabManager.dataStore

    var isBarFocused by remember { mutableStateOf(false) }
    var urlInput by remember(activeTab.id) { mutableStateOf(if (activeTab.isNewTab) "" else activeTab.url) }
    var showTabsSheet by remember { mutableStateOf(false) }
    var showLibrarySheet by remember { mutableStateOf(false) }
    var showShieldSheet by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showCrashDialog by remember { mutableStateOf(false) }
    var dragAccum by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(activeTab.url, isBarFocused) {
        if (!isBarFocused) {
            urlInput = if (activeTab.isNewTab) "" else activeTab.url
        }
    }

    val accent = if (activeTab.isPrivate) AccentPrivate else AccentBlue
    val tabCount = tabManager.tabs.size
    val activeSession = if (activeTab.isNewTab) null else activeTab.session?.takeIf { it.isOpen }
    val isBookmarked = !activeTab.isNewTab && dataStore.isBookmarked(activeTab.url)
    val suggestions = remember(urlInput, isBarFocused, dataStore.bookmarks.size, dataStore.history.size) {
        if (isBarFocused && urlInput.isNotBlank()) dataStore.suggestions(urlInput, limit = 5) else emptyList()
    }

    LaunchedEffect(activeTab.id, activeTab.isNewTab) {
        if (!activeTab.isNewTab && activeTab.session?.isOpen != true) {
            tabManager.ensureSession(activeTab)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDeep)
            .let { mod ->
                if (tabManager.isFullscreen || tabManager.isInPip) mod else mod.statusBarsPadding().navigationBarsPadding().imePadding()
            }
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(BgDeep)
        ) {
            // Single persistent GeckoView backed by TextureView (avoids blank SurfaceView compositing inside Compose).
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    GeckoView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW)
                        coverUntilFirstPaint(0xFF0B111A.toInt())
                    }
                },
                update = { view ->
                    val shouldShow = !activeTab.isNewTab && activeSession != null
                    val targetVis = if (shouldShow) View.VISIBLE else View.INVISIBLE
                    if (view.visibility != targetVis) {
                        view.visibility = targetVis
                    }
                    if (!shouldShow) {
                        if (view.session != null) {
                            view.releaseSession()
                        }
                    } else if (activeSession != null && view.session !== activeSession && activeSession.isOpen) {
                        if (view.session != null) {
                            view.releaseSession()
                        }
                        view.coverUntilFirstPaint(0xFF0B111A.toInt())
                        view.setSession(activeSession)
                    }
                },
                onRelease = { view ->
                    if (view.session != null) {
                        view.releaseSession()
                    }
                }
            )

            if (activeTab.isNewTab) {
                val quickLinks = if (dataStore.bookmarks.isNotEmpty()) {
                    dataStore.bookmarks.take(6).map { QuickLink(it.title.take(18), it.url) }
                } else {
                    DEFAULT_QUICK_LINKS
                }
                StartPage(
                    isPrivate = activeTab.isPrivate,
                    searchEngineName = dataStore.settings.searchEngine.label,
                    quickLinks = quickLinks,
                    accent = accent,
                    onSearchOrOpen = { query ->
                        focusManager.clearFocus()
                        tabManager.navigate(activeTab, query)
                    }
                )
            }

            // Overlay suggestions & find bar inside Box so GeckoView TextureView NEVER resizes (eliminates resize flicker!)
            if (!tabManager.isFullscreen && !tabManager.isInPip) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                ) {
                    if (suggestions.isNotEmpty()) {
                Surface(
                    color = BarBg,
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(thickness = 0.5.dp, color = Color(0xFF223045))
                        suggestions.forEach { (url, title) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        focusManager.clearFocus()
                                        tabManager.navigate(activeTab, url)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        color = TextPrimary,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = url,
                                        color = TextMuted,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Find in page bar
            if (tabManager.isFindVisible) {
                Surface(color = BarBg, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = PillBg,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    if (tabManager.findQuery.isEmpty()) {
                                        Text("Find in page...", color = TextMuted, fontSize = 13.sp)
                                    }
                                    BasicTextField(
                                        value = tabManager.findQuery,
                                        onValueChange = { tabManager.performFind(it, backwards = false) },
                                        singleLine = true,
                                        textStyle = TextStyle(color = TextPrimary, fontSize = 13.sp),
                                        cursorBrush = SolidColor(accent),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(
                                            onSearch = { tabManager.performFind(tabManager.findQuery, backwards = false) }
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                if (tabManager.findTotal > 0) {
                                    Text(
                                        text = "${tabManager.findCurrent}/${tabManager.findTotal}",
                                        color = TextMuted,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = { tabManager.performFind(tabManager.findQuery, backwards = true) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous", tint = TextPrimary)
                        }
                        IconButton(
                            onClick = { tabManager.performFind(tabManager.findQuery, backwards = false) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next", tint = TextPrimary)
                        }
                        IconButton(
                            onClick = { tabManager.closeFind() },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close find", tint = TextPrimary)
                        }
                    }
                }
                }
            }
            }
        }

        if (!tabManager.isFullscreen && !tabManager.isInPip) {
            // Bottom browser chrome with swipe-to-switch-tab gesture
            Surface(
                color = BarBg,
                tonalElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(tabCount) {
                        detectHorizontalDragGestures(
                            onDragStart = { dragAccum = 0f },
                            onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                            onDragEnd = {
                                if (dragAccum > 120f) tabManager.switchRelativeTab(-1)
                                else if (dragAccum < -120f) tabManager.switchRelativeTab(1)
                                dragAccum = 0f
                            }
                        )
                    }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    LoadingProgressBar(tab = activeTab, accent = accent)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (activeTab.canGoBack) {
                                    activeTab.session?.goBack()
                                } else if (!activeTab.isNewTab) {
                                    tabManager.goHome(activeTab)
                                }
                            },
                            enabled = activeTab.canGoBack || !activeTab.isNewTab,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = if (activeTab.canGoBack || !activeTab.isNewTab) TextPrimary else TextMuted.copy(alpha = 0.35f),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Surface(
                            color = PillBg,
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(
                                width = 1.dp,
                                color = when {
                                    isBarFocused -> accent
                                    activeTab.isPrivate -> AccentPrivate.copy(alpha = 0.45f)
                                    else -> Color(0xFF283850)
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .padding(horizontal = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (activeTab.isPrivate) Icons.Default.Lock else Icons.Default.Shield,
                                    contentDescription = "Kestrel Shield",
                                    tint = accent,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { showShieldSheet = true }
                                )
                                Spacer(Modifier.width(8.dp))

                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    val displayText = if (isBarFocused) {
                                        urlInput
                                    } else {
                                        if (activeTab.isNewTab) "" else activeTab.displayHost
                                    }

                                    if (displayText.isEmpty() && !isBarFocused) {
                                        Text(
                                            text = if (activeTab.isPrivate) "Search privately..." else "Search or enter URL",
                                            color = TextMuted,
                                            fontSize = 14.sp,
                                            maxLines = 1
                                        )
                                    }

                                    BasicTextField(
                                        value = if (isBarFocused) urlInput else displayText,
                                        onValueChange = { urlInput = it },
                                        singleLine = true,
                                        textStyle = TextStyle(color = TextPrimary, fontSize = 14.sp),
                                        cursorBrush = SolidColor(accent),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                        keyboardActions = KeyboardActions(
                                            onGo = {
                                                focusManager.clearFocus()
                                                tabManager.navigate(activeTab, urlInput)
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { state ->
                                                isBarFocused = state.isFocused
                                                if (state.isFocused) {
                                                    urlInput = if (activeTab.isNewTab) "" else activeTab.url
                                                }
                                            }
                                    )
                                }

                                if (isBarFocused && urlInput.isNotEmpty()) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear",
                                        tint = TextMuted,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clickable { urlInput = "" }
                                    )
                                } else if (!isBarFocused && !activeTab.isNewTab) {
                                    Icon(
                                        imageVector = if (activeTab.progress in 1..99) Icons.Default.Close else Icons.Default.Refresh,
                                        contentDescription = if (activeTab.progress in 1..99) "Stop" else "Reload",
                                        tint = TextMuted,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clickable {
                                                tabManager.reloadOrStop(activeTab)
                                            }
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.5.dp, accent),
                            color = Color.Transparent,
                            modifier = Modifier
                                .padding(horizontal = 6.dp)
                                .size(26.dp)
                                .clickable { showTabsSheet = true }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (tabCount > 99) "∞" else tabCount.toString(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { showMenu = true },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "Menu",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false }
                            ) {
                                if (!activeTab.isNewTab) {
                                    DropdownMenuItem(
                                        text = { Text(if (activeTab.progress in 1..99) "Stop" else "Reload") },
                                        leadingIcon = {
                                            Icon(
                                                if (activeTab.progress in 1..99) Icons.Default.Close else Icons.Default.Refresh,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            tabManager.reloadOrStop(activeTab)
                                        }
                                    )
                                }
                                if (activeTab.canGoForward) {
                                    DropdownMenuItem(
                                        text = { Text("Forward") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            activeTab.session?.goForward()
                                        }
                                    )
                                }
                                if (!activeTab.isNewTab) {
                                    DropdownMenuItem(
                                        text = { Text(if (isBookmarked) "Remove Bookmark" else "Bookmark Page") },
                                        leadingIcon = {
                                            Icon(
                                                if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            val added = dataStore.toggleBookmark(activeTab.url, activeTab.displayTitle)
                                            Toast.makeText(
                                                context,
                                                if (added) "Bookmarked" else "Bookmark removed",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Find in Page") },
                                        leadingIcon = { Icon(Icons.Default.FindInPage, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            tabManager.openFind()
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Bookmarks & History") },
                                    leadingIcon = { Icon(Icons.Default.Bookmarks, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        showLibrarySheet = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Downloads") },
                                    leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        runCatching {
                                            context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("New Tab") },
                                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        tabManager.openTab(isPrivate = false, select = true)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("New Private Tab") },
                                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        tabManager.openTab(isPrivate = true, select = true)
                                    }
                                )
                                if (!activeTab.isNewTab) {
                                    DropdownMenuItem(
                                        text = { Text("Home") },
                                        leadingIcon = { Icon(Icons.Default.Home, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            tabManager.goHome(activeTab)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (activeTab.desktopMode) "Mobile Site" else "Desktop Site") },
                                        leadingIcon = { Icon(Icons.Default.DesktopWindows, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            tabManager.toggleDesktopMode(activeTab)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Copy URL") },
                                        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            copyText(context, "URL", UrlSanitizer.sanitize(activeTab.url))
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Share") },
                                        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            shareUrl(context, UrlSanitizer.sanitize(activeTab.url))
                                        }
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Clear Site Data") },
                                    leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        tabManager.clearAllSiteDataAndReload { ok ->
                                            Toast.makeText(
                                                context,
                                                if (ok) "Cookies & site data cleared" else "Failed to clear site data",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Clear & Exit") },
                                    leadingIcon = { Icon(Icons.Default.Close, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        onClearAndExit()
                                    }
                                )
                                if (!lastCrashLog.isNullOrBlank()) {
                                    DropdownMenuItem(
                                        text = { Text("View Last Crash Log") },
                                        leadingIcon = { Icon(Icons.Default.BugReport, contentDescription = null) },
                                        onClick = {
                                            showMenu = false
                                            showCrashDialog = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTabsSheet) {
        TabsSheet(
            tabManager = tabManager,
            onDismiss = { showTabsSheet = false }
        )
    }

    if (showLibrarySheet) {
        LibrarySheet(
            dataStore = dataStore,
            onOpenUrl = { url -> tabManager.navigate(activeTab, url) },
            onDismiss = { showLibrarySheet = false }
        )
    }

    if (showShieldSheet) {
        ShieldAndSettingsSheet(
            app = app,
            tabManager = tabManager,
            tab = activeTab,
            accent = accent,
            onClearAndReload = {
                tabManager.clearAllSiteDataAndReload { ok ->
                    Toast.makeText(
                        context,
                        if (ok) "Site data cleared" else "Failed to clear site data",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                showShieldSheet = false
            },
            onDismiss = { showShieldSheet = false }
        )
    }

    tabManager.pendingPermission?.let { req ->
        AlertDialog(
            onDismissRequest = { tabManager.respondToPendingPermission(false) },
            title = { Text("Site Permission") },
            text = { Text("Allow ${req.host} to use ${req.label}?") },
            confirmButton = {
                TextButton(onClick = { tabManager.respondToPendingPermission(true) }) {
                    Text("Allow")
                }
            },
            dismissButton = {
                TextButton(onClick = { tabManager.respondToPendingPermission(false) }) {
                    Text("Deny")
                }
            }
        )
    }

    if (showCrashDialog && !lastCrashLog.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = { showCrashDialog = false },
            title = { Text("Last Crash Log") },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = lastCrashLog,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    copyText(context, "Kestrel Crash Log", lastCrashLog)
                    showCrashDialog = false
                }) { Text("Copy") }
            },
            dismissButton = {
                TextButton(onClick = {
                    onClearCrashLog()
                    showCrashDialog = false
                }) { Text("Clear") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StartPage(
    isPrivate: Boolean,
    searchEngineName: String,
    quickLinks: List<QuickLink>,
    accent: Color,
    onSearchOrOpen: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDeep)
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_launcher_foreground),
            contentDescription = "Kestrel",
            modifier = Modifier.size(92.dp)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (isPrivate) "Kestrel Private" else "Kestrel",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (isPrivate) {
                "Strict protection • Session wiped on close"
            } else {
                "Strict ETP • dFPI • GPC • Swipe pill to switch tabs"
            },
            fontSize = 12.sp,
            color = TextMuted
        )

        Spacer(Modifier.height(28.dp))

        Surface(
            color = PillBg,
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = if (isPrivate) "Search privately with $searchEngineName..." else "Search with $searchEngineName or enter URL...",
                            color = TextMuted,
                            fontSize = 14.sp,
                            maxLines = 1
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = TextPrimary, fontSize = 15.sp),
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                if (query.isNotBlank()) onSearchOrOpen(query)
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear",
                        tint = TextMuted,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { query = "" }
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            quickLinks.forEach { link ->
                Surface(
                    color = CardBg,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFF223045)),
                    modifier = Modifier.clickable { onSearchOrOpen(link.url) }
                ) {
                    Text(
                        text = link.label,
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ShieldAndSettingsSheet(
    app: KestrelApp,
    tabManager: TabManager,
    tab: BrowserTab,
    accent: Color,
    onClearAndReload: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val dataStore = tabManager.dataStore
    val st = dataStore.settings
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BarBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Kestrel Shield & Settings",
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp
                    )
                    Text(
                        text = when {
                            tab.isNewTab -> "New Tab"
                            tab.isExtensionPage -> "${tab.displayHost} • Internal Extension"
                            else -> "${tab.displayHost} • ${if (tab.isSecure) "HTTPS" else "HTTP"}"
                        },
                        color = TextMuted,
                        fontSize = 12.sp
                    )
                }
            }

            if (!tab.isNewTab && !tab.isExtensionPage && tab.displayHost.isNotBlank()) {
                val isExempt = dataStore.isHostExempt(tab.displayHost)
                Spacer(Modifier.height(12.dp))
                ToggleRow(
                    title = "Shield on ${tab.displayHost}",
                    subtitle = if (isExempt) "Disabled for this site (compatibility mode)" else "Strict tracking protection active",
                    checked = !isExempt,
                    onCheckedChange = {
                        val nowExempt = tabManager.toggleSiteShieldException(tab)
                        Toast.makeText(
                            context,
                            if (nowExempt) "Shield paused for ${tab.displayHost}" else "Shield enabled for ${tab.displayHost}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
                val jsDisabled = dataStore.isJsDisabled(tab.displayHost)
                ToggleRow(
                    title = "JavaScript on ${tab.displayHost}",
                    subtitle = if (jsDisabled) "Blocked for this site" else "Allowed for this site",
                    checked = !jsDisabled,
                    onCheckedChange = {
                        val nowDisabled = tabManager.toggleSiteJavaScript(tab)
                        Toast.makeText(
                            context,
                            if (nowDisabled) "JS blocked on ${tab.displayHost}" else "JS enabled on ${tab.displayHost}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )
            }

            Spacer(Modifier.height(14.dp))
            Text("Search Engine", color = TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchEngine.entries.forEach { engine ->
                    FilterChip(
                        selected = st.searchEngine == engine,
                        onClick = { dataStore.updateSettings { it.copy(searchEngine = engine) } },
                        label = { Text(engine.label, fontSize = 12.sp) }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            ToggleRow(
                title = "WebRTC Leak Hardening",
                subtitle = "Restricts local/host IPs (applies on restart)",
                checked = st.webrtcHardening,
                onCheckedChange = { checked ->
                    val updated = st.copy(webrtcHardening = checked)
                    dataStore.updateSettings { updated }
                    PrivacyConfig.writeRuntimeConfigYaml(context, updated)
                }
            )
            ToggleRow(
                title = "Disable WebRTC Completely",
                subtitle = "Blocks all WebRTC IPs (breaks video/voice calls; restart)",
                checked = st.disableWebRtc,
                onCheckedChange = { checked ->
                    val updated = st.copy(disableWebRtc = checked)
                    dataStore.updateSettings { updated }
                    PrivacyConfig.writeRuntimeConfigYaml(context, updated)
                }
            )
            ToggleRow(
                title = "HTTPS-Only Mode",
                subtitle = "Enforces HTTPS upgrades (applies on restart)",
                checked = st.httpsOnly,
                onCheckedChange = { checked ->
                    val updated = st.copy(httpsOnly = checked)
                    dataStore.updateSettings { updated }
                    PrivacyConfig.writeRuntimeConfigYaml(context, updated)
                }
            )
            Spacer(Modifier.height(10.dp))
            Text("DNS-over-HTTPS (DoH)", color = TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DohProvider.entries.forEach { provider ->
                    FilterChip(
                        selected = st.dohProvider == provider,
                        onClick = {
                            val updated = st.copy(dohProvider = provider)
                            dataStore.updateSettings { updated }
                            PrivacyConfig.writeRuntimeConfigYaml(context, updated)
                            Toast.makeText(context, "DoH: ${provider.label} (restart to apply)", Toast.LENGTH_SHORT).show()
                        },
                        label = { Text(provider.label, fontSize = 12.sp) }
                    )
                }
            }
            if (st.dohProvider == DohProvider.CUSTOM) {
                var customDohDraft by remember(st.customDohUri) { mutableStateOf(st.customDohUri) }
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = PillBg,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (customDohDraft.isEmpty()) {
                            Text("https://dns.example/dns-query", color = TextMuted, fontSize = 12.sp)
                        }
                        BasicTextField(
                            value = customDohDraft,
                            onValueChange = { customDohDraft = it },
                            singleLine = true,
                            textStyle = TextStyle(color = TextPrimary, fontSize = 12.sp),
                            cursorBrush = SolidColor(accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    val updated = st.copy(customDohUri = customDohDraft.trim())
                                    dataStore.updateSettings { updated }
                                    PrivacyConfig.writeRuntimeConfigYaml(context, updated)
                                    Toast.makeText(context, "Custom DoH saved (restart to apply)", Toast.LENGTH_SHORT).show()
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            if (st.dohProvider != DohProvider.OFF) {
                ToggleRow(
                    title = "Strict DoH Only (No Fallback)",
                    subtitle = "Blocks DNS leaks to ISP (network.trr.mode = 3; restart)",
                    checked = st.dohStrict,
                    onCheckedChange = { checked ->
                        val updated = st.copy(dohStrict = checked)
                        dataStore.updateSettings { updated }
                        PrivacyConfig.writeRuntimeConfigYaml(context, updated)
                    }
                )
            }
            Spacer(Modifier.height(8.dp))
            ToggleRow(
                title = "Strip Tracking Parameters",
                subtitle = "Removes utm_*, fbclid, gclid, igshid, etc.",
                checked = st.stripTrackingParams,
                onCheckedChange = { checked ->
                    dataStore.updateSettings { it.copy(stripTrackingParams = checked) }
                }
            )
            ToggleRow(
                title = "Resist Fingerprinting (RFP)",
                subtitle = "Stronger anti-fingerprinting (may force light/UTC; restart)",
                checked = st.resistFingerprinting,
                onCheckedChange = { checked ->
                    val updated = st.copy(resistFingerprinting = checked)
                    dataStore.updateSettings { updated }
                    PrivacyConfig.writeRuntimeConfigYaml(context, updated)
                }
            )
            ToggleRow(
                title = "Safe Browsing (Phishing/Malware)",
                subtitle = "Off by default for privacy (LibreWolf stance); restart",
                checked = st.safeBrowsingEnabled,
                onCheckedChange = { checked ->
                    dataStore.updateSettings { it.copy(safeBrowsingEnabled = checked) }
                }
            )
            ToggleRow(
                title = "Clear History & Site Data on Exit",
                subtitle = "Wipes browsing history & cookies when closing Kestrel",
                checked = st.clearOnExit,
                onCheckedChange = { checked ->
                    dataStore.updateSettings { it.copy(clearOnExit = checked) }
                }
            )
            ToggleRow(
                title = "Smooth Scrolling & Overscroll",
                subtitle = "APZ overscroll + smooth scroll (applies on restart)",
                checked = st.smoothScroll,
                onCheckedChange = { checked ->
                    val updated = st.copy(smoothScroll = checked)
                    dataStore.updateSettings { updated }
                    PrivacyConfig.writeRuntimeConfigYaml(context, updated)
                }
            )

            Spacer(Modifier.height(12.dp))
            Text(
                text = "uBlock Origin • ${app.ublockStatus}",
                color = if (app.ublockExtension != null) AccentBlue else TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            val dashboardUrl = app.getUBlockDashboardUrl()
            if (dashboardUrl != null) {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        tabManager.openTab(url = dashboardUrl, isPrivate = false, select = true)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open uBlock Origin Dashboard")
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Tip: Enable EasyList Cookie & Annoyances in Filter Lists to block cookie popups.",
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = {
                    Toast.makeText(context, "Checking uBlock Origin...", Toast.LENGTH_SHORT).show()
                    app.installUBlockOrigin { msg ->
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (app.ublockExtension != null) "Check for uBlock Update" else "Install uBlock Origin"
                )
            }

            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onClearAndReload,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = BgDeep),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Clear Cookies & Site Data", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = TextPrimary, fontSize = 14.sp)
            Text(text = subtitle, color = TextMuted, fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun copyText(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
}

private fun shareUrl(context: Context, url: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
    }
    context.startActivity(Intent.createChooser(sendIntent, "Share link"))
}

@Composable
private fun LoadingProgressBar(tab: BrowserTab, accent: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp)
    ) {
        HorizontalDivider(
            thickness = 0.5.dp,
            color = if (tab.isPrivate) AccentPrivate.copy(alpha = 0.35f) else Color(0xFF223045),
            modifier = Modifier.align(Alignment.BottomCenter)
        )
        if (!tab.isNewTab && tab.progress in 1..99) {
            LinearProgressIndicator(
                progress = { tab.progress / 100f },
                color = accent,
                trackColor = Color.Transparent,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
