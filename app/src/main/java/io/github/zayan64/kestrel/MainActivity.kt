package io.github.zayan64.kestrel

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.zayan64.kestrel.data.TabSnapshotStore
import io.github.zayan64.kestrel.engine.TabManager
import io.github.zayan64.kestrel.ui.BrowserScreen

class MainActivity : ComponentActivity() {

    private lateinit var tabManager: TabManager

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        val app = application as KestrelApp
        val runtime = app.getOrCreateRuntime()
        val snapshotStore = TabSnapshotStore(applicationContext)
        tabManager = TabManager(runtime, snapshotStore)
        tabManager.restoreOrInit(intent?.dataString)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val activeTab = tabManager.activeTab
                var lastCrashText by remember { mutableStateOf(app.readLastCrash()) }

                BackHandler(
                    enabled = activeTab != null &&
                        (activeTab.canGoBack || !activeTab.isNewTab || tabManager.tabs.size > 1)
                ) {
                    val tab = tabManager.activeTab ?: return@BackHandler
                    when {
                        tab.canGoBack -> tab.session?.goBack()
                        !tab.isNewTab -> tabManager.goHome(tab)
                        tabManager.tabs.size > 1 -> tabManager.closeTab(tab.id)
                    }
                }

                if (activeTab != null) {
                    BrowserScreen(
                        tabManager = tabManager,
                        activeTab = activeTab,
                        lastCrashLog = lastCrashText,
                        onClearCrashLog = {
                            app.clearLastCrash()
                            lastCrashText = null
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val uri = intent.dataString?.takeIf { it.isNotBlank() } ?: return
        tabManager.openTab(url = uri, isPrivate = false, select = true)
    }

    override fun onStop() {
        tabManager.persistNormalTabs()
        super.onStop()
    }

    override fun onDestroy() {
        if (isFinishing) {
            tabManager.releaseAllSessions()
        } else {
            tabManager.persistNormalTabs()
        }
        super.onDestroy()
    }
}
