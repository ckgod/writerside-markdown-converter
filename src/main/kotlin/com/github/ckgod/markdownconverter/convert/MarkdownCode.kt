package com.github.ckgod.markdownconverter.convert

/**
 * A Markdown document split into its code and everything else.
 *
 * @property blocks contents of fenced code blocks and `<code-block>` elements
 * @property inlineCode inline code including its backticks
 * @property prose the document with all code blanked out, line numbers unchanged
 * @property hasOpenFence whether the last fenced code block is never closed
 * @property hasFenceInQuote whether a fenced code block is part of a blockquote
 */
internal class MarkdownCode private constructor(
    val blocks: List<String>,
    val inlineCode: List<String>,
    val prose: String,
    val hasOpenFence: Boolean,
    val hasFenceInQuote: Boolean,
) {
    companion object {
        private val FENCE = Regex("""^(\s*(?:>\s?)*(?:[-*+]\s+|\d+[.)]\s+)?)(`{3,}|~{3,})([^`]*)$""")
        private val QUOTE_MARKER = Regex("""^\s*>\s?""")
        private val CODE_ELEMENT = Regex("""(<code-block\b[^>]*>)(.*?)(</code-block>)""", RegexOption.DOT_MATCHES_ALL)
        private val CDATA = Regex("""<!\[CDATA\[(.*?)]]>""", RegexOption.DOT_MATCHES_ALL)
        private val COMMENT = Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL)
        private val INLINE_CODE = Regex("""(?<!`)(`+)(?!`)((?:(?!\n\s*\n)[\s\S])+?)(?<!`)\1(?!`)""")

        fun parse(markdown: String): MarkdownCode {
            val blocks = mutableListOf<String>()
            val prose = StringBuilder()
            var fence: String? = null
            var isQuoted = false
            var hasFenceInQuote = false
            val block = mutableListOf<String>()

            for (line in markdown.lines()) {
                val marker = FENCE.matchEntire(line)
                val open = fence
                when {
                    open == null && marker != null -> {
                        fence = marker.groupValues[2]
                        isQuoted = '>' in marker.groupValues[1]
                        hasFenceInQuote = hasFenceInQuote || isQuoted
                        prose.appendLine()
                    }
                    open == null -> prose.appendLine(line)
                    marker != null && marker.groupValues[2].startsWith(open) && marker.groupValues[3].isBlank() -> {
                        blocks += block.joinToString("\n")
                        block.clear()
                        fence = null
                        prose.appendLine()
                    }
                    else -> {
                        block += if (isQuoted) line.replace(QUOTE_MARKER, "") else line
                        prose.appendLine()
                    }
                }
            }

            val withoutElements = CODE_ELEMENT.replace(prose) { match ->
                val (start, code, end) = match.destructured
                blocks += decodeEntities(CDATA.replace(code) { it.groupValues[1] })
                start + blank(code) + end
            }
            val withoutComments = listOf(COMMENT, CDATA).fold(withoutElements) { text, pattern ->
                pattern.replace(text) { blank(it.value) }
            }
            val inlineCode = INLINE_CODE.findAll(withoutComments).map { it.value }.toList()
            val withoutCode = INLINE_CODE.replace(withoutComments) { blank(it.value) }
            return MarkdownCode(blocks, inlineCode, withoutCode, hasOpenFence = fence != null, hasFenceInQuote)
        }

        fun decodeEntities(text: String): String = text
            .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&percnt;", "%").replace("&amp;", "&")

        private fun blank(text: String): String = text.filter { it == '\n' }
    }
}
