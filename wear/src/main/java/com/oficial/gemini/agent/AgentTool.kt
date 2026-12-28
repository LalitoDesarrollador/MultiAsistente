package com.oficial.gemini.agent

import org.json.JSONArray
import org.json.JSONObject

enum class ToolRisk {
    READ_ONLY,
    OPENS_CONFIRMATION_UI,
    DIRECT_DEVICE_CHANGE
}

interface AgentTool {
    val name: String
    val risk: ToolRisk
    val declaration: JSONObject

    fun execute(arguments: JSONObject): JSONObject
}

internal fun functionDeclaration(
    name: String,
    description: String,
    properties: JSONObject = JSONObject(),
    required: List<String> = emptyList()
): JSONObject {
    val normalizedProperties = JSONObject(properties.toString())
    required.forEach { propertyName ->
        require(normalizedProperties.has(propertyName)) {
            "Required tool parameter '$propertyName' is not defined in properties."
        }
    }

    val parameters = JSONObject()
        .put("type", "object")
        .put("properties", normalizedProperties)
    if (required.isNotEmpty()) {
        parameters.put(
            "required",
            JSONArray().apply { required.forEach(::put) }
        )
    }
    return JSONObject()
        .put("name", name)
        .put("description", description)
        .put("parameters", parameters)
}

internal fun stringProperty(description: String): JSONObject =
    JSONObject().put("type", "string").put("description", description)

internal fun integerProperty(description: String): JSONObject =
    JSONObject().put("type", "integer").put("description", description)
