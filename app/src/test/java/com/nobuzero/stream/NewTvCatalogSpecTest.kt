package com.nobuzero.stream

import com.nobuzero.stream.data.newtv.NewTvCatalogSpec
import com.nobuzero.stream.data.newtv.NewTvFilterQuery
import com.nobuzero.stream.data.newtv.NewTvTabType
import com.nobuzero.stream.domain.GenreShelf
import com.nobuzero.stream.domain.Media
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewTvCatalogSpecTest {

    private fun sampleMedia(id: String): Media = Media(
        id = id,
        title = "",
        posterUrl = "https://imgcdn.kim/poster/341/$id.jpg",
        backdropUrl = "https://imgcdn.kim/poster/h/$id.jpg",
        overview = "",
        rating = null,
        year = null,
        type = "movie"
    )

    @Test
    fun hasThreeProvidersWithArtwork() {
        val ids = NewTvCatalogSpec.providers.map { it.id }
        assertEquals(listOf("nf", "pv", "hs"), ids)
        assertTrue(NewTvCatalogSpec.providers.all { it.cardImageUrl.startsWith("https://") && it.logoUrl.startsWith("https://") })
    }

    @Test
    fun curateGlobalShelvesFiltersIndiaAndPrioritizesGlobal() {
        val raw = listOf(
            GenreShelf("s1", "Bollywood Movies", items = listOf(sampleMedia("1"))),
            GenreShelf("s2", "Tamil & Telugu Hits", items = listOf(sampleMedia("2"))),
            GenreShelf("s3", "Workplace TV Shows", items = listOf(sampleMedia("3"))),
            GenreShelf("s4", "Top 10 Series in Netflix Today", items = listOf(sampleMedia("4")), isTop10 = true),
            GenreShelf("s5", "K-Dramas", items = listOf(sampleMedia("5")))
        )
        val curated = NewTvCatalogSpec.curateGlobalShelves(raw, ottId = "nf", tab = NewTvTabType.ALL)
        val titles = curated.map { it.title }
        assertFalse(titles.any { it.contains("Bollywood") || it.contains("Tamil") })
        assertEquals("Top 10 Series in Netflix Today", titles.first())
        assertTrue(titles.contains("Workplace TV Shows"))
        assertTrue(titles.contains("K-Dramas"))
    }

    @Test
    fun discoverShelvesCapEachGenreAtTopTen() {
        val twentyItems = (1..20).map { sampleMedia("m$it") }
        val shelves = listOf(
            GenreShelf("g1", "Horror Movies", items = twentyItems),
            GenreShelf("g2", "Top 10 Movies in Netflix Today", items = twentyItems, isTop10 = true)
        )
        val top10 = NewTvCatalogSpec.buildTop10DiscoverShelves(shelves)
        assertEquals(2, top10.size)
        assertEquals("Top 10 Movies in Netflix Today", top10.first().title)
        assertTrue(top10.all { it.items.size == 10 && it.isTop10 })
    }

    @Test
    fun filterQueryRoundTripPreservesOttAndTab() {
        val query = NewTvFilterQuery(ottId = "pv", tab = NewTvTabType.SERIES, selectedGenre = "Anime TV")
        val parsed = NewTvFilterQuery.parse(query.toCursor())
        assertEquals(query, parsed)
    }

    @Test
    fun genreKeywordExtractionAndMatchingWorkAcrossRelatedShelves() {
        val animeRoot = NewTvCatalogSpec.extractGenreKeyword("Anime")
        assertEquals("anime", animeRoot)
        assertTrue(NewTvCatalogSpec.matchesGenreKeyword("Anime TV", animeRoot!!))
        assertTrue(NewTvCatalogSpec.matchesGenreKeyword("Crunchyroll: Most Popular", animeRoot))
        assertFalse(NewTvCatalogSpec.matchesGenreKeyword("Horror Movies", animeRoot))
    }
}
