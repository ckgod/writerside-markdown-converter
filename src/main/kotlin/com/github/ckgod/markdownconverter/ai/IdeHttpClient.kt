package com.github.ckgod.markdownconverter.ai

import ai.koog.http.client.KoogHttpClient
import ai.koog.http.client.KoogHttpClientException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.timeout
import kotlinx.coroutines.future.await
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodySubscribers
import java.net.http.HttpTimeoutException
import java.util.concurrent.CompletionException
import java.util.concurrent.Flow.Subscriber
import java.util.concurrent.Flow.Subscription
import kotlin.reflect.KClass
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

/**
 * Koog transport on top of the JDK client, which follows the proxy and certificate settings of the IDE.
 *
 * Koog's own JDK transport drops the body of a failed streaming request, so the reason never reaches the user,
 * and it blocks a thread until the server sends the next line, so a request can't be cancelled.
 */
internal class IdeHttpClient(
    override val clientName: String,
    private val baseUrl: String,
    private val headers: Map<String, String>,
    private val json: Json,
    private val silenceLimit: Duration,
) : KoogHttpClient {
    private val httpClient = HttpClient.newBuilder()
        .connectTimeout(CONNECT_TIMEOUT.toJavaDuration())
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    override suspend fun <R : Any> get(
        path: String,
        responseType: KClass<R>,
        parameters: Map<String, String>,
        headers: Map<String, String>,
    ): R = send(request(path, parameters, headers).GET(), responseType)

    override suspend fun <T : Any, R : Any> post(
        path: String,
        requestBody: T,
        requestBodyType: KClass<T>,
        responseType: KClass<R>,
        parameters: Map<String, String>,
        headers: Map<String, String>,
    ): R = send(postRequest(path, requestBody, requestBodyType, parameters, headers), responseType)

    override fun <T : Any, R : Any, O : Any> sse(
        path: String,
        requestBody: T,
        requestBodyType: KClass<T>,
        dataFilter: (String?) -> Boolean,
        decodeStreamingResponse: (String) -> R,
        processStreamingChunk: (R) -> O?,
        parameters: Map<String, String>,
        headers: Map<String, String>,
    ): Flow<O> = lines(path, requestBody, requestBodyType, parameters, headers).mapNotNull { line ->
        val data = line.takeIf { it.startsWith(DATA_FIELD) }?.removePrefix(DATA_FIELD)?.trim()
        if (data.isNullOrEmpty() || data == END_OF_STREAM || !dataFilter(data)) return@mapNotNull null
        val event = try {
            decodeStreamingResponse(data)
        } catch (e: SerializationException) {
            // Servers report errors that occur mid-stream as an event of a different shape.
            throw KoogHttpClientException(clientName, errorBody = data, cause = e)
        }
        processStreamingChunk(event)
    }

    @OptIn(FlowPreview::class)
    override fun <T : Any> lines(
        path: String,
        requestBody: T,
        requestBodyType: KClass<T>,
        parameters: Map<String, String>,
        headers: Map<String, String>,
    ): Flow<String> = callbackFlow {
        var subscription: Subscription? = null
        val lineSubscriber = object : Subscriber<String> {
            override fun onSubscribe(newSubscription: Subscription) {
                subscription = newSubscription
                newSubscription.request(Long.MAX_VALUE)
            }

            override fun onNext(line: String) {
                trySend(line)
            }

            override fun onError(error: Throwable) {
                close(error)
            }

            override fun onComplete() = Unit
        }

        val request = postRequest(path, requestBody, requestBodyType, parameters, headers).build()
        val response = httpClient.sendAsync(request) { info ->
            if (info.statusCode() in SUCCESS) {
                BodySubscribers.fromLineSubscriber(lineSubscriber, { "" }, Charsets.UTF_8, null)
            } else {
                BodySubscribers.ofString(Charsets.UTF_8)
            }
        }
        response.whenComplete { result, error ->
            close(error?.unwrapped() ?: result.failure())
        }
        awaitClose {
            subscription?.cancel()
            response.cancel(true)
        }
    }
        .buffer(Channel.UNLIMITED)
        .timeout(silenceLimit)
        .catch { error ->
            throw if (error is TimeoutCancellationException) HttpTimeoutException("No data for $silenceLimit") else error
        }

    override fun close() = httpClient.shutdownNow()

    private suspend fun <R : Any> send(request: HttpRequest.Builder, responseType: KClass<R>): R {
        val response = httpClient
            .sendAsync(request.timeout(silenceLimit.toJavaDuration()).build(), HttpResponse.BodyHandlers.ofString())
            .await()
        response.failure()?.let { throw it }
        @Suppress("UNCHECKED_CAST")
        return if (responseType == String::class) {
            response.body() as R
        } else {
            json.decodeFromString(serializer(responseType.java), response.body()) as R
        }
    }

    private fun <T : Any> postRequest(
        path: String,
        body: T,
        bodyType: KClass<T>,
        parameters: Map<String, String>,
        headers: Map<String, String>,
    ): HttpRequest.Builder {
        val text = body as? String ?: json.encodeToString(serializer(bodyType.java), body)
        return request(path, parameters, headers)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(text))
    }

    private fun request(
        path: String,
        parameters: Map<String, String>,
        headers: Map<String, String>,
    ): HttpRequest.Builder {
        val query = parameters.entries.joinToString("&") { (name, value) -> "${encode(name)}=${encode(value)}" }
        val address = "${baseUrl.trimEnd('/')}/${path.trimStart('/')}" + if (query.isEmpty()) "" else "?$query"
        return HttpRequest.newBuilder(URI.create(address)).apply {
            (this@IdeHttpClient.headers + headers).forEach { (name, value) -> setHeader(name, value) }
        }
    }

    private fun HttpResponse<String>.failure(): KoogHttpClientException? =
        if (statusCode() in SUCCESS) null else KoogHttpClientException(clientName, statusCode(), body())

    private fun Throwable.unwrapped(): Throwable = if (this is CompletionException) cause ?: this else this

    private fun encode(text: String): String = URLEncoder.encode(text, Charsets.UTF_8)

    /** @property authorization headers that identify the user, set here so that a key never ends up in a URL */
    class Factory(
        private val authorization: Map<String, String>,
        private val silenceLimit: Duration = 3.minutes,
    ) : KoogHttpClient.Factory {
        override fun create(
            clientName: String,
            baseUrl: String,
            headers: Map<String, String>,
            queryParameters: Map<String, String>,
            requestTimeoutMillis: Long,
            connectTimeoutMillis: Long,
            socketTimeoutMillis: Long,
            json: Json,
        ) = IdeHttpClient(clientName, baseUrl, authorization, json, silenceLimit)
    }

    private companion object {
        val CONNECT_TIMEOUT = 20.seconds
        val SUCCESS = 200..299
        const val DATA_FIELD = "data:"
        const val END_OF_STREAM = "[DONE]"
    }
}
