package com.github.ckgod.markdownconverter.convert

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptTemplateTest {
    @Test
    fun `fills every placeholder for all options`() {
        for (language in Language.entries) for (semanticMarkup in listOf(true, false)) {
            val prompt = PromptTemplate.system(language, semanticMarkup)
            assertFalse(prompt, "{{" in prompt)
            assertTrue(language.englishName ?: "Don't translate", (language.englishName ?: "Don't translate") in prompt)
            assertTrue(semanticMarkup == ("`<procedure>` with" in prompt))
        }
    }
}
