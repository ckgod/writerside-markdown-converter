package com.github.ckgod.markdownconverter.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Reads model lists, newest models first, and leaves out models that can't answer with text. */
internal object ModelList {
    private val GEMINI_OTHER_PURPOSE = Regex(
        "embedding|image|banana|omni|tts|audio|live|transcribe|robotics|computer-use|customtools|veo|imagen|lyria|aqa|" +
            "antigravity|deep-research",
    )
    private val OPENAI_OTHER_PURPOSE = Regex(
        "embedding|image|dall-e|sora|audio|realtime|live|tts|whisper|transcribe|translate|moderation|search|" +
            "instruct|codex|computer-use|deep-research|babbage|davinci|-pro",
    )

    fun gemini(response: String): List<String> = entries(response, "models")
        .filter { model ->
            model["supportedGenerationMethods"]?.jsonArray.orEmpty()
                .any { it.jsonPrimitive.contentOrNull == "generateContent" }
        }
        .mapNotNull { it.text("name")?.removePrefix("models/") }
        .filterNot { it.contains(GEMINI_OTHER_PURPOSE) }
        .asReversed()

    fun claude(response: String): List<String> = ids(response)

    fun openAi(response: String): List<String> = ids(response).filterNot { it.contains(OPENAI_OTHER_PURPOSE) }.sortedDescending()

    fun compatible(response: String): List<String> = ids(response).sorted()

    private fun ids(response: String): List<String> = entries(response, "data").mapNotNull { it.text("id") }

    private fun entries(response: String, field: String): List<JsonObject> =
        Json.parseToJsonElement(response).jsonObject[field]?.jsonArray.orEmpty().map { it.jsonObject }

    private fun JsonObject.text(field: String): String? = this[field]?.jsonPrimitive?.contentOrNull
}
