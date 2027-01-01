package io.github.zayan64.kestrel

import android.app.Application
import org.mozilla.geckoview.GeckoRuntime

class KestrelApp : Application() {

    lateinit var geckoRuntime: GeckoRuntime
        private set

    override fun onCreate() {
        super.onCreate()
        geckoRuntime = GeckoRuntime.create(this, PrivacyConfig.buildRuntimeSettings())
    }
}
