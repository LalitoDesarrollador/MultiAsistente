package com.oficial.gemini

import com.oficial.gemini.media.*
import org.junit.Assert.*
import org.junit.Test

class PlaylistMatchingTest {
    private val lists = listOf("Salsa", "Salsa 2", "Concentración", "Favoritas", "Leo", "Leo (lista vieja)", "Maná - Luna", "Maná - MTV Unplugged", "Romanticas")
        .mapIndexed { i, name -> PowerampPlaylist(i.toLong() + 1, name, "", 5) }
    @Test fun ignoresAccentPunctuationAndExtension() { assertEquals("Concentración", matchPlaylists(lists, "concentracion.m3u8").single().name) }
    @Test fun exactWinsOverLongerName() { assertEquals("Leo", matchPlaylists(lists, "Leo").single().name) }
    @Test fun numbersArePreserved() {
        assertEquals("Salsa 2", matchPlaylists(lists, "salsa dos").single().name)
        assertTrue(matchPlaylists(lists, "salsa 3").isEmpty())
    }
    @Test fun closeSpellingMatchesOnlyWhenUnambiguous() { assertEquals("Romanticas", matchPlaylists(lists, "Romantica").single().name) }
    @Test fun partialAmbiguityIsNotHidden() { assertEquals(2, matchPlaylists(lists, "mana").size) }
    @Test fun blanksUnknownAndTooShortAreNotGuessed() {
        listOf("", " ", "sals", "nada que ver").forEach { assertTrue(matchPlaylists(lists, it).isEmpty()) }
    }
    @Test fun duplicatedNamesRemainAmbiguous() { assertEquals(2, matchPlaylists(lists + PowerampPlaylist(100, "Favoritas", "other", 9), "favoritas").size) }
    @Test fun explicitIdOnlyUsesExistingCatalogEntries() {
        assertEquals("Favoritas", matchPlaylists(lists, "id 4").single().name)
        assertTrue(matchPlaylists(lists, "id 999999").isEmpty())
    }
}
