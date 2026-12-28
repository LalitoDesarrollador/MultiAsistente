package com.oficial.gemini.agent

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import com.oficial.gemini.core.network.GeminiHttpTransport
import com.oficial.gemini.core.security.ApiKeyStore
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class TurnSafetyInstrumentedTest {
    @Test fun cancellingHttpActuallyClosesConnectionAndDoesNotRetry() = runBlocking {
        val entered = CountDownLatch(1)
        val closed = CountDownLatch(1)
        val opened = AtomicInteger()
        val transport = GeminiHttpTransport { url ->
            opened.incrementAndGet()
            object : HttpURLConnection(url) {
                override fun connect() = Unit
                override fun usingProxy() = false
                override fun disconnect() { closed.countDown() }
                override fun getOutputStream() = object : OutputStream() {
                    override fun write(value: Int) {
                        entered.countDown()
                        if (!closed.await(3, TimeUnit.SECONDS)) throw IOException("test timeout")
                        throw IOException("closed by cancellation")
                    }
                }
            }
        }
        val request = launch { transport.generateCancellable("test-model", "test-key-not-real", "{}") }
        assertTrue(withContext(Dispatchers.IO) { entered.await(3, TimeUnit.SECONDS) })
        val startedAt = SystemClock.elapsedRealtime()
        request.cancelAndJoin()
        assertTrue(closed.await(1, TimeUnit.SECONDS))
        assertTrue("Cancellation must not wait for the HTTP timeout", SystemClock.elapsedRealtime() - startedAt < 1_000)
        assertEquals(1, opened.get())
    }

    @Test fun unreadableStoredKeyIsNotDeleted() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "test_unreadable_key_${System.nanoTime()}"
        val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        try {
            prefs.edit().putString("api_key_ciphertext", "invalid-ciphertext")
                .putString("api_key_iv", "invalid-iv").commit()
            val store = ApiKeyStore(context, name)
            assertTrue(store.hasKey())
            assertNull(store.load())
            assertTrue(store.hasKey())
            assertEquals("invalid-ciphertext", prefs.getString("api_key_ciphertext", null))
        } finally {
            context.deleteSharedPreferences(name)
        }
    }

    @Test fun phoneOnlyRequestCannotCreateWatchTimer() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        val result = WearToolRegistry(app).execute("set_timer", JSONObject().put("device", "phone").put("seconds", 120))
        assertEquals("error", result.optString("status"))
        assertTrue(result.optString("message").contains("no la ejecuté"))
    }
}
