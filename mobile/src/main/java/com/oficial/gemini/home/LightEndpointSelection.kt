package com.oficial.gemini.home

/** Superset light types can describe the same endpoint. Distinct endpoints stay separate. */
internal data class LightEndpoint<T>(val partId: String, val priority: Int, val value: T)

internal fun lightEndpointKey(partId: String?, isPrimary: Boolean): String? =
    if (!partId.isNullOrEmpty()) "part:$partId" else if (isPrimary) "primary" else null

internal fun <T> selectLightEndpoints(candidates: List<LightEndpoint<T>>): List<T> =
    candidates.groupBy { it.partId }.values.map { sameEndpoint ->
        sameEndpoint.maxBy { it.priority }.value
    }
