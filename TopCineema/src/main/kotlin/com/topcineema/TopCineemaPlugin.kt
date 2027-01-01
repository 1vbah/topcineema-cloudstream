package com.topcineema

import android.content.Context
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin
import com.topcineema.extractors.D0o0d
import com.topcineema.extractors.OkStream
import com.topcineema.extractors.StreamTapeCc
import com.topcineema.extractors.UpDown
import com.topcineema.extractors.VidTube

@CloudstreamPlugin
class TopCineemaPlugin : Plugin() {
    override fun load(context: Context) {
        registerMainAPI(TopCineemaProvider())

        // Extractors for the servers used by topcineema.cc that are not covered
        // (or covered under a different domain) by the built-in extractors.
        registerExtractorAPI(VidTube())
        registerExtractorAPI(UpDown())
        registerExtractorAPI(OkStream())
        registerExtractorAPI(D0o0d())
        registerExtractorAPI(StreamTapeCc())
    }
}
