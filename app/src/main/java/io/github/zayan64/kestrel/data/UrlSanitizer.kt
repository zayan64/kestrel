package io.github.zayan64.kestrel.data

import android.net.Uri

/**
 * Strips known cross-site tracking query parameters before requests leave the device.
 */
object UrlSanitizer {

    private val TRACKING_PARAMS = setOf(
        "fbclid", "gclid", "gbraid", "wbraid", "dclid",
        "msclkid", "twclid", "ttclid", "yclid",
        "mc_cid", "mc_eid", "igshid", "vero_id",
        "_hsenc", "_hsmi", "mkt_tok",
        "oly_anon_id", "oly_enc_id",
        "ref_src", "ref_url", "spm", "si", "s_kwcid", "wickedid"
    )

    fun sanitize(rawUrl: String): String {
        if (!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://")) return rawUrl
        if (!rawUrl.contains("?")) return rawUrl
        return runCatching {
            val uri = Uri.parse(rawUrl)
            val names = uri.queryParameterNames
            if (names.isEmpty()) return rawUrl
            val hasTracker = names.any { isTrackingParam(it) }
            if (!hasTracker) return rawUrl

            val builder = uri.buildUpon().clearQuery()
            for (name in names) {
                if (isTrackingParam(name)) continue
                for (value in uri.getQueryParameters(name)) {
                    builder.appendQueryParameter(name, value)
                }
            }
            builder.build().toString()
        }.getOrDefault(rawUrl)
    }

    private fun isTrackingParam(name: String): Boolean {
        val lower = name.lowercase()
        return lower.startsWith("utm_") || lower in TRACKING_PARAMS
    }
}
