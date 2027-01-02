# Agent handoff — CloudStream extension repo (TopCineema + FaselHD)

Last updated: 2027-01-02

- **Working copy:** `C:\Users\Home\Documents\Projet par défaut` (Windows, PowerShell)
- **Remote:** <https://github.com/1vbah/topcineema-cloudstream> (public repository)
- **Branches:** `main` = source code, `builds` = CI artifacts (`plugins.json` + `*.cs3` files)
- **Install entry point for users:** `https://raw.githubusercontent.com/1vbah/topcineema-cloudstream/main/repo.json`
- **Generated plugin list:** `https://raw.githubusercontent.com/1vbah/topcineema-cloudstream/builds/plugins.json`

> **GitHub token:** the user's personal access token is stored in
> `AGENT_HANDOFF.local.md` in the repository root. That file is **gitignored**
> (`*.local.md`) and must **never** be committed or pushed — the repository is public.
> Read the token from that file when you need to call the GitHub API or push.
> If the token returns 401, ask the user for a new one and update
> `AGENT_HANDOFF.local.md`. Remind the user to revoke it when the work is done.

## Current status

| Item | Status |
| --- | --- |
| **TopCineema provider** (`https://topcineema.cc`) | **Complete, published, CI green.** Verified live: home, search, series/episodes, movie details, link extraction. |
| **FaselHD provider** (`https://www.faselhd.cc/main`) | **Not started in the repo yet.** Research and player-JS analysis done; implement `FaselHD/` module next. |
| Last CI run on `main` (`df954a3`) | Run [#3](https://github.com/1vbah/topcineema-cloudstream/actions/runs/53160999513) — success. `builds` branch currently has `plugins.json` + `TopCineema.cs3` only. |

The immediate goal is to add https://www.faselhd.cc/main as a second CloudStream provider in
this same repository, push it to `main`, let GitHub Actions build it, and confirm the
`builds` branch contains both plugins.

## Environment / toolchain on this machine

The machine has **no system Java or Android SDK**, and `git` is not on `PATH`.
Everything needed was downloaded under `C:\Users\Home\AppData\Local\Temp\opencode`
(referred to as `%TEMP%\opencode` below).

| Tool | Path / note |
| --- | --- |
| Git | `C:\Program Files\Git\cmd\git.exe` (add `C:\Program Files\Git\cmd` to `PATH`). Git Credential Manager sign-in fails ("user cancelled"); push with an explicit token URL and `GIT_TERMINAL_PROMPT=0`. |
| Node.js | `C:\Program Files\nodejs\node.exe` v26.13.1 (used for JS deobfuscation and smoke-checking player scripts). |
| JDK 17 | `%TEMP%\opencode\tools\work\jdk-17.0.21.1+2` |
| Kotlin 2.4.0 compiler | `%TEMP%\opencode\tools\work\kc240\kotlinc\bin\kotlinc.bat` (use this one — CloudStream's `classes.jar` has Kotlin 2.4 metadata). |
| Kotlin 2.1.0 compiler | `%TEMP%\opencode\tools\work\kotlinc` — **do not use**, it fails on Kotlin 2.4 metadata. |
| CloudStream API stubs | `%TEMP%\opencode\tools\classes.jar` (inspect with `%TEMP%\opencode\tools\work\jdk-17.0.21.1+2\bin\javap.exe`). |
| Runtime jars for smoke tests | `%TEMP%\opencode\tools\runtime\` (coroutines, ktor, ksoup, cryptography, rhino, Jackson, NewPipeExtractor, …), plus jars directly in `%TEMP%\opencode\tools\` (`NiceHttp-0.4.11.jar`, `jsoup-1.18.3.jar`, okhttp, okio, json, coroutines 1.7.1). |
| Android SDK | `%TEMP%\opencode\android-sdk` (`platforms/android-35`, `build-tools/35.0.0` + `34.0.0`). |
| Gradle build test harness | `%TEMP%\opencode\ktcheck\run-gradle-test.ps1`: copies the repo to `%TEMP%\opencode\buildtest`, writes `local.properties` with `sdk.dir`, sets `GITHUB_REPOSITORY=testuser/testrepo`, and runs `gradlew.bat --no-daemon --console=plain make makePluginsJson` (builds all modules). Gradle 8.12 is cached in `C:\Users\Home\.gradle`. |
| kotlinc smoke harness | `%TEMP%\opencode\ktcheck\` — `src/` (copy of TopCineema sources + an `android.content.Context` stub), `smoke/Smoke.kt`, `smoke/Smoke2.kt`, `run-compile.ps1`. `run-compile.ps1` uses `work\kc240\kotlinc` (Kotlin 2.4.0), includes `classes.jar` + deps + `android-sdk\platforms\android-35\android.jar`, and outputs to `out-240`. `smoke/` classes are compiled/run against `classes.jar` + `tools\runtime\*` and can hit live sites for non-WebView code (see `smoke-cp.txt`). |
| FaselHD research files | `%TEMP%\opencode\faselhd\` (see below). |
| In-app browser tools | The `browser` namespace (load the `browser` skill first) can open https://www.faselhd.cc/main and passes the Cloudflare challenge after ~15 s. From the solved page, `fetch(url, { credentials: 'include' })` works. |

PowerShell scripts must be run with:
`powershell -NoProfile -ExecutionPolicy Bypass -File <script>`.
Keep `.ps1` files ASCII-only (non-ASCII in paths breaks Windows PowerShell 5.1); the repo
folder name is `Projet par défaut` (with accents), so find it with
`Get-ChildItem 'C:\Users\Home\Documents' -Directory | Where-Object { Test-Path (Join-Path $_.FullName 'repo.json') }`.

## GitHub / CI mechanics

### Token usage (with the token from `AGENT_HANDOFF.local.md`)

```powershell
$pat = ([regex]::Match((Get-Content -Raw 'AGENT_HANDOFF.local.md'), 'ghp_[A-Za-z0-9]+')).Value
$h = @{
    Authorization          = "Bearer $pat"
    Accept                 = 'application/vnd.github+json'
    'X-GitHub-Api-Version' = '2022-11-28'
    'User-Agent'           = 'opencode'
}
# Verify identity (user should be 1vbah):
Invoke-RestMethod -Uri 'https://api.github.com/user' -Headers $h | Select-Object login, id
```

### Pushing

```powershell
$env:Path = 'C:\Program Files\Git\cmd;' + $env:Path
$env:GIT_TERMINAL_PROMPT = '0'
$pat = ([regex]::Match((Get-Content -Raw 'AGENT_HANDOFF.local.md'), 'ghp_[A-Za-z0-9]+')).Value
& 'C:\Program Files\Git\cmd\git.exe' add <files...>
& 'C:\Program Files\Git\cmd\git.exe' commit -m "..."
& 'C:\Program Files\Git\cmd\git.exe' push "https://1vbah:$pat@github.com/1vbah/topcineema-cloudstream.git" main
```

- Do **not** store the token in `origin` (it is plain
  `https://github.com/1vbah/topcineema-cloudstream.git`) or in any tracked file.
- The workflow triggers on pushes to `main` **except** pushes that only touch `*.md`
  files (`paths-ignore: '*.md'`). To trigger a build you must push a non-Markdown change
  (e.g. Kotlin source, `build.gradle.kts`, `.gitignore`, `repo.json`).
- Repository Actions permissions already allow write access
  (`default_workflow_permissions: write`), so the workflow can force-push the `builds` branch.

### CI workflow (`.github/workflows/build.yml`)

1. Checks out `main` to `src/` and `builds` to `builds/`.
2. `rm -f builds/*.cs3` (template deviation: `-f` so a fresh `builds` branch does not fail).
3. JDK 17 (`actions/setup-java@v4`, Temurin) and Android SDK
   (`android-actions/setup-android@v4`; `@v2` fails on current runners).
4. In `src/`: `./gradlew make makePluginsJson`.
5. Copies `**/build/*.cs3` and `build/plugins.json` into `builds/`.
6. Amends the last commit on `builds` and force-pushes.

Monitor runs with the GitHub API:

```powershell
$api = 'https://api.github.com/repos/1vbah/topcineema-cloudstream'
$runs = Invoke-RestMethod -Uri "$api/actions/runs?per_page=3" -Headers $h
$runs.workflow_runs | Select-Object run_number, id, status, conclusion, head_sha, head_branch, created_at
# job log: Invoke-WebRequest -Uri "$api/actions/jobs/<jobId>/logs" -Headers $h -OutFile ci.log
# artifacts: Invoke-RestMethod -Uri "$api/contents/plugins.json?ref=builds" -Headers $h
# raw list: https://raw.githubusercontent.com/1vbah/topcineema-cloudstream/builds/plugins.json
```

`%TEMP%\opencode\ktcheck\monitor-ci.ps1` is a reference monitoring script (it expects a
`.pat` file that no longer exists — update it to read `AGENT_HANDOFF.local.md` if you reuse it).

## Repository layout and build

```
.
├── .github/workflows/build.yml   # CI described above
├── build.gradle.kts              # root build: Kotlin Gradle plugin 2.4.0, AGP 8.7.3,
│                                 #   CloudStream Gradle plugin -SNAPSHOT, namespace
│                                 #   "com.topcineema" for all subprojects, minSdk 21,
│                                 #   compileSdk/targetSdk 35, deps: CloudStream pre-release,
│                                 #   NiceHttp 0.4.11, jsoup 1.18.3, Jackson 2.13.1
├── settings.gradle.kts           # auto-includes every subdir that has build.gradle.kts
├── gradle.properties, gradlew(.bat), gradle/wrapper/*
├── repo.json                     # CloudStream repository manifest (install URL)
├── README.md                     # user-facing docs (currently TopCineema only)
├── AGENT_HANDOFF.md              # this file
├── AGENT_HANDOFF.local.md        # local only, gitignored: GitHub token (never commit)
└── TopCineema/                   # working extension module
    ├── build.gradle.kts          # version 1, status 1, language "ar",
    │                             #   tvTypes Movie/TvSeries/Anime, iconUrl
    └── src/main/
        ├── AndroidManifest.xml   # <manifest />
        └── kotlin/com/topcineema/
            ├── TopCineemaPlugin.kt  # @CloudstreamPlugin, load(context)
            ├── TopCineemaProvider.kt
            └── extractors/{VidTube,UpDown,OkStream,Dood}.kt
```

Template deviations already documented in `README.md`: Kotlin 2.4.0, setup-java v4,
setup-android v4, `rm -f` cleanup.

To add a new module: create `FaselHD/build.gradle.kts` (with `version = 1` and the
`cloudstream { ... }` block) plus `src/main/AndroidManifest.xml` and sources. Because
`settings.gradle.kts` auto-includes any subdirectory with a `build.gradle.kts`, no
settings edit is needed. The root build forces `namespace = "com.topcineema"` on every
subproject — either override it in `FaselHD/build.gradle.kts` with
`android { namespace = "com.faselhd" }` (as the old arprov plugin did) or keep the
default and verify Gradle accepts two modules with the same namespace (it likely will,
but a unique namespace is safer).

## TopCineema (finished — treat as reference, do not break it)

- Provider package `com.topcineema`, plugin `TopCineemaPlugin` registers
  `TopCineemaProvider` + extractors `VidTube`, `UpDown`, `OkStream`, `D0o0d : DoodLaExtractor()`,
  `StreamTapeCc : StreamTape()`.
- Home: 8 listing sections with pagination; `sequentialMainPage = true`; search with
  grouping of episodes by show; series episodes resolved from breadcrumbs; seasons with
  >50 episodes completed from `/list/` pages; movie/episode details parsed; links loaded via
  `loadExtractor` (VidTube M3U8, UpDown MP4, DoodStream, StreamTape, plus built-ins).
- Verified live with smoke harness and live provider tests; built and published by CI.
- TopCineema site is not Cloudflare-challenged the same way as FaselHD — do not assume
  the same HTTP approach works for FaselHD.

## FaselHD task — research findings

Target: add provider for `https://www.faselhd.cc/main` (Arabic streaming site, WordPress
theme `faselhd_2020`; assets on `static.faselhdcdn.com`; icon observed:
`https://static.faselhdcdn.com/wp-content/uploads/2022/06/cropped-icon-03-192x192.png`).

### 1. Cloudflare protection (main technical challenge)

- Plain server-side requests (NiceHttp/PowerShell without a real browser) to
  `/main`, `/movies`, `/series`, `/episodes`, `/anime`, `/most_recent`, `/?s=...`, `/faq`,
  `/robots.txt`, `/sitemap.xml` all return **403** with `cf-mitigated: challenge`
  ("Just a moment...", 6 KB challenge page). The root `/` occasionally returns 200
  (~17.8 KB), `/wp-json/` returns plain 404.
- The in-app browser passes the challenge after ~15 s. Visible JS cookies after solving
  included `_ga`, `_ga_90Y2KCT5XX`, `fcuid`; no `cf_clearance` cookie was seen in the
  browser diagnostics. Replaying the browser UA (`Chrome/158.0.0.0`) + these cookies
  server-side still returned 403.
- Later, even in the browser, `fetch()` of another page returned the 403 challenge once
  (after a prior successful fetch), so clearance can be rate-limited / short-lived and
  per-session. A WebView-based solver with persistent cookies is needed.
- The provider must solve the challenge with an Android `WebView` (in-app) and either:
  (a) use CloudStream's built-in `com.lagradost.cloudstream3.network.CloudflareKiller` /
  `WebViewResolver` (present in `classes.jar`; old arprov provider imports them and sets
  `usesWebView = true`), or (b) attach a hidden WebView to the current Activity, drive the
  challenge, and extract HTML/cookies (approach in `csar-CloudflareSolver.kt`).
  Verify how CloudStream registers the WebView interceptor and whether `load(context)`
  gives an Activity context on-device. **WebView behavior cannot be tested locally
  (JVM-only environment) — it must be verified by installing on a device/emulator.**

### 2. Site structure (from live in-app browser)

- **Home `/main`:** `#slideshow` / `#homeSlide` swiper slider (`.slideContent`, `.h1 a`,
  `.imdbRate`, `.slideCats span`, `p`, `.poster`); then `section#blockList` blocks with
  `.blockHead` (`.h3` title + "شاهد الكل" link):
  - "آخر الحلقات المضافة" — cards `.epDivHome` / `.epHomeContent`, link `/episodes`
  - "آخر الأفلام المضافة" — cards `.blockMovie` / `.blockMovieMeta h5`, link `/all-movies`
  - "آخر الحلقات الأسيوية المضافة" — link `/asian-episodes`
  - "آخر الأنميات المضافة" — `.blockAlt`
  - "أفضل مسلسلات هذا الشهر" — `.mb-5`
- **Listing pages** `/episodes`, `/movies` (all movies), `/series`, `/anime`,
  `/asian-episodes`:
  - cards `div.postDiv > a[href] > .imgdiv-class img[data-src]` + `.postInner`
    (`.playIcon`, `.posTop span.quality` e.g. `1080p WEB-DL` / `8 حلقة`, `span.cat`
    genres, `.h1` title)
  - pagination `ul.pagination.justify-content-center > li.page-item > a.page-link`
    (`.../<section>/page/2`; active `li.page-item.disabled.active > span.page-link`;
    `›` next, `»` last). `/series` had 178 pages, `/anime` 85 pages.
- **Search** `GET /?s=<query>`: page title `لقد بحثت عن - فاصل إعلاني`; results are
  `div.postDiv` cards including `/seasons/<slug>` and `/movies/...` links; pagination URL
  form not yet confirmed (probably `/page/N/?s=` or `/?s=...&page=N`).
- **Series / seasons**
  - `/seasons/<slug>` page (e.g. `/seasons/مسلسل-harry-potter`): `.singleInfo .title.h1`,
    `#seasonList` with `.seasonDiv` entries (onclick `window.location.href = '...'`,
    `img[data-src]`, `.title`, class `active` marks current), `.imdbRate`,
    `ul.tabs-ul li` server tabs, `iframe[name=playeriframe]`.
  - Season page `/series/<slug>-الموسم-الأول`: `.singleInfo .title.h1`,
    `.posterImg img`, `.singleDesc`, `#epAll a` episode links ("الحلقة 1", …),
    `#seasonList .seasonDiv`, `ul.tabs-ul li` server tabs
    (`onclick="player_iframe.location.href = 'https://www.faselhd.cc/video_player?player_token=…'"`),
    `<iframe name="playeriframe" data-src="…/video_player?player_token=…" src="">`,
    `.imdbRate`, `.quality`.
- **Movie page** `/movies/<slug>` (snapshot: `%TEMP%\opencode\faselhd\movie-clayface.html`,
  104 KB):
  - `.posterImg img`, `meta[itemprop=image]`, `og:image`, `.singleDesc`,
    `.singleInfo .title.h1`, `.quality`
  - `#singleList` rows: categories `التصنيف` → `/movies-cats/<slug>` links, quality
    `جودة المشاهدة` → `/movies_quality/1080p-web-dl`, classification `التصنيف العمري`
    → `/movies_types/r`, … (remaining rows still need inspection: year, country, language,
    duration, actors, etc.)
  - `ul.tabs-ul li` has **2 server tabs** with `onclick="player_iframe.location.href = 'https://www.faselhd.cc/video_player?player_token=…'"`.
  - Note: in the saved movie snapshot the literal `playeriframe` string was **not**
    found, only the `player_iframe` JS references / tab onclicks — verify per page type.
- **Player page** `GET /video_player?player_token=<long token>` (HTML ~94 KB
  "FaselHD Player"; token is a long base64-ish value with `::` and URL-encoded tail).
  Token may be single-use / tied to referer: in one test fetching the iframe's `data-src`
  URL over plain fetch returned 404 while the `onclick` URL returned 200; navigating the
  browser to the `onclick` URL worked. Fetch each player URL once and keep its referer.
  Page loads JW Player 8.33.2 + jQuery 3.2.1 + js-cookie 2.2.0 and inline scripts:
  - script 0 (~28 KB): anti-bot/obfuscated markup generator (`document.write`), not
    needed for media extraction.
  - script 1 (~33 KB, `_0x` obfuscated): calls `document.write` with
    `<button class="hd_btn" data-url="…m3u8">auto|1080p|720p|360p</button>` buttons.
  - script 2 (~36 KB): defines `var hlsPlaylist = _0x52e254` (JSON with
    `{"preload":"none","sources":[{"file":"https://master.c.scdns.io/stream/v2/…/master.m3u8","type":"hls","hlshtml":true,"label":"Aut…`),
    `mp4Playlist = null`, `mainPlayer = jwplayer("player")`, `mainPlayer.load(hlsPlaylist)`.
  - Static server HTML does **not** contain plain `.m3u8` URLs (obfuscated). Browser-rendered
    DOM does (buttons inserted by script 1). Analysis in Node (files in
    `%TEMP%\opencode\faselhd\`):
    - `run-script1.js` → executing script 1 with a stub `document.write` yields the four
      `.hd_btn` buttons with `data-url`:
      `https://master.c.scdns.io/stream/v2/<id>/<ts>/normal/0/<ip>/yes/<hash>/www.faselhd.cc/master.m3u8`
      ("auto") and `https://r467--1pqdyczv.c.scdns.io/stream/v1/hls/<id>/<ts>/www.faselhd.cc/all/<ip>/yes/DZ/0/01-02/4/<hash>/160_hd1080b_playlist.m3u8`
      (1080p), `155_hd720b_playlist.m3u8` (720p), `140_sd360b_playlist.m3u8` (360p).
    - `run-player2.js` → executing script 2 with stub `jwplayer`/`document`/`$` exposes
      `hlsPlaylist.sources[0].file` = the master m3u8. `hlsPlaylist` is also available in
      the page after load (`document.documentElement.outerHTML` snapshot
      `player.html` already includes the `.hd_btn` buttons).
  - Recommended extraction on device: load the player page in the WebView (or evaluate
    its inline scripts / loaded DOM), then read `.hd_btn[data-url]` attributes and/or
    `hlsPlaylist` via JS evaluation; or intercept media requests / JW Player
    `setup`/`load` calls. Check whether stream URLs need `Referer: <player page URL>` /
    `Origin` headers when played (likely yes for the CDN). Verify CloudStream's
    `evalJs`/`JsInterpreter`/Rhino can run the obfuscated scripts if used outside a
    WebView (untested; Node executes them fine).
  - Build links with `newExtractorLink(...)` (`ExtractorLinkType.M3U8`) and quality labels
    from button text (`auto`, `1080p`, `720p`, `360p`), e.g. via `Qualities` /
    `getVideoQualityFromName`.

### 3. Reference implementations (downloaded, not yet adapted)

Files in `%TEMP%\opencode\faselhd\`:

- `csar-Faselhd.kt` (36 KB), `csar-CloudflareSolver.kt` (10 KB), `csar-FaselhdPlugin.kt`,
  `csar-build.gradle.kts` — from `mo7AmMeD64/cs-ar` `Faselhd/`:
  - package `com.faselhd`; plugin is `@CloudstreamPlugin class FaselhdPlugin : Plugin()` and
    passes the `Context` from `load(context: Context)` into `FASELHD(context)`.
  - `CloudflareSolver.solve(activity, url, userAgent)` adds an invisible `WebView` to
    `activity.findViewById(android.R.id.content)`, simulates touch clicks on the challenge
    checkbox (CSS path `html > body > div:nth-of-type(1) > div > div:nth-of-type(2) > div`),
    polls until Cloudflare is gone, returns `document.documentElement.outerHTML` parsed by
    Jsoup. 60 s timeout.
  - Provider resolves base URL by calling `app.get(mainUrl)` and following redirects;
    builds modern browser headers (`Cookie` from `CookieManager.getCookie(url)`, UA,
    sec-ch-ua, sec-fetch-*, accept-language) for requests.
  - Targets older mirror `https://web31312x.faselhdx.bid`, not `www.faselhd.cc`; selectors
    may be similar (same theme) but need checking against current HTML.
- `arprov-FaselHDProvider.kt` (88 KB), `arprov-FaselHDPlugin.kt`,
  `arprov-build.gradle.kts` — from `ramailo1/arprov`:
  - package `com.lagradost.cloudstream3.faselhd`; `FaselHDPlugin : BasePlugin()` with
    `load()`; `usesWebView = true`; imports `CloudflareKiller` and `WebViewResolver` from
    `com.lagradost.cloudstream3.network`.
  - Has extensive regexes for `video_player?player_token=` / `videoplayer?playertoken`,
    `playeriframe`, absolute/relative `.m3u8`/`.mp4` and JSON `"file"/"src"` media URLs,
    plus raw HTML scanning; notes player tokens are single-use. Targets
    `faselhdx.bid` / `web31818x.faselhdx.bid`, not current `faselhd.cc`.
- `JsInterpreter.kt` — copy of CloudStream's own JS interpreter source (for reference if
  evaluating player scripts outside WebView).
- Snapshots/scripts: `movie-clayface.html`, `player.html`, `script0.js`, `script1.js`,
  `script2.js`, `run-player*.js`, `run-script1.js`, `analyze.js`, `*.out`.

### 4. CloudStream API notes (verified in `classes.jar` / previous work)

- `MainAPI` open properties: `name`, `mainUrl`, `lang`, `hasMainPage`, `supportedTypes`;
  override `mainPage` via `mainPageOf(...)`, `sequentialMainPage`,
  `getMainPage(page, request: MainPageRequest)`, `search(query, page)`,
  `load(url)`, `loadLinks(data, isSub, subtitleCallback, callback)`.
- Builders: `newHomePageResponse`, `newSearchResponseList`, `newMovieSearchResponse`,
  `newTvSeriesSearchResponse`, `newAnimeSearchResponse`, `newMovieLoadResponse`,
  `newTvSeriesLoadResponse`, `newAnimeLoadResponse`, `newEpisode`, `addEpisodes`,
  `addActors`, `Score.from10`, `Actor`.
- Networking: `app.get/post` (NiceHttp; `defaultHeaders` already includes `USER_AGENT`),
  `loadExtractor(embedUrl, referer, subtitleCallback, callback)`, `newExtractorLink`,
  `ExtractorLinkType`, `Qualities`, `getVideoQualityFromName`, `getAndUnpack`,
  `evalJs`, `JsUnpacker`, `JsHunter`, `JsInterpreter`.
- Plugins: `@CloudstreamPlugin class X : Plugin() { override fun load(context: Context) }`,
  `registerMainAPI(...)`, `registerExtractorAPI(...)`.
- WebView/Cloudflare helpers confirmed present in `classes.jar`:
  `com.lagradost.cloudstream3.network.CloudflareKiller`,
  `com.lagradost.cloudstream3.network.WebViewResolver`,
  `com.lagradost.cloudstream3.utils.JsInterpreter`.
  Inspect signatures with
  `& "$tools\work\jdk-17.0.21.1+2\bin\javap.exe" -classpath classes.jar -p com.lagradost.cloudstream3.network.CloudflareKiller`.
- TopCineema source is the style/import reference for provider code.

## Suggested next steps for FaselHD

1. **Optional extra recon** via the in-app browser (`browser` tools) on live
   `https://www.faselhd.cc`: inspect full markup/metadata rows on movie/series/season
   pages (year, duration, actors, country, language, rating, recommendations), slider
   items, `#epAll` episode URLs, listing card links, search pagination; save raw snapshots
   to `%TEMP%\opencode\faselhd\`.
2. **Decide the WebView strategy**: read `arprov-FaselHDProvider.kt` around `usesWebView`,
   `CloudflareKiller`, `WebViewResolver`, and read `javap` signatures. Compare with csar's
   hidden-Activity-WebView solver. Contain Cloudflare solving in one helper so the rest of
   the provider can call `getHtml(url)` / `getDocument(url)` and get Jsoup docs. Make sure
   cookies from `CookieManager` + matching UA are passed to NiceHttp requests, or fetch
   HTML via `evaluateJavascript("document.documentElement.outerHTML")` in the WebView.
3. **Implement `FaselHD/` module**:
   - `build.gradle.kts` (version 1, description, authors, status 1, language `ar`, tvTypes
     `Movie`, `TvSeries`, `Anime`, icon URL above; add module namespace if needed).
   - `src/main/AndroidManifest.xml` (`<manifest />`).
   - `src/main/kotlin/com/faselhd/FaselHDPlugin.kt` (`@CloudstreamPlugin`, `load(context)`
     registers provider; keep context/activity for WebView if needed).
   - `FaselHDProvider.kt` + `CloudflareSolver.kt` (or equivalent):
     - home sections from `/main` or listing endpoints (decide one-request vs
       `mainPageOf` per section; handle `/main` slider if using one-request parsing);
     - search `/?s=`;
     - `load`: movie (`/movies/...`), series/season (`/seasons/...`, `/series/...`),
       episodes (build episode list with season numbers, resolve episode page → series if
       needed); fill name, poster, plot, year, genres, rating, actors, duration,
       recommendations as available;
     - `loadLinks`: collect all server tabs (`ul.tabs-ul li[onclick]` / iframe `data-src`),
       for each once fetch player page through WebView, wait for JS, extract
       `.hd_btn[data-url]` and/or `hlsPlaylist` m3u8 URLs, return `ExtractorLink`s with
       quality labels and referer; de-duplicate URLs.
4. **Compile locally**:
   - Copy the new `FaselHD` sources into `%TEMP%\opencode\ktcheck\src` and run
     `powershell -NoProfile -ExecutionPolicy Bypass -File "%TEMP%\opencode\ktcheck\run-compile.ps1"`
     (uses Kotlin 2.4.0, `classes.jar` + deps + `android.jar`); verify no type errors.
   - Run the full Gradle build via
     `powershell -NoProfile -ExecutionPolicy Bypass -File "%TEMP%\opencode\ktcheck\run-gradle-test.ps1"`
     and confirm it generates `buildtest\build\plugins.json` with **both** plugins and both
     `.cs3` files.
5. **Update docs/manifest**:
   - `README.md`: document FaselHD provider, module, Cloudflare/WebView behavior, and both
     plugins in the build.
   - `repo.json`: consider updating `name`/`description` to cover both providers (keep
     `pluginLists` URL pointing at `builds/plugins.json`).
6. **Commit + push** (token from `AGENT_HANDOFF.local.md`) to `main` with a non-`.md`
   change so CI runs; monitor the Actions run until success; verify `builds/plugins.json`
   lists both `TopCineema` and `FaselHD` with downloadable `.cs3` URLs.
7. Tell the user to install/update from the repo and test FaselHD on-device (Cloudflare
   solving and player playback cannot be validated locally). Remind the user to revoke
   the GitHub token when finished.

## Known caveats / things still to verify

- WebView/Cloudflare solver behavior on Android is untested locally.
- Whether the stream CDN URLs require a `Referer`/`Origin`/cookies; test via device.
- Exact search pagination URL pattern and season/episode URL structure (verify live).
- Some movie metadata rows and recommendations selectors were not fully captured yet.
- Player token single-use behavior: don't fetch a player URL twice; construct one URL per
  server and reuse that response.
