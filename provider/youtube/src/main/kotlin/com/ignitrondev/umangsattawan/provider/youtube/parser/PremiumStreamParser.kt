/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.provider.youtube.parser

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Inspects authenticated YouTube Music InnerTube responses for:
 * 1) Active YouTube Premium / YouTube Music Premium membership status (`accountMenu` & `SPunlimited`).
 * 2) Premium-tier 200kbps+ audio streams (256kbps VBR Opus itag 774 / 256kbps AAC itag 141) from
 *    authenticated `youtubei/v1/player` responses.
 */
internal object PremiumStreamParser {

    const val PREMIUM_BITRATE_THRESHOLD_BPS = 200_000
    private const val ITAG_OPUS_256 = 774
    private const val ITAG_AAC_256 = 141

    data class HighBitrateAudio(
        val url: String,
        val mimeType: String,
        val bitrateBps: Int,
        val contentLengthBytes: Long?,
        val loudnessDb: Double?,
        val headers: Map<String, String>,
    )

    /**
     * Parses `youtubei/v1/account/account_menu` for YouTube Premium / Music Premium indicators.
     *
     * Returns:
     * - `true` when the account clearly has an active Premium membership (no upsell + paid membership
     *   management or Premium header badge).
     * - `false` when the menu clearly shows a free-tier upsell ("Get Music Premium", "Try Music Premium",
     *   "Get YouTube Premium", "Upgrade").
     * - `null` when inconclusive (caller can fall back to `browse(browseId = "SPunlimited")`).
     */
    fun parsePremiumStatus(accountMenuJson: JsonObject): Boolean? {
        val popup = (accountMenuJson.arr("actions")?.firstOrNull() as? JsonObject)
            .path("openPopupAction", "popup", "multiPageMenuRenderer")
            ?: accountMenuJson.findObjects("multiPageMenuRenderer").firstOrNull()
            ?: return null

        val header = popup.path("header", "activeAccountHeaderRenderer")
        val headerTexts = buildList {
            header.obj("accountName").text()?.let(::add)
            header.obj("email").text()?.let(::add)
            header?.findObjects("metadataBadgeRenderer")?.forEach { badge ->
                badge.str("label")?.let(::add)
                badge.str("tooltip")?.let(::add)
            }
        }
        val hasHeaderPremiumBadge = headerTexts.any { text ->
            val lower = text.lowercase()
            lower.contains("premium") && !lower.contains("get ") && !lower.contains("try ")
        }
        if (hasHeaderPremiumBadge) return true

        val links = popup.findObjects("compactLinkRenderer") + popup.findObjects("toggleMenuServiceItemRenderer")
        if (links.isEmpty()) return null

        var hasUpsell = false
        var hasPaidMembershipLink = false
        var hasPremiumBenefitLink = false

        for (link in links) {
            val title = (link.obj("title").text() ?: link.obj("defaultText").text()).orEmpty().lowercase()
            val subtitle = link.obj("subtitle").text().orEmpty().lowercase()
            val combined = "$title $subtitle".trim()
            val iconType = link.path("icon", "iconType")?.jsonPrimitive?.content?.uppercase().orEmpty()
            val browseId = link.path("navigationEndpoint", "browseEndpoint", "browseId")
                ?.jsonPrimitive?.content.orEmpty()
            val url = link.path("navigationEndpoint", "urlEndpoint", "url")
                ?.jsonPrimitive?.content.orEmpty().lowercase()

            if (
                combined.contains("get music premium") ||
                combined.contains("try music premium") ||
                combined.contains("get youtube premium") ||
                combined.contains("try youtube premium") ||
                combined.contains("upgrade") ||
                combined.contains("free trial") ||
                url.contains("/music_premium") ||
                url.contains("/premium") && (combined.contains("get") || combined.contains("try"))
            ) {
                hasUpsell = true
            }

            if (
                combined.contains("your premium benefits") ||
                combined.contains("premium benefits") ||
                combined.contains("manage membership") ||
                iconType == "YOUTUBE_PREMIUM" ||
                iconType == "MUSIC_PREMIUM"
            ) {
                hasPremiumBenefitLink = true
            }

            if (
                browseId.equals("SPunlimited", ignoreCase = true) ||
                combined.contains("paid memberships") ||
                combined.contains("purchases and memberships") ||
                combined.contains("memberships") ||
                iconType == "MONETIZATION_ON" ||
                iconType == "PAID" ||
                iconType == "MEMBERSHIP"
            ) {
                hasPaidMembershipLink = true
            }
        }

        return when {
            hasUpsell -> false
            hasPremiumBenefitLink -> true
            hasPaidMembershipLink -> null // Ambiguous on some locales ("Purchases and memberships" appears on free accounts too); verify via SPunlimited
            else -> null
        }
    }

