package com.topcineema.extractors

import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.getAndUnpack
import com.lagradost.cloudstream3.utils.newExtractorLink

/**
 * OkStream (okstream.online)
 *
 * The player data is not in the embed page itself, it is returned by a form POST
 * to `<origin>/dl` with the file code. The response contains a packed jwplayer
 * setup with the HLS master playlist. The POST is rejected unless the referer
 * belongs to the site embedding the player (topcineema.cc) and the request
 * comes from the player origin.
 */
class OkStream : ExtractorApi() {
    override var name = "OkStream"
    override var mainUrl = "https://okstream.online"
    override val requiresReferer = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        val code = EMBED_CODE_REGEX.find(url)?.groupValues?.getOrNull(1)
            ?: PATH_CODE_REGEX.find(url)?.groupValues?.getOrNull(1)
            ?: return
        val origin = ORIGIN_REGEX.find(url)?.value ?: mainUrl
        val embedUrl = if (url.contains("/embed-") || url.contains("/e/")) url else "$origin/e/$code.html"
        val siteReferer = referer?.takeIf { it.startsWith("http") } ?: DEFAULT_REFERER

        val body = app.post(
            "$origin/dl",
            data = mapOf(
                "op" to "embed",
                "file_code" to code,
                "auto" to "1",
                "referer" to siteReferer
            ),
            referer = embedUrl,
            headers = mapOf("Origin" to origin)
        ).text

        val unpacked = getAndUnpack(body)
        val fileUrl = FILE_REGEX.find(unpacked)?.groupValues?.getOrNull(1) ?: return

        callback.invoke(
            newExtractorLink(
                source = name,
                name = name,
                url = fileUrl,
                type = ExtractorLinkType.M3U8
            ) {
                this.referer = "$origin/"
                this.quality = Qualities.Unknown.value
            }
        )
    }

    companion object {
        private const val DEFAULT_REFERER = "https://topcineema.cc/"
        private val EMBED_CODE_REGEX = Regex("""/embed-([A-Za-z0-9]+?)(?:-\d+x\d+)?\.html""")
        private val PATH_CODE_REGEX = Regex("""/(?:e|d)/([A-Za-z0-9]+)""")
        private val ORIGIN_REGEX = Regex("""^https?://[^/]+""")
        private val FILE_REGEX = Regex("""file\s*:\s*["']([^"']+)["']""")
    }
}
