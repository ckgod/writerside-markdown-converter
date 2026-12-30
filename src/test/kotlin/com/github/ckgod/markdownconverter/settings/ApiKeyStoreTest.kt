package com.github.ckgod.markdownconverter.settings

import com.github.ckgod.markdownconverter.ai.AiProvider
import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.components.service
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import kotlinx.coroutines.runBlocking
import java.util.Base64

class ApiKeyStoreTest : BasePlatformTestCase() {
    private val store get() = service<ApiKeyStore>()
    private val oldProperty = "com.github.ckgod.markdownconverter.apikey"

    override fun runInDispatchThread() = false

    override fun tearDown() {
        try {
            PropertiesComponent.getInstance().unsetValue(oldProperty)
            runBlocking { AiProvider.entries.forEach { store.set(it, "").join() } }
        } finally {
            super.tearDown()
        }
    }

    fun `test keeps one key per provider`() = runBlocking {
        store.set(AiProvider.CLAUDE, "c").join()
        store.set(AiProvider.OPENAI, "o").join()
        assertEquals("c", store.get(AiProvider.CLAUDE))
        assertEquals("o", store.get(AiProvider.OPENAI))
        store.set(AiProvider.OPENAI, "").join()
        assertEquals("", store.get(AiProvider.OPENAI))
    }

    fun `test takes over the key of version 2`() = runBlocking {
        PropertiesComponent.getInstance().setValue(oldProperty, Base64.getEncoder().encodeToString("old".toByteArray()))
        assertEquals("old", store.get(AiProvider.GEMINI))
    }

    fun `test a new key wins over the key of version 2`() = runBlocking {
        PropertiesComponent.getInstance().setValue(oldProperty, Base64.getEncoder().encodeToString("old".toByteArray()))
        store.set(AiProvider.GEMINI, "new").join()
        assertEquals("new", store.get(AiProvider.GEMINI))
    }
}
