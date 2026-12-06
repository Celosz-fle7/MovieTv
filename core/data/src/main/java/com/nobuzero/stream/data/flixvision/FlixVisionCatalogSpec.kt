package com.nobuzero.stream.data.flixvision

/**
 * Indonesia-first FlixVision (`com.netflix.sv1` v9.6.0) catalog taxonomy:
 * 18 sub-providers (region=ID / watch_region=ID prioritized), Media Types (Series / Movies),
 * Genre lists, Year filters, and Sort By options.
 */
data class SubProviderSpec(
    val id: String,
    val name: String,
    val shortBadge: String,
    val brandColorHex: Long,
    val logoUrl: String?,
    val tvParams: Map<String, String>,
    val movieParams: Map<String, String>
)

data class GenreOption(
    val id: String?,
    val label: String
)

enum class MediaFilterType(val apiType: String, val label: String) {
    SERIES("tv", "Series"),
    MOVIES("movie", "Movies")
}

enum class SortByOption(val key: String, val label: String) {
    POPULARITY("popularity", "Popularity"),
    RELEASE_DATE("release_date", "Release Date");

    fun toTmdbSortParam(mediaType: MediaFilterType): String = when (this) {
        POPULARITY -> "popularity.desc"
        RELEASE_DATE -> if (mediaType == MediaFilterType.SERIES) "first_air_date.desc" else "primary_release_date.desc"
    }
}

