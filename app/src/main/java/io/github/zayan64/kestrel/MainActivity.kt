package io.github.zayan64.kestrel

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.zayan64.kestrel.data.TabSnapshotStore
import io.github.zayan64.kestrel.engine.TabManager
import io.github.zayan64.kestrel.ui.BrowserScreen
import org.mozilla.geckoview.GeckoSession
import java.util.ArrayDeque

class MainActivity : ComponentActivity() {

    private lateinit var tabManager: TabManager
    private val pendingAndroidPermQueue = ArrayDeque<Pair<Array<String>, GeckoSession.PermissionDelegate.Callback>>()
    private var activeAndroidPermCallback: GeckoSession.PermissionDelegate.Callback? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        val app = application as KestrelApp
        val runtime = app.getOrCreateRuntime()
        val snapshotStore = TabSnapshotStore(applicationContext)
        tabManager = TabManager(
            context = applicationContext,
            runtime = runtime,
            snapshotStore = snapshotStore,
            dataStore = app.dataStore,
            onRequestAndroidPermissions = { permissions, callback ->
                val launcher = androidPermLauncherRef
                if (launcher == null) {
                    callback.reject()
                } else if (activeAndroidPermCallback == null) {
                    activeAndroidPermCallback = callback
                    launcher.invoke(permissions)
                } else {
                    pendingAndroidPermQueue.addLast(permissions to callback)
                }
            }
        )
        tabManager.restoreOrInit(intent?.dataString)

        setContent {
            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->
                val allGranted = results.isNotEmpty() && results.values.all { it }
                val cb = activeAndroidPermCallback
                activeAndroidPermCallback = null
                if (allGranted) cb?.grant() else cb?.reject()
                val next = pendingAndroidPermQueue.pollFirst()
                val launcher = androidPermLauncherRef
                if (next != null && launcher != null) {
                    activeAndroidPermCallback = next.second
                    launcher.invoke(next.first)
                } else {
                    next?.second?.reject()
                }
            }

            LaunchedEffect(permissionLauncher) {
                androidPermLauncherRef = { perms -> permissionLauncher.launch(perms) }
            }

            LaunchedEffect(tabManager.isFullscreen) {
                applyFullscreenSystemBars(tabManager.isFullscreen)
            }

            MaterialTheme(colorScheme = darkColorScheme()) {
                val activeTab = tabManager.activeTab
                var lastCrashText by remember { mutableStateOf(app.readLastCrash()) }

                BackHandler(
                    enabled = tabManager.isFullscreen ||
                        tabManager.isFindVisible ||
                        (activeTab != null && (activeTab.canGoBack || !activeTab.isNewTab || tabManager.tabs.size > 1))
                ) {
                    val tab = tabManager.activeTab
                    when {
                        tabManager.isFullscreen -> tab?.session?.takeIf { it.isOpen }?.exitFullScreen()
                        tabManager.isFindVisible -> tabManager.closeFind()
                        tab?.canGoBack == true -> tab.session?.goBack()
                        tab != null && !tab.isNewTab -> tabManager.goHome(tab)
                        tab != null && tabManager.tabs.size > 1 -> tabManager.closeTab(tab.id)
                    }
                }

                if (activeTab != null) {
                    BrowserScreen(
                        app = app,
                        tabManager = tabManager,
                        activeTab = activeTab,
                        lastCrashLog = lastCrashText,
                        onClearCrashLog = {
                            app.clearLastCrash()
                            lastCrashText = null
                        },
                        onClearAndExit = {
                            app.dataStore.clearHistory()
                            tabManager.clearAllSiteDataAndClose { ok ->
                                if (!ok) {
                                    android.widget.Toast.makeText(
                                        this@MainActivity,
                                        "Could not confirm full site-data wipe",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                                finishAndRemoveTask()
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (::tabManager.isInitialized && tabManager.isFullscreen && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (::tabManager.isInitialized) {
            tabManager.isInPip = isInPictureInPictureMode
        }
    }

    private fun applyFullscreenSystemBars(fullscreen: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (fullscreen) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val uri = intent.dataString?.takeIf { it.isNotBlank() } ?: return
        tabManager.openTab(url = uri, isPrivate = false, select = true)
    }

    override fun onStart() {
        super.onStart()
        if (::tabManager.isInitialized) tabManager.setAppActive(true)
    }

    override fun onStop() {
        if (::tabManager.isInitialized) {
            tabManager.setAppActive(false)
            tabManager.persistNormalTabs()
        }
        super.onStop()
    }

    override fun onDestroy() {
        androidPermLauncherRef = null
        activeAndroidPermCallback?.reject()
        activeAndroidPermCallback = null
        while (pendingAndroidPermQueue.isNotEmpty()) {
            pendingAndroidPermQueue.pollFirst()?.second?.reject()
        }
        if (::tabManager.isInitialized) {
            tabManager.cancelAllPendingPermissions()
            if (isFinishing) {
                val app = application as KestrelApp
                if (app.dataStore.settings.clearOnExit) {
                    app.dataStore.clearHistory()
                    tabManager.clearAllSiteDataAndClose {}
                } else {
                    tabManager.releaseAllSessions()
                }
            } else {
                tabManager.releaseAllSessions()
            }
        }
        super.onDestroy()
    }

    companion object {
        private var androidPermLauncherRef: ((Array<String>) -> Unit)? = null
    }
}
