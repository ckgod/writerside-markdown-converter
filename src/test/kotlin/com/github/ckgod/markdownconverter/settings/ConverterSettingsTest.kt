package com.github.ckgod.markdownconverter.settings

import com.github.ckgod.markdownconverter.ai.AiProvider
import com.github.ckgod.markdownconverter.convert.Language
import com.intellij.configurationStore.deserialize
import com.intellij.configurationStore.serialize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConverterSettingsTest {
    @Test
    fun `restores saved values`() {
        val saved = ConverterSettings().apply {
            provider = AiProvider.COMPATIBLE
            serverUrl = "http://localhost:11434/v1"
            language = Language.KOREAN
            semanticMarkup = true
            setModel(AiProvider.COMPATIBLE, "qwen")
        }
        val xml = checkNotNull(serialize(saved.state))

        val restored = ConverterSettings().apply { loadState(xml.deserialize(ConverterSettings.Values::class.java)) }
        assertEquals(AiProvider.COMPATIBLE, restored.provider)
        assertEquals("http://localhost:11434/v1", restored.serverUrl)
        assertEquals(Language.KOREAN, restored.language)
        assertTrue(restored.semanticMarkup)
        assertEquals("qwen", restored.model(AiProvider.COMPATIBLE))
        assertEquals(AiProvider.CLAUDE.defaultModel, restored.model(AiProvider.CLAUDE))
    }
}
