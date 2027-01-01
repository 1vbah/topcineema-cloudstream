package com.topcineema

import com.lagradost.cloudstream3.Actor
import com.lagradost.cloudstream3.DubStatus
import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.Score
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.SearchResponseList
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.addEpisodes
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.mainPageOf
import com.lagradost.cloudstream3.newAnimeLoadResponse
import com.lagradost.cloudstream3.newAnimeSearchResponse
import com.lagradost.cloudstream3.newEpisode
import com.lagradost.cloudstream3.newHomePageResponse
import com.lagradost.cloudstream3.newMovieLoadResponse
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.newSearchResponseList
import com.lagradost.cloudstream3.newTvSeriesLoadResponse
import com.lagradost.cloudstream3.newTvSeriesSearchResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.loadExtractor
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.CancellationException
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

class TopCineemaProvider : MainAPI() {
    override var mainUrl = "https://topcineema.cc"
    override var name = "TopCineema"
    override var lang = "ar"
    override val hasMainPage = true
    override val supportedTypes = setOf(TvType.Movie, TvType.TvSeries, TvType.Anime)

    // The site is behind Cloudflare, so the main page sections are fetched one by one.
    override var sequentialMainPage = true
    override var sequentialMainPageDelay: Long = 150L

    override val mainPage = mainPageOf(
        "$mainUrl/category/%d9%85%d8%b3%d9%84%d8%b3%d9%84%d8%a7%d8%aa-%d8%a7%d8%ac%d9%86%d8%a8%d9%8a/?key=episodes" to "آخر الحلقات",
        "$mainUrl/category/anime-series/?key=episodes" to "آخر الأنميات",
        "$mainUrl/category/%d9%85%d8%b3%d9%84%d8%b3%d9%84%d8%a7%d8%aa-%d8%a7%d8%b3%d9%8a%d9%88%d9%8a%d8%a9/?key=episodes" to "آخر الحلقات الأسيوية",
        "$mainUrl/movies/" to "آخر الأفلام",
        "$mainUrl/category/%d8%a7%d9%81%d9%84%d8%a7%d9%85-%d8%a7%d8%ac%d9%86%d8%a8%d9%8a-8/" to "أفلام أجنبي",
        "$mainUrl/category/%d9%85%d8%b3%d9%84%d8%b3%d9%84%d8%a7%d8%aa-%d8%a7%d8%ac%d9%86%d8%a8%d9%8a/" to "مسلسلات أجنبي",
        "$mainUrl/category/anime-series/" to "أنمي",
        "$mainUrl/netflix-series/" to "مسلسلات نتفليكس"
    )

