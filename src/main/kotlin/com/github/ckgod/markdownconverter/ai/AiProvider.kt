package com.github.ckgod.markdownconverter.ai

/** [defaultModel] is only a starting point: the settings page loads the current list from the provider. */
enum class AiProvider(val displayName: String, val defaultModel: String, val keyPageUrl: String?) {
    GEMINI("Google Gemini", "gemini-4-hydrogen", "https://aistudio.google.com/apikey"),
    CLAUDE("Anthropic Claude", "claude-sonnet-5-6", "https://platform.claude.com/settings/keys"),
    OPENAI("OpenAI", "gpt-6.2-sol", "https://platform.openai.com/api-keys"),

    /** Any server that speaks the OpenAI chat completions protocol, such as OpenRouter, Ollama, or LM Studio. */
    COMPATIBLE("OpenAI-compatible server", "", null),
}

/** @property baseUrl address of an [AiProvider.COMPATIBLE] server, including the version segment (`…/v1`) */
data class AiConnection(
    val provider: AiProvider,
    val model: String,
    val apiKey: String,
    val baseUrl: String = "",
)