data class CatalogFilterQuery(
    val networkId: String = "netflix",
    val mediaType: MediaFilterType = MediaFilterType.SERIES,
    val genreId: String? = null,
    val year: Int? = null,
    val sortBy: SortByOption = SortByOption.POPULARITY,
    val page: Int = 1
) {
    fun toCursor(): String {
        val parts = mutableListOf(
            "net=$networkId",
            "type=${mediaType.apiType}",
            "sort=${sortBy.key}",
            "page=$page"
        )
        genreId?.takeIf { it.isNotBlank() }?.let { parts.add("genre=$it") }
        year?.let { parts.add("year=$it") }
        return parts.joinToString("&")
    }

    companion object {
        fun parse(cursor: String?, defaultType: MediaFilterType): CatalogFilterQuery {
            if (cursor.isNullOrBlank()) {
                return CatalogFilterQuery(mediaType = defaultType)
            }
            if (cursor.startsWith("genre:")) {
                val g = cursor.removePrefix("genre:").trim().ifBlank { null }
                return CatalogFilterQuery(mediaType = defaultType, genreId = g)
            }
            if (cursor.all { it.isDigit() }) {
                return CatalogFilterQuery(mediaType = defaultType, page = cursor.toIntOrNull()?.coerceAtLeast(1) ?: 1)
            }
            val map = cursor.split("&").mapNotNull { kv ->
                val idx = kv.indexOf('=')
                if (idx > 0) kv.substring(0, idx) to kv.substring(idx + 1) else null
            }.toMap()
            val net = map["net"] ?: "netflix"
            val type = if (map["type"] == "movie") MediaFilterType.MOVIES else if (map["type"] == "tv") MediaFilterType.SERIES else defaultType
            val genre = map["genre"]?.takeIf { it.isNotBlank() }
            val year = map["year"]?.toIntOrNull()
            val sort = if (map["sort"] == "release_date") SortByOption.RELEASE_DATE else SortByOption.POPULARITY
            val page = map["page"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
            return CatalogFilterQuery(
                networkId = net,
                mediaType = type,
                genreId = genre,
                year = year,
                sortBy = sort,
                page = page
            )
        }
    }
}

object FlixVisionCatalogSpec {
    private const val TMDB_IMG_W300 = "https://image.tmdb.org/t/p/w300"

    val subProviders: List<SubProviderSpec> = listOf(
        SubProviderSpec(
            id = "netflix",
            name = "Netflix",
            shortBadge = "N",
            brandColorHex = 0xFFE50914,
            logoUrl = "$TMDB_IMG_W300/wwemzKWzjKYJFfCeiB57q3r4Bcm.png",
            tvParams = mapOf("with_watch_providers" to "8", "watch_region" to "ID"),
            movieParams = mapOf("with_watch_providers" to "8", "watch_region" to "ID")
        ),
        SubProviderSpec(
            id = "indonesia",
            name = "Indonesia",
            shortBadge = "ID",
            brandColorHex = 0xFFDC2626,
            logoUrl = null,
            tvParams = mapOf("with_original_language" to "id"),
            movieParams = mapOf("with_original_language" to "id")
        ),
        SubProviderSpec(
            id = "disney",
            name = "Disney+",
            shortBadge = "D+",
            brandColorHex = 0xFF113CCF,
            logoUrl = "$TMDB_IMG_W300/1edZOYAfoyZyZ3rklNSiUpXX30Q.png",
            tvParams = mapOf("with_networks" to "2739"),
            movieParams = mapOf("with_watch_providers" to "337", "watch_region" to "US")
        ),
        SubProviderSpec(
            id = "prime",
            name = "Prime Video",
            shortBadge = "PV",
            brandColorHex = 0xFF00A8E1,
            logoUrl = "$TMDB_IMG_W300/w7HfLNm9CWwRmAMU58udl2L7We7.png",
            tvParams = mapOf("with_watch_providers" to "119", "watch_region" to "ID"),
            movieParams = mapOf("with_watch_providers" to "119", "watch_region" to "ID")
        ),
        SubProviderSpec(
            id = "vidio",
            name = "Vidio",
            shortBadge = "VD",
            brandColorHex = 0xFFE11D48,
            logoUrl = "$TMDB_IMG_W300/yEa5cB4KpN4LkiuNhbtsnUR6PX5.png",
            tvParams = mapOf("with_watch_providers" to "489", "watch_region" to "ID"),
            movieParams = mapOf("with_watch_providers" to "489", "watch_region" to "ID")
        ),
        SubProviderSpec(
            id = "viu",
            name = "Viu",
            shortBadge = "VIU",
            brandColorHex = 0xFFF59E0B,
            logoUrl = "$TMDB_IMG_W300/nBpJSaPMp3Ivg5Ny13ZU182D9w6.png",
            tvParams = mapOf("with_watch_providers" to "158", "watch_region" to "ID"),
            movieParams = mapOf("with_watch_providers" to "158", "watch_region" to "ID")
        ),
        SubProviderSpec(
            id = "kdrama",
            name = "K-Drama",
            shortBadge = "KR",
            brandColorHex = 0xFFEC407A,
            logoUrl = null,
            tvParams = mapOf("with_original_language" to "ko"),
            movieParams = mapOf("with_original_language" to "ko")
        ),
        SubProviderSpec(
            id = "apple",
            name = "Apple TV+",
            shortBadge = "TV+",
            brandColorHex = 0xFF2C2C2E,
            logoUrl = "$TMDB_IMG_W300/bngHRFi794mnMq34gfVcm9nDxN1.png",
            tvParams = mapOf("with_watch_providers" to "350", "watch_region" to "ID"),
            movieParams = mapOf("with_watch_providers" to "350", "watch_region" to "ID")
        ),
        SubProviderSpec(
            id = "paramount",
            name = "Paramount+",
            shortBadge = "P+",
            brandColorHex = 0xFF0064FF,
            logoUrl = "$TMDB_IMG_W300/fi83B1oztoS47xxcemFdPMhIzK.png",
            tvParams = mapOf("with_networks" to "4330"),
            movieParams = mapOf("with_watch_providers" to "2303", "watch_region" to "US")
        ),
        SubProviderSpec(
            id = "hbomax",
            name = "HBO Max",
            shortBadge = "MAX",
            brandColorHex = 0xFF5822B4,
            logoUrl = "$TMDB_IMG_W300/nmU0UMDJB3dRRQSTUqawzF2Od1a.png",
            tvParams = mapOf("with_networks" to "3186"),
            movieParams = mapOf("with_watch_providers" to "1899", "watch_region" to "US")
        ),
        SubProviderSpec(
            id = "hulu",
            name = "Hulu",
            shortBadge = "hulu",
            brandColorHex = 0xFF1CE783,
            logoUrl = "$TMDB_IMG_W300/pqUTCleNUiTLAVlelGxUgWn1ELh.png",
            tvParams = mapOf("with_networks" to "453"),
            movieParams = mapOf("with_watch_providers" to "15", "watch_region" to "US")
        ),
        SubProviderSpec(
            id = "starz",
            name = "Starz",
            shortBadge = "STZ",
            brandColorHex = 0xFF0E1B2A,
            logoUrl = "$TMDB_IMG_W300/qx3Y9LCaK4mq1ykFuDIfjshlo3U.png",
            tvParams = mapOf("with_networks" to "318"),
            movieParams = mapOf("with_watch_providers" to "43", "watch_region" to "US")
        ),
        SubProviderSpec(
            id = "abc",
            name = "ABC",
            shortBadge = "abc",
            brandColorHex = 0xFF1E293B,
            logoUrl = "$TMDB_IMG_W300/2uy2ZWcplrSObIyt4x0Y9rkG6qO.png",
            tvParams = mapOf("with_networks" to "2"),
            movieParams = emptyMap()
        ),
        SubProviderSpec(
            id = "cbs",
            name = "CBS",
            shortBadge = "CBS",
            brandColorHex = 0xFF0F172A,
            logoUrl = "$TMDB_IMG_W300/wju8KhOUsR5y4bH9p3Jc50hhaLO.png",
            tvParams = mapOf("with_networks" to "16"),
            movieParams = emptyMap()
        ),
        SubProviderSpec(
            id = "amc",
            name = "AMC",
            shortBadge = "AMC",
            brandColorHex = 0xFF18181B,
            logoUrl = "$TMDB_IMG_W300/pmvRmATOCaDykE6JrVoeYxlFHw3.png",
            tvParams = mapOf("with_networks" to "174"),
            movieParams = mapOf("with_watch_providers" to "528", "watch_region" to "US")
        ),
        SubProviderSpec(
            id = "peacock",
            name = "Peacock",
            shortBadge = "PCK",
            brandColorHex = 0xFF111827,
            logoUrl = "$TMDB_IMG_W300/gIAcGTjKKr0KOHL5s4O36roJ8p7.png",
            tvParams = mapOf("with_networks" to "3353"),
            movieParams = mapOf("with_watch_providers" to "386", "watch_region" to "US")
        ),
        SubProviderSpec(
            id = "marvel",
            name = "Marvel Studios",
            shortBadge = "MVL",
            brandColorHex = 0xFFB91C1C,
            logoUrl = "$TMDB_IMG_W300/mIkZDuulwMPzESbzF9lg3rD8CcO.png",
            tvParams = mapOf("with_companies" to "420"),
            movieParams = mapOf("with_companies" to "420")
        ),
        SubProviderSpec(
            id = "all",
            name = "All Networks",
            shortBadge = "ALL",
            brandColorHex = 0xFF334155,
            logoUrl = null,
            tvParams = mapOf("watch_region" to "ID"),
            movieParams = mapOf("watch_region" to "ID")
        )
    )

    fun findSubProvider(id: String): SubProviderSpec =
        subProviders.firstOrNull { it.id == id } ?: subProviders.first()

    val tvGenres: List<GenreOption> = listOf(
        GenreOption(null, "All (Semua)"),
        GenreOption("10759", "Action & Adventure"),
        GenreOption("16", "Animation"),
        GenreOption("35", "Comedy"),
        GenreOption("80", "Crime"),
        GenreOption("99", "Documentary"),
        GenreOption("18", "Drama"),
        GenreOption("10751", "Family"),
        GenreOption("10762", "Kids"),
        GenreOption("9648", "Mystery"),
        GenreOption("10763", "News"),
        GenreOption("10764", "Reality"),
        GenreOption("10765", "Sci-Fi & Fantasy"),
        GenreOption("10766", "Soap"),
        GenreOption("10767", "Talk"),
        GenreOption("10768", "War & Politics"),
        GenreOption("37", "Western")
    )

    val movieGenres: List<GenreOption> = listOf(
        GenreOption(null, "All (Semua)"),
        GenreOption("28", "Action"),
        GenreOption("12", "Adventure"),
        GenreOption("16", "Animation"),
        GenreOption("35", "Comedy"),
        GenreOption("80", "Crime"),
        GenreOption("99", "Documentary"),
        GenreOption("18", "Drama"),
        GenreOption("10751", "Family"),
        GenreOption("14", "Fantasy"),
        GenreOption("36", "History"),
        GenreOption("27", "Horror"),
        GenreOption("10402", "Music"),
        GenreOption("9648", "Mystery"),
        GenreOption("10749", "Romance"),
        GenreOption("878", "Science Fiction"),
        GenreOption("10770", "TV Movie"),
        GenreOption("53", "Thriller"),
        GenreOption("10752", "War"),
        GenreOption("37", "Western")
    )

    fun genresFor(type: MediaFilterType): List<GenreOption> =
        if (type == MediaFilterType.SERIES) tvGenres else movieGenres

    val years: List<Int?> = listOf(null) + (2026 downTo 2012).toList()
}
