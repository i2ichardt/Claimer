package com.example.freegamesclaimer.store

import org.json.JSONObject

internal const val GOG_HOME = "https://www.gog.com/en"

internal const val GOG_GIVEAWAY_ID_PREFIX = "gog-giveaway-"

/** The one giveaway GOG shows in its homepage banner. The claim endpoint only ever applies to this game. */
data class GogGiveaway(
    val slug: String,
    val title: String,
    val productId: String? = null,
    val endsAt: String? = null
) {
    val url: String get() = "https://www.gog.com/en/game/$slug"
}

/** Reads the giveaway banner from the homepage HTML, or null when no giveaway is running. */
fun parseGogGiveaway(html: String): GogGiveaway? {
    val banner = html.indexOf("id=\"giveaway\"")
    if (banner < 0) return null
    val slug = Regex("""class="giveaway__overlay-link"[^>]*?href="[^"]*/game/([^"/?#]+)""")
        .find(html, banner)?.groupValues?.get(1)?.lowercase() ?: return null
    val details = Regex(""""properties":\{"endDate":"([^"]+)","product":\{"id":"(\d+)","title":("(?:[^"\\]|\\.)*")""")
        .find(html)
    val title = details?.groupValues?.get(3)?.let { runCatching { JSONObject("{\"t\":$it}").getString("t") }.getOrNull() }
        ?: Regex("""alt="([^"]+) giveaway"""", RegexOption.IGNORE_CASE).find(html, banner)?.groupValues?.get(1)
        ?: slug.replace('_', ' ').replace('-', ' ')
    return GogGiveaway(slug, title, details?.groupValues?.get(2), details?.groupValues?.get(1))
}

fun gogSlug(url: String): String? =
    Regex("""gog\.com/(?:[a-z]{2}/)?game/([^/?#]+)""", RegexOption.IGNORE_CASE)
        .find(url)?.groupValues?.get(1)?.lowercase()
