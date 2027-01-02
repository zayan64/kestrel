package io.github.zayan64.kestrel

import android.app.ActivityManager
import android.app.Application
import android.os.Build
import android.os.Process
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.zayan64.kestrel.data.BrowserDataStore
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

class KestrelApp : Application() {

    private var runtime: GeckoRuntime? = null
    private var autoInstallTriedThisLaunch = false
    lateinit var dataStore: BrowserDataStore
        private set

    var ublockExtension by mutableStateOf<WebExtension?>(null)
        private set
    var ublockStatus by mutableStateOf("Checking uBlock Origin...")
        private set

    override fun onCreate() {
        super.onCreate()
        if (!isMainProcess()) return
        installCrashRecorder()
        dataStore = BrowserDataStore(applicationContext)
    }

    fun getOrCreateRuntime(): GeckoRuntime {
        runtime?.let { return it }
        synchronized(this) {
            runtime?.let { return it }
            val created = GeckoRuntime.create(
                this,
                PrivacyConfig.buildRuntimeSettings(this, dataStore.settings)
            )
            installExtensionDelegates(created)
            runtime = created
            syncUBlockState(created)
            return created
        }
    }

    private fun isUBlock(ext: WebExtension): Boolean =
        ext.id.contains("uBlock", ignoreCase = true) ||
            ext.metaData?.name?.contains("uBlock", ignoreCase = true) == true

    private fun syncUBlockState(rt: GeckoRuntime) {
        val controller = rt.webExtensionController
        controller.list().accept(
            { list ->
                val existing = list?.firstOrNull { isUBlock(it) }
                if (existing != null) {
                    finalizeUBlock(controller, existing)
                } else if (!autoInstallTriedThisLaunch) {
                    autoInstallTriedThisLaunch = true
                    installUBlockOrigin { _ -> }
                } else {
                    ublockStatus = "Not installed"
                }
            },
            { err ->
                ublockStatus = formatInstallError(err)
            }
        )
    }

    private fun finalizeUBlock(controller: WebExtensionController, ext: WebExtension) {
        ublockExtension = ext
        dataStore.updateSettings { it.copy(ublockInstalled = true, ublockAutoInstallAttempted = true) }
        val ver = ext.metaData?.version ?: "installed"
        val isEnabled = ext.metaData?.enabled == true
        if (!isEnabled) {
            controller.enable(ext, WebExtensionController.EnableSource.USER).accept(
                { updated ->
                    val target = updated ?: ext
                    ublockExtension = target
                    controller.setAllowedInPrivateBrowsing(target, true)
                    ublockStatus = "Active ($ver)"
                },
                { _ ->
                    controller.setAllowedInPrivateBrowsing(ext, true)
                    ublockStatus = "Active ($ver)"
                }
            )
        } else {
            controller.setAllowedInPrivateBrowsing(ext, true)
            ublockStatus = "Active ($ver)"
        }
    }

    fun getUBlockDashboardUrl(): String? {
        val meta = ublockExtension?.metaData ?: return null
        val base = meta.baseUrl?.takeIf { it.isNotBlank() }
        if (base != null) {
            return if (base.endsWith("/")) "${base}dashboard.html" else "$base/dashboard.html"
        }
        return meta.optionsPageUrl?.takeIf { it.startsWith("moz-extension://") }
    }

