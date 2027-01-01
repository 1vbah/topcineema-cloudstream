package com.topcineema.extractors

import com.lagradost.cloudstream3.extractors.DoodLaExtractor
import com.lagradost.cloudstream3.extractors.StreamTape

/**
 * DoodStream clone used by topcineema.cc (d0o0d.com).
 * The built-in DoodLaExtractor already implements the pass_md5 flow and follows
 * the redirect to the actual media host, only the domain differs.
 */
class D0o0d : DoodLaExtractor() {
    override var mainUrl = "https://d0o0d.com"
}

/**
 * StreamTape mirror used by topcineema.cc (streamtape.cc).
 * The built-in StreamTape extractor only registers streamtape.com/.net/.xyz and
 * a few other mirrors, so the .cc domain is registered here.
 */
class StreamTapeCc : StreamTape() {
    override var mainUrl = "https://streamtape.cc"
}
