package com.oficial.gemini.agent

import com.oficial.gemini.core.network.GeminiApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class TurnExecutionTest {
    @Test fun homeActionCannotBeRepeatedAcrossRoundsInSameTurn() {
        val execution = TurnExecution(15_000) { 0L }
        assertTrue(execution.claimHomeAction("on", "Lámpara"))
        assertFalse(execution.claimHomeAction("on", "lampara"))
        assertTrue(execution.claimHomeAction("color", "lampara"))
        assertTrue(execution.claimHomeAction("on", "TV"))
        assertTrue(TurnExecution(15_000) { 0L }.claimHomeAction("on", "lampara"))
    }
    @Test fun modelFailureAfterActionNeverReplaysInstruction() = runBlocking {
        val execution = TurnExecution(15_000) { 0L }
        var timerCreations = 0
        var modelRequests = 0
        val result = runCatching {
            runModelChain(listOf("primary", "backup"), execution, { true }) {
                modelRequests++
                execution.actionStarted = true
                timerCreations++
                execution.actionMessages.add("Temporizador creado.")
                // A second model round fails after the external action succeeded.
                modelRequests++
                throw GeminiApiException(503, "Unavailable")
            }
        }
        assertTrue(result.exceptionOrNull() is GeminiApiException)
        assertEquals(1, timerCreations)
        assertEquals(2, modelRequests)
        assertTrue(execution.partialReply().contains("Temporizador creado."))
        assertTrue(execution.partialReply().contains("No repetí"))
    }

    @Test fun backupSharesOriginalDeadlineAndFailedRemoteTime() = runBlocking {
        var now = 0L
        val execution = TurnExecution(15_000) { now }
        val attempted = mutableListOf<String>()
        val result = runModelChain(listOf("primary", "backup"), execution, { true }) { model ->
            attempted.add(model)
            execution.rounds++
            if (model == "primary") {
                now += 6_000
                execution.remoteMillis += 6_000
                throw GeminiApiException(503, "Unavailable")
            }
            assertEquals(9_000L, execution.remainingMillis)
            now += 1_000
            execution.remoteMillis += 1_000
            "ok"
        }
        assertEquals("ok", result)
        assertEquals(listOf("primary", "backup"), attempted)
        assertEquals(7_000L, execution.elapsedMillis)
        assertEquals(7_000L, execution.remoteMillis)
        assertEquals(2, execution.rounds)
    }

    @Test fun expiredBudgetAndManualModeCannotTryAnotherModel() = runBlocking {
        for (models in listOf(listOf("manual"), listOf("primary", "backup"))) {
            var now = 0L
            val execution = TurnExecution(15_000) { now }
            var attempts = 0
            runCatching {
                runModelChain(models, execution, { true }) {
                    attempts++
                    now = 14_000
                    throw GeminiApiException(503, "Unavailable")
                }
            }
            assertEquals(1, attempts)
        }
    }

    @Test fun cancellationNeverTriggersBackup() = runBlocking {
        var attempts = 0
        val execution = TurnExecution(15_000) { 0L }
        val result = runCatching {
            runModelChain(listOf("primary", "backup"), execution, { true }) {
                attempts++
                throw CancellationException()
            }
        }
        assertTrue(result.exceptionOrNull() is CancellationException)
        assertEquals(1, attempts)
    }
}
