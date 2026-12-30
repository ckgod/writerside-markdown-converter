package com.github.ckgod.markdownconverter.ai

import com.github.ckgod.markdownconverter.ai.ChatTurn.Author
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Talks to a local server that answers in the wire format of each provider. */
class KoogAiClientTest {
    private class Request(val path: String, val headers: Map<String, List<String>>, val body: String)

    private lateinit var server: HttpServer
    private val executor = Executors.newCachedThreadPool()
    private var respond: (HttpExchange) -> Unit = {}
    private lateinit var request: Request

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = executor
        server.createContext("/") { exchange ->
            val headers = exchange.requestHeaders.mapKeys { it.key.lowercase() }
            request = Request(exchange.requestURI.toString(), headers, exchange.requestBody.reader().readText())
            exchange.use { respond(it) }
        }
        server.start()
    }

    @After
    fun stop() {
        server.stop(0)
        executor.shutdownNow()
    }

    private val url get() = "http://127.0.0.1:${server.address.port}"

    private fun client(provider: AiProvider, key: String = "secret") =
        AiConnection(provider, "model-x", key, "$url/v1").let { connection ->
            val serverUrl = if (provider == AiProvider.COMPATIBLE) connection.baseUrl else url
            KoogAiClient(connection, serverUrl, retryDelays = listOf(10.milliseconds, 10.milliseconds))
        }

    private fun ask(client: AiClient): String = runBlocking {
        withTimeout(10.seconds) {
            client.answer("SYSTEM", listOf(ChatTurn(Author.USER, "Q"), ChatTurn(Author.ASSISTANT, "A"), ChatTurn(Author.USER, "Q2")))
                .toList().joinToString("")
        }
    }

    private fun answer(status: Int, body: String) {
        respond = { exchange ->
            exchange.sendResponseHeaders(status, 0)
            exchange.responseBody.write(body.toByteArray())
        }
    }

    private fun failure(client: AiClient): String = assertThrows(AiException::class.java) { ask(client) }.message.orEmpty()

    private fun claudeStream(stopReason: String) = """
        event: message_start
        data: {"type":"message_start","message":{"id":"m","type":"message","role":"assistant","content":[],"model":"model-x","usage":{"input_tokens":3,"output_tokens":1}}}

        event: content_block_start
        data: {"type":"content_block_start","index":0,"content_block":{"type":"thinking","thinking":"","signature":""}}

        event: content_block_delta
        data: {"type":"content_block_delta","index":0,"delta":{"type":"thinking_delta","thinking":"hmm"}}

        event: content_block_delta
        data: {"type":"content_block_delta","index":0,"delta":{"type":"signature_delta","signature":"abc"}}

        event: content_block_stop
        data: {"type":"content_block_stop","index":0}

        event: ping
        data: {"type":"ping"}

        event: content_block_start
        data: {"type":"content_block_start","index":1,"content_block":{"type":"text","text":""}}

        event: content_block_delta
        data: {"type":"content_block_delta","index":1,"delta":{"type":"text_delta","text":"안녕 "}}

        event: content_block_delta
        data: {"type":"content_block_delta","index":1,"delta":{"type":"text_delta","text":"<tabs>"}}

        event: content_block_stop
        data: {"type":"content_block_stop","index":1}

        event: message_delta
        data: {"type":"message_delta","delta":{"stop_reason":"$stopReason","stop_sequence":null},"usage":{"output_tokens":9}}

        event: message_stop
        data: {"type":"message_stop"}

    """.trimIndent()

    private fun openAiStream(finishReason: String) = """
        data: {"id":"c","object":"chat.completion.chunk","created":1,"model":"model-x","choices":[{"index":0,"delta":{"role":"assistant","content":""},"finish_reason":null}]}

        data: {"id":"c","object":"chat.completion.chunk","created":1,"model":"model-x","choices":[{"index":0,"delta":{"content":"안녕 "},"finish_reason":null}]}

        data: {"id":"c","object":"chat.completion.chunk","created":1,"model":"model-x","choices":[{"index":0,"delta":{"content":"<tabs>"},"finish_reason":null}]}

        data: {"id":"c","object":"chat.completion.chunk","created":1,"model":"model-x","choices":[{"index":0,"delta":{},"finish_reason":"$finishReason"}]}

        data: {"id":"c","object":"chat.completion.chunk","created":1,"model":"model-x","choices":[],"usage":{"prompt_tokens":3,"completion_tokens":9,"total_tokens":12}}

        data: [DONE]

    """.trimIndent()

    private fun geminiStream(finishReason: String) = """
        data: {"candidates":[{"content":{"parts":[{"text":"hmm","thought":true}],"role":"model"},"index":0}],"modelVersion":"model-x"}

        data: {"candidates":[{"content":{"parts":[{"text":"안녕 "}],"role":"model"},"index":0}],"usageMetadata":{"promptTokenCount":3,"totalTokenCount":5}}

        data: {"candidates":[{"content":{"parts":[{"text":"<tabs>"}],"role":"model"},"finishReason":"$finishReason","index":0}],"usageMetadata":{"promptTokenCount":3,"candidatesTokenCount":9,"totalTokenCount":12}}

    """.trimIndent()

    @Test
    fun `streams from Claude`() {
        answer(200, claudeStream("end_turn"))
        assertEquals("안녕 <tabs>", ask(client(AiProvider.CLAUDE)))
        assertEquals("/v1/messages", request.path)
        assertEquals(listOf("secret"), request.headers["x-api-key"])
        assertTrue(request.body, "\"model\":\"model-x\"" in request.body && "\"max_tokens\":64000" in request.body)
    }

    @Test
    fun `streams from OpenAI`() {
        answer(200, openAiStream("stop"))
        assertEquals("안녕 <tabs>", ask(client(AiProvider.OPENAI)))
        assertEquals("/v1/chat/completions", request.path)
        assertEquals(listOf("Bearer secret"), request.headers["authorization"])
    }

    @Test
    fun `streams from a compatible server without a key`() {
        answer(200, openAiStream("stop"))
        assertEquals("안녕 <tabs>", ask(client(AiProvider.COMPATIBLE, key = "")))
        assertEquals("/v1/chat/completions", request.path)
        assertFalse("authorization" in request.headers)
    }

    @Test
    fun `streams from Gemini and keeps the key out of the address`() {
        answer(200, geminiStream("STOP"))
        assertEquals("안녕 <tabs>", ask(client(AiProvider.GEMINI)))
        assertEquals("/v1beta/models/model-x:streamGenerateContent?alt=sse", request.path)
        assertEquals(listOf("secret"), request.headers["x-goog-api-key"])
    }

    @Test
    fun `reports answers that were cut off or refused`() {
        answer(200, claudeStream("max_tokens"))
        assertTrue("too long" in failure(client(AiProvider.CLAUDE)))
        answer(200, openAiStream("length"))
        assertTrue("too long" in failure(client(AiProvider.OPENAI)))
        answer(200, geminiStream("MAX_TOKENS"))
        assertTrue("too long" in failure(client(AiProvider.GEMINI)))
        answer(200, geminiStream("SAFETY"))
        assertTrue("SAFETY" in failure(client(AiProvider.GEMINI)))
        answer(200, claudeStream("end_turn").substringBefore("event: message_delta"))
        assertTrue("ended early" in failure(client(AiProvider.CLAUDE)))
    }

    @Test
    fun `passes on the reason of the server`() {
        answer(401, """{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}""")
        assertEquals("Anthropic Claude rejected the API key. Check it in the settings. (invalid x-api-key)", failure(client(AiProvider.CLAUDE)))
        answer(400, """[{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT"}}]""")
        assertTrue("rejected the API key" in failure(client(AiProvider.GEMINI)))
        answer(429, """{"error":{"message":"Quota exceeded","code":"insufficient_quota"}}""")
        assertTrue(failure(client(AiProvider.OPENAI)).let { "usage limit" in it && "Quota exceeded" in it })
        answer(404, """{"error":{"message":"No such model"}}""")
        assertTrue("no model named model-x" in failure(client(AiProvider.OPENAI)))
        answer(503, "<html>busy</html>")
        assertTrue("HTTP 503" in failure(client(AiProvider.OPENAI)))
    }

    @Test
    fun `tries again while the server is overloaded`() {
        var requests = 0
        respond = { exchange ->
            val isReady = ++requests == 3
            exchange.sendResponseHeaders(if (isReady) 200 else 503, 0)
            exchange.responseBody.write((if (isReady) geminiStream("STOP") else "{}").toByteArray())
        }
        assertEquals("안녕 <tabs>", ask(client(AiProvider.GEMINI)))

        requests = -10
        assertTrue("has a problem" in failure(client(AiProvider.GEMINI)))
        assertEquals(-7, requests)
    }

    @Test
    fun `reports errors in the middle of a stream`() {
        answer(200, "data: {\"error\":{\"message\":\"Provider crashed\",\"code\":502}}\n\n")
        assertTrue("Provider crashed" in failure(client(AiProvider.COMPATIBLE)))
        answer(200, "event: error\ndata: {\"type\":\"error\",\"error\":{\"type\":\"overloaded_error\",\"message\":\"Overloaded\"}}\n\n")
        assertTrue("Overloaded" in failure(client(AiProvider.CLAUDE)))
    }

    @Test
    fun `reports a server that can't be reached`() {
        val client = client(AiProvider.OPENAI)
        server.stop(0)
        assertTrue("Couldn't reach OpenAI" in failure(client))
    }

    @Test
    fun `stops waiting for a silent server`() {
        val release = CountDownLatch(1)
        respond = { it.sendResponseHeaders(200, 0); it.responseBody.flush(); release.await() }
        val connection = AiConnection(AiProvider.OPENAI, "model-x", "secret")
        val client = KoogAiClient(connection, url, IdeHttpClient.Factory(emptyMap(), silenceLimit = 300.milliseconds))
        assertTrue("sent nothing" in failure(client))
        release.countDown()
    }

    @Test
    fun `cancels at once while the server is silent`() = runBlocking {
        val connected = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        respond = { it.sendResponseHeaders(200, 0); it.responseBody.flush(); connected.complete(Unit); release.await() }
        val conversion = launch(Dispatchers.Default) { client(AiProvider.CLAUDE).answer("S", listOf(ChatTurn(Author.USER, "Q"))).collect {} }
        connected.await()
        withTimeout(1.seconds) { conversion.cancelAndJoin() }
        release.countDown()
    }

    @Test
    fun `lists models that can convert text`() = runBlocking {
        answer(200, """{"models":[{"name":"models/gemini-helium","supportedGenerationMethods":["generateContent"]},{"name":"models/gemini-embedding-001","supportedGenerationMethods":["embedContent"]},{"name":"models/gemini-x-image","supportedGenerationMethods":["generateContent"]},{"name":"models/nano-banana-pro-preview","supportedGenerationMethods":["generateContent"]},{"name":"models/gemini-newest","supportedGenerationMethods":["generateContent"]}]}""")
        assertEquals(listOf("gemini-newest", "gemini-helium"), client(AiProvider.GEMINI).models())
        answer(200, """{"data":[{"type":"model","id":"claude-sonnet-5-6","display_name":"Claude Sonnet 5.6"}],"has_more":false}""")
        assertEquals(listOf("claude-sonnet-5-6"), client(AiProvider.CLAUDE).models())
        assertEquals("/v1/models?limit=1000", request.path)
        answer(200, """{"object":"list","data":[{"id":"text-embedding-3-small"},{"id":"gpt-6-luna"},{"id":"gpt-6.2-sol"},{"id":"gpt-audio"}]}""")
        assertEquals(listOf("gpt-6.2-sol", "gpt-6-luna"), client(AiProvider.OPENAI).models())
        assertEquals(4, client(AiProvider.COMPATIBLE).models().size)
        assertEquals("/v1/models", request.path)
    }
}
