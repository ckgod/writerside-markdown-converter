package com.github.ckgod.markdownconverter.convert

/** @property englishName name used in the prompt, or `null` to keep the language of the source */
enum class Language(val displayName: String, val englishName: String?) {
    ORIGINAL("Format only (no translation)", null),
    ENGLISH("English", "English"),
    KOREAN("한국어", "Korean"),
    CHINESE_SIMPLIFIED("简体中文", "Simplified Chinese"),
    JAPANESE("日本語", "Japanese"),
    SPANISH("Español", "Spanish"),
    FRENCH("Français", "French"),
    GERMAN("Deutsch", "German"),
    RUSSIAN("Русский", "Russian"),
    PORTUGUESE("Português", "Portuguese"),
    ITALIAN("Italiano", "Italian"),
}
