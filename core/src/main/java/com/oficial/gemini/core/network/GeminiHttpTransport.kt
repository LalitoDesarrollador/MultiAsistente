package com.oficial.gemini.core.network

import android.os.SystemClock
import android.util.Log
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class GeminiHttpTransport(
    private val openConnection: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }
) {
    /** Cancellation closes the active socket and prevents a retry of abandoned work. */
    suspend fun generateCancellable(
        modelName: String,
        apiKey: String,
        requestBody: String,
        callBudgetMillis: Long = TOTAL_CALL_TIMEOUT_MS,
        preview: ((String) -> Unit)? = null
    ): String = suspendCancellableCoroutine { continuation ->
        val cancellation = HttpRequestCancellation()
        continuation.invokeOnCancellation { cancellation.cancel() }
        Dispatchers.IO.dispatch(continuation.context, Runnable {
            val result = runCatching {
                cancellation.checkActive()
                generate(modelName, apiKey, requestBody, callBudgetMillis, cancellation, preview)
            }
            continuation.resumeWith(result)
        })
    }

    fun generate(
        modelName: String,
        apiKey: String,
        requestBody: String,
        callBudgetMillis: Long = TOTAL_CALL_TIMEOUT_MS,
        cancellation: HttpRequestCancellation = HttpRequestCancellation(),
        preview: ((String) -> Unit)? = null
    ): String {
        if (apiKey.isBlank()) {
            throw GeminiApiException(
                statusCode = 401,
                userMessage = "Configura tu API key de Gemini antes de comenzar."
            )
        }

        if (callBudgetMillis < MIN_ATTEMPT_BUDGET_MS) {
            throw GeminiApiException(408, "Se agotó el tiempo disponible para consultar Gemini.")
        }
        val deadline = SystemClock.elapsedRealtime() + minOf(callBudgetMillis, TOTAL_CALL_TIMEOUT_MS)
        var lastIoError: IOException? = null
        repeat(MAX_IO_ATTEMPTS) { attempt ->
            cancellation.checkActive()
            val remainingMillis = deadline - SystemClock.elapsedRealtime()
            if (remainingMillis < MIN_ATTEMPT_BUDGET_MS) return@repeat
            val attemptStartedAt = SystemClock.elapsedRealtime()
            try {
                Log.i(
                    LOG_TAG,
                    "request model=$modelName attempt=${attempt + 1} bytes=${requestBody.length} " +
                        "audio=${GeminiProtocol.containsAudio(requestBody)}"
                )
                return generateOnce(modelName, apiKey, requestBody, remainingMillis.toInt(), cancellation, preview)
            } catch (error: GeminiApiException) {
                throw error
            } catch (error: IOException) {
                cancellation.checkActive()
                if (preview != null) throw GeminiApiException(null, "Se interrumpió la conexión con Gemini.")
                lastIoError = error
                Log.w(
                    LOG_TAG,
                    "network failure attempt=${attempt + 1} " +
                        "elapsedMs=${SystemClock.elapsedRealtime() - attemptStartedAt} " +
                        "type=${error.javaClass.simpleName}",
                    error
                )
                val retryBudget = deadline - SystemClock.elapsedRealtime()
                if (attempt + 1 < MAX_IO_ATTEMPTS && retryBudget >= MIN_ATTEMPT_BUDGET_MS) {
                    Thread.sleep(IO_RETRY_DELAY_MS)
                }
            }
        }
        throw GeminiApiException(
            statusCode = null,
            userMessage = "No se pudo conectar con Gemini. Revisa la conexión del dispositivo.",
            retryable = true,
            cause = lastIoError
        )
    }

    private fun generateOnce(
        modelName: String,
        apiKey: String,
        requestBody: String,
        attemptBudgetMillis: Int,
        cancellation: HttpRequestCancellation,
        preview: ((String) -> Unit)?
    ): String {
        val requestBytes = requestBody.toByteArray(StandardCharsets.UTF_8)
        val startedAt = SystemClock.elapsedRealtime()
        val method = if (preview == null) "generateContent" else "streamGenerateContent?alt=sse"
        val connection = openConnection(URL("$BASE_URL/models/$modelName:$method")).apply {
                requestMethod = "POST"
                connectTimeout = minOf(CONNECT_TIMEOUT_MS, attemptBudgetMillis)
                readTimeout = minOf(READ_TIMEOUT_MS, attemptBudgetMillis)
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("x-goog-api-key", apiKey)
                setRequestProperty("Accept", if (preview == null) "application/json" else "text/event-stream")
                setFixedLengthStreamingMode(requestBytes.size)
            }

        var responseConsumed = false
        val forcedClose = timeoutExecutor.schedule(
            { connection.disconnect() },
            attemptBudgetMillis.toLong(),
            TimeUnit.MILLISECONDS
        )
        try {
            cancellation.attach(connection)
            cancellation.checkActive()
            connection.outputStream.use { output ->
                output.write(requestBytes)
            }
            Log.i(
                LOG_TAG,
                "request written bytes=${requestBytes.size} " +
                    "elapsedMs=${SystemClock.elapsedRealtime() - startedAt}"
            )

            val status = connection.responseCode
            val responseText = (
                if (status in 200..299) connection.inputStream else connection.errorStream
                )?.bufferedReader(StandardCharsets.UTF_8)?.use {
                    if (status in 200..299 && preview != null) readGeminiStream(it, preview) else it.readText()
                }.orEmpty()
            responseConsumed = true
            cancellation.checkActive()
            Log.i(
                LOG_TAG,
                "response status=$status bytes=${responseText.length} " +
                    "elapsedMs=${SystemClock.elapsedRealtime() - startedAt}"
            )

            if (status !in 200..299) {
                val retryAfterMillis = GeminiErrorDetails.parseRetryAfterMillis(
                    connection.getHeaderField("Retry-After"),
                    responseText
                )
                throw GeminiApiException(
                    statusCode = status,
                    userMessage = friendlyError(status, responseText),
                    retryable = status == 408 || status >= 500,
                    retryAfterMillis = retryAfterMillis
                )
            }
            return responseText
        } finally {
            cancellation.detach(connection)
            forcedClose.cancel(false)
            if (!responseConsumed) connection.disconnect()
        }
    }

    private fun friendlyError(status: Int, responseText: String): String {
        val serverMessage = runCatching {
            JSONObject(responseText)
                .optJSONObject("error")
                ?.optString("message")
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()

        return when (status) {
            400 -> serverMessage ?: "Gemini rechazó la solicitud."
            401, 403 -> "La API key no es válida o no tiene acceso a Gemini."
            404 -> "El modelo de Gemini solicitado no está disponible."
            408 -> "Gemini tardó demasiado en responder."
            429 -> GeminiErrorDetails.quotaMessage(responseText)
            in 500..599 -> "Gemini está temporalmente saturado. Intenta de nuevo."
            else -> serverMessage ?: "Gemini devolvió un error ($status)."
        }
    }

    private companion object {
        const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        const val CONNECT_TIMEOUT_MS = 3_500
        const val READ_TIMEOUT_MS = 6_500
        const val TOTAL_CALL_TIMEOUT_MS = 9_000L
        const val MIN_ATTEMPT_BUDGET_MS = 2_000L
        const val MAX_IO_ATTEMPTS = 2
        const val IO_RETRY_DELAY_MS = 150L
        const val LOG_TAG = "GeminiHttp"
        val timeoutExecutor = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "gemini-http-timeout").apply { isDaemon = true }
        }
    }
}

