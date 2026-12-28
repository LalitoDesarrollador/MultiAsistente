package com.oficial.gemini

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.platform.app.InstrumentationRegistry
import com.oficial.gemini.home.HomeRequestGuard
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class HomeRequestGuardTest {
    @Test fun persistedGuardRejectsReplayExpiredFutureAndExcessTraffic() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "test_home_guard_${UUID.randomUUID()}"
        val context = object : ContextWrapper(base) {
            override fun getSharedPreferences(ignored: String, mode: Int): SharedPreferences = base.getSharedPreferences(name, mode)
        }
        try {
            val now = System.currentTimeMillis()
            val id = UUID.randomUUID().toString()
            assertFalse(HomeRequestGuard.claim(context, "watch", id, now - 20_000))
            assertFalse(HomeRequestGuard.claim(context, "watch", id, now + 60_000))
            assertTrue(HomeRequestGuard.claim(context, "watch", id, now))
            assertFalse(HomeRequestGuard.claim(context, "watch", id, now))
            assertTrue(HomeRequestGuard.claim(context, "another-watch", id, now))
            repeat(62) { assertTrue(HomeRequestGuard.claim(context, "watch", UUID.randomUUID().toString(), now)) }
            assertFalse(HomeRequestGuard.claim(context, "watch", UUID.randomUUID().toString(), now))
            val values = context.getSharedPreferences(name, Context.MODE_PRIVATE).all
            assertEquals(64, values.size)
            assertTrue(values.keys.all { it.length == 64 && !it.contains(id) })
        } finally { base.deleteSharedPreferences(name) }
    }
}