    private fun installExtensionDelegates(rt: GeckoRuntime) {
        rt.webExtensionController.setAddonManagerDelegate(object : WebExtensionController.AddonManagerDelegate {
            override fun onReady(extension: WebExtension) {
                if (isUBlock(extension)) {
                    ublockExtension = extension
                    val ver = extension.metaData?.version ?: "active"
                    ublockStatus = "Active ($ver)"
                    rt.webExtensionController.setAllowedInPrivateBrowsing(extension, true)
                }
            }
        })

        rt.webExtensionController.promptDelegate = object : WebExtensionController.PromptDelegate {
            override fun onInstallPromptRequest(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>,
                dataCollectionPermissions: Array<String>
            ): GeckoResult<WebExtension.PermissionPromptResponse> {
                val allowed = isUBlock(extension)
                return GeckoResult.fromValue(
                    WebExtension.PermissionPromptResponse(
                        allowed,
                        allowed,
                        false
                    )
                )
            }

            override fun onUpdatePrompt(
                extension: WebExtension,
                newPermissions: Array<String>,
                newOrigins: Array<String>,
                newDataCollectionPermissions: Array<String>
            ): GeckoResult<AllowOrDeny> =
                GeckoResult.fromValue(if (isUBlock(extension)) AllowOrDeny.ALLOW else AllowOrDeny.DENY)

            override fun onOptionalPrompt(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>,
                dataCollectionPermissions: Array<String>
            ): GeckoResult<AllowOrDeny> = GeckoResult.fromValue(AllowOrDeny.DENY)
        }
    }

    fun installUBlockOrigin(onComplete: (String) -> Unit) {
        val rt = getOrCreateRuntime()
        val controller = rt.webExtensionController
        controller.list().accept(
            { list ->
                val existing = list?.firstOrNull { isUBlock(it) }
                if (existing != null) {
                    finalizeUBlock(controller, existing)
                    controller.update(existing).accept(
                        { updated ->
                            if (updated != null) {
                                finalizeUBlock(controller, updated)
                                onComplete("uBlock Origin updated to ${updated.metaData?.version ?: "latest"}")
                            } else {
                                onComplete("uBlock Origin up to date (${existing.metaData?.version ?: "active"})")
                            }
                        },
                        { err ->
                            onComplete("uBlock Origin active (${existing.metaData?.version ?: "ok"}); update check failed: ${formatInstallError(err)}")
                        }
                    )
                    return@accept
                }
                doInstall(controller, onComplete)
            },
            { _ ->
                doInstall(controller, onComplete)
            }
        )
    }

    private fun doInstall(controller: WebExtensionController, onComplete: (String) -> Unit) {
        controller.install(PrivacyConfig.UBLOCK_AMO_URL).accept(
            { ext ->
                if (ext != null) {
                    finalizeUBlock(controller, ext)
                    onComplete("uBlock Origin installed (${ext.metaData?.version ?: "active"})")
                } else {
                    ublockStatus = "Install returned null"
                    onComplete("uBlock Origin install returned null")
                }
            },
            { err ->
                val msg = formatInstallError(err)
                ublockStatus = msg
                onComplete(msg)
            }
        )
    }

    private fun formatInstallError(err: Throwable?): String {
        if (err == null) return "uBlock Origin failed: null error"
        return if (err is WebExtension.InstallException) {
            val detail = err.message?.takeIf { it.isNotBlank() } ?: err.toString()
            "uBlock error code ${err.code}: $detail"
        } else {
            "uBlock ${err.javaClass.simpleName}: ${err.message ?: "no message"}"
        }
    }

    fun readLastCrash(): String? {
        val file = File(filesDir, CRASH_FILE_NAME)
        return if (file.exists()) runCatching { file.readText(Charsets.UTF_8) }.getOrNull() else null
    }

    fun clearLastCrash() {
        runCatching { File(filesDir, CRASH_FILE_NAME).delete() }
    }

    private fun installCrashRecorder() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = StringWriter()
                PrintWriter(sw).use { pw ->
                    pw.println("Thread: ${thread.name}")
                    throwable.printStackTrace(pw)
                }
                File(filesDir, CRASH_FILE_NAME).writeText(sw.toString().take(12_000), Charsets.UTF_8)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun isMainProcess(): Boolean {
        val currentName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getProcessName()
        } else {
            val pid = Process.myPid()
            val am = getSystemService(ACTIVITY_SERVICE) as? ActivityManager
            am?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
        }
        return currentName == null || currentName == packageName
    }

    companion object {
        private const val CRASH_FILE_NAME = "last_crash.txt"
    }
}
