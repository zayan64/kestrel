package io.github.zayan64.kestrel.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.zayan64.kestrel.engine.BrowserTab
import io.github.zayan64.kestrel.engine.TabManager
import org.mozilla.geckoview.GeckoView

private val PrivateAccent = Color(0xFFB388FF)

@Composable
fun BrowserScreen(
    tabManager: TabManager,
    activeTab: BrowserTab
) {
    val focusManager = LocalFocusManager.current
    var urlInput by remember(activeTab.id) { mutableStateOf(activeTab.url) }
    var showTabsSheet by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

    LaunchedEffect(activeTab.url) {
        urlInput = activeTab.url
    }

    val activeSession = remember(activeTab.id) {
        tabManager.ensureSession(activeTab)
    }

    val tabCount = tabManager.tabs.size
    val accent = if (activeTab.isPrivate) PrivateAccent else MaterialTheme.colorScheme.primary

    Scaffold(
        bottomBar = {
            Surface(
                tonalElevation = 4.dp,
                border = if (activeTab.isPrivate) BorderStroke(1.dp, PrivateAccent.copy(alpha = 0.5f)) else null
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (activeTab.progress in 1..99) {
                        LinearProgressIndicator(
                            progress = { activeTab.progress / 100f },
                            color = accent,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { activeSession.goBack() },
                            enabled = activeTab.canGoBack
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }

                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 2.dp),
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            leadingIcon = {
                                Icon(
                                    imageVector = if (activeTab.isPrivate) Icons.Default.Lock else Icons.Default.Shield,
                                    contentDescription = if (activeTab.isPrivate) "Private Tab" else "Privacy Shield",
                                    tint = accent
                                )
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    focusManager.clearFocus()
                                    tabManager.navigate(activeTab, urlInput)
                                }
                            )
                        )

                        // Tab switcher button with live count
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.5.dp, accent),
                            color = Color.Transparent,
                            modifier = Modifier
                                .padding(horizontal = 6.dp)
                                .size(28.dp)
                                .clickable { showTabsSheet = true }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (tabCount > 99) "∞" else tabCount.toString(),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                            }
                        }

                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Menu")
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false }
                            ) {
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
                                        if (activeTab.progress in 1..99) activeSession.stop() else activeSession.reload()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("New tab") },
                                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        tabManager.openTab(isPrivate = false, select = true)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("New private tab") },
                                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        tabManager.openTab(isPrivate = true, select = true)
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(if (activeTab.desktopMode) "Mobile site" else "Desktop site")
                                    },
                                    leadingIcon = { Icon(Icons.Default.DesktopWindows, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        tabManager.toggleDesktopMode(activeTab)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Close tab") },
                                    leadingIcon = { Icon(Icons.Default.Close, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        tabManager.closeTab(activeTab.id)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            factory = { context ->
                GeckoView(context).apply {
                    setSession(activeSession)
                }
            },
            update = { view ->
                if (view.session != activeSession) {
                    view.releaseSession()
                    view.setSession(activeSession)
                }
            }
        )
    }

    if (showTabsSheet) {
        TabsSheet(
            normalTabs = tabManager.normalTabs,
            privateTabs = tabManager.privateTabs,
            activeTabId = activeTab.id,
            initialShowPrivate = activeTab.isPrivate,
            onDismiss = { showTabsSheet = false },
            onSelectTab = { tabManager.selectTab(it) },
            onCloseTab = { tabManager.closeTab(it) },
            onNewTab = { isPrivate -> tabManager.openTab(isPrivate = isPrivate, select = true) },
            onCloseAllPrivate = { tabManager.closeAllPrivateTabs() }
        )
    }
}
