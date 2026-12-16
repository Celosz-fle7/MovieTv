package com.nobuzero.stream.data.newtv

import com.nobuzero.stream.domain.GenreShelf

data class NewTvProviderSpec(
    val id: String,
    val name: String,
    val shortBadge: String,
    val cardImageUrl: String,
    val logoUrl: String,
    val brandColorHex: Long
)

enum class NewTvTabType(val apiPage: String, val label: String) {
    ALL("all", "All"),
    SERIES("show", "TV Series"),
    MOVIES("movie", "Movies");

    companion object {
        fun fromKey(value: String?): NewTvTabType =
            entries.firstOrNull { it.apiPage.equals(value, ignoreCase = true) || it.name.equals(value, ignoreCase = true) }
                ?: ALL
    }
}

data class NewTvFilterQuery(
    val ottId: String = "nf",
    val tab: NewTvTabType = NewTvTabType.ALL,
    val selectedGenre: String? = null
) {
    fun toCursor(): String = buildString {
        append("ott=").append(ottId)
        append(";tab=").append(tab.apiPage)
        selectedGenre?.takeIf { it.isNotBlank() }?.let { append(";genre=").append(it) }
    }

    companion object {
        fun parse(cursor: String?, defaultTab: NewTvTabType = NewTvTabType.ALL): NewTvFilterQuery {
            if (cursor.isNullOrBlank()) return NewTvFilterQuery(tab = defaultTab)
            var ott = "nf"
            var tab = defaultTab
            var genre: String? = null
            cursor.split(';').forEach { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) return@forEach
                val k = part.substring(0, idx)
                val v = part.substring(idx + 1)
                when (k) {
                    "ott" -> if (NewTvCatalogSpec.providers.any { it.id == v }) ott = v
                    "tab" -> tab = NewTvTabType.fromKey(v)
                    "genre" -> genre = v.takeIf { it.isNotBlank() }
                }
            }
            return NewTvFilterQuery(ottId = ott, tab = tab, selectedGenre = genre)
        }
    }
}

/**
 * Pure catalog taxonomy & global curation rules for NewTV (`app.netmirror.newtv`).
 * Covers the 3 authentic OTT providers (Netflix, Prime Video, Hotstar),
 * tab mapping (`all`, `show`, `movie`), global non-India shelf filtering,
 * and Top-10 per-genre derivation for the Discover view.
 */
object NewTvCatalogSpec {

    val providers: List<NewTvProviderSpec> = listOf(
        NewTvProviderSpec(
            id = "nf",
            name = "Netflix",
            shortBadge = "NF",
            cardImageUrl = "https://tv.imgcdn.kim/newtv/img/nf.webp",
            logoUrl = "https://tv.imgcdn.kim/newtv/img/nf_logo.png",
            brandColorHex = 0xFFE50914L
        ),
        NewTvProviderSpec(
            id = "pv",
            name = "Prime Video",
            shortBadge = "PV",
            cardImageUrl = "https://tv.imgcdn.kim/newtv/img/pv.webp",
            logoUrl = "https://tv.imgcdn.kim/newtv/img/prime22.png",
            brandColorHex = 0xFF00A8E1L
        ),
        NewTvProviderSpec(
            id = "hs",
            name = "Hotstar",
            shortBadge = "HS",
            cardImageUrl = "https://tv.imgcdn.kim/newtv/img/hs.jpg",
            logoUrl = "https://tv.imgcdn.kim/newtv/img/disney-hotstar.png",
            brandColorHex = 0xFF1F80E0L
        )
    )

    private val indiaRegionalRegex = Regex(
        """\b(india|indian|bollywood|tamil|telugu|hindi|malayalam|punjabi|kannada|marathi|bengali|desi|tollywood|kollywood)\b""",
        RegexOption.IGNORE_CASE
    )

    private val hsSeriesKeywords = listOf(
        "series", "specials", "korean", "channel", "junior", "defenders", "documentaries"
    )

    private val hsMovieKeywords = listOf(
        "movies", "movie", "mcu", "marvel origin", "marvel legacy movies", "pixar",
        "walt disney animation", "toy story", "vader", "princesses", "horror stories", "shorts"
    )

    fun findProvider(id: String): NewTvProviderSpec =
        providers.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: providers.first()

