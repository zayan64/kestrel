package io.github.zayan64.kestrel

import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoRuntimeSettings

/**
 * Centralized LibreWolf-inspired privacy defaults for GeckoView.
 * All hardening flags live here so Phase 2 UI toggles can mutate one source of truth.
 */
object PrivacyConfig {

    const val DEFAULT_SEARCH_TEMPLATE = "https://duckduckgo.com/?q=%s"
    const val HOME_URL = "https://duckduckgo.com/"

    fun buildRuntimeSettings(
        debug: Boolean = false
    ): GeckoRuntimeSettings {
        val contentBlocking = ContentBlocking.Settings.Builder()
            .antiTracking(
                ContentBlocking.AntiTracking.DEFAULT or
                    ContentBlocking.AntiTracking.CRYPTOMINING or
                    ContentBlocking.AntiTracking.FINGERPRINTING or
                    ContentBlocking.AntiTracking.EMAIL or
                    ContentBlocking.AntiTracking.STP
            )
            .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
            .cookieBehaviorPrivateMode(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
            .enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.STRICT)
            .safeBrowsing(ContentBlocking.SafeBrowsing.NONE)
            .build()

        return GeckoRuntimeSettings.Builder()
            .contentBlocking(contentBlocking)
            .aboutConfigEnabled(true)
            .remoteDebuggingEnabled(debug)
            .consoleOutput(debug)
            .javaScriptEnabled(true)
            .webManifest(false)
            .globalPrivacyControlEnabled(true)
            .forceUserScalableEnabled(true)
            .loginAutofillEnabled(false)
            .build()
    }
}
