package io.github.zayan64.kestrel

import android.app.ActivityManager
import android.app.Application
import android.os.Build
import android.os.Process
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
    lateinit var dataStore: BrowserDataStore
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
            installExtensionPromptDelegate(created)
            runtime = created

            if (!dataStore.settings.ublockAutoInstallAttempted) {
                dataStore.updateSettings { it.copy(ublockAutoInstallAttempted = true) }
                installUBlockOrigin { _ -> }
            }
            return created
        }
    }

    private fun installExtensionPromptDelegate(rt: GeckoRuntime) {
        rt.webExtensionController.promptDelegate = object : WebExtensionController.PromptDelegate {
            override fun onInstallPromptRequest(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>,
                dataCollectionPermissions: Array<String>
            ): GeckoResult<WebExtension.PermissionPromptResponse> {
                val allowed = extension.id.contains("uBlock", ignoreCase = true) ||
                    extension.metaData?.name?.contains("uBlock", ignoreCase = true) == true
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
            ): GeckoResult<AllowOrDeny> = GeckoResult.fromValue(AllowOrDeny.ALLOW)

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
                val existing = list?.firstOrNull {
                    it.id.contains("uBlock", ignoreCase = true) ||
                        it.metaData?.name?.contains("uBlock", ignoreCase = true) == true
                }
                if (existing != null) {
                    controller.setAllowedInPrivateBrowsing(existing, true)
                    dataStore.updateSettings { it.copy(ublockInstalled = true) }
                    onComplete("uBlock Origin already active (${existing.metaData?.version ?: "installed"})")
                    return@accept
                }
                controller.install(PrivacyConfig.UBLOCK_AMO_URL).accept(
                    { ext ->
                        if (ext != null) {
                            controller.setAllowedInPrivateBrowsing(ext, true)
                            dataStore.updateSettings { it.copy(ublockInstalled = true) }
                            onComplete("uBlock Origin installed & active")
                        } else {
                            onComplete("uBlock Origin install returned null")
                        }
                    },
                    { err ->
                        onComplete(formatInstallError(err))
                    }
                )
            },
            { _ ->
                controller.install(PrivacyConfig.UBLOCK_AMO_URL).accept(
                    { ext ->
                        if (ext != null) {
                            controller.setAllowedInPrivateBrowsing(ext, true)
                            dataStore.updateSettings { it.copy(ublockInstalled = true) }
                            onComplete("uBlock Origin installed & active")
                        } else {
                            onComplete("uBlock Origin install returned null")
                        }
                    },
                    { err ->
                        onComplete(formatInstallError(err))
                    }
                )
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
