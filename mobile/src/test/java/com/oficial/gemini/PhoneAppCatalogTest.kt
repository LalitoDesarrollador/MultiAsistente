package com.oficial.gemini

import org.junit.Assert.*
import org.junit.Test

class PhoneAppCatalogTest {
    @Test fun spokenPlusMatchesSymbol() {
        assertEquals("Disney+", PhoneAppCatalog.matches("Disney plus", listOf(PhoneApp("Disney+", "com.disney.disneyplus", "Main"))).single().label)
    }
    @Test fun duplicateNamesUsePackageToDisambiguate() {
        val duplicates = listOf(PhoneApp("YouTube", "org.example.clone", "A"), PhoneApp("YouTube", "com.google.android.youtube", "B"))
        assertEquals("com.google.android.youtube", PhoneAppCatalog.matches("youtube", duplicates).single().packageName)
        assertEquals("org.example.clone", PhoneAppCatalog.matches("org.example.clone", duplicates).single().packageName)
    }
    @Test fun chosenAppWinsEvenIfAnotherPackageFitsBetter() {
        val duplicates = listOf(PhoneApp("WhatsApp", "com.whatsapp", "A"), PhoneApp("WhatsApp", "org.example.chat", "B"))
        assertEquals("org.example.chat", PhoneAppCatalog.choose("whatsapp", duplicates, "org.example.chat").single().packageName)
        assertEquals("com.whatsapp", PhoneAppCatalog.choose("WhatsApp", duplicates, null).single().packageName)
        assertEquals("ya no está instalada", "com.whatsapp", PhoneAppCatalog.choose("WhatsApp", duplicates, "org.gone").single().packageName)
        assertEquals("org.example.chat", PhoneAppCatalog.choose("org.example.chat", duplicates, null).single().packageName)
    }
    @Test fun uncertainDuplicateRemainsAmbiguous() {
        assertEquals(2, PhoneAppCatalog.matches("Video", listOf(PhoneApp("Video", "org.a.player", "A"), PhoneApp("Video", "org.b.player", "B"))).size)
    }
    @Test fun acceptsSingleTypoButNotDifferentApp() {
        assertEquals("WhatsApp", PhoneAppCatalog.matches("whatsap", apps).single().label)
        assertTrue(PhoneAppCatalog.matches("whatsxyz", apps).isEmpty())
    }
    private val apps = listOf(PhoneApp("YT Music", "com.google.android.apps.youtube.music", "Music"),
        PhoneApp("YouTube", "com.google.android.youtube", "Video"),
        PhoneApp("WhatsApp", "com.whatsapp", "Chat"), PhoneApp("WhatsApp Business", "com.whatsapp.w4b", "Business"))
    @Test fun resolvesAbbreviatedLauncherUsingPackage() {
        assertEquals("YT Music", PhoneAppCatalog.matches("YouTube Music", apps).single().label)
    }
    @Test fun exactWinsOverPartial() { assertEquals("WhatsApp", PhoneAppCatalog.matches("whatsapp", apps).single().label) }
    @Test fun doesNotGuessAmbiguousApps() {
        assertEquals(2, PhoneAppCatalog.matches("music", apps + PhoneApp("Other Music", "org.other.music", "Other")).size)
    }
    @Test fun rejectsEmptyUnknownAndSubstrings() {
        listOf("", "   ", "you", "missing").forEach { assertTrue(PhoneAppCatalog.matches(it, apps).isEmpty()) }
    }
    @Test fun ignoresAccentCaseAndPunctuation() { assertEquals("musica youtube", appNameKey("MÚSICA—YouTube")) }
}
