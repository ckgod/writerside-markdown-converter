package com.github.ckgod.markdownconverter.ai

import kotlinx.coroutines.flow.Flow

interface AiClient {
    /** Emits the answer piece by piece. Fails with [AiException] if the answer is incomplete. */
    fun answer(systemPrompt: String, conversation: List<ChatTurn>): Flow<String>

    /** Returns IDs of the models that can generate text with the current key. */
    suspend fun models(): List<String>
}

data class ChatTurn(val author: Author, val text: String) {
    enum class Author { USER, ASSISTANT }
}

/** Failure with a message that can be shown to the user as is. */
class AiException(message: String, cause: Throwable? = null) : Exception(message, cause)
