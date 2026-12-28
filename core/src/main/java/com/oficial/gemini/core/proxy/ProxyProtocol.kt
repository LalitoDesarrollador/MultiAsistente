package com.oficial.gemini.core.proxy

object ProxyProtocol {
    const val REQUEST_PATH = "/gemini/proxy/request"
    const val RESPONSE_PATH = "/gemini/proxy/response"
    const val ACTION_PATH = "/gemini/action/request"
    const val ACTION_RESPONSE_PATH = "/gemini/action/response"

    const val FIELD_REQUEST_ID = "requestId"
    const val FIELD_MODEL = "model"
    const val FIELD_BODY = "body"
    /** El idioma en que se habló, que es el del reloj: el teléfono puede tener otro hasta que se abra su app. */
    const val FIELD_LANGUAGE = "language"
    const val FIELD_ACTION = "action"
    const val FIELD_ARGUMENTS = "arguments"
    const val FIELD_OK = "ok"
    const val FIELD_ERROR = "error"
    const val FIELD_ERROR_CODE = "errorCode"
    const val FIELD_HTTP_STATUS = "httpStatus"
    const val FIELD_RETRY_AFTER_MILLIS = "retryAfterMillis"
    const val FIELD_TRANSCRIPT = "transcript"

    const val ERROR_KEY_MISSING = "phone_key_missing"
    const val ERROR_NETWORK = "phone_network_error"
    const val ERROR_GEMINI_API = "gemini_api_error"
}