class HttpRequestCancellation {
    private val cancelled = AtomicBoolean(false)
    private val active = AtomicReference<HttpURLConnection?>(null)

    fun checkActive() {
        if (cancelled.get()) throw CancellationException("HTTP request cancelled")
    }

    internal fun attach(connection: HttpURLConnection) {
        active.set(connection)
        if (cancelled.get()) {
            active.getAndSet(null)?.disconnect()
            checkActive()
        }
    }

    internal fun detach(connection: HttpURLConnection) {
        active.compareAndSet(connection, null)
    }

    fun cancel() {
        cancelled.set(true)
        active.getAndSet(null)?.disconnect()
    }
}

internal object GeminiErrorDetails {
    fun quotaMessage(responseText: String): String {
        val root = runCatching { JSONObject(responseText) }.getOrNull()
        val serverMessage = root?.optJSONObject("error")?.optString("message").orEmpty()
        val dimension = when {
            serverMessage.contains("per minute", ignoreCase = true) -> "por minuto"
            serverMessage.contains("per day", ignoreCase = true) -> "diaria"
            serverMessage.contains("token", ignoreCase = true) -> "de tokens"
            serverMessage.contains("spend", ignoreCase = true) -> "de gasto"
            else -> null
        }
        return if (dimension == null) {
            "Gemini alcanzó la cuota del proyecto. Espera antes de volver a intentarlo."
        } else {
            "Gemini alcanzó la cuota $dimension del proyecto. Espera antes de volver a intentarlo."
        }
    }

    fun parseRetryAfterMillis(header: String?, responseText: String): Long? {
        header?.trim()?.toLongOrNull()?.let { return it.coerceAtLeast(1L) * 1_000L }
        val details = runCatching {
            JSONObject(responseText).optJSONObject("error")?.optJSONArray("details")
        }.getOrNull() ?: return null
        for (index in 0 until details.length()) {
            val retryDelay = details.optJSONObject(index)?.optString("retryDelay").orEmpty()
            if (retryDelay.isBlank()) continue
            runCatching { Duration.parse("PT${retryDelay.uppercase()}").toMillis() }
                .getOrNull()
                ?.takeIf { it > 0 }
                ?.let { return it }
        }
        return null
    }

}

class GeminiApiException(
    val statusCode: Int?,
    val userMessage: String,
    val retryable: Boolean = false,
    val retryAfterMillis: Long? = null,
    cause: Throwable? = null
) : Exception(userMessage, cause)
