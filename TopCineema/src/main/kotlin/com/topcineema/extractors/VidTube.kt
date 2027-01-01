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
 * VidTube (down.vidtube.one)
 *
 * The embed page contains a packed jwplayer setup with an HLS master playlist.
 * The embed has to be requested with the topcineema watch page as referer and
 * the resulting media playlist only accepts requests coming from down.vidtube.one.
 */
class VidTube : ExtractorApi() {
    override var name = "VidTube"
    override var mainUrl = "https://down.vidtube.one"
    override val requiresReferer = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        val response = app.get(url, referer = referer ?: DEFAULT_REFERER)
        val unpacked = getAndUnpack(response.text)
        val fileUrl = FILE_REGEX.find(unpacked)?.groupValues?.getOrNull(1) ?: return

        callback.invoke(
            newExtractorLink(
                source = name,
                name = name,
                url = fileUrl,
                type = ExtractorLinkType.M3U8
            ) {
                this.referer = "$mainUrl/"
                this.quality = Qualities.Unknown.value
            }
        )
    }

    companion object {
        private const val DEFAULT_REFERER = "https://topcineema.cc/"
        private val FILE_REGEX = Regex("""file\s*:\s*["']([^"']+)["']""")
    }
}
