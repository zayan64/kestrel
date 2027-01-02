package io.github.zayan64.kestrel.engine

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.webkit.URLUtil
import android.widget.Toast
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import io.github.zayan64.kestrel.PrivacyConfig
import io.github.zayan64.kestrel.data.BrowserDataStore
import io.github.zayan64.kestrel.data.SavedTabState
import io.github.zayan64.kestrel.data.TabSnapshotStore
import io.github.zayan64.kestrel.data.UrlSanitizer
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse
import java.net.URLEncoder
import java.util.ArrayDeque
import java.util.UUID

@Stable
class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val isPrivate: Boolean,
    initialUrl: String = PrivacyConfig.NEW_TAB_URL,
    initialTitle: String = "",
    initialDesktopMode: Boolean = false
) {
    var url by mutableStateOf(initialUrl)
    var title by mutableStateOf(initialTitle)
    var progress by mutableIntStateOf(0)
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)
    var desktopMode by mutableStateOf(initialDesktopMode)
    var isSecure by mutableStateOf(false)
    var session: GeckoSession? by mutableStateOf(null)
    var lastActiveAt: Long = System.nanoTime()
    var lastPolicyHost: String = ""
    var crashCount: Int = 0
    var lastCrashAt: Long = 0L

    val isNewTab: Boolean
        get() = url == PrivacyConfig.NEW_TAB_URL || url.isBlank()

    val isExtensionPage: Boolean
        get() = url.startsWith("moz-extension://")

    val isLive: Boolean
        get() = session?.isOpen == true

    val displayHost: String
        get() {
            if (isNewTab) return ""
            if (isExtensionPage) return "uBlock Origin"
            return runCatching {
                Uri.parse(url).host?.removePrefix("www.") ?: url
            }.getOrDefault(url)
        }

    val displayTitle: String
        get() = when {
            isNewTab -> if (isPrivate) "Private Tab" else "New Tab"
            title.isNotBlank() -> title
            else -> displayHost.ifBlank { url }
        }
}

sealed class PendingPermissionRequest(
    open val host: String,
    open val label: String
) {
    class Content(
        override val host: String,
        override val label: String,
        val result: GeckoResult<Int>
    ) : PendingPermissionRequest(host, label)

    class Media(
        override val host: String,
        override val label: String,
        val videoId: String?,
        val audioId: String?,
        val callback: GeckoSession.PermissionDelegate.MediaCallback
    ) : PendingPermissionRequest(host, label)
}

