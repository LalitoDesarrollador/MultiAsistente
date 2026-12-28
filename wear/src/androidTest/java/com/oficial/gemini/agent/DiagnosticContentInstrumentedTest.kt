package com.oficial.gemini.agent

import android.content.Context
import android.content.ContextWrapper
import com.oficial.gemini.presentation.DiagnosticStore
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class DiagnosticContentInstrumentedTest {
    @Test fun contentIsBoundedRedactedAndCanBeDisabled() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val context = object : ContextWrapper(base) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String, mode: Int) = base.getSharedPreferences("test_log_$name", mode)
        }
        val store = DiagnosticStore(context)
        try {
            store.clear()
            store.setConversationEnabled(true)
            store.conversation("user", "secret AIza" + "X".repeat(35))
            assertFalse(store.entries().toString().contains("AIza"))
            assertTrue(store.entries().toString().contains("OCULTA"))
            val count = store.entries().length()
            store.setConversationEnabled(false)
            store.conversation("user", "not stored")
            assertEquals(count, store.entries().length())
            store.setConversationEnabled(true)
            repeat(25) { store.conversation("assistant", "á".repeat(4000)) }
            assertTrue(store.entries().toString().toByteArray(Charsets.UTF_8).size <= 48_000)
            store.clear()
            assertEquals(0, store.entries().length())
        } finally { store.clear(); store.setConversationEnabled(false) }
    }
}
