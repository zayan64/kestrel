package io.github.zayan64.kestrel

import android.app.ActivityManager
import android.app.Application
import android.os.Build
import android.os.Process
import org.mozilla.geckoview.GeckoRuntime
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

class KestrelApp : Application() {

    private var runtime: GeckoRuntime? = null

    override fun onCreate() {
        super.onCreate()
        if (!isMainProcess()) return
        installCrashRecorder()
    }

    /**
     * Lazy main-process-only GeckoRuntime creation.
     * Prevents IllegalStateException crashes inside GeckoView child processes (:tab, :gpu, etc.).
     */
    fun getOrCreateRuntime(): GeckoRuntime {
        runtime?.let { return it }
        synchronized(this) {
            runtime?.let { return it }
            val created = GeckoRuntime.create(this, PrivacyConfig.buildRuntimeSettings())
            runtime = created
            return created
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
