package io.github.zayan64.kestrel.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

data class SavedTabState(
    val id: String,
    val url: String,
    val title: String,
    val desktopMode: Boolean = false
)

data class SavedTabsPayload(
    val tabs: List<SavedTabState>,
    val activeTabId: String?
)

class TabSnapshotStore(context: Context) {

    private val file = File(context.filesDir, "tabs_v1.json")
    private val tmpFile = File(context.filesDir, "tabs_v1.json.tmp")

    fun saveAsync(tabs: List<SavedTabState>, activeTabId: String?) {
        val snapshot = tabs.toList()
        sharedIo.execute {
            runCatching {
                val array = JSONArray()
                for (tab in snapshot) {
                    array.put(
                        JSONObject()
                            .put("id", tab.id)
                            .put("url", tab.url)
                            .put("title", tab.title)
                            .put("desktopMode", tab.desktopMode)
                    )
                }
                val root = JSONObject()
                    .put("schema", SCHEMA_VERSION)
                    .put("activeTabId", activeTabId ?: JSONObject.NULL)
                    .put("tabs", array)

                tmpFile.writeText(root.toString(), Charsets.UTF_8)
                if (!tmpFile.renameTo(file)) {
                    file.writeText(root.toString(), Charsets.UTF_8)
                    tmpFile.delete()
                }
            }
        }
    }

    fun clear() {
        sharedIo.execute {
            runCatching { file.delete() }
            runCatching { tmpFile.delete() }
        }
    }

    fun load(): SavedTabsPayload {
        if (!file.exists()) return SavedTabsPayload(emptyList(), null)
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val activeId = root.optString("activeTabId", "").takeIf { it.isNotBlank() && it != "null" }
            val array = root.optJSONArray("tabs") ?: JSONArray()
            val list = buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").takeIf { it.isNotBlank() } ?: continue
                    val url = obj.optString("url", "").takeIf { it.isNotBlank() } ?: continue
                    val title = obj.optString("title", "")
                    val desktop = obj.optBoolean("desktopMode", false)
                    add(SavedTabState(id = id, url = url, title = title, desktopMode = desktop))
                }
            }
            SavedTabsPayload(tabs = list, activeTabId = activeId)
        }.getOrDefault(SavedTabsPayload(emptyList(), null))
    }

    companion object {
        private const val SCHEMA_VERSION = 1
        private val sharedIo = Executors.newSingleThreadExecutor()
    }
}
