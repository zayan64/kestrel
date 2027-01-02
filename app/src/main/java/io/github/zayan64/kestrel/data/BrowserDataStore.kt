package io.github.zayan64.kestrel.data

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

enum class SearchEngine(val label: String, val template: String) {
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    BRAVE("Brave", "https://search.brave.com/search?q=%s"),
    STARTPAGE("Startpage", "https://www.startpage.com/do/search?q=%s"),
    GOOGLE("Google", "https://www.google.com/search?q=%s");

    companion object {
        fun fromName(name: String?): SearchEngine =
            entries.firstOrNull { it.name == name } ?: DUCKDUCKGO
    }
}

enum class DohProvider(val label: String, val uri: String?) {
    OFF("System", null),
    QUAD9("Quad9", "https://dns.quad9.net/dns-query"),
    MULLVAD("Mullvad", "https://dns.mullvad.net/dns-query"),
    CLOUDFLARE("Cloudflare", "https://mozilla.cloudflare-dns.com/dns-query"),
    CUSTOM("Custom", null);

    companion object {
        fun fromName(name: String?): DohProvider =
            entries.firstOrNull { it.name == name } ?: OFF
    }
}

@Immutable
data class BookmarkEntry(
    val url: String,
    val title: String,
    val addedAt: Long
)

@Immutable
data class HistoryEntry(
    val url: String,
    val title: String,
    val lastVisitedAt: Long
)

@Immutable
data class BrowserSettings(
    val searchEngine: SearchEngine = SearchEngine.DUCKDUCKGO,
    val dohProvider: DohProvider = DohProvider.QUAD9,
    val dohStrict: Boolean = true,
    val customDohUri: String = "",
    val httpsOnly: Boolean = true,
    val safeBrowsingEnabled: Boolean = false,
    val webrtcHardening: Boolean = true,
    val disableWebRtc: Boolean = false,
    val stripTrackingParams: Boolean = true,
    val resistFingerprinting: Boolean = false,
    val clearOnExit: Boolean = false,
    val smoothScroll: Boolean = true,
    val ublockAutoInstallAttempted: Boolean = false,
    val ublockInstalled: Boolean = false
)

class BrowserDataStore(context: Context) {

    private val file = File(context.filesDir, "kestrel_data_v1.json")
    private val tmpFile = File(context.filesDir, "kestrel_data_v1.json.tmp")
    private val io = Executors.newSingleThreadExecutor()

    val bookmarks = mutableStateListOf<BookmarkEntry>()
    val history = mutableStateListOf<HistoryEntry>()
    val exemptHosts = mutableStateListOf<String>()
    val jsDisabledHosts = mutableStateListOf<String>()
    var settings by mutableStateOf(BrowserSettings())
        private set

    init {
        load()
    }

    fun isBookmarked(url: String): Boolean =
        bookmarks.any { it.url == url }

    fun toggleBookmark(url: String, title: String): Boolean {
        if (url.isBlank() || url.startsWith("kestrel://") || url.startsWith("data:") || url.startsWith("moz-extension://")) return false
        val idx = bookmarks.indexOfFirst { it.url == url }
        val added = if (idx >= 0) {
            bookmarks.removeAt(idx)
            false
        } else {
            bookmarks.add(
                0,
                BookmarkEntry(
                    url = url,
                    title = title.ifBlank { url },
                    addedAt = System.currentTimeMillis()
                )
            )
            true
        }
        saveAsync()
        return added
    }

    fun removeBookmark(url: String) {
        if (bookmarks.removeAll { it.url == url }) {
            saveAsync()
        }
    }

    fun isHostExempt(host: String): Boolean {
        val clean = host.lowercase().removePrefix("www.")
        return clean.isNotBlank() && exemptHosts.contains(clean)
    }

    fun toggleHostExempt(host: String): Boolean {
        val clean = host.lowercase().removePrefix("www.")
        if (clean.isBlank()) return false
        val nowExempt = if (exemptHosts.contains(clean)) {
            exemptHosts.remove(clean)
            false
        } else {
            exemptHosts.add(clean)
            true
        }
        saveAsync()
        return nowExempt
    }

    fun isJsDisabled(host: String): Boolean {
        val clean = host.lowercase().removePrefix("www.")
        return clean.isNotBlank() && jsDisabledHosts.contains(clean)
    }

