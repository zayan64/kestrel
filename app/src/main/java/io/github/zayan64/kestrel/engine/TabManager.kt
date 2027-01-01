package io.github.zayan64.kestrel.engine

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zayan64.kestrel.PrivacyConfig
import io.github.zayan64.kestrel.data.SavedTabState
import io.github.zayan64.kestrel.data.TabSnapshotStore
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.StorageController
import java.net.URLEncoder
import java.util.UUID

@Stable
class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val isPrivate: Boolean,
    initialUrl: String = PrivacyConfig.HOME_URL,
    initialTitle: String = "",
    initialDesktopMode: Boolean = false
) {
    var url by mutableStateOf(initialUrl)
    var title by mutableStateOf(initialTitle)
    var progress by mutableIntStateOf(0)
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)
    var desktopMode by mutableStateOf(initialDesktopMode)
    var session: GeckoSession? by mutableStateOf(null)

    val displayTitle: String
        get() = title.ifBlank {
            url.removePrefix("https://").removePrefix("http://").removeSuffix("/")
                .ifBlank { if (isPrivate) "Private Tab" else "New Tab" }
        }
}

/**
 * Owns all BrowserTabs and lazily opens GeckoSessions so restoring 10+ tabs
 * never spikes RAM on 4 GB devices.
 */
class TabManager(
    private val runtime: GeckoRuntime,
    private val snapshotStore: TabSnapshotStore
) {
    val tabs = mutableStateListOf<BrowserTab>()
    var activeTabId by mutableStateOf<String?>(null)
        private set

    val activeTab: BrowserTab?
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()

    val normalTabs: List<BrowserTab>
        get() = tabs.filter { !it.isPrivate }

    val privateTabs: List<BrowserTab>
        get() = tabs.filter { it.isPrivate }

    fun restoreOrInit(initialIntentUrl: String?) {
        val saved = snapshotStore.load()
        if (saved.tabs.isNotEmpty()) {
            saved.tabs.forEach { state ->
                tabs.add(
                    BrowserTab(
                        id = state.id,
                        isPrivate = false,
                        initialUrl = state.url,
                        initialTitle = state.title,
                        initialDesktopMode = state.desktopMode
                    )
                )
            }
            activeTabId = saved.activeTabId?.takeIf { id -> tabs.any { it.id == id } }
                ?: tabs.first().id
        }

        if (!initialIntentUrl.isNullOrBlank()) {
            openTab(url = initialIntentUrl, isPrivate = false, select = true)
        } else if (tabs.isEmpty()) {
            openTab(url = PrivacyConfig.HOME_URL, isPrivate = false, select = true)
        } else {
            activeTab?.let { ensureSession(it) }
        }
    }

    fun openTab(
        url: String = PrivacyConfig.HOME_URL,
        isPrivate: Boolean = false,
        select: Boolean = true
    ): BrowserTab {
        val tab = BrowserTab(isPrivate = isPrivate, initialUrl = url)
        tabs.add(tab)
        if (select) {
            selectTab(tab.id)
        }
        persistNormalTabs()
        return tab
    }

    fun selectTab(tabId: String) {
        val target = tabs.firstOrNull { it.id == tabId } ?: return
        activeTabId = target.id
        ensureSession(target)
        persistNormalTabs()
    }

    fun closeTab(tabId: String) {
        val index = tabs.indexOfFirst { it.id == tabId }
        if (index == -1) return
        val removed = tabs.removeAt(index)
        removed.session?.close()
        removed.session = null

        if (tabs.isEmpty()) {
            openTab(url = PrivacyConfig.HOME_URL, isPrivate = false, select = true)
            return
        }

        if (activeTabId == tabId) {
            val nextIndex = (index - 1).coerceAtLeast(0)
            selectTab(tabs[nextIndex].id)
        }
        persistNormalTabs()
    }

    fun closeAllPrivateTabs() {
        val toRemove = tabs.filter { it.isPrivate }
        if (toRemove.isEmpty()) return
        val wasActivePrivate = activeTab?.isPrivate == true
        toRemove.forEach { tab ->
            tab.session?.close()
            tab.session = null
            tabs.remove(tab)
        }
        // Best-effort purge of private-mode storage
        runCatching {
            runtime.storageController.clearData(
                StorageController.ClearFlags.COOKIES or
                    StorageController.ClearFlags.DOM_STORAGES or
                    StorageController.ClearFlags.SITE_DATA
            )
        }
        if (tabs.isEmpty()) {
            openTab(url = PrivacyConfig.HOME_URL, isPrivate = false, select = true)
        } else if (wasActivePrivate) {
            selectTab(tabs.first().id)
        }
    }

    fun ensureSession(tab: BrowserTab): GeckoSession {
        tab.session?.let { return it }
        val newSession = GeckoSession(
            PrivacyConfig.buildSessionSettings(
                isPrivate = tab.isPrivate,
                desktopMode = tab.desktopMode
            )
        )
        attachDelegates(tab, newSession)
        newSession.open(runtime)
        tab.session = newSession
        newSession.loadUri(tab.url)
        return newSession
    }

    fun navigate(tab: BrowserTab, rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return
        val target = resolveUrlOrSearch(trimmed)
        tab.url = target
        ensureSession(tab).loadUri(target)
        persistNormalTabs()
    }

    fun toggleDesktopMode(tab: BrowserTab) {
        tab.desktopMode = !tab.desktopMode
        val session = ensureSession(tab)
        session.settings.userAgentMode = if (tab.desktopMode) {
            org.mozilla.geckoview.GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        } else {
            org.mozilla.geckoview.GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        }
        session.reload()
        persistNormalTabs()
    }

    fun persistNormalTabs() {
        val saved = normalTabs.map {
            SavedTabState(
                id = it.id,
                url = it.url,
                title = it.title,
                desktopMode = it.desktopMode
            )
        }
        val activeNormalId = activeTab?.takeIf { !it.isPrivate }?.id
            ?: saved.firstOrNull()?.id
        snapshotStore.saveAsync(saved, activeNormalId)
    }

    fun releaseAllSessions() {
        persistNormalTabs()
        tabs.forEach { tab ->
            tab.session?.close()
            tab.session = null
        }
    }

    private fun attachDelegates(tab: BrowserTab, session: GeckoSession) {
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                tab.url = url
                tab.progress = 5
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                tab.progress = progress
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                tab.progress = 100
                persistNormalTabs()
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                if (!title.isNullOrBlank()) {
                    tab.title = title
                }
            }
        }

        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                tab.canGoBack = canGoBack
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                tab.canGoForward = canGoForward
            }

            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                if (!url.isNullOrBlank()) {
                    tab.url = url
                }
            }
        }
    }

    companion object {
        fun resolveUrlOrSearch(input: String): String {
            return when {
                input.startsWith("http://") ||
                    input.startsWith("https://") ||
                    input.startsWith("about:") -> input
                input.contains(".") && !input.contains(" ") -> "https://$input"
                else -> PrivacyConfig.DEFAULT_SEARCH_TEMPLATE.replace(
                    "%s",
                    URLEncoder.encode(input, "UTF-8")
                )
            }
        }
    }
}
