package com.oficial.gemini.agent

import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.core.idioma.traducir
import kotlinx.coroutines.CancellationException

/** One clock and one side-effect boundary for the entire model chain. */
internal class TurnExecution(
    private val budgetMillis: Long,
    private val clock: () -> Long
) {
    private val startedAt = clock()
    val elapsedMillis: Long get() = (clock() - startedAt).coerceAtLeast(0L)
    val remainingMillis: Long get() = (budgetMillis - elapsedMillis).coerceAtLeast(0L)
    var remoteMillis = 0L
    var toolMillis = 0L
    var rounds = 0
    var actionStarted = false
    val actionMessages = mutableListOf<String>()
    private val homeActions = mutableSetOf<Pair<String, String>>()

    fun claimHomeAction(action: String, target: String): Boolean = homeActions.add(
        action to com.oficial.gemini.core.proxy.normalizeHomeText(target)
    )

    fun partialReply(): String = actionMessages.distinct().joinToString(" ", transform = ::traducir).let { completed ->
        if (completed.isBlank()) tr("La acción se inició, pero no pude confirmar su resultado. No la repetí; compruébalo antes de intentarlo de nuevo.")
        else completed + " " + tr("No pude completar el resto de la solicitud. No repetí las acciones.")
    }
}

/** Once an external action starts, retrying the original instruction is unsafe. */
internal suspend fun <T> runModelChain(
    models: List<String>,
    execution: TurnExecution,
    shouldRetry: (Exception) -> Boolean,
    attempt: suspend (String) -> T
): T {
    for ((index, model) in models.withIndex()) {
        try {
            return attempt(model)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            val retryable = shouldRetry(error)
            if (execution.actionStarted || !retryable || index == models.lastIndex ||
                execution.remainingMillis < 2_000L) throw error
        }
    }
    throw AgentException("Ningún modelo de Gemini está disponible en este momento.")
}
