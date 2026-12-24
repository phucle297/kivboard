package com.kivboard.android

import java.net.URI
import java.net.URLEncoder
import org.json.JSONObject

internal data class GifFile(val url: String, val mime: String, val size: Int)
internal data class Gif(val title: String, val preview: GifFile, val files: List<GifFile>)
internal data class GifPage(val items: List<Gif>, val hasNext: Boolean)

private val mimeTypes = mapOf("gif" to "image/gif", "webp" to "image/webp", "png" to "image/png")

// No customer_id or ad parameters are sent, so requests carry only the search and region.
internal fun klipyUrl(key: String, stickers: Boolean, query: String, page: Int, region: String): String {
    fun encode(value: String) = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    val path = (if (stickers) "stickers" else "gifs") + if (query.isBlank()) "/trending" else "/search"
    val parameters = buildList {
        add("page=$page")
        add("per_page=24")
        add("content_filter=high")
        add("format_filter=gif,webp")
        if (region.length == 2) add("locale=${encode(region.lowercase())}")
        if (query.isNotBlank()) add("q=${encode(query.trim())}")
    }
    return "https://api.klipy.com/api/v1/${encode(key)}/$path?${parameters.joinToString("&")}"
}

internal fun isKlipyMedia(url: String) = try {
    val uri = URI(url)
    uri.scheme == "https" && uri.host.orEmpty().let { it == "klipy.com" || it.endsWith(".klipy.com") }
} catch (_: java.net.URISyntaxException) {
    false
}

// Keep the order KLIPY returns. Skip only entries this keyboard cannot display.
internal fun parseGifs(json: String): GifPage {
    val data = JSONObject(json).getJSONObject("data")
    val list = data.getJSONArray("data")
    val items = (0 until list.length()).mapNotNull { index ->
        val item = list.optJSONObject(index) ?: return@mapNotNull null
        val sizes = item.optJSONObject("file") ?: return@mapNotNull null
        fun files(size: String): List<GifFile> {
            val formats = sizes.optJSONObject(size) ?: return emptyList()
            return mimeTypes.mapNotNull { (name, mime) ->
                val file = formats.optJSONObject(name) ?: return@mapNotNull null
                GifFile(file.optString("url"), mime, file.optInt("size")).takeIf { isKlipyMedia(it.url) }
            }
        }
        val previews = files("xs") + files("sm")
        val preview = previews.firstOrNull { it.mime == "image/webp" } ?: previews.firstOrNull() ?: return@mapNotNull null
        Gif(item.optString("title"), preview, files("md") + files("sm") + files("hd"))
    }
    return GifPage(items, data.optBoolean("has_next"))
}

internal const val MAX_SHARED_GIF = 4 * 1024 * 1024

/** The best file that the editor accepts, or null if it takes no images. */
internal fun Gif.fileFor(accepted: List<String>): GifFile? {
    fun matches(file: GifFile) = accepted.any { it == file.mime || it == "image/*" || it == "*/*" }
    return files.firstOrNull { matches(it) && it.size in 1..MAX_SHARED_GIF }
        ?: files.filter(::matches).minByOrNull { it.size }
}
