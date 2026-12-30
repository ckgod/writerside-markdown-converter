package com.github.ckgod.markdownconverter.convert

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkupCheckTest {
    private fun problems(converted: String, source: String = converted) = MarkupCheck.problems(source, converted)

    @Test
    fun `accepts valid Writerside markup`() {
        val topic = """
            # Database

            ## Setup {#setup}

            Go to <ui-path>File | Settings</ui-path> and press <shortcut>Ctrl+S</shortcut>.<br/>

            <tabs>
            <tab title="Kotlin">

            ```kotlin
            val names: List<String> = listOf("a")
            ```

            </tab>
            <tab title="Java">

            Use `Map<String, Integer>` here. See <https://example.com>.

            </tab>
            </tabs>

            > Back up first.
            {style="warning"}

            <img src="a.png" alt="A" width="300"/>
        """.trimIndent()
        assertEquals(emptyList<String>(), problems(topic))
    }

    @Test
    fun `reports generics outside code as unknown elements`() {
        assertEquals(
            listOf("`<String>` isn't a Writerside element. Escape it, or put it in backticks if it's code."),
            problems("Returns a List<String> value."),
        )
    }

    @Test
    fun `reports elements that aren't balanced`() {
        assertEquals(listOf("`<tab>` is never closed."), problems("<tabs>\n<tab title=\"A\">\ntext\n</tabs>"))
        assertEquals(listOf("`</note>` has no opening tag."), problems("text</note>"))
    }

    @Test
    fun `requires titles`() {
        assertEquals(listOf("`<def>` has no `title`."), problems("<deflist><def>Text</def></deflist>"))
        assertEquals(emptyList<String>(), problems("<chapter id=\"a\"><title>A</title>Text</chapter>"))
    }

    @Test
    fun `checks heading IDs`() {
        assertEquals(
            listOf("The level 1 heading must not have an ID.", "The heading \"B\" has no ID.", "The heading ID `c` is used more than once."),
            problems("# A {#a}\n\n## B\n\n## C {#c}\n\n### D {#c}\n\n### E {id=\"e\" collapsible=\"true\"}"),
        )
    }

    @Test
    fun `accepts heading IDs in any script`() {
        assertEquals(emptyList<String>(), problems("## 설정 {#설정}\n\n## B {collapsible=\"true\" #b}"))
    }

    @Test
    fun `reports escaped characters inside inline code`() {
        assertEquals(
            listOf("The inline code `List&lt;T>` contains an escaped character. Inside backticks, write the character itself."),
            problems("Returns `List&lt;T>`.", source = "Returns `List<T>`."),
        )
        assertEquals(emptyList<String>(), problems("Write `&lt;` instead."))
    }

    @Test
    fun `ignores headings and tags inside code`() {
        assertEquals(emptyList<String>(), problems("```bash\n# comment\n## not a heading <T>\n```"))
    }

    @Test
    fun `reports changed code`() {
        assertEquals(
            listOf("The code block that starts with `val a = 1` was changed or is missing."),
            problems("```kotlin\nval a = 2\n```", source = "```kotlin\nval a = 1\n```"),
        )
    }

    @Test
    fun `accepts code that moved into another container`() {
        val source = "1. Step\n\n   ```xml\n   <a b=\"1\">\n     <c/>\n   </a>\n   ```"
        val converted = "<step>\n\n```xml\n<a b=\"1\">\n  <c/>\n</a>\n```\n\n</step>"
        assertEquals(emptyList<String>(), problems(converted, source))
        val element = "<code-block lang=\"xml\"><![CDATA[\n<a b=\"1\">\n  <c/>\n</a>\n]]></code-block>"
        assertEquals(emptyList<String>(), problems(element, source))
        val escaped = "<code-block lang=\"xml\">\n&lt;a b=\"1\"&gt;\n  &lt;c/&gt;\n&lt;/a&gt;\n</code-block>"
        assertEquals(emptyList<String>(), problems(escaped, source))
    }

    @Test
    fun `accepts code that moved out of a quote`() {
        assertEquals(emptyList<String>(), problems("> Text\n\n```\na\n\nb\n```", source = "> Text\n> ```\n> a\n>\n> b\n> ```"))
    }

    @Test
    fun `reports a fence that is open or inside a quote`() {
        assertEquals(listOf("A fenced code block is never closed."), problems("```kotlin\nval a = 1"))
        assertEquals(listOf("A fenced code block is inside a blockquote."), problems("> ```\n> a\n> ```"))
        assertEquals(emptyList<String>(), problems("````md\n> ```\n> a\n> ```\n````"))
    }

    @Test
    fun `reports lost links`() {
        val source = "See [a](https://a.com/?x=1&y=2) and ![b](images/b.png)."
        assertEquals(emptyList<String>(), problems("<a href=\"https://a.com/?x=1&amp;y=2\">a</a> <img src=\"images/b.png\"/>", source))
        assertEquals(listOf("The link to `images/b.png` is missing."), problems("[a](https://a.com/?x=1&y=2)", source))
    }
}
