package com.github.ckgod.markdownconverter.convert

internal object PromptTemplate {
    fun system(language: Language, semanticMarkup: Boolean): String =
        resource("system.md")
            .replace("{{LANGUAGE}}", languageRule(language))
            .replace("{{MARKUP}}", resource(if (semanticMarkup) "markup-semantic.md" else "markup-markdown.md"))
            .trim()

    fun document(source: String): String = "<document>\n$source\n</document>"

    fun correction(problems: List<String>): String = buildString {
        appendLine("An automatic check found these problems in your conversion:")
        appendLine()
        problems.forEach { appendLine("- $it") }
        appendLine()
        append("Fix them and reply with the complete corrected document, not only the changed parts.")
    }

    private fun languageRule(language: Language): String =
        if (language.englishName == null) {
            "Keep the language of the source. Don't translate anything."
        } else {
            """
            Translate the text into natural, professional ${language.englishName}, the way a technical writer who is a native speaker would phrase it.

            - Keep identifiers, commands, file names, and product names in their original form.
            - For technical terms, follow the usage in ${language.englishName} developer documentation: keep the English term where developers normally use it, and translate everyday words.
            - Text that is already in ${language.englishName} keeps its wording.
            """.trimIndent()
        }

    private fun resource(name: String): String =
        checkNotNull(PromptTemplate::class.java.getResourceAsStream("/prompts/$name")) { "Missing prompt: $name" }
            .use { it.reader().readText() }
}
