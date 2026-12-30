<!-- Keep a Changelog guide -> https://keepachangelog.com -->

# writerside-markdown-converter Changelog

## [Unreleased]

## [3.0.0] - 2026-12-30

### Added

- Support for Anthropic Claude, OpenAI, and OpenAI-compatible servers such as OpenRouter, Ollama, and LM Studio, in addition to Google Gemini
- Choice of the model, with a list that is loaded from the provider
- Conversion of a Markdown file or a selection directly in the editor, with a side-by-side review
- Automatic check of the result, with one round of corrections by the AI
- The result appears while it is being written, and a conversion can be cancelled

### Changed

- Rewrote the instructions for current AI models. They are now part of the repository.
- API keys are kept in the password storage of the IDE. An existing Gemini key moves there automatically.
- Error messages state the reason and what to do about it
- The plugin requires an IDE of version 2025.3 or later

### Fixed

- A request without a response no longer runs forever
- Text such as `[TRANS_MODE]` in a document is no longer replaced

## [2.1.0] - 2025-11-27

### Added

- Semantic Markup conversion feature

### Changed

- Basic Transformation Promport Improvement

## [2.0.3] - 2025-11-14

### Changed

- Change API Key Storage Strategy from PasswordSafe to PropertiesComponent

## [2.0.2] - 2025-08-27

### Changed

- Change the color of the tool window icon

## [2.0.1] - 2025-08-21

### Fixed

- Fix the prompt bug

## [2.0.0] - 2025-08-21

### Added

- Support for multiple target languages for translation, including Korean, Japanese, and English.
- Added a "Format Only" mode to reformat text without translation.

### Changed

- Renamed the plugin to 'Writerside Markdown Converter'.
- Updated the plugin logo and Tool Window icon with a new design.

[Unreleased]: https://github.com/ckgod/writerside-markdown-converter/compare/v3.0.0...HEAD
[3.0.0]: https://github.com/ckgod/writerside-markdown-converter/compare/v2.1.0...v3.0.0
[2.1.0]: https://github.com/ckgod/writerside-markdown-converter/compare/v2.0.3...v2.1.0
[2.0.3]: https://github.com/ckgod/writerside-markdown-converter/compare/v2.0.2...v2.0.3
[2.0.2]: https://github.com/ckgod/writerside-markdown-converter/compare/v2.0.1...v2.0.2
[2.0.1]: https://github.com/ckgod/writerside-markdown-converter/compare/v2.0.0...v2.0.1
[2.0.0]: https://github.com/ckgod/writerside-markdown-converter/commits/v2.0.0
