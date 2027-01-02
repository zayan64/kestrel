package io.github.zayan64.kestrel

import android.content.Context
import io.github.zayan64.kestrel.data.BrowserSettings
import io.github.zayan64.kestrel.data.DohProvider
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSessionSettings
import java.io.File

/**
 * LibreWolf-inspired privacy defaults + Gecko runtime preferences YAML.
 */
object PrivacyConfig {

    const val NEW_TAB_URL = "kestrel://newtab"
    const val UBLOCK_AMO_URL = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi"

    fun resolveDohUri(settings: BrowserSettings): String? = when (settings.dohProvider) {
        DohProvider.OFF -> null
        DohProvider.CUSTOM -> settings.customDohUri
            .replace("\r", "")
            .replace("\n", "")
            .replace("\"", "")
            .trim()
            .takeIf { it.startsWith("https://") }
        else -> settings.dohProvider.uri
    }

    fun writeRuntimeConfigYaml(context: Context, settings: BrowserSettings): File {
        val configFile = File(context.filesDir, "geckoview-config.yaml")
        val dohUri = resolveDohUri(settings)
        val trrMode = when {
            dohUri == null -> 0
            settings.dohStrict -> 3
            else -> 2
        }
        val yaml = buildString {
            appendLine("prefs:")
            appendLine("  media.peerconnection.enabled: ${!settings.disableWebRtc}")
            appendLine("  media.peerconnection.ice.default_address_only: ${settings.webrtcHardening}")
            appendLine("  media.peerconnection.ice.no_host: ${settings.webrtcHardening}")
            appendLine("  dom.security.https_only_mode: ${settings.httpsOnly}")
            appendLine("  privacy.resistFingerprinting: ${settings.resistFingerprinting}")
            appendLine("  apz.overscroll.enabled: ${settings.smoothScroll}")
            appendLine("  general.smoothScroll: ${settings.smoothScroll}")
            appendLine("  network.trr.mode: $trrMode")
            if (dohUri != null) {
                appendLine("  network.trr.uri: \"$dohUri\"")
            }
        }
        runCatching { configFile.writeText(yaml, Charsets.UTF_8) }
        return configFile
    }

    fun buildRuntimeSettings(context: Context, settings: BrowserSettings): GeckoRuntimeSettings {
        val configFile = writeRuntimeConfigYaml(context, settings)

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
            .configFilePath(configFile.absolutePath)
            .contentBlocking(contentBlocking)
            .aboutConfigEnabled(false)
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
        desktopMode: Boolean = false,
        trackingProtection: Boolean = true,
        allowJavascript: Boolean = true
    ): GeckoSessionSettings {
        val uaMode = if (desktopMode) {
            GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        } else {
            GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        }
        return GeckoSessionSettings.Builder()
            .usePrivateMode(isPrivate)
            .userAgentMode(uaMode)
            .useTrackingProtection(trackingProtection)
            .allowJavascript(allowJavascript)
            .build()
    }
}