    fun toggleJsDisabled(host: String): Boolean {
        val clean = host.lowercase().removePrefix("www.")
        if (clean.isBlank()) return false
        val nowDisabled = if (jsDisabledHosts.contains(clean)) {
            jsDisabledHosts.remove(clean)
            false
        } else {
            jsDisabledHosts.add(clean)
            true
        }
        saveAsync()
        return nowDisabled
    }

    fun recordHistory(url: String, title: String) {
        if (url.isBlank() || url.startsWith("kestrel://") || url.startsWith("data:") || url.startsWith("about:") || url.startsWith("moz-extension://")) {
            return
        }
        val cleanTitle = title.ifBlank { url }
        val existingIdx = history.indexOfFirst { it.url == url }
        if (existingIdx >= 0) {
            history.removeAt(existingIdx)
        }
        history.add(0, HistoryEntry(url = url, title = cleanTitle, lastVisitedAt = System.currentTimeMillis()))
        while (history.size > MAX_HISTORY) {
            history.removeAt(history.lastIndex)
        }
        saveAsync()
    }

    fun clearHistory() {
        history.clear()
        saveAsync()
    }

    fun updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
        settings = transform(settings)
        saveAsync()
    }

    fun suggestions(query: String, limit: Int = 6): List<Pair<String, String>> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val results = LinkedHashMap<String, String>()
        for (b in bookmarks) {
            if (b.url.lowercase().contains(q) || b.title.lowercase().contains(q)) {
                results.putIfAbsent(b.url, b.title)
                if (results.size >= limit) return results.entries.map { it.key to it.value }
            }
        }
        for (h in history) {
            if (h.url.lowercase().contains(q) || h.title.lowercase().contains(q)) {
                results.putIfAbsent(h.url, h.title)
                if (results.size >= limit) break
            }
        }
        return results.entries.map { it.key to it.value }
    }

    fun exportBackupJson(): String {
        val root = JSONObject()
        root.put("schema", 3)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("settings", settingsToJson(settings))
        val bmArr = JSONArray()
        for (b in bookmarks) {
            bmArr.put(
                JSONObject()
                    .put("url", b.url)
                    .put("title", b.title)
                    .put("addedAt", b.addedAt)
            )
        }
        root.put("bookmarks", bmArr)
        val exArr = JSONArray()
        for (h in exemptHosts) exArr.put(h)
        root.put("exemptHosts", exArr)
        val jsArr = JSONArray()
        for (h in jsDisabledHosts) jsArr.put(h)
        root.put("jsDisabledHosts", jsArr)
        return root.toString(2)
    }

    fun importBackupJson(rawJson: String): Result<String> = runCatching {
        val root = JSONObject(rawJson)
        var addedBookmarks = 0
        root.optJSONArray("bookmarks")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val u = o.optString("url", "").takeIf { it.isNotBlank() } ?: continue
                if (bookmarks.none { it.url == u }) {
                    bookmarks.add(
                        BookmarkEntry(
                            url = u,
                            title = o.optString("title", u),
                            addedAt = o.optLong("addedAt", System.currentTimeMillis())
                        )
                    )
                    addedBookmarks++
                }
            }
        }
        var addedHosts = 0
        root.optJSONArray("exemptHosts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val h = arr.optString(i, "").trim().lowercase().removePrefix("www.")
                if (h.isNotBlank() && !exemptHosts.contains(h)) {
                    exemptHosts.add(h)
                    addedHosts++
                }
            }
        }
        root.optJSONArray("jsDisabledHosts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val h = arr.optString(i, "").trim().lowercase().removePrefix("www.")
                if (h.isNotBlank() && !jsDisabledHosts.contains(h)) {
                    jsDisabledHosts.add(h)
                    addedHosts++
                }
            }
        }
        root.optJSONObject("settings")?.let { s ->
            settings = settingsFromJson(s, keepUblockState = settings)
        }
        saveAsync()
        "Imported $addedBookmarks bookmark(s), $addedHosts site rule(s)"
    }

    private fun settingsToJson(st: BrowserSettings): JSONObject = JSONObject()
        .put("searchEngine", st.searchEngine.name)
        .put("dohProvider", st.dohProvider.name)
        .put("dohStrict", st.dohStrict)
        .put("customDohUri", st.customDohUri)
        .put("httpsOnly", st.httpsOnly)
        .put("safeBrowsingEnabled", st.safeBrowsingEnabled)
        .put("webrtcHardening", st.webrtcHardening)
        .put("disableWebRtc", st.disableWebRtc)
        .put("stripTrackingParams", st.stripTrackingParams)
        .put("resistFingerprinting", st.resistFingerprinting)
        .put("clearOnExit", st.clearOnExit)
        .put("smoothScroll", st.smoothScroll)
        .put("ublockAutoInstallAttempted", st.ublockAutoInstallAttempted)
        .put("ublockInstalled", st.ublockInstalled)

    private fun settingsFromJson(s: JSONObject, keepUblockState: BrowserSettings? = null): BrowserSettings =
        BrowserSettings(
            searchEngine = SearchEngine.fromName(s.optString("searchEngine", "")),
            dohProvider = s.optString("dohProvider", "").takeIf { it.isNotBlank() }?.let { DohProvider.fromName(it) } ?: DohProvider.QUAD9,
            dohStrict = s.optBoolean("dohStrict", true),
            customDohUri = s.optString("customDohUri", ""),
            httpsOnly = s.optBoolean("httpsOnly", true),
            safeBrowsingEnabled = s.optBoolean("safeBrowsingEnabled", false),
            webrtcHardening = s.optBoolean("webrtcHardening", true),
            disableWebRtc = s.optBoolean("disableWebRtc", false),
            stripTrackingParams = s.optBoolean("stripTrackingParams", true),
            resistFingerprinting = s.optBoolean("resistFingerprinting", false),
            clearOnExit = s.optBoolean("clearOnExit", false),
            smoothScroll = s.optBoolean("smoothScroll", true),
            ublockAutoInstallAttempted = keepUblockState?.ublockAutoInstallAttempted
                ?: s.optBoolean("ublockAutoInstallAttempted", false),
            ublockInstalled = keepUblockState?.ublockInstalled
                ?: s.optBoolean("ublockInstalled", false)
        )

    private fun load() {
        if (!file.exists()) return
        runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))

            root.optJSONObject("settings")?.let { s ->
                settings = settingsFromJson(s)
            }

            bookmarks.clear()
            root.optJSONArray("bookmarks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val u = o.optString("url", "").takeIf { it.isNotBlank() } ?: continue
                    bookmarks.add(
                        BookmarkEntry(
                            url = u,
                            title = o.optString("title", u),
                            addedAt = o.optLong("addedAt", 0L)
                        )
                    )
                }
            }

            history.clear()
            root.optJSONArray("history")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val u = o.optString("url", "").takeIf { it.isNotBlank() } ?: continue
                    history.add(
                        HistoryEntry(
                            url = u,
                            title = o.optString("title", u),
                            lastVisitedAt = o.optLong("lastVisitedAt", 0L)
                        )
                    )
                }
            }

            exemptHosts.clear()
            root.optJSONArray("exemptHosts")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val h = arr.optString(i, "").trim().lowercase()
                    if (h.isNotBlank()) exemptHosts.add(h)
                }
            }
            jsDisabledHosts.clear()
            root.optJSONArray("jsDisabledHosts")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val h = arr.optString(i, "").trim().lowercase()
                    if (h.isNotBlank()) jsDisabledHosts.add(h)
                }
            }
        }
    }

    private fun saveAsync() {
        val bmSnap = bookmarks.toList()
        val hiSnap = history.toList()
        val exSnap = exemptHosts.toList()
        val jsSnap = jsDisabledHosts.toList()
        val stSnap = settings
        io.execute {
            runCatching {
                val root = JSONObject()
                root.put("settings", settingsToJson(stSnap))
                val bmArr = JSONArray()
                for (b in bmSnap) {
                    bmArr.put(
                        JSONObject()
                            .put("url", b.url)
                            .put("title", b.title)
                            .put("addedAt", b.addedAt)
                    )
                }
                root.put("bookmarks", bmArr)

                val hiArr = JSONArray()
                for (h in hiSnap) {
                    hiArr.put(
                        JSONObject()
                            .put("url", h.url)
                            .put("title", h.title)
                            .put("lastVisitedAt", h.lastVisitedAt)
                    )
                }
                root.put("history", hiArr)

                val exArr = JSONArray()
                for (h in exSnap) exArr.put(h)
                root.put("exemptHosts", exArr)
                val jsArr = JSONArray()
                for (h in jsSnap) jsArr.put(h)
                root.put("jsDisabledHosts", jsArr)

                tmpFile.writeText(root.toString(), Charsets.UTF_8)
                if (!tmpFile.renameTo(file)) {
                    file.writeText(root.toString(), Charsets.UTF_8)
                    tmpFile.delete()
                }
            }
        }
    }

    companion object {
        private const val MAX_HISTORY = 200
    }
}
