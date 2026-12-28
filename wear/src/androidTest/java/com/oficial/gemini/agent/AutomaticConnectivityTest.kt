package com.oficial.gemini.agent

import androidx.test.platform.app.InstrumentationRegistry
import com.oficial.gemini.presentation.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class AutomaticConnectivityTest {
    @Test fun phoneHealthAndRealLiveSessionWithoutMicrophone() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val phone = probePhoneInternet(context)
        println("AUTO_TEST phoneOnline=${phone.online} phoneKey=${phone.hasKey} live=${phone.live}")
        assertTrue(phone.online && phone.hasKey && phone.live)
        assertEquals("ready", LiveTranscriber.transcribe(context, { event, ms -> println("AUTO_TEST $event=$ms") }, {},
            probeOnly = true, phoneNode = phone.node))
    }
    @Test fun offlineLocalCommandBypassesGeminiButChatFailsFast() = runBlocking {
        val application = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as android.app.Application
        val engine = AgentEngine(application)
        val local = engine.runTurn("Dime la hora", emptyList(), preferPhone = false, allowRemote = false)
        assertTrue(local.replyText.isNotBlank())
        try { engine.runTurn("Explícame la gravedad", emptyList(), false, allowRemote = false); fail("Remote call must be blocked") }
        catch (error: AgentException) { assertTrue(error.message.orEmpty().contains("internet")) }
    }
}
