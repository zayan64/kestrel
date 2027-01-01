package io.github.zayan64.kestrel

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import io.github.zayan64.kestrel.data.TabSnapshotStore
import io.github.zayan64.kestrel.engine.TabManager
import io.github.zayan64.kestrel.ui.BrowserScreen

class MainActivity : ComponentActivity() {

    private lateinit var tabManager: TabManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val runtime = (application as KestrelApp).geckoRuntime
        val snapshotStore = TabSnapshotStore(applicationContext)
        tabManager = TabManager(runtime, snapshotStore)
        tabManager.restoreOrInit(intent?.dataString)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val activeTab = tabManager.activeTab
                BackHandler(enabled = activeTab != null && (activeTab.canGoBack || tabManager.tabs.size > 1)) {
                    val tab = tabManager.activeTab ?: return@BackHandler
                    if (tab.canGoBack) {
                        tab.session?.goBack()
                    } else if (tabManager.tabs.size > 1) {
                        tabManager.closeTab(tab.id)
                    }
                }
                if (activeTab != null) {
                    BrowserScreen(
                        tabManager = tabManager,
                        activeTab = activeTab
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.dataString?.let { uri ->
            tabManager.openTab(url = uri, isPrivate = false, select = true)
        }
    }

    override fun onStop() {
        tabManager.persistNormalTabs()
        super.onStop()
    }

    override fun onDestroy() {
        tabManager.releaseAllSessions()
        super.onDestroy()
    }
}
