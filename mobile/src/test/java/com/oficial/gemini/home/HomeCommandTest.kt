package com.oficial.gemini.home

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class HomeCommandTest {
    @Test fun acceptedMeansExactlyOneSend() = runBlocking {
        var count = 0
        assertEquals(HomeCommandResult.ACCEPTED, executeHomeCommand({ true }, true) { count++ })
        assertEquals(1, count)
    }
    @Test fun revokedPermissionNeverSends() = runBlocking {
        assertEquals(HomeCommandResult.NOT_AUTHORIZED, executeHomeCommand({ false }, true) { fail() })
    }
    @Test fun unsupportedCommandDoesNotEvenRequestAuthorization() = runBlocking {
        assertEquals(HomeCommandResult.NOT_SUPPORTED,
            executeHomeCommand({ fail(); true }, false) { fail() })
    }
    @Test fun preparationFailureIsNotSent() = runBlocking {
        assertEquals(HomeCommandResult.NOT_SENT,
            executeHomeCommand({ error("no connection") }, true) { fail() })
    }
    @Test fun lostReplyIsUnknownAndNeverRetried() = runBlocking {
        var count = 0
        assertEquals(HomeCommandResult.UNKNOWN, executeHomeCommand({ true }, true) {
            count++
            error("reply lost")
        })
        assertEquals(1, count)
    }
    @Test fun responseTimeoutIsUnknownWithoutRetry() = runBlocking {
        var count = 0
        assertEquals(HomeCommandResult.UNKNOWN, executeHomeCommand({ true }, true, 100) {
            count++
            awaitCancellation()
        })
        assertEquals(1, count)
    }
    @Test fun authorizationTimeoutDoesNotSend() = runBlocking {
        assertEquals(HomeCommandResult.NOT_SENT,
            executeHomeCommand({ awaitCancellation() }, true, 100) { fail() })
    }
    @Test fun lifecycleCancellationPropagates() {
        try {
            runBlocking {
                executeHomeCommand({ true }, true) { throw CancellationException("leaving") }
            }
            fail("Cancellation was swallowed")
        } catch (_: CancellationException) { /* expected */ }
    }
    @Test fun parentDeadlineIsNotMistakenForOurCommandTimeout() {
        try {
            runBlocking {
                withTimeout(100) {
                    executeHomeCommand({ true }, true, 10_000) { awaitCancellation() }
                }
            }
            fail("Parent deadline was swallowed")
        } catch (_: TimeoutCancellationException) { /* expected */ }
    }
}
