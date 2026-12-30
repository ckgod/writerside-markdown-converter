package com.github.ckgod.markdownconverter.ai

import ai.koog.http.client.KoogHttpClientException
import com.github.ckgod.markdownconverter.MCBundle
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.IOException
import java.net.http.HttpConnectTimeoutException
import java.net.http.HttpTimeoutException

internal object AiErrorMessage {
    fun of(error: Throwable, connection: AiConnection): String {
        val causes = generateSequence(error) { it.cause }.toList()
        val http = causes.filterIsInstance<KoogHttpClientException>().firstOrNull()
        val provider = connection.provider.displayName
        return when {
            http != null -> describe(http, connection)
            causes.any { it is HttpTimeoutException && it !is HttpConnectTimeoutException } ->
                MCBundle.message("error.timeout", provider)
            causes.any { it is IOException } -> MCBundle.message("error.unreachable", provider)
            else -> MCBundle.message("error.other", provider, error.message ?: error.javaClass.simpleName)
        }
    }

    private fun describe(error: KoogHttpClientException, connection: AiConnection): String {
        val provider = connection.provider.displayName
        val reason = serverMessage(error.errorBody) ?: error.statusCode?.let { "HTTP $it" }.orEmpty()
        return when (error.statusCode) {
            401, 403 -> MCBundle.message("error.key", provider, reason)
            // Gemini answers 400 instead of 401.
            400 if reason.contains("API key", ignoreCase = true) -> MCBundle.message("error.key", provider, reason)
            404 -> MCBundle.message("error.model", provider, connection.model, reason)
            429 -> MCBundle.message("error.limit", provider, reason)
            in 500..599 -> MCBundle.message("error.server", provider, reason)
            else -> MCBundle.message("error.other", provider, reason)
        }
    }

    private fun serverMessage(body: String?): String? {
        val json = runCatching { Json.parseToJsonElement(body.orEmpty()) }.getOrNull() ?: return null
        return findMessage(json)?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim()
    }

    /** All providers nest the text as `error.message`; Gemini wraps the object in an array when streaming. */
    private fun findMessage(json: JsonElement): String? = when (json) {
        is JsonArray -> json.firstNotNullOfOrNull(::findMessage)
        is JsonObject -> when (val error = json["error"]) {
            is JsonPrimitive -> error.contentOrNull
            is JsonObject -> (error["message"] as? JsonPrimitive)?.contentOrNull
            else -> (json["message"] as? JsonPrimitive)?.contentOrNull
        }
        else -> null
    }
}
