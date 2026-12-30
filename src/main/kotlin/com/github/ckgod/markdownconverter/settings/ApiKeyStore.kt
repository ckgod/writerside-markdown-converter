package com.github.ckgod.markdownconverter.settings

import com.github.ckgod.markdownconverter.ai.AiProvider
import com.intellij.credentialStore.CredentialAttributes
import com.intellij.credentialStore.Credentials
import com.intellij.credentialStore.generateServiceName
import com.intellij.ide.passwordSafe.PasswordSafe
import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.components.Service
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Base64

/** Keeps API keys in the password storage of the IDE. Access can be slow, so nothing here runs on the UI thread. */
@Service
class ApiKeyStore(private val scope: CoroutineScope) {
    private val access = Mutex()

    suspend fun get(provider: AiProvider): String = withContext(Dispatchers.IO) {
        access.withLock {
            if (provider == AiProvider.GEMINI) moveKeyOfVersion2()
            PasswordSafe.instance.getPassword(attributes(provider)).orEmpty()
        }
    }

    /** Runs in the scope of the application, so closing the settings dialog doesn't interrupt it. */
    fun set(provider: AiProvider, key: String): Job = scope.launch(Dispatchers.IO) {
        access.withLock {
            if (provider == AiProvider.GEMINI) moveKeyOfVersion2()
            store(provider, key)
        }
    }

    private fun store(provider: AiProvider, key: String) {
        val credentials = if (key.isEmpty()) null else Credentials(USER_NAME, key)
        PasswordSafe.instance.set(attributes(provider), credentials)
    }

    /**
     * Version 2 supported only Gemini and kept its key Base64-encoded, but not encrypted, in the IDE options.
     * The old copy goes away only after the key can be read back from the new place.
     */
    private fun moveKeyOfVersion2() {
        val properties = PropertiesComponent.getInstance()
        val encoded = properties.getValue(VERSION_2_PROPERTY) ?: return
        val key = runCatching { Base64.getDecoder().decode(encoded).decodeToString() }.getOrDefault("")
        val attributes = attributes(AiProvider.GEMINI)
        if (key.isNotBlank() && PasswordSafe.instance.getPassword(attributes).isNullOrEmpty()) {
            store(AiProvider.GEMINI, key)
            if (PasswordSafe.instance.isMemoryOnly || PasswordSafe.instance.getPassword(attributes) != key) return
        }
        properties.unsetValue(VERSION_2_PROPERTY)
    }

    private fun attributes(provider: AiProvider) =
        CredentialAttributes(generateServiceName("Writerside Markdown Converter", provider.name), USER_NAME)

    private companion object {
        const val USER_NAME = "api-key"
        const val VERSION_2_PROPERTY = "com.github.ckgod.markdownconverter.apikey"
    }
}
