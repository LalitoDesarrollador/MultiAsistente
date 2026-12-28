package com.oficial.gemini.agent

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneProxyChannelInstrumentedTest {
    @Test
    fun largeRequestReceivesPhoneResponseWithoutCallingGemini() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val client = PhoneProxyClient(context)

        val error = runCatching {
            client.generate(
                modelName = "",
                requestBody = "x".repeat(90 * 1024)
            )
        }.exceptionOrNull()

        assertTrue(error is PhoneProxyException)
        assertEquals("invalid_request", (error as PhoneProxyException).code)
    }

}
