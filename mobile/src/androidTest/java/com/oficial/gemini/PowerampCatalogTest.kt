package com.oficial.gemini

import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import com.oficial.gemini.media.*
import org.junit.Assert.*
import org.junit.Test

class PowerampCatalogTest {
    @Test fun readRealCatalogWithoutPlayback() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val lists = PowerampCatalog.load(instrumentation.targetContext)
        assertTrue("Poweramp catalog must be readable", lists.isNotEmpty())
        val favorites = matchPlaylists(lists, "favoritas").single()
        assertTrue(favorites.path.isNotBlank())
        assertTrue(favorites.tracks > 0)
        assertEquals("Salsa 2", matchPlaylists(lists, "salsa dos").single().name)
        instrumentation.sendStatus(0, Bundle().apply { putString("stream", "POWERAMP_CATALOG lists=${lists.size} favoritesId=${favorites.id} tracks=${favorites.tracks}\n") })
    }
}