    /**
     * Parses `youtubei/v1/browse` with `browseId = "SPunlimited"` (Purchases & Memberships) to confirm
     * whether an active YouTube Premium / YouTube Music Premium membership exists.
     */
    fun parseMembershipsBrowse(browseJson: JsonObject): Boolean {
        val raw = browseJson.toString().lowercase()
        val hasActiveSignals = listOf(
            "manage membership",
            "individual membership",
            "family membership",
            "student membership",
            "next billing",
            "renews on",
            "membership benefits",
            "your premium benefits",
            "youtube music premium",
            "youtube premium",
        ).any { signal -> raw.contains(signal) }

        if (!hasActiveSignals) return false

        val hasStrongActiveMarker = listOf(
            "manage membership",
            "individual membership",
            "family membership",
            "student membership",
            "next billing",
            "renews on",
            "your premium benefits",
            "deactivate",
            "pause membership",
            "cancel membership",
        ).any { marker -> raw.contains(marker) }

        if (hasStrongActiveMarker) return true

        val isOnlyUpsell = listOf(
            "try it free",
            "start free trial",
            "get music premium",
            "get youtube premium",
            "no active memberships",
        ).any { upsell -> raw.contains(upsell) }

        return !isOnlyUpsell
    }

    /**
     * Scans `youtubei/v1/player` `streamingData.adaptiveFormats` for a direct Premium-tier audio
     * stream (`bitrate >= 200_000` bps), prioritizing 256kbps VBR Opus (`itag == 774`), then
     * 256kbps AAC (`itag == 141`), then the highest available 200kbps+ audio stream.
     */
    fun parseHighBitrateAudio(
        playerJson: JsonObject,
        headers: Map<String, String> = emptyMap(),
    ): HighBitrateAudio? {
        val status = playerJson.obj("playabilityStatus").str("status")
        if (status != null && !status.equals("OK", ignoreCase = true)) return null

        val formats = playerJson.obj("streamingData").arr("adaptiveFormats").objects()
        if (formats.isEmpty()) return null

        val loudnessDb = playerJson.path("playerConfig", "audioConfig")
            .let { (it as? JsonObject)?.get("loudnessDb")?.jsonPrimitive?.content?.toDoubleOrNull() }

        val candidates = formats.mapNotNull { format ->
            val mimeType = format.str("mimeType") ?: return@mapNotNull null
            if (!mimeType.startsWith("audio/", ignoreCase = true)) return@mapNotNull null
            val url = format.str("url")?.takeIf { it.startsWith("http", ignoreCase = true) }
                ?: return@mapNotNull null
            val itag = format["itag"]?.jsonPrimitive?.intOrNull ?: 0
            val avgBitrate = format["averageBitrate"]?.jsonPrimitive?.intOrNull ?: 0
            val bitrate = format["bitrate"]?.jsonPrimitive?.intOrNull ?: 0
            val effectiveBitrate = maxOf(avgBitrate, bitrate)
            val isKnownPremiumItag = itag == ITAG_OPUS_256 || itag == ITAG_AAC_256
            if (!isKnownPremiumItag && effectiveBitrate < PREMIUM_BITRATE_THRESHOLD_BPS) {
                return@mapNotNull null
            }
            val priority = when (itag) {
                ITAG_OPUS_256 -> 3
                ITAG_AAC_256 -> 2
                else -> 1
            }
            val contentLength = format["contentLength"]?.jsonPrimitive?.longOrNull
                ?: format.str("contentLength")?.toLongOrNull()
            Triple(
                priority,
                effectiveBitrate.coerceAtLeast(if (isKnownPremiumItag) 256_000 else effectiveBitrate),
                HighBitrateAudio(
                    url = url,
                    mimeType = mimeType,
                    bitrateBps = effectiveBitrate.coerceAtLeast(if (isKnownPremiumItag) 256_000 else effectiveBitrate),
                    contentLengthBytes = contentLength,
                    loudnessDb = loudnessDb,
                    headers = headers,
                ),
            )
        }

        return candidates
            .maxWithOrNull(compareBy<Triple<Int, Int, HighBitrateAudio>>({ it.first }, { it.second }))
            ?.third
    }
}
