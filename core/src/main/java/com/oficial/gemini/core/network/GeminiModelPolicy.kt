package com.oficial.gemini.core.network

object GeminiModelPolicy {
    const val PRIMARY = "gemini-3.5-flash-lite"
    const val FALLBACK = "gemini-3.1-flash-lite"
    private val sunset = java.time.Instant.parse("2027-05-07T00:00:00Z")
    fun automaticAt(now: java.time.Instant) = if (now < sunset) listOf(PRIMARY, FALLBACK) else listOf(PRIMARY)
    val automaticChain get() = automaticAt(java.time.Instant.now())
    val suggestedManualModels = automaticChain + listOf(
        "gemini-3.6-flash", "gemini-3.7-flash", "gemini-3.8-flash"
    )

    fun isConversationModel(id: String): Boolean =
        Regex("gemini-[a-z0-9][a-z0-9.-]{0,100}").matches(id) &&
            listOf("image", "tts", "transcribe", "live", "audio", "embedding", "robotics", "computer-use")
                .none { it in id }

    fun chain(manualModel: String?): List<String> {
        if (manualModel.isNullOrBlank()) return automaticChain
        require(isConversationModel(manualModel)) { "El modelo elegido no es un modelo de conversación válido." }
        return listOf(manualModel)
    }

    // Only set parameters whose supported levels are known. New catalog entries
    // retain the service defaults instead of receiving speculative configuration.
    fun thinkingLevel(id: String?): String? = when (id) {
        PRIMARY, FALLBACK, "gemini-3.6-flash" -> "MINIMAL"
        "gemini-3.7-flash", "gemini-3.8-flash" -> "LOW"
        else -> null
    }
}
