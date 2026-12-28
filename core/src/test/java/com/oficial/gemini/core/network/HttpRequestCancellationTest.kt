package com.oficial.gemini.core.network

import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CancellationException
import org.junit.Assert.*
import org.junit.Test

class HttpRequestCancellationTest {
    private class Connection : HttpURLConnection(URL("http://localhost")) {
        var closes = 0
        override fun disconnect() { closes++ }
        override fun usingProxy() = false
        override fun connect() = Unit
    }

    @Test fun cancellationClosesActiveConnectionAndForbidsRetry() {
        val cancellation = HttpRequestCancellation()
        val connection = Connection()
        cancellation.attach(connection)
        cancellation.cancel()
        cancellation.cancel()
        assertEquals(1, connection.closes)
        assertThrows(CancellationException::class.java) { cancellation.checkActive() }
    }

    @Test fun cancellationBeforeAttachmentAlsoClosesConnection() {
        val cancellation = HttpRequestCancellation()
        cancellation.cancel()
        val connection = Connection()
        assertThrows(CancellationException::class.java) { cancellation.attach(connection) }
        assertEquals(1, connection.closes)
    }

    @Test fun cancellationAfterCompletionLeavesPooledConnectionAlone() {
        val cancellation = HttpRequestCancellation()
        val connection = Connection()
        cancellation.attach(connection)
        cancellation.detach(connection)
        cancellation.cancel()
        assertEquals(0, connection.closes)
    }
}