class TabManager(
    private val context: Context,
    private val runtime: GeckoRuntime,
    private val snapshotStore: TabSnapshotStore,
    val dataStore: BrowserDataStore,
    private val onRequestAndroidPermissions: (Array<String>, GeckoSession.PermissionDelegate.Callback) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val permissionQueue = ArrayDeque<PendingPermissionRequest>()

    val tabs = mutableStateListOf<BrowserTab>()
    var activeTabId by mutableStateOf<String?>(null)
        private set

    var isFullscreen by mutableStateOf(false)
        private set
    var isInPip by mutableStateOf(false)
    private var isAppActive: Boolean = true

    // Find in page state
    var isFindVisible by mutableStateOf(false)
        private set
    var findQuery by mutableStateOf("")
    var findCurrent by mutableIntStateOf(0)
        private set
    var findTotal by mutableIntStateOf(0)
        private set

    // Active permission dialog backed by FIFO queue
    var pendingPermission by mutableStateOf<PendingPermissionRequest?>(null)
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
            openTab(url = PrivacyConfig.NEW_TAB_URL, isPrivate = false, select = true)
        } else {
            activeTab?.takeIf { !it.isNewTab }?.let { ensureSession(it) }
        }
    }

    fun openTab(
        url: String = PrivacyConfig.NEW_TAB_URL,
        isPrivate: Boolean = false,
        select: Boolean = true
    ): BrowserTab {
        val cleanUrl = if (dataStore.settings.stripTrackingParams) UrlSanitizer.sanitize(url) else url
        val tab = BrowserTab(isPrivate = isPrivate, initialUrl = cleanUrl)
        tabs.add(tab)
        if (select) selectTab(tab.id)
        persistNormalTabs()
        return tab
    }

    fun selectTab(tabId: String) {
        val target = tabs.firstOrNull { it.id == tabId } ?: return
        target.lastActiveAt = System.nanoTime()
        isFullscreen = false
        closeFind()
        activeTabId = target.id
        tabs.forEach { tab ->
            val s = tab.session?.takeIf { it.isOpen } ?: return@forEach
            if (tab.id != target.id) s.setActive(false)
        }
        if (!target.isNewTab) {
            ensureSession(target).setActive(true)
        }
        trimLiveSessions(exceptTabId = target.id)
        persistNormalTabs()
    }

    fun switchRelativeTab(delta: Int) {
        if (tabs.size < 2) return
        val currentIdx = tabs.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)
        val nextIdx = (currentIdx + delta + tabs.size) % tabs.size
        selectTab(tabs[nextIdx].id)
    }

    fun closeTab(tabId: String) {
        val index = tabs.indexOfFirst { it.id == tabId }
        if (index == -1) return
        val removed = tabs.removeAt(index)
        closeSessionSafely(removed)

        if (tabs.isEmpty()) {
            openTab(url = PrivacyConfig.NEW_TAB_URL, isPrivate = false, select = true)
            return
        }

        if (activeTabId == tabId) {
            selectTab(tabs[(index - 1).coerceAtLeast(0)].id)
        }
        persistNormalTabs()
    }

    fun setAppActive(active: Boolean) {
        isAppActive = active
        val target = activeTab
        tabs.forEach { tab ->
            val s = tab.session?.takeIf { it.isOpen } ?: return@forEach
            s.setActive(active && tab.id == target?.id && !tab.isNewTab)
        }
    }

    fun cancelAllPendingPermissions() {
        val all = buildList {
            pendingPermission?.let { add(it) }
            while (permissionQueue.isNotEmpty()) {
                add(permissionQueue.pollFirst()!!)
            }
        }
        pendingPermission = null
        all.forEach { req ->
            when (req) {
                is PendingPermissionRequest.Content ->
                    req.result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                is PendingPermissionRequest.Media ->
                    runCatching { req.callback.reject() }
            }
        }
    }

    fun closeAllPrivateTabs() {
        val toRemove = tabs.filter { it.isPrivate }
        if (toRemove.isEmpty()) return
        val wasActivePrivate = activeTab?.isPrivate == true
        toRemove.forEach { tab ->
            closeSessionSafely(tab)
            tabs.remove(tab)
        }
        // Private-mode sessions isolate cookies/storage in memory; closing all private sessions discards them
        // without wiping the user's normal-profile cookies and site data.
        if (tabs.isEmpty()) {
            openTab(url = PrivacyConfig.NEW_TAB_URL, isPrivate = false, select = true)
        } else if (wasActivePrivate) {
            selectTab(tabs.first().id)
        }
    }

    fun clearAllSiteData(onComplete: ((Boolean) -> Unit)? = null) {
        val flags = StorageController.ClearFlags.COOKIES or
            StorageController.ClearFlags.DOM_STORAGES or
            StorageController.ClearFlags.SITE_DATA
        runCatching {
            runtime.storageController.clearData(flags).accept(
                { onComplete?.invoke(true) },
                { onComplete?.invoke(false) }
            )
        }.onFailure {
            onComplete?.invoke(false)
        }
    }

    fun clearAllSiteDataAndClose(onComplete: (Boolean) -> Unit) {
        cancelAllPendingPermissions()
        snapshotStore.clear()
        tabs.forEach { closeSessionSafely(it) }
        clearAllSiteData(onComplete)
    }

    fun clearAllSiteDataAndReload(onComplete: (Boolean) -> Unit) {
        cancelAllPendingPermissions()
        tabs.forEach { closeSessionSafely(it) }
        clearAllSiteData { ok ->
            val current = activeTab
            if (isAppActive && current != null && !current.isNewTab) {
                ensureSession(current).setActive(true)
            }
            onComplete(ok)
        }
    }

    fun reloadOrStop(tab: BrowserTab) {
        if (tab.isNewTab) return
        val s = tab.session?.takeIf { it.isOpen }
        if (s != null) {
            if (tab.progress in 1..99) s.stop() else s.reload()
        } else {
            tab.crashCount = 0
            tab.lastCrashAt = 0L
            ensureSession(tab).setActive(isAppActive && tab.id == activeTabId)
        }
    }

    fun ensureSession(tab: BrowserTab, loadInitial: Boolean = true): GeckoSession {
        tab.session?.takeIf { it.isOpen }?.let { return it }
        closeSessionSafely(tab)

        val isExt = tab.isExtensionPage
        val newSession = GeckoSession(
            PrivacyConfig.buildSessionSettings(
                isPrivate = if (isExt) false else tab.isPrivate,
                desktopMode = if (isExt) false else tab.desktopMode,
                trackingProtection = if (isExt) false else !dataStore.isHostExempt(tab.displayHost),
                allowJavascript = if (isExt) true else !dataStore.isJsDisabled(tab.displayHost)
            )
        )
        attachDelegates(tab, newSession)
        newSession.open(runtime)
        tab.session = newSession
        tab.lastActiveAt = System.nanoTime()

        if (loadInitial && !tab.isNewTab) {
            newSession.loadUri(tab.url)
        }
        trimLiveSessions(exceptTabId = tab.id)
        return newSession
    }

    fun navigate(tab: BrowserTab, rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return
        val resolved = resolveUrlOrSearch(trimmed, dataStore.settings.searchEngine.template)
        val target = if (dataStore.settings.stripTrackingParams) UrlSanitizer.sanitize(resolved) else resolved
        tab.url = target
        tab.title = ""
        tab.progress = 5
        tab.lastActiveAt = System.nanoTime()
        closeFind()
        val session = ensureSession(tab, loadInitial = false)
        session.loadUri(target)
        persistNormalTabs()
    }

    fun goHome(tab: BrowserTab) {
        tab.session?.takeIf { it.isOpen }?.stop()
        isFullscreen = false
        closeFind()
        tab.url = PrivacyConfig.NEW_TAB_URL
        tab.title = ""
        tab.progress = 0
        tab.isSecure = false
        tab.canGoBack = false
        tab.canGoForward = false
        persistNormalTabs()
    }

    fun toggleDesktopMode(tab: BrowserTab) {
        tab.desktopMode = !tab.desktopMode
        val session = tab.session?.takeIf { it.isOpen } ?: return
        session.settings.userAgentMode = if (tab.desktopMode) {
            GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        } else {
            GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        }
        session.reload()
        persistNormalTabs()
    }

    fun toggleSiteShieldException(tab: BrowserTab): Boolean {
        val host = tab.displayHost
        val nowExempt = dataStore.toggleHostExempt(host)
        tab.session?.takeIf { it.isOpen }?.let { s ->
            s.settings.useTrackingProtection = !nowExempt
            s.reload()
        }
        return nowExempt
    }

    fun toggleSiteJavaScript(tab: BrowserTab): Boolean {
        val host = tab.displayHost
        val nowDisabled = dataStore.toggleJsDisabled(host)
        tab.session?.takeIf { it.isOpen }?.let { s ->
            s.settings.allowJavascript = !nowDisabled
            s.reload()
        }
        return nowDisabled
    }

    // Find in page
    fun openFind() {
        if (activeTab?.isNewTab == true) return
        isFindVisible = true
    }

    fun closeFind() {
        isFindVisible = false
        findQuery = ""
        findCurrent = 0
        findTotal = 0
        activeTab?.session?.takeIf { it.isOpen }?.finder?.clear()
    }

    fun performFind(query: String, backwards: Boolean = false) {
        findQuery = query
        val session = activeTab?.session?.takeIf { it.isOpen } ?: return
        if (query.isBlank()) {
            findCurrent = 0
            findTotal = 0
            session.finder.clear()
            return
        }
        val flags = if (backwards) GeckoSession.FINDER_FIND_BACKWARDS else 0
        session.finder.find(query, flags).accept { res ->
            if (res != null) {
                findCurrent = res.current
                findTotal = res.total
            }
        }
    }

    private fun enqueuePermission(req: PendingPermissionRequest) {
        if (pendingPermission == null) {
            pendingPermission = req
        } else {
            permissionQueue.addLast(req)
        }
    }

    fun respondToPendingPermission(allow: Boolean) {
        val req = pendingPermission ?: return
        pendingPermission = permissionQueue.pollFirst()
        when (req) {
            is PendingPermissionRequest.Content -> {
                req.result.complete(
                    if (allow) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                    else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                )
            }
            is PendingPermissionRequest.Media -> {
                if (allow) req.callback.grant(req.videoId, req.audioId)
                else req.callback.reject()
            }
        }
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
        tabs.forEach { closeSessionSafely(it) }
    }

    private fun trimLiveSessions(exceptTabId: String) {
        val liveBackground = tabs
            .filter { it.id != exceptTabId && it.session?.isOpen == true }
            .sortedBy { it.lastActiveAt }

        val allowedBackground = (MAX_LIVE_SESSIONS - 1).coerceAtLeast(0)
        val excess = liveBackground.size - allowedBackground
        if (excess > 0) {
            liveBackground.take(excess).forEach { closeSessionSafely(it) }
        }
    }

    private fun closeSessionSafely(tab: BrowserTab) {
        val s = tab.session ?: return
        tab.session = null
        tab.canGoBack = false
        tab.canGoForward = false
        tab.lastPolicyHost = ""
        runCatching {
            if (s.isOpen) s.close()
        }
    }

    private fun syncSitePolicy(tab: BrowserTab, session: GeckoSession, url: String) {
        if (url.startsWith("moz-extension://")) {
            tab.lastPolicyHost = "moz-extension"
            session.settings.useTrackingProtection = false
            session.settings.allowJavascript = true
            return
        }
        val host = extractHost(url)
        if (host.isBlank() || host == tab.lastPolicyHost) return
        tab.lastPolicyHost = host
        session.settings.useTrackingProtection = !dataStore.isHostExempt(host)
        session.settings.allowJavascript = !dataStore.isJsDisabled(host)
    }

    private fun handleExternalIntent(uriString: String): Boolean {
        return runCatching {
            val intent = if (uriString.startsWith("intent:")) {
                Intent.parseUri(uriString, Intent.URI_INTENT_SCHEME).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    component = null
                    selector = null
                }
            } else {
                Intent(Intent.ACTION_VIEW, Uri.parse(uriString))
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrElse {
            Toast.makeText(context, "No app available for this link", Toast.LENGTH_SHORT).show()
            false
        }
    }

    private fun enqueueDownload(tab: BrowserTab, response: WebResponse) {
        runCatching { response.body?.close() }
        val url = response.uri
        if (!url.startsWith("http://") && !url.startsWith("https://")) return

        val contentDisposition = response.headers["content-disposition"]
        val mimeType = response.headers["content-type"]?.substringBefore(";")?.trim()
        val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)

        runCatching {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val req = DownloadManager.Request(Uri.parse(url))
                .setTitle(fileName)
                .setDescription("Downloading via Kestrel")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)

            val canWritePublic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED

            if (canWritePublic) {
                req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            } else {
                req.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
            }

            if (tab.url.startsWith("http://") || tab.url.startsWith("https://")) {
                runCatching {
                    val u = Uri.parse(tab.url)
                    val portPart = if (u.port > 0) ":${u.port}" else ""
                    val origin = "${u.scheme}://${u.host}$portPart/"
                    req.addRequestHeader("Referer", origin)
                }
            }
            response.headers["user-agent"]?.takeIf { it.isNotBlank() }?.let {
                req.addRequestHeader("User-Agent", it)
            }
            if (!mimeType.isNullOrBlank()) {
                req.setMimeType(mimeType)
            }
            dm.enqueue(req)
            Toast.makeText(context, "Downloading $fileName", Toast.LENGTH_SHORT).show()
        }.onFailure { err ->
            Toast.makeText(context, "Download failed: ${err.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun extractHost(url: String): String =
        runCatching { Uri.parse(url).host?.removePrefix("www.") ?: "" }.getOrDefault("")

    private fun attachDelegates(tab: BrowserTab, session: GeckoSession) {
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                if (!url.startsWith("data:text/html") && url != "about:blank") {
                    tab.url = url
                    tab.isSecure = url.startsWith("https://") || url.startsWith("moz-extension://")
                }
                tab.progress = 10
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                tab.progress = progress
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                tab.progress = 100
                if (success && !tab.isPrivate) {
                    dataStore.recordHistory(tab.url, tab.title)
                }
                persistNormalTabs()
            }

            override fun onSecurityChange(
                session: GeckoSession,
                securityInfo: GeckoSession.ProgressDelegate.SecurityInformation
            ) {
                tab.isSecure = securityInfo.isSecure
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                if (!title.isNullOrBlank()) {
                    tab.title = title
                    if (!tab.isPrivate) {
                        dataStore.recordHistory(tab.url, title)
                    }
                }
            }

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                if (tab.id == activeTabId) {
                    isFullscreen = fullScreen
                }
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                enqueueDownload(tab, response)
            }

            override fun onCrash(session: GeckoSession) {
                if (tab.session === session) closeSessionSafely(tab)
                if (tab.id == activeTabId && !tab.isNewTab) {
                    val now = System.currentTimeMillis()
                    if (now - tab.lastCrashAt > 30_000L) tab.crashCount = 0
                    tab.lastCrashAt = now
                    tab.crashCount++
                    if (tab.crashCount <= 2) {
                        Toast.makeText(context, "Tab crashed — reloading (${tab.crashCount}/2)", Toast.LENGTH_SHORT).show()
                        mainHandler.post { if (tab.id == activeTabId && !tab.isNewTab) ensureSession(tab) }
                    } else {
                        Toast.makeText(context, "Tab crashed repeatedly — tap Reload", Toast.LENGTH_LONG).show()
                    }
                }
            }

            override fun onKill(session: GeckoSession) {
                if (tab.session === session) closeSessionSafely(tab)
                if (tab.id == activeTabId && !tab.isNewTab) {
                    val now = System.currentTimeMillis()
                    if (now - tab.lastCrashAt > 30_000L) tab.crashCount = 0
                    tab.lastCrashAt = now
                    tab.crashCount++
                    if (tab.crashCount <= 2) {
                        mainHandler.post { if (tab.id == activeTabId && !tab.isNewTab) ensureSession(tab) }
                    } else {
                        Toast.makeText(context, "Tab was closed by system — tap Reload", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }

        session.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onAndroidPermissionsRequest(
                session: GeckoSession,
                permissions: Array<String>?,
                callback: GeckoSession.PermissionDelegate.Callback
            ) {
                if (permissions.isNullOrEmpty()) {
                    callback.grant()
                    return
                }
                onRequestAndroidPermissions(permissions, callback)
            }

            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission
            ): GeckoResult<Int> {
                if (perm.permission == GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE) {
                    return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                }
                if (perm.permission == GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE) {
                    return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                }
                val host = runCatching { Uri.parse(perm.uri).host ?: perm.uri }.getOrDefault(perm.uri)
                val label = when (perm.permission) {
                    GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> "location"
                    GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> "notifications"
                    GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE -> "persistent storage"
                    else -> "site permission"
                }
                val result = GeckoResult<Int>()
                enqueuePermission(PendingPermissionRequest.Content(host = host, label = label, result = result))
                return result
            }

            override fun onMediaPermissionRequest(
                session: GeckoSession,
                uri: String,
                video: Array<GeckoSession.PermissionDelegate.MediaSource>?,
                audio: Array<GeckoSession.PermissionDelegate.MediaSource>?,
                callback: GeckoSession.PermissionDelegate.MediaCallback
            ) {
                val hasVideo = !video.isNullOrEmpty()
                val hasAudio = !audio.isNullOrEmpty()
                if (!hasVideo && !hasAudio) {
                    callback.reject()
                    return
                }
                val host = extractHost(uri).ifBlank { uri }
                val label = when {
                    hasVideo && hasAudio -> "camera & microphone"
                    hasVideo -> "camera"
                    else -> "microphone"
                }
                enqueuePermission(
                    PendingPermissionRequest.Media(
                        host = host,
                        label = label,
                        videoId = video?.firstOrNull()?.id,
                        audioId = audio?.firstOrNull()?.id,
                        callback = callback
                    )
                )
            }
        }

        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                tab.canGoBack = canGoBack
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                tab.canGoForward = canGoForward
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny> {
                val uri = request.uri
                val lower = uri.lowercase()
                // External app intents (mailto:, tel:, sms:, geo:, market:, intent://)
                if (lower.startsWith("mailto:") ||
                    lower.startsWith("tel:") ||
                    lower.startsWith("sms:") ||
                    lower.startsWith("geo:") ||
                    lower.startsWith("market:") ||
                    lower.startsWith("intent:")
                ) {
                    handleExternalIntent(uri)
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }

                // Strip tracking query params on every link click and redirect
                if (dataStore.settings.stripTrackingParams &&
                    (lower.startsWith("http://") || lower.startsWith("https://")) &&
                    uri.contains("?")
                ) {
                    val clean = UrlSanitizer.sanitize(uri)
                    if (clean != uri) {
                        mainHandler.post {
                            if (session.isOpen) session.loadUri(clean)
                        }
                        return GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                }
                if (lower.startsWith("http://") || lower.startsWith("https://")) {
                    syncSitePolicy(tab, session, uri)
                }
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }

            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                if (!url.isNullOrBlank() && !url.startsWith("data:text/html") && url != "about:blank") {
                    tab.url = url
                    tab.isSecure = url.startsWith("https://") || url.startsWith("moz-extension://")
                    syncSitePolicy(tab, session, url)
                }
            }

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession> {
                val cleanUri = if (dataStore.settings.stripTrackingParams) UrlSanitizer.sanitize(uri) else uri
                val childTab = BrowserTab(isPrivate = tab.isPrivate, initialUrl = cleanUri)
                val childHost = extractHost(cleanUri)
                tabs.add(childTab)
                val childSession = GeckoSession(
                    PrivacyConfig.buildSessionSettings(
                        isPrivate = childTab.isPrivate,
                        desktopMode = childTab.desktopMode,
                        trackingProtection = !dataStore.isHostExempt(childHost),
                        allowJavascript = !dataStore.isJsDisabled(childHost)
                    )
                )
                attachDelegates(childTab, childSession)
                childTab.session = childSession
                mainHandler.post {
                    if (tabs.any { it.id == childTab.id }) {
                        childTab.lastActiveAt = System.nanoTime()
                        activeTabId = childTab.id
                        trimLiveSessions(exceptTabId = childTab.id)
                        persistNormalTabs()
                    }
                }
                return GeckoResult.fromValue(childSession)
            }

            override fun onLoadError(
                session: GeckoSession,
                uri: String?,
                error: WebRequestError
            ): GeckoResult<String> {
                val failedUri = uri ?: tab.url
                if (failedUri.startsWith("moz-extension://")) {
                    mainHandler.post {
                        Toast.makeText(
                            context,
                            "Extension load error ${error.code} (cat ${error.category})",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
                val safeUri = failedUri.replace("<", "&lt;").replace(">", "&gt;")
                val html = buildString {
                    append("<!doctype html><html><head>")
                    append("<meta name='viewport' content='width=device-width,initial-scale=1'/>")
                    append("<style>")
                    append("body{margin:0;padding:32px 24px;background:#0B111A;color:#E2E8F0;font-family:sans-serif;line-height:1.5}")
                    append(".card{max-width:460px;margin:48px auto;background:#141D2B;border:1px solid #243247;border-radius:16px;padding:24px}")
                    append("h2{margin:0 0 8px;color:#38BDF8;font-size:20px}")
                    append("p{margin:0 0 12px;color:#94A3B8;font-size:14px;word-break:break-all}")
                    append("code{color:#CBD5E1;background:#0F172A;padding:2px 6px;border-radius:6px}")
                    append("</style></head><body><div class='card'>")
                    append("<h2>Could not load page</h2>")
                    append("<p>").append(safeUri).append("</p>")
                    append("<p>Error code: <code>").append(error.code).append("</code> (category ").append(error.category).append(")</p>")
                    append("<p>Check your connection or tap Reload.</p>")
                    append("</div></body></html>")
                }
                val dataUri = "data:text/html;charset=utf-8," +
                    URLEncoder.encode(html, "UTF-8").replace("+", "%20")
                return GeckoResult.fromValue(dataUri)
            }
        }
    }

    companion object {
        const val MAX_LIVE_SESSIONS = 2

        fun resolveUrlOrSearch(input: String, searchTemplate: String): String {
            return when {
                input.startsWith("http://") ||
                    input.startsWith("https://") ||
                    input.startsWith("about:") ||
                    input.startsWith("moz-extension://") -> input
                input.contains(".") && !input.contains(" ") -> "https://$input"
                else -> searchTemplate.replace(
                    "%s",
                    URLEncoder.encode(input, "UTF-8")
                )
            }
        }
    }
}
