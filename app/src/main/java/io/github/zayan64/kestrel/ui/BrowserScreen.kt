package io.github.zayan64.kestrel.ui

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
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Home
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import io.github.zayan64.kestrel.R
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

private val QUICK_LINKS = listOf(
    QuickLink("DuckDuckGo", "https://duckduckgo.com"),
    QuickLink("Wikipedia", "https://en.wikipedia.org"),
    QuickLink("GitHub", "https://github.com"),
    QuickLink("Reddit", "https://old.reddit.com"),
    QuickLink("YouTube", "https://m.youtube.com"),
    QuickLink("Proton", "https://proton.me")
)

@Composable
fun BrowserScreen(
    tabManager: TabManager,
    activeTab: BrowserTab,
    lastCrashLog: String? = null,
    onClearCrashLog: () -> Unit = {}
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var isBarFocused by remember { mutableStateOf(false) }
    var urlInput by remember(activeTab.id) { mutableStateOf(if (activeTab.isNewTab) "" else activeTab.url) }
    var showTabsSheet by remember { mutableStateOf(false) }
    var showShieldSheet by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showCrashDialog by remember { mutableStateOf(false) }

    LaunchedEffect(activeTab.url, isBarFocused) {
        if (!isBarFocused) {
            urlInput = if (activeTab.isNewTab) "" else activeTab.url
        }
    }

    val accent = if (activeTab.isPrivate) AccentPrivate else AccentBlue
    val tabCount = tabManager.tabs.size
    val activeSession = if (activeTab.isNewTab) null else activeTab.session?.takeIf { it.isOpen }

    LaunchedEffect(activeTab.id, activeTab.isNewTab) {
        if (!activeTab.isNewTab && activeTab.session?.isOpen != true) {
            tabManager.ensureSession(activeTab)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDeep)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(BgDeep)
        ) {
            // Single persistent GeckoView — never destroyed/recreated on Start Page or tab switches.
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
                    if (activeTab.isNewTab || activeSession == null) {
                        view.visibility = View.INVISIBLE
                        if (view.session != null) {
                            view.releaseSession()
                        }
                    } else {
                        view.visibility = View.VISIBLE
                        if (view.session !== activeSession && activeSession.isOpen) {
                            if (view.session != null) {
                                view.releaseSession()
                            }
                            view.coverUntilFirstPaint(0xFF0B111A.toInt())
                            view.setSession(activeSession)
                        }
                    }
                },
                onRelease = { view ->
                    if (view.session != null) {
                        view.releaseSession()
                    }
                }
            )

            if (activeTab.isNewTab) {
                StartPage(
                    isPrivate = activeTab.isPrivate,
                    accent = accent,
                    onSearchOrOpen = { query ->
                        focusManager.clearFocus()
                        tabManager.navigate(activeTab, query)
                    }
                )
            }
        }

        // Bottom browser chrome
        Surface(
            color = BarBg,
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!activeTab.isNewTab && activeTab.progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { activeTab.progress / 100f },
                        color = accent,
                        trackColor = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    )
                } else {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = if (activeTab.isPrivate) AccentPrivate.copy(alpha = 0.35f) else Color(0xFF223045)
                    )
                }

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

                    // Compact pill address bar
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
                                contentDescription = "Privacy Shield",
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
                                    textStyle = TextStyle(
                                        color = TextPrimary,
                                        fontSize = 14.sp
                                    ),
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
                            }
                        }
                    }

                    // Tab counter button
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
                                        val s = activeTab.session?.takeIf { it.isOpen } ?: return@DropdownMenuItem
                                        if (activeTab.progress in 1..99) s.stop() else s.reload()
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
                                        copyText(context, "URL", activeTab.url)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Share") },
                                    leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        shareUrl(context, activeTab.url)
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Clear Site Data") },
                                leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    tabManager.clearAllSiteData()
                                    activeTab.session?.takeIf { it.isOpen }?.reload()
                                    Toast.makeText(context, "Cookies & site data cleared", Toast.LENGTH_SHORT).show()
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

    if (showTabsSheet) {
        TabsSheet(
            tabManager = tabManager,
            onDismiss = { showTabsSheet = false }
        )
    }

    if (showShieldSheet) {
        ShieldBottomSheet(
            tab = activeTab,
            accent = accent,
            onClearAndReload = {
                tabManager.clearAllSiteData()
                activeTab.session?.takeIf { it.isOpen }?.reload()
                Toast.makeText(context, "Site data cleared", Toast.LENGTH_SHORT).show()
                showShieldSheet = false
            },
            onDismiss = { showShieldSheet = false }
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
                "Strict tracking protection • First-party cookie isolation"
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
                            text = if (isPrivate) "Search privately with DuckDuckGo..." else "Search or enter URL...",
                            color = TextMuted,
                            fontSize = 15.sp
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
            QUICK_LINKS.forEach { link ->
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShieldBottomSheet(
    tab: BrowserTab,
    accent: Color,
    onClearAndReload: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BarBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
                        text = "Kestrel Shield",
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp
                    )
                    Text(
                        text = if (tab.isNewTab) "New Tab" else tab.displayHost,
                        color = TextMuted,
                        fontSize = 12.sp
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            ShieldRow("Enhanced Tracking Protection", "Strict")
            ShieldRow("Cookie Isolation (dFPI)", "Active")
            ShieldRow("Global Privacy Control (GPC)", "On")
            ShieldRow("Fingerprinting & Cryptomining", "Blocked")
            ShieldRow("Connection", if (tab.isNewTab) "Local" else if (tab.isSecure) "HTTPS" else "HTTP")

            Spacer(Modifier.height(16.dp))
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
private fun ShieldRow(label: String, status: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = TextPrimary, fontSize = 14.sp)
        Text(text = status, color = AccentBlue, fontSize = 13.sp, fontWeight = FontWeight.Medium)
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