    fun isIndiaRegionalShelf(categoryTitle: String): Boolean =
        indiaRegionalRegex.containsMatchIn(categoryTitle)

    fun matchesHotstarTab(tab: NewTvTabType, categoryTitle: String): Boolean {
        if (tab == NewTvTabType.ALL) return true
        val low = categoryTitle.lowercase()
        return when (tab) {
            NewTvTabType.SERIES -> hsSeriesKeywords.any { low.contains(it) } && !low.contains("original movies")
            NewTvTabType.MOVIES -> hsMovieKeywords.any { low.contains(it) } && !low.contains("series and specials")
            NewTvTabType.ALL -> true
        }
    }

    fun globalBoostScore(categoryTitle: String): Int {
        val low = categoryTitle.lowercase()
        return when {
            low.contains("top 10") -> 100
            low.contains("k-drama") || low.contains("korean") -> 90
            low.contains("anime") || low.contains("crunchyroll") -> 85
            low.contains("new on") || low.contains("latest") || low.contains("recently added") -> 80
            low.contains("only on") || low.contains("featured originals") || low.contains("hotstar specials") -> 75
            low.contains("mcu") || low.contains("marvel") || low.contains("pixar") || low.contains("walt disney") -> 70
            low.contains("workplace") || low.contains("action") || low.contains("horror") || low.contains("sci-fi") -> 65
            low.contains("crime") || low.contains("thriller") || low.contains("drama") || low.contains("comedy") -> 55
            else -> 40
        }
    }

    fun curateGlobalShelves(
        rawShelves: List<GenreShelf>,
        ottId: String,
        tab: NewTvTabType
    ): List<GenreShelf> {
        val filtered = rawShelves
            .filter { it.items.isNotEmpty() }
            .filterNot { isIndiaRegionalShelf(it.title) }
            .let { list ->
                if (ottId == "hs") list.filter { matchesHotstarTab(tab, it.title) } else list
            }
            .distinctBy { it.title.lowercase() }

        val effective = filtered.ifEmpty { rawShelves.filter { it.items.isNotEmpty() }.distinctBy { it.title.lowercase() } }
        return effective.sortedWith(
            compareByDescending<GenreShelf> { globalBoostScore(it.title) }
                .thenBy { it.title }
        )
    }

    /**
     * Derives Discover shelves: prioritizes official Top 10 shelves first,
     * then caps every genre shelf to its Top 10 items.
     */
    fun buildTop10DiscoverShelves(shelves: List<GenreShelf>): List<GenreShelf> {
        val ordered = shelves.sortedWith(
            compareByDescending<GenreShelf> { it.title.contains("top 10", ignoreCase = true) }
                .thenByDescending { globalBoostScore(it.title) }
        )
        return ordered.map { shelf ->
            val topTitle = if (shelf.title.contains("top 10", ignoreCase = true)) {
                shelf.title
            } else {
                "Top 10 · ${shelf.title}"
            }
            shelf.copy(
                id = "top10_${shelf.id}",
                title = topTitle,
                items = shelf.items.take(10),
                isTop10 = true
            )
        }
    }

    private val genreRoots = listOf(
        "anime", "k-drama", "korean", "crime", "horror", "comedy", "comedies",
        "action", "sci-fi", "thriller", "romance", "romantic", "drama",
        "documentary", "documentaries", "fantasy", "mystery", "mysteries",
        "family", "kids", "mcu", "marvel", "pixar", "disney", "workplace",
        "medical", "supernatural", "retro", "war"
    )

    fun extractGenreKeyword(categoryTitle: String): String? {
        val low = categoryTitle.lowercase()
        return genreRoots.firstOrNull { low.contains(it) }
    }

    fun matchesGenreKeyword(candidateCategory: String, rootKeyword: String): Boolean {
        val low = candidateCategory.lowercase()
        return when (rootKeyword) {
            "comedy", "comedies" -> low.contains("comedy") || low.contains("comedies") || low.contains("laughs")
            "romantic", "romance" -> low.contains("romanc")
            "mystery", "mysteries" -> low.contains("myster")
            "documentary", "documentaries" -> low.contains("documentar")
            "k-drama", "korean" -> low.contains("k-drama") || low.contains("korean")
            "anime" -> low.contains("anime") || low.contains("crunchyroll")
            else -> low.contains(rootKeyword)
        }
    }
}
