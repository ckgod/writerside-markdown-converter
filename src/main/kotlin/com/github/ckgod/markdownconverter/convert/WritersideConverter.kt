package com.github.ckgod.markdownconverter.convert

import com.github.ckgod.markdownconverter.ai.AiClient
import com.github.ckgod.markdownconverter.ai.AiException
import com.github.ckgod.markdownconverter.ai.ChatTurn
import com.github.ckgod.markdownconverter.ai.ChatTurn.Author
import kotlinx.coroutines.flow.toList

data class ConversionRequest(val source: String, val language: Language, val semanticMarkup: Boolean)

/** @property problems what the automatic check still finds in [text], for the user to look at */
data class Conversion(val text: String, val problems: List<String>)

sealed interface ConversionProgress {
    data class Writing(val textSoFar: String) : ConversionProgress
    data class Correcting(val problemCount: Int) : ConversionProgress
}

class WritersideConverter(private val client: AiClient) {
    /** Converts the document, checks the result, and lets the model correct it once if the check finds problems. */
    suspend fun convert(request: ConversionRequest, onProgress: (ConversionProgress) -> Unit = {}): Conversion {
        val source = request.source.replace("\r\n", "\n")
        val systemPrompt = PromptTemplate.system(request.language, request.semanticMarkup)
        val question = ChatTurn(Author.USER, PromptTemplate.document(source))

        val answer = StringBuilder()
        client.answer(systemPrompt, listOf(question)).collect { piece ->
            answer.append(piece)
            onProgress(ConversionProgress.Writing(answer.toString()))
        }
        val first = checked(source, answer.toString())
        if (first.problems.isEmpty()) return first

        onProgress(ConversionProgress.Correcting(first.problems.size))
        val corrections = listOf(
            question,
            ChatTurn(Author.ASSISTANT, first.text),
            ChatTurn(Author.USER, PromptTemplate.correction(first.problems)),
        )
        val corrected = try {
            client.answer(systemPrompt, corrections).toList().joinToString("")
        } catch (_: AiException) {
            return first
        }
        val second = checked(source, corrected)
        return if (second.problems.size < first.problems.size) second else first
    }

    private fun checked(source: String, answer: String): Conversion {
        val text = unwrap(source, answer)
        return Conversion(text, MarkupCheck.problems(source, text))
    }

    /** Removes the wrapping that models sometimes add although the prompt asks them not to. */
    private fun unwrap(source: String, answer: String): String {
        val text = answer.replace("\r\n", "\n").trim().removeSurrounding("<document>", "</document>").trim()
        val fenced = WRAPPING_FENCE.matchEntire(text) ?: return text
        return if (source.trimStart().startsWith("```")) text else fenced.groupValues[1].trim()
    }

    private companion object {
        val WRAPPING_FENCE = Regex("""```(?:markdown|md)\n(.*)\n```""", RegexOption.DOT_MATCHES_ALL)
    }
}
