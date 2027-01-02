package com.lampa.nativeapp.ui.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoodPickerHelperTest {

    @Test
    fun `buildDiscoverFilter forces anime category regardless of target`() {
        val filterFromMovie = MoodPickerHelper.buildDiscoverFilter(
            preset = MoodPreset.ANIME,
            target = MoodMediaTarget.MOVIE,
            minRating = 7.5,
            era = MoodEra.ANY,
            randomPage = 1
        )
        assertEquals("anime", filterFromMovie.category)
        assertEquals(listOf(16), filterFromMovie.genreIds)
        assertEquals(7.5, filterFromMovie.ratingFrom!!, 0.001)
        assertEquals("popularity.desc", filterFromMovie.sortBy)

        val filterFromTv = MoodPickerHelper.buildDiscoverFilter(
            preset = MoodPreset.ANIME,
            target = MoodMediaTarget.TV,
            minRating = 0.0,
            era = MoodEra.ANY,
            randomPage = 2
        )
        assertEquals("anime", filterFromTv.category)
        assertNull(filterFromTv.ratingFrom)
        assertEquals("vote_average.desc", filterFromTv.sortBy)
    }

    @Test
    fun `buildDiscoverFilter maps tv and movie targets and sort order`() {
        val tvFilter = MoodPickerHelper.buildDiscoverFilter(
            preset = MoodPreset.COMEDY,
            target = MoodMediaTarget.TV,
            minRating = 6.5,
            era = MoodEra.ANY,
            randomPage = 4
        )
        assertEquals("tv", tvFilter.category)
        assertEquals(listOf(35), tvFilter.genreIds)
        assertEquals("vote_average.desc", tvFilter.sortBy)
        assertEquals(6.5, tvFilter.ratingFrom!!, 0.001)

        val movieFilter = MoodPickerHelper.buildDiscoverFilter(
            preset = MoodPreset.ADRENALINE,
            target = MoodMediaTarget.MOVIE,
            minRating = 0.0,
            era = MoodEra.ANY,
            randomPage = 3
        )
        assertEquals("movie", movieFilter.category)
        assertEquals(listOf(28, 12), movieFilter.genreIds)
        assertEquals("popularity.desc", movieFilter.sortBy)
        assertNull(movieFilter.ratingFrom)
    }

    @Test
    fun `buildDiscoverFilter maps era year bounds accurately`() {
        val fresh = MoodPickerHelper.buildDiscoverFilter(
            preset = MoodPreset.SCIFI,
            target = MoodMediaTarget.MOVIE,
            minRating = 7.0,
            era = MoodEra.FRESH,
            randomPage = 1
        )
        assertEquals(2023, fresh.yearFrom)
        assertNull(fresh.yearTo)

        val modern = MoodPickerHelper.buildDiscoverFilter(
            preset = MoodPreset.MYSTERY,
            target = MoodMediaTarget.MOVIE,
            minRating = 0.0,
            era = MoodEra.MODERN,
            randomPage = 2
        )
        assertEquals(2015, modern.yearFrom)
        assertEquals(2022, modern.yearTo)

        val classic = MoodPickerHelper.buildDiscoverFilter(
            preset = MoodPreset.DRAMA,
            target = MoodMediaTarget.MOVIE,
            minRating = 8.0,
            era = MoodEra.CLASSIC,
            randomPage = 1
        )
        assertNull(classic.yearFrom)
        assertEquals(2014, classic.yearTo)

        val any = MoodPickerHelper.buildDiscoverFilter(
            preset = MoodPreset.FAMILY,
            target = MoodMediaTarget.ANY,
            minRating = 0.0,
            era = MoodEra.ANY,
            randomPage = 1
        )
        assertNull(any.yearFrom)
        assertNull(any.yearTo)
    }

    @Test
    fun `moodPreset label returns localized strings`() {
        assertEquals("Аніме", MoodPreset.ANIME.label("uk"))
        assertEquals("Аніме", MoodPreset.ANIME.label("ua"))
        assertEquals("Anime", MoodPreset.ANIME.label("en"))
        assertEquals("Аниме", MoodPreset.ANIME.label("ru"))
    }
}
