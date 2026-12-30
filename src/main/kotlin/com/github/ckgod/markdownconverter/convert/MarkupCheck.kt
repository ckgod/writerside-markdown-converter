package com.github.ckgod.markdownconverter.convert

/** Finds mistakes that break a Writerside build or lose content of the source. */
internal object MarkupCheck {
    private val TAG = Regex("""<(/?)([A-Za-z][A-Za-z0-9-]*)((?:\s+[^<>]*?)?)(/?)>""")
    private val HEADING = Regex("""^(#{1,6})\s+(.*?)\s*$""")
    private val HEADING_ID = Regex("""\{(?:[^}]*\s)?(?:#|id=")([^\s"}]+)"?[^}]*}\s*$""")
    private val ENTITY = Regex("""&(?:lt|gt|amp|quot);""")
    private val LINK = Regex("""]\(\s*<?([^)\s>]+)""")

    /** Elements that HTML allows without a closing tag; Writerside requires `<br/>`. */
    private val VOID_ELEMENTS = setOf("br", "img", "hr", "include", "anchor", "property", "show-structure")

    private val ELEMENTS = VOID_ELEMENTS + setOf(
        "a", "api-doc", "api-endpoint", "api-schema", "api-webhook", "caption", "card", "card-block", "card-summary",
        "cards", "category", "chapter", "code", "code-block", "compare", "contribute-url", "control", "def", "deflist",
        "description", "emphasis", "format", "group", "help-id", "icon", "if", "include-in-head", "inline-frame", "item",
        "li", "link-summary", "links", "list", "math", "misc", "note", "p", "path", "primary", "primary-label",
        "procedure", "quote", "request", "resource", "response", "sample", "search", "search-keyword", "secondary",
        "secondary-label", "section-starting-page", "seealso", "shortcut", "snippet", "spotlight", "step", "tab",
        "table", "tabs", "td", "timeline", "tip", "title", "tldr", "tooltip", "topic", "tr", "ui-path", "value", "var",
        "video", "warning", "web-file-name", "web-summary",
        // HTML that Markdown sources commonly contain
        "b", "strong", "i", "em", "u", "s", "del", "ins", "sub", "sup", "kbd", "ul", "ol", "th", "thead", "tbody", "div",
        "span", "blockquote", "pre",
    )
    private val TITLED_ELEMENTS = setOf("tab", "def", "chapter")

    fun problems(source: String, converted: String): List<String> {
        val before = MarkdownCode.parse(source)
        val after = MarkdownCode.parse(converted)
        return buildList {
            if (after.hasOpenFence) add("A fenced code block is never closed.")
            if (after.hasFenceInQuote) add("A fenced code block is inside a blockquote.")
            addAll(elementProblems(after.prose))
            addAll(headingProblems(after.prose))
            addAll(lostCode(before, after))
            addAll(escapedCode(before, after))
            addAll(lostLinks(before.prose, converted))
        }.distinct()
    }

    private fun elementProblems(prose: String): List<String> = buildList {
        val open = ArrayDeque<String>()
        for (tag in TAG.findAll(prose)) {
            val (slash, name, attributes, selfClosing) = tag.destructured
            when {
                name !in ELEMENTS -> add("`${tag.value}` isn't a Writerside element. Escape it, or put it in backticks if it's code.")
                slash.isEmpty() && name in TITLED_ELEMENTS && "title=" !in attributes &&
                    !prose.startsWithTitle(tag.range.last + 1) -> add("`<$name>` has no `title`.")
            }
            when {
                name !in ELEMENTS || selfClosing.isNotEmpty() || attributes.endsWith("/") -> Unit
                slash.isEmpty() -> open.addLast(name)
                open.lastOrNull() == name -> open.removeLast()
                name in open -> {
                    while (open.last() != name) add("`<${open.removeLast()}>` is never closed.")
                    open.removeLast()
                }
                else -> add("`</$name>` has no opening tag.")
            }
        }
        open.forEach { add("`<$it>` is never closed.") }
    }

    private fun String.startsWithTitle(index: Int): Boolean = substring(index).trimStart().startsWith("<title")

    private fun headingProblems(prose: String): List<String> = buildList {
        val ids = mutableListOf<String>()
        for (line in prose.lineSequence()) {
            val (level, text) = HEADING.matchEntire(line)?.destructured ?: continue
            val id = HEADING_ID.find(text)?.groupValues?.get(1)
            when {
                level.length == 1 && id != null -> add("The level 1 heading must not have an ID.")
                level.length > 1 && id == null -> add("The heading \"$text\" has no ID.")
                id != null -> ids += id
            }
        }
        ids.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.forEach { add("The heading ID `$it` is used more than once.") }
    }

    private fun lostCode(before: MarkdownCode, after: MarkdownCode): List<String> {
        val remaining = after.blocks.map(::normalizeCode).toMutableList()
        return before.blocks.map(::normalizeCode).filter { it.isNotEmpty() && !remaining.remove(it) }.map { code ->
            "The code block that starts with `${code.lineSequence().first().trim().take(60)}` was changed or is missing."
        }
    }

    /** Entities aren't decoded inside backticks, so the reader would see them. */
    private fun escapedCode(before: MarkdownCode, after: MarkdownCode): List<String> =
        after.inlineCode.filter { it.contains(ENTITY) && it !in before.inlineCode }
            .map { "The inline code $it contains an escaped character. Inside backticks, write the character itself." }

    /** Ignores the indentation that a block gains or loses when it moves into or out of a list. */
    private fun normalizeCode(code: String): String =
        code.lines().joinToString("\n") { it.trimEnd() }.trimIndent().trim('\n')

    private fun lostLinks(sourceProse: String, converted: String): List<String> {
        val text = MarkdownCode.decodeEntities(converted)
        return LINK.findAll(sourceProse).map { it.groupValues[1] }.distinct()
            .filter { MarkdownCode.decodeEntities(it) !in text }
            .map { "The link to `$it` is missing." }.toList()
    }
}
