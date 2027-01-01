// Use an integer for version numbers
version = 1

cloudstream {
    description = "TopCineema - Arabic movies, TV series and anime streaming site"
    authors = listOf("TopCineema")

    /**
     * Status int as one of the following:
     * 0: Down
     * 1: Ok
     * 2: Slow
     * 3: Beta-only
     **/
    status = 1

    tvTypes = listOf("Movie", "TvSeries", "Anime")

    language = "ar"

    iconUrl = "https://topcineema.cc/wp-content/uploads/2023/05/cropped-icon-192x192.png"
}
