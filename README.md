![Build](https://github.com/ckgod/writerside-markdown-converter/workflows/Build/badge.svg)
[![Version](https://img.shields.io/jetbrains/plugin/v/28161.svg)](https://plugins.jetbrains.com/plugin/28161)
[![Downloads](https://img.shields.io/jetbrains/plugin/d/28161.svg)](https://plugins.jetbrains.com/plugin/28161)

<!-- Plugin description -->
# Writerside Markdown Converter

-----

Converts plain text and Markdown into topics for JetBrains Writerside, and translates them on the way if you like. The plugin works with the AI provider of your choice and checks every result before you use it.

### Screenshots

Conversion in the editor, with a review of the changes:

<img src="https://github.com/ckgod/writerside-markdown-converter/raw/main/images/example_review.png" width="80%" alt="Review of the converted text next to the current text">

Conversion in the tool window:

<img src="https://github.com/ckgod/writerside-markdown-converter/raw/main/images/example_usage.png" width="60%" alt="Tool window with the source on top and the converted text below">

### Features

* **Your choice of AI**: Google Gemini, Anthropic Claude, OpenAI, or any OpenAI-compatible server such as OpenRouter, Ollama, or LM Studio. You use your own API key, and the list of models comes directly from the provider.
* **Conversion in the editor**: Right-click a Markdown file or a selection, review the changes side by side, and apply them.
* **Automatic check**: Finds unbalanced or unknown elements, missing heading IDs, changed code blocks, and lost links. The AI corrects them once, and the plugin lists whatever is left.
* **Semantic markup**: Uses elements such as `<ui-path>`, `<shortcut>`, `<warning>`, and `<tabs>` where they fit the content.
* **Translation**: Translates into 10 languages while code, links, and IDs stay as they are.

### Usage

1. Open <kbd>Settings</kbd> > <kbd>Tools</kbd> > <kbd>Writerside Markdown Converter</kbd>, choose an AI provider, and enter your API key.
2. Right-click a Markdown file or selected text and choose <kbd>Convert File to Writerside</kbd> or <kbd>Convert Selection to Writerside</kbd>. To convert text from elsewhere, paste it into the **Writerside Markdown Converter** tool window.

The text you convert is sent to the AI provider that you chose. API keys are kept in the password storage of the IDE.

Requires an IDE of version 2025.3 or later.

### Example

**Input Text:**

```
## Database Configuration

To configure the connection, navigate to File > Settings > Database.
You can press Ctrl+Alt+S to open settings quickly.

Warning: Do not share your production credentials in the chat.

If you are using PostgreSQL, set the port to 5432.
If you are using MySQL, set the port to 3306.
```

**Output (with semantic markup):**

```
## Database Configuration {#database-configuration}

To configure the connection, navigate to <ui-path>File | Settings | Database</ui-path>.
You can press <shortcut>Ctrl+Alt+S</shortcut> to open settings quickly.

<warning>
Do not share your production credentials in the chat.
</warning>

<tabs>
<tab title="PostgreSQL">
If you are using PostgreSQL, set the port to 5432.
</tab>
<tab title="MySQL">
If you are using MySQL, set the port to 3306.
</tab>
</tabs>
```

**Rendering Output ↓**

<img src="https://github.com/ckgod/writerside-markdown-converter/raw/main/images/example_rendering.png" alt="example rendering">

### Installation

* **Via the built-in plugin system:**

  <kbd>Settings/Preferences</kbd> > <kbd>Plugins</kbd> > <kbd>Marketplace</kbd> > <kbd>Search for "Writerside Markdown Converter"</kbd> > <kbd>Install</kbd>

* **Via JetBrains Marketplace:**

  Navigate to the [JetBrains Marketplace page](https://plugins.jetbrains.com/plugin/28161) and click the <kbd>Install to...</kbd> button while your IDE is running.

### Change Log

[View the full changelog here.](https://github.com/ckgod/writerside-markdown-converter/blob/main/CHANGELOG.md)

### Contribute

Contributions of any kind are welcome, including bug reports, feature suggestions, or code contributions. The instructions for the AI are in `src/main/resources/prompts`.

* [Issues](https://github.com/ckgod/writerside-markdown-converter/issues)
* [Pull Requests](https://github.com/ckgod/writerside-markdown-converter/pulls)

<!-- Plugin description end -->

---
Plugin based on the [IntelliJ Platform Plugin Template][template].

[template]: https://github.com/JetBrains/intellij-platform-plugin-template
