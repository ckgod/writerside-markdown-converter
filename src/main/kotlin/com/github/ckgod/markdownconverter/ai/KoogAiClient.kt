package com.github.ckgod.markdownconverter.ai

import ai.koog.http.client.KoogHttpClient
import ai.koog.http.client.KoogHttpClientException
import ai.koog.prompt.dsl.prompt
import ai.koog.prompt.executor.clients.LLMClient
import ai.koog.prompt.executor.clients.anthropic.AnthropicClientSettings
import ai.koog.prompt.executor.clients.anthropic.AnthropicLLMClient
import ai.koog.prompt.executor.clients.google.GoogleClientSettings
import ai.koog.prompt.executor.clients.google.GoogleLLMClient
import ai.koog.prompt.executor.clients.openai.OpenAIClientSettings
import ai.koog.prompt.executor.clients.openai.OpenAILLMClient
import ai.koog.prompt.llm.LLMCapability
import ai.koog.prompt.llm.LLMProvider
import ai.koog.prompt.llm.LLModel
import ai.koog.prompt.params.LLMParams
import ai.koog.prompt.streaming.IncompleteStreamException
import ai.koog.prompt.streaming.StreamFrame
import com.github.ckgod.markdownconverter.MCBundle
import com.github.ckgod.markdownconverter.ai.ChatTurn.Author
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.serialization.json.Json
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** @param serverUrl replaces the public address of the provider */
class KoogAiClient(
    private val connection: AiConnection,
    private val serverUrl: String = connection.publicUrl(),
    httpClientFactory: KoogHttpClient.Factory = IdeHttpClient.Factory(connection.authorization()),
    private val retryDelays: List<Duration> = listOf(2.seconds, 6.seconds, 15.seconds),
) : AiClient {
    private val model = connection.toKoogModel()
    private val http = httpClientFactory.create(connection.provider.displayName, serverUrl, json = JSON)

    override fun answer(systemPrompt: String, conversation: List<ChatTurn>): Flow<String> {
        var hasText = false
        return request(systemPrompt, conversation)
            .onEach { hasText = true }
            .retryWhen { error, attempt ->
                val pause = retryDelays.getOrNull(attempt.toInt())
                // Once text has arrived, another attempt would repeat it.
                if (pause == null || hasText || !error.isServerOverload()) return@retryWhen false
                delay(pause)
                true
            }
            .catch { throw it.toUserFacing(connection) }
    }

    private fun request(systemPrompt: String, conversation: List<ChatTurn>): Flow<String> = flow {
        val request = prompt("writerside-conversion", LLMParams(maxTokens = connection.answerLimit())) {
            system(systemPrompt)
            conversation.forEach { turn ->
                when (turn.author) {
                    Author.USER -> user(turn.text)
                    Author.ASSISTANT -> assistant(turn.text)
                }
            }
        }

        koogClient().executeStreaming(request, model, emptyList()).collect { frame ->
            when (frame) {
                is StreamFrame.TextDelta -> emit(frame.text)
                is StreamFrame.End -> requireCompleteAnswer(frame.finishReason)
                else -> Unit
            }
        }
    }

    override suspend fun models(): List<String> = try {
        when (connection.provider) {
            AiProvider.GEMINI -> ModelList.gemini(getText("v1beta/models", "pageSize" to "1000"))
            AiProvider.CLAUDE -> ModelList.claude(getText("v1/models", "limit" to "1000"))
            AiProvider.OPENAI -> ModelList.openAi(getText("v1/models"))
            AiProvider.COMPATIBLE -> ModelList.compatible(getText("models"))
        }
    } catch (e: Exception) {
        throw e.toUserFacing(connection)
    }

    private suspend fun getText(path: String, vararg parameters: Pair<String, String>): String =
        http.get(path, String::class, parameters.toMap(), emptyMap())

    private fun koogClient(): LLMClient = when (connection.provider) {
        AiProvider.GEMINI -> GoogleLLMClient(GoogleClientSettings(baseUrl = serverUrl), http)
        AiProvider.CLAUDE -> AnthropicLLMClient(
            // Koog rejects every model that is missing from this map, including all that are newer than Koog itself.
            AnthropicClientSettings(modelVersionsMap = mapOf(model to model.id), baseUrl = serverUrl),
            http,
        )
        AiProvider.OPENAI -> OpenAILLMClient(OpenAIClientSettings(baseUrl = serverUrl), http)
        AiProvider.COMPATIBLE -> OpenAILLMClient(
            OpenAIClientSettings(baseUrl = serverUrl, chatCompletionsPath = "chat/completions"),
            http,
        )
    }

    private fun requireCompleteAnswer(finishReason: String?) {
        when (finishReason?.lowercase()) {
            "stop", "end_turn", "stop_sequence" -> Unit
            null -> throw AiException(MCBundle.message("error.interrupted"))
            "max_tokens", "length", "model_context_window_exceeded" ->
                throw AiException(MCBundle.message("error.tooLong", connection.model))
            else -> throw AiException(MCBundle.message("error.refused", connection.model, finishReason))
        }
    }

    private companion object {
        val JSON = Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
            explicitNulls = false
        }
    }
}

private const val ANTHROPIC_VERSION = "2023-06-01"

/** The Claude API requires a limit. The other providers default to the maximum of the model. */
private const val CLAUDE_ANSWER_LIMIT = 64_000

private fun AiConnection.answerLimit(): Int? = CLAUDE_ANSWER_LIMIT.takeIf { provider == AiProvider.CLAUDE }

private fun AiConnection.publicUrl(): String = when (provider) {
    AiProvider.GEMINI -> "https://generativelanguage.googleapis.com"
    AiProvider.CLAUDE -> "https://api.anthropic.com"
    AiProvider.OPENAI -> "https://api.openai.com"
    AiProvider.COMPATIBLE -> baseUrl
}

private fun AiConnection.authorization(): Map<String, String> = when {
    provider == AiProvider.CLAUDE -> mapOf("x-api-key" to apiKey, "anthropic-version" to ANTHROPIC_VERSION)
    provider == AiProvider.GEMINI -> mapOf("x-goog-api-key" to apiKey)
    apiKey.isEmpty() -> emptyMap()
    else -> mapOf("Authorization" to "Bearer $apiKey")
}

private fun AiConnection.toKoogModel() = LLModel(
    provider = when (provider) {
        AiProvider.GEMINI -> LLMProvider.Google
        AiProvider.CLAUDE -> LLMProvider.Anthropic
        AiProvider.OPENAI, AiProvider.COMPATIBLE -> LLMProvider.OpenAI
    },
    id = model,
    capabilities = listOf(LLMCapability.Completion, LLMCapability.OpenAIEndpoint.Completions),
)

/** 529 is what Claude answers when it is overloaded. */
private fun Throwable.isServerOverload(): Boolean =
    generateSequence(this) { it.cause }.filterIsInstance<KoogHttpClientException>().any { it.statusCode in setOf(500, 502, 503, 504, 529) }

private fun Throwable.toUserFacing(connection: AiConnection): Throwable = when (this) {
    is AiException, is CancellationException -> this
    is IncompleteStreamException -> AiException(MCBundle.message("error.interrupted"), this)
    else -> AiException(AiErrorMessage.of(this, connection), this)
}
