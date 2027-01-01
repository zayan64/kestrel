package io.github.zayan64.kestrel

import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSessionSettings

/**
 * Centralized LibreWolf-inspired privacy defaults for GeckoView.
 */
object PrivacyConfig {

    const val DEFAULT_SEARCH_TEMPLATE = "https://duckduckgo.com/?q=%s"
    const val NEW_TAB_URL = "kestrel://newtab"
    const val HOME_URL = NEW_TAB_URL

    fun buildRuntimeSettings(): GeckoRuntimeSettings {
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
            .remoteDebuggingEnabled(false)
            .consoleOutput(false)
            .javaScriptEnabled(true)
            .webManifest(false)
            .globalPrivacyControlEnabled(true)
            .forceUserScalableEnabled(true)
            .loginAutofillEnabled(false)
            .build()
    }

    fun buildSessionSettings(
        isPrivate: Boolean,
        desktopMode: Boolean = false
    ): GeckoSessionSettings {
        val uaMode = if (desktopMode) {
            GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        } else {
            GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        }
        return GeckoSessionSettings.Builder()
            .usePrivateMode(isPrivate)
            .userAgentMode(uaMode)
            .useTrackingProtection(true)
            .build()
    }
}
