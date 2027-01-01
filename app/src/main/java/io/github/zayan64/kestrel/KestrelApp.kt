package io.github.zayan64.kestrel

import android.app.Application
import org.mozilla.geckoview.GeckoRuntime

/**
 * Owns the single GeckoRuntime instance for the entire process.
 * GeckoView throws if GeckoRuntime.create() is called more than once per process.
 */
class KestrelApp : Application() {

    lateinit var geckoRuntime: GeckoRuntime
        private set

    override fun onCreate() {
        super.onCreate()
        geckoRuntime = GeckoRuntime.create(
            this,
            PrivacyConfig.buildRuntimeSettings(debug = BuildConfig.DEBUG)
        )
    }
}