    // -------------------------------------------------------------------------
    // Main page & search
    // -------------------------------------------------------------------------

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = pageUrl(request.data, page)
        val document = app.get(url).document
        val items = parseCards(document)
        return newHomePageResponse(request, items, hasNextPage(document, page))
    }

    override suspend fun search(query: String): List<SearchResponse>? {
        return search(query, 1)?.items
    }

    override suspend fun search(query: String, page: Int): SearchResponseList? {
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val url = buildString {
            append(mainUrl)
            append("/search/?query=")
            append(encodedQuery)
            append("&type=all")
            if (page > 1) {
                append("&offset=")
                append(page)
            }
        }
        val document = app.get(url).document
        val cards = parseSearchCards(document)
        return newSearchResponseList(cards, hasNextPage(document, page))
    }

    /**
     * Search returns post level cards, so for series every episode is a separate
     * result. Group those by the title without the episode part (keeping the first
     * URL, which load() resolves to the parent series anyway) so the result list
     * is not flooded with dozens of episodes of the same show.
     */
    private fun parseSearchCards(document: Document): List<SearchResponse> {
        // key -> (card, display title). LinkedHashMap keeps the first-seen order while a
        // later duplicate replaces the card: the results are sorted newest first, so the
        // last duplicate is the oldest episode of that show, which is less likely to be
        // a not-yet-published / dead link than the newest one.
        val grouped = LinkedHashMap<String, Pair<RawCard, String>>()
        val seen = HashSet<String>()
        for (element in listElements(document)) {
            val card = parseRawCard(element) ?: continue
            val match = EPISODE_SUFFIX_REGEX.find(card.title)
            if (match != null) {
                val baseTitle = card.title.substring(0, match.range.first).trim()
                if (baseTitle.isEmpty()) continue
                grouped["title:$baseTitle"] = card to baseTitle
            } else if (seen.add("url:${card.href}")) {
                grouped["url:${card.href}"] = card to card.title
            }
        }
        return grouped.values.map { (card, title) -> toSearchResponse(card, title) }
    }

    private fun parseCards(document: Document): List<SearchResponse> {
        return listElements(document)
            .mapNotNull { parseRawCard(it) }
            .distinctBy { it.href }
            .map { toSearchResponse(it) }
    }

    private fun listElements(document: Document): List<Element> {
        val inList = document.select("ul.Posts--List div.Small--Box:not(.Season)")
        return if (inList.isNotEmpty()) inList else document.select("div.Small--Box:not(.Season)")
    }

    private fun parseRawCard(element: Element): RawCard? {
        val link = element.selectFirst("a[href]") ?: return null
        val href = absoluteUrl(link.attr("href"))
        if (href.isBlank()) return null
        val title = link.attr("title").trim().ifBlank {
            element.selectFirst("h3.title")?.text()?.trim().orEmpty()
        }
        if (title.isBlank()) return null
        val poster = posterFrom(element.selectFirst("div.Poster img"))
        val score = element.selectFirst("li.imdbRating")?.text()?.let { text ->
            NUMBER_REGEX.find(text)?.value?.toDoubleOrNull()
        }
        return RawCard(title, href, poster, score)
    }

    private fun toSearchResponse(card: RawCard, title: String = card.title): SearchResponse {
        val year = YEAR_REGEX.find(title)?.value?.toIntOrNull()
        return when (getType(title, card.href)) {
            TvType.Anime -> newAnimeSearchResponse(title, card.href, TvType.Anime) {
                this.posterUrl = card.poster
                this.score = Score.from10(card.score)
                this.year = year
            }

            TvType.TvSeries -> newTvSeriesSearchResponse(title, card.href, TvType.TvSeries) {
                this.posterUrl = card.poster
                this.score = Score.from10(card.score)
                this.year = year
            }

            else -> newMovieSearchResponse(title, card.href, TvType.Movie) {
                this.posterUrl = card.poster
                this.score = Score.from10(card.score)
                this.year = year
            }
        }
    }

    private fun getType(title: String, url: String): TvType {
        val text = title.trim()
        return when {
            (text.startsWith("انمي") || text.startsWith("أنمي")) && !text.contains("فيلم") -> TvType.Anime
            text.contains("مسلسل") || text.contains("الحلقة") || text.contains("الموسم") || url.contains("/series/") -> TvType.TvSeries
            else -> TvType.Movie
        }
    }

    // -------------------------------------------------------------------------
    // Load (details page)
    // -------------------------------------------------------------------------

    override suspend fun load(url: String): LoadResponse? {
        return loadPage(url, 0)
    }

    private suspend fun loadPage(url: String, depth: Int): LoadResponse? {
        val response = app.get(url)
        if (response.code >= 400) return null
        val document = response.document

        // Season and episode pages also show season boxes. When opened directly
        // (from search, main page or recommendations) resolve the parent series
        // from the breadcrumbs first so the whole series is shown.
        if (depth == 0) {
            val parentUrl = parentSeriesUrl(document, url)
            if (parentUrl != null) {
                return loadPage(parentUrl, 1)
            }
        }

        val title = extractTitle(document) ?: return null
        val details = parseDetails(document, title)

        // Main series page: has the seasons section but no episode list. Season and
        // episode pages have both (and are normally already resolved above).
        val hasEpisodeList = document.selectFirst("section.allepcont .row > a[href]") != null
        val hasSeasonsSection = document.selectFirst("section.allseasonss") != null

        return if (hasSeasonsSection && !hasEpisodeList) {
            loadSeries(document, url, title, details)
        } else {
            loadMovie(document, url, title, details)
        }
    }

    private fun extractTitle(document: Document): String? {
        val heading = document.selectFirst("h1.post-title")?.text()?.trim()
        if (!heading.isNullOrBlank()) return heading
        return document.selectFirst("meta[property=og:title]")?.attr("content")
            ?.substringBefore(" - ")
            ?.trim()
            ?.ifBlank { null }
    }

    /**
     * Returns the series URL from the breadcrumbs of a season/episode page.
     * On a series page the only /series/ breadcrumb is the current page itself,
     * in which case null is returned.
     */
    private fun parentSeriesUrl(document: Document, currentUrl: String): String? {
        val currentPath = normalizePath(currentUrl)
        return document.select("#mpbreadcrumbs a[href]")
            .map { absoluteUrl(it.attr("href")) }
            .firstOrNull { href ->
                href.contains("/series/") && normalizePath(href) != currentPath
            }
    }

    private suspend fun loadSeries(document: Document, url: String, title: String, details: Details): LoadResponse {
        val type = getType(title, url)

        val seasons = document.select("section.allseasonss .Small--Box.Season > a[href]")
            .mapIndexedNotNull { index, anchor ->
                val href = absoluteUrl(anchor.attr("href"))
                if (href.isBlank()) return@mapIndexedNotNull null
                val number = anchor.selectFirst(".epnum")?.text()
                    ?.let { DIGITS_REGEX.find(it)?.value?.toIntOrNull() }
                    ?: (index + 1)
                SeasonLink(number, href)
            }
            .distinctBy { it.url }
            .sortedBy { it.number }

        val episodes = ArrayList<Episode>()
        for (season in seasons) {
            episodes.addAll(loadSeasonEpisodes(season.url, season.number))
        }

        return if (type == TvType.Anime) {
            newAnimeLoadResponse(title, url, type) {
                applyDetails(details)
                addEpisodes(DubStatus.Subbed, episodes)
            }
        } else {
            newTvSeriesLoadResponse(title, url, type, episodes) {
                applyDetails(details)
            }
        }
    }

    private suspend fun loadSeasonEpisodes(seasonUrl: String, seasonNumber: Int): List<Episode> {
        val seasonDocument = app.get(seasonUrl).document

        val direct = seasonDocument.select("section.allepcont .row > a[href]")
            .mapIndexedNotNull { index, anchor ->
                val href = absoluteUrl(anchor.attr("href"))
                if (href.isBlank()) return@mapIndexedNotNull null
                val epTitle = anchor.selectFirst("div.ep-info h2")?.text()?.trim().orEmpty()
                    .ifBlank { anchor.attr("title").trim() }
                val epNumber = anchor.selectFirst(".epnum")?.text()
                    ?.let { DIGITS_REGEX.find(it)?.value?.toIntOrNull() }
                    ?: (index + 1)
                val poster = posterFrom(anchor.selectFirst("div.image img"))
                newEpisode(href.trimEnd('/') + "/watch/") {
                    this.name = epTitle.ifBlank { "الحلقة $epNumber" }
                    this.season = seasonNumber
                    this.episode = epNumber
                    this.posterUrl = poster
                }
            }

        // Season pages only show the latest 50 episodes. When there are more, the
        // page links to "<season>/list/" which paginates through all episodes.
        if (seasonDocument.selectFirst("#load-more-episodes") == null) {
            return direct.reversed()
        }

        val all = loadEpisodeList(seasonUrl, seasonNumber)
        return if (all.isNotEmpty()) all else direct.reversed()
    }

    private suspend fun loadEpisodeList(seasonUrl: String, seasonNumber: Int): List<Episode> {
        val base = seasonUrl.trimEnd('/') + "/list/"
        val episodes = ArrayList<Episode>()
        var page = 1
        while (true) {
            val url = if (page == 1) base else "$base?page=$page"
            val response = app.get(url)
            if (response.code >= 400) break
            val document = response.document

            val cards = document.select("ul.Posts--List div.Small--Box:not(.Season)")
                .ifEmpty { document.select("div.Small--Box:not(.Season)") }
                .mapNotNull { element ->
                    val link = element.selectFirst("a[href]") ?: return@mapNotNull null
                    val href = absoluteUrl(link.attr("href"))
                    if (href.isBlank() || href.contains("/series/")) return@mapNotNull null
                    val cardTitle = link.attr("title").trim()
                        .ifBlank { element.selectFirst("h3.title")?.text()?.trim().orEmpty() }
                    val epNumber = EPISODE_NUMBER_REGEX.find(cardTitle)?.groupValues?.getOrNull(1)?.toIntOrNull()
                        ?: element.selectFirst("div.number")?.text()?.let { DIGITS_REGEX.find(it)?.value?.toIntOrNull() }
                        ?: return@mapNotNull null
                    val poster = posterFrom(element.selectFirst("div.Poster img"))
                    newEpisode(href.trimEnd('/') + "/watch/") {
                        this.name = cardTitle.ifBlank { "الحلقة $epNumber" }
                        this.season = seasonNumber
                        this.episode = epNumber
                        this.posterUrl = poster
                    }
                }
            episodes.addAll(cards)

            if (cards.isEmpty() || !hasNextPage(document, page)) break
            page += 1
            if (page > MAX_EPISODE_LIST_PAGES) break
        }
        return episodes.distinctBy { it.episode }.sortedBy { it.episode }
    }

    private suspend fun loadMovie(document: Document, url: String, title: String, details: Details): LoadResponse {
        val watchUrl = absoluteUrl(document.selectFirst("a.watch[href]")?.attr("href").orEmpty())
            .ifBlank { url.trimEnd('/') + "/watch/" }
        return newMovieLoadResponse(title, url, TvType.Movie, watchUrl) {
            applyDetails(details)
        }
    }

    private fun LoadResponse.applyDetails(details: Details) {
        this.posterUrl = details.poster
        this.year = details.year
        this.plot = details.plot
        this.tags = details.tags
        this.score = details.score
        this.duration = details.duration
        this.recommendations = details.recommendations
        addActors(details.actors)
    }

    private fun parseDetails(document: Document, title: String): Details {
        val poster = posterFrom(document.selectFirst("div.MainSingle div.left div.image img"))
            ?: document.selectFirst("meta[property=og:image]")?.attr("content")?.trim()?.ifBlank { null }

        val plot = document.selectFirst("div.story")?.text()?.trim()?.ifBlank { null }

        val taxLinks = document.select("ul.RightTaxContent a[href]")
        val genres = taxLinks
            .filter { it.attr("href").contains("/genre/") }
            .map { it.text().trim() }
            .filter { it.isNotEmpty() }
        val qualities = taxLinks
            .filter { it.attr("href").contains("/Quality/", ignoreCase = true) }
            .map { it.text().trim() }
            .filter { it.isNotEmpty() }
        val tags = (genres + qualities).distinct().ifEmpty { null }

        val year = taxLinks.firstOrNull { it.attr("href").contains("/release-year/") }
            ?.text()?.trim()?.toIntOrNull()
            ?: YEAR_REGEX.find(title)?.value?.toIntOrNull()

        val score = document.selectFirst("div.imdbR span")?.text()?.trim()?.toDoubleOrNull()

        val actors = document.select("ul.RightTaxContent li.actor a")
            .map { it.text().trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .map { Actor(it) }

        // Prefer the human readable "158 دقيقة" entry, fall back to the ISO 8601 meta tag.
        val duration = document.select("ul.RightTaxContent li")
            .firstOrNull { it.text().contains("دقيقة") }
            ?.text()
            ?.let { DURATION_TEXT_REGEX.find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }
            ?: document.selectFirst("meta[itemprop=duration]")?.attr("content")?.let { parseIsoDuration(it) }

        val recommendations = document
            .select("div.related--Posts div.Small--Box:not(.Season), section.otherser div.Small--Box:not(.Season)")
            .mapNotNull { parseRawCard(it) }
            .distinctBy { it.href }
            .map { toSearchResponse(it) }

        return Details(
            poster = poster,
            year = year,
            plot = plot,
            tags = tags,
            score = Score.from10(score),
            duration = duration,
            actors = actors,
            recommendations = recommendations
        )
    }

    private fun parseIsoDuration(value: String): Int? {
        val match = ISO_DURATION_REGEX.find(value.trim()) ?: return null
        val hours = match.groupValues[1].toIntOrNull() ?: 0
        val minutes = match.groupValues[2].toIntOrNull() ?: 0
        val seconds = match.groupValues[3].toIntOrNull() ?: 0
        val total = hours * 60 + minutes + if (seconds >= 30) 1 else 0
        return total.takeIf { it > 0 }
    }

    // -------------------------------------------------------------------------
    // Links
    // -------------------------------------------------------------------------

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val watchUrl = absoluteUrl(data)
        val response = app.get(watchUrl)
        if (response.code >= 400) return false
        val document = response.document

        val embedUrls = LinkedHashSet<String>()

        // The first server is already rendered in the page.
        document.select("div.player--iframe iframe[src]").forEach { iframe ->
            val src = absoluteUrl(iframe.attr("src"))
            if (src.startsWith("http")) embedUrls.add(src)
        }

        // Every other server is available through Server.php (POST id + server index).
        val serverAjaxUrl = mainUrl.trimEnd('/') + "/wp-content/themes/movies2023/Ajaxat/Single/Server.php"
        val servers = document.select("li.server--item[data-id][data-server]")
        for (server in servers) {
            val id = server.attr("data-id").trim()
            val index = server.attr("data-server").trim()
            if (id.isEmpty() || index.isEmpty()) continue
            try {
                val serverResponse = app.post(
                    serverAjaxUrl,
                    data = mapOf("id" to id, "i" to index),
                    referer = watchUrl,
                    headers = mapOf(
                        "x-requested-with" to "XMLHttpRequest",
                        "origin" to mainUrl.trimEnd('/')
                    )
                )
                serverResponse.document.select("iframe[src]").forEach { iframe ->
                    val src = absoluteUrl(iframe.attr("src"))
                    if (src.startsWith("http")) embedUrls.add(src)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A single broken server should not prevent the other servers from loading.
            }
        }

        var found = false
        for (embedUrl in embedUrls) {
            try {
                val loaded = loadExtractor(embedUrl, watchUrl, subtitleCallback, callback)
                if (loaded) found = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Ignore a single failing extractor and try the next server.
            }
        }
        return found
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun pageUrl(url: String, page: Int): String {
        if (page <= 1) return url
        val queryIndex = url.indexOf('?')
        val base = (if (queryIndex >= 0) url.substring(0, queryIndex) else url).trimEnd('/')
        val query = if (queryIndex >= 0) url.substring(queryIndex) else ""
        return "$base/page/$page/$query"
    }

    private fun hasNextPage(document: Document, currentPage: Int): Boolean {
        val next = currentPage + 1
        val nextStr = next.toString()
        return document.select("ul.page-numbers a[href], a.page-numbers[href]").any { link ->
            val href = link.attr("href")
            val text = link.text().trim()
            link.hasClass("next") ||
                text == nextStr ||
                href.contains("/page/$next/") ||
                Regex("""[?&](?:page|offset)=$next(?:&|$)""").containsMatchIn(href)
        }
    }

    private fun absoluteUrl(href: String): String {
        val value = href.trim()
        return when {
            value.isBlank() -> ""
            value.startsWith("http://") || value.startsWith("https://") -> value
            value.startsWith("//") -> "https:$value"
            value.startsWith("/") -> mainUrl.trimEnd('/') + value
            else -> mainUrl.trimEnd('/') + "/" + value
        }
    }

    /** Decoded path (no scheme/host/query, no trailing slash) used to compare URLs. */
    private fun normalizePath(url: String): String {
        val withoutQuery = url.substringBefore('#').substringBefore('?')
        val path = SCHEME_HOST_REGEX.replaceFirst(withoutQuery, "")
        return try {
            URLDecoder.decode(path.replace("+", "%2B"), "UTF-8").trimEnd('/')
        } catch (e: Exception) {
            path.trimEnd('/')
        }
    }

    private fun posterFrom(image: Element?): String? {
        if (image == null) return null
        val candidates = listOf(
            image.attr("data-src"),
            image.attr("data-lazy-src"),
            image.attr("data-original"),
            image.attr("src")
        )
        return candidates
            .firstOrNull { it.isNotBlank() && !it.trim().endsWith("/cover.jpg") }
            ?.trim()
            ?.let { absoluteUrl(it) }
    }

    private data class SeasonLink(val number: Int, val url: String)

    companion object {
        private const val MAX_EPISODE_LIST_PAGES = 50

        private val EPISODE_SUFFIX_REGEX = Regex("""\s*الحلقة\s*(\d+|الاخيرة|الاخيره).*$""")
        private val EPISODE_NUMBER_REGEX = Regex("""الحلقة\s*(\d+)""")
        private val DURATION_TEXT_REGEX = Regex("""(\d+)\s*دقيقة""")
        private val ISO_DURATION_REGEX = Regex("""^PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?$""")
        private val NUMBER_REGEX = Regex("""\d+(?:\.\d+)?""")
        private val DIGITS_REGEX = Regex("""\d+""")
        private val YEAR_REGEX = Regex("""\b(19|20)\d{2}\b""")
        private val SCHEME_HOST_REGEX = Regex("""^https?://[^/]+""")
    }
}

private data class RawCard(
    val title: String,
    val href: String,
    val poster: String?,
    val score: Double?
)

private data class Details(
    val poster: String?,
    val year: Int?,
    val plot: String?,
    val tags: List<String>?,
    val score: Score?,
    val duration: Int?,
    val actors: List<Actor>,
    val recommendations: List<SearchResponse>
)
