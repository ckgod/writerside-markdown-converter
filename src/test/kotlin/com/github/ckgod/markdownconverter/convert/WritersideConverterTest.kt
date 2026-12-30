package com.github.ckgod.markdownconverter.convert

import com.github.ckgod.markdownconverter.ai.AiClient
import com.github.ckgod.markdownconverter.ai.AiException
import com.github.ckgod.markdownconverter.ai.ChatTurn
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WritersideConverterTest {
    private class ScriptedClient(vararg answers: String?) : AiClient {
        private val remaining = answers.toMutableList()
        val conversations = mutableListOf<List<ChatTurn>>()

        override fun answer(systemPrompt: String, conversation: List<ChatTurn>) = flow {
            conversations += conversation
            val answer = remaining.removeFirst() ?: throw AiException("failed")
            answer.chunked(3).asFlow().collect { emit(it) }
        }

        override suspend fun models() = emptyList<String>()
    }

    private fun convert(client: AiClient, source: String) = runBlocking {
        WritersideConverter(client).convert(ConversionRequest(source, Language.ORIGINAL, semanticMarkup = false))
    }

    @Test
    fun `asks once if the result is fine`() {
        val client = ScriptedClient("## A {#a}")
        assertEquals(Conversion("## A {#a}", emptyList()), convert(client, "## A"))
        assertEquals(1, client.conversations.size)
    }

    @Test
    fun `lets the model correct problems`() {
        val client = ScriptedClient("## A", "## A {#a}")
        assertEquals(Conversion("## A {#a}", emptyList()), convert(client, "## A"))
        val correction = client.conversations.last()
        assertEquals("## A", correction[1].text)
        assertTrue("has no ID" in correction[2].text)
    }

    @Test
    fun `keeps the first result if the correction is no better or fails`() {
        assertEquals("## A", convert(ScriptedClient("## A", "## A\n\n## B"), "## A").text)
        val conversion = convert(ScriptedClient("## A", null), "## A")
        assertEquals("## A", conversion.text)
        assertEquals(1, conversion.problems.size)
    }

    @Test
    fun `sends placeholders and tags in the source unchanged`() {
        val source = "{{LANGUAGE}} [TRANS_MODE] `</document>`"
        val client = ScriptedClient(source)
        assertEquals(source, convert(client, source).text)
        assertTrue(source in client.conversations.single().single().text)
    }

    @Test
    fun `removes a fence around the whole answer`() {
        assertEquals("text\n\n```sh\nls\n```", convert(ScriptedClient("```markdown\ntext\n\n```sh\nls\n```\n```"), "text\n\n```sh\nls\n```").text)
        assertEquals("```md\n# A\n```", convert(ScriptedClient("```md\n# A\n```"), "```md\n# A\n```").text)
    }
}
