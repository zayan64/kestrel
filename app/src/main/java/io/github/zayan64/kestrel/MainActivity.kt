package io.github.zayan64.kestrel

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import java.net.URLEncoder

class MainActivity : ComponentActivity() {

    private lateinit var session: GeckoSession
    private var currentUrl by mutableStateOf(PrivacyConfig.HOME_URL)
    private var urlInput by mutableStateOf(PrivacyConfig.HOME_URL)
    private var progress by mutableIntStateOf(0)
    private var canGoBack by mutableStateOf(false)
    private var canGoForward by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val runtime = (application as KestrelApp).geckoRuntime
        session = GeckoSession().apply {
            progressDelegate = object : GeckoSession.ProgressDelegate {
                override fun onPageStart(session: GeckoSession, url: String) {
                    currentUrl = url
                    urlInput = url
                }

                override fun onProgressChange(session: GeckoSession, progressValue: Int) {
                    progress = progressValue
                }

                override fun onPageStop(session: GeckoSession, success: Boolean) {
                    progress = 100
                }
            }

            navigationDelegate = object : GeckoSession.NavigationDelegate {
                override fun onCanGoBack(session: GeckoSession, canGoBackValue: Boolean) {
                    canGoBack = canGoBackValue
                }

                override fun onCanGoForward(session: GeckoSession, canGoForwardValue: Boolean) {
                    canGoForward = canGoForwardValue
                }

                override fun onLocationChange(
                    session: GeckoSession,
                    url: String?,
                    perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                    hasUserGesture: Boolean
                ) {
                    if (!url.isNullOrBlank()) {
                        currentUrl = url
                        urlInput = url
                    }
                }
            }
        }

        session.open(runtime)
        val initialUri = intent?.dataString ?: PrivacyConfig.HOME_URL
        session.loadUri(initialUri)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                BackHandler(enabled = canGoBack) {
                    session.goBack()
                }
                BrowserScreen(
                    session = session,
                    urlInput = urlInput,
                    progress = progress,
                    canGoBack = canGoBack,
                    canGoForward = canGoForward,
                    onUrlInputChange = { urlInput = it },
                    onNavigate = { raw -> navigateTo(raw) },
                    onBack = { session.goBack() },
                    onForward = { session.goForward() },
                    onReloadOrStop = {
                        if (progress in 1..99) session.stop() else session.reload()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.dataString?.let { session.loadUri(it) }
    }

    override fun onDestroy() {
        session.close()
        super.onDestroy()
    }

    private fun navigateTo(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        val target = when {
            trimmed.startsWith("http://") ||
                trimmed.startsWith("https://") ||
                trimmed.startsWith("about:") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> PrivacyConfig.DEFAULT_SEARCH_TEMPLATE.replace(
                "%s",
                URLEncoder.encode(trimmed, "UTF-8")
            )
        }
        session.loadUri(target)
    }
}

@Composable
private fun BrowserScreen(
    session: GeckoSession,
    urlInput: String,
    progress: Int,
    canGoBack: Boolean,
    canGoForward: Boolean,
    onUrlInputChange: (String) -> Unit,
    onNavigate: (String) -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReloadOrStop: () -> Unit
) {
    val focusManager = LocalFocusManager.current

    Scaffold(
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (progress in 1..99) {
                        LinearProgressIndicator(
                            progress = { progress / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack, enabled = canGoBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        IconButton(onClick = onForward, enabled = canGoForward) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward")
                        }
                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = onUrlInputChange,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp),
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            leadingIcon = {
                                Icon(Icons.Default.Shield, contentDescription = "Privacy Shield")
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    focusManager.clearFocus()
                                    onNavigate(urlInput)
                                }
                            )
                        )
                        IconButton(onClick = onReloadOrStop) {
                            if (progress in 1..99) {
                                Icon(Icons.Default.Close, contentDescription = "Stop")
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = "Reload")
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
                    setSession(session)
                }
            },
            update = { view ->
                if (view.session != session) {
                    view.setSession(session)
                }
            }
        )
    }
}
