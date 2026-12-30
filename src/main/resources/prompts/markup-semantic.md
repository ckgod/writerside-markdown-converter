## Markup

Write Markdown, and use Writerside's semantic elements where the source has content that an element describes. Prose, headings, lists, and tables without such a role stay in Markdown. A document may need only a few elements, or none.

- Steps the reader carries out in order: `<procedure>` with `<step>`
- Alternatives for different platforms, languages, or tools: `<tabs>` with `<tab title="Kotlin">`
- A note, a tip, a warning: `<note>`, `<tip>`, `<warning>`
- A summary at the start: `<tldr>`
- Terms with their definitions, questions with their answers: `<deflist>` with `<def title="Term">`
- Two short versions of the same code to compare, neither with a blank line: `<compare>` with two `<code-block>` elements
- A menu path: `<ui-path>File | Settings</ui-path>`
- A button, field, or other control: `<control>Save</control>`
- A key combination: `<shortcut>Ctrl+S</shortcut>`
- A file name or path: `<path>build.gradle.kts</path>`
- Text to collapse: `<chapter title="Details" id="details" collapsible="true">`

Rules for these elements:

- Use only elements that exist in Writerside. There is no `<collapse>`, `<details>`, or `<callout>`.
- `<tab>`, `<def>`, and `<chapter>` require a `title`.
- Headings of the source stay headings. Give a `<procedure>` a `title` and an `id` only if no heading directly above it already names the task.
- Leave a blank line before and after a block element. Inside one, leave a blank line around Markdown content, and don't indent that content.
- Code inside an element stays a fenced code block. In `<compare>`, use `<code-block lang="kotlin">` and wrap the code in `<![CDATA[ ]]>` when it contains `<` or `&`.
- Inline elements such as `<control>` and `<path>` go inside a sentence. Code identifiers stay in backticks.
