package com.github.ckgod.markdownconverter.settings

import com.github.ckgod.markdownconverter.ai.AiConnection
import com.github.ckgod.markdownconverter.ai.AiProvider
import com.github.ckgod.markdownconverter.convert.Language
import com.intellij.openapi.components.BaseState
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.SimplePersistentStateComponent
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.service

@Service
@State(name = "WritersideMarkdownConverter", storages = [Storage("writersideMarkdownConverter.xml")])
class ConverterSettings : SimplePersistentStateComponent<ConverterSettings.Values>(Values()) {
    class Values : BaseState() {
        var provider by enum(AiProvider.GEMINI)
        var models by map<String, String>()
        var serverUrl by string()
        var language by enum(Language.ORIGINAL)
        var semanticMarkup by property(false)
    }

    // Loading the settings replaces the state object, so these have to read it on every access.
    var provider: AiProvider
        get() = state.provider
        set(value) {
            state.provider = value
        }

    var language: Language
        get() = state.language
        set(value) {
            state.language = value
        }

    var semanticMarkup: Boolean
        get() = state.semanticMarkup
        set(value) {
            state.semanticMarkup = value
        }

    var serverUrl: String
        get() = state.serverUrl.orEmpty()
        set(value) {
            state.serverUrl = value
        }

    fun model(provider: AiProvider): String = state.models[provider.name] ?: provider.defaultModel

    fun setModel(provider: AiProvider, model: String) {
        state.models = (state.models + (provider.name to model)).toMutableMap()
    }

    /** Returns the configured connection, or `null` if something required is missing. */
    suspend fun connection(): AiConnection? {
        val provider = provider
        val connection = AiConnection(provider, model(provider), service<ApiKeyStore>().get(provider), serverUrl)
        return connection.takeIf { it.isComplete() }
    }

    companion object {
        fun getInstance(): ConverterSettings = service()
    }
}

fun AiConnection.isComplete(): Boolean =
    model.isNotBlank() && if (provider == AiProvider.COMPATIBLE) baseUrl.isNotBlank() else apiKey.isNotBlank()
