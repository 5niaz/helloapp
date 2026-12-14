package com.example.model

data class LanguageOption(
    val code: String,
    val persianName: String,
    val nativeName: String,
    val localeTag: String,
    val isRtl: Boolean
)

object SupportedLanguages {
    val AUTO = LanguageOption(
        code = "auto",
        persianName = "تشخیص خودکار",
        nativeName = "Auto-Detect",
        localeTag = "und",
        isRtl = true
    )
    val PERSIAN = LanguageOption("fa", "فارسی", "فارسی", "fa-IR", true)
    val ENGLISH = LanguageOption("en", "انگلیسی", "English", "en-US", false)
    val ARABIC = LanguageOption("ar", "عربی", "العربية", "ar-SA", true)
    val FRENCH = LanguageOption("fr", "فرانسوی", "Français", "fr-FR", false)
    val GERMAN = LanguageOption("de", "آلمانی", "Deutsch", "de-DE", false)
    val SPANISH = LanguageOption("es", "اسپانیایی", "Español", "es-ES", false)
    val TURKISH = LanguageOption("tr", "ترکی استانبولی", "Türkçe", "tr-TR", false)
    val JAPANESE = LanguageOption("ja", "ژاپنی", "日本語", "ja-JP", false)
    val CHINESE = LanguageOption("zh", "چینی", "中文", "zh-CN", false)
    val RUSSIAN = LanguageOption("ru", "روسی", "Русский", "ru-RU", false)

    val allTargetLanguages = listOf(
        PERSIAN,
        ENGLISH,
        ARABIC,
        FRENCH,
        GERMAN,
        SPANISH,
        TURKISH,
        JAPANESE,
        CHINESE,
        RUSSIAN
    )

    val allSourceLanguages = listOf(AUTO) + allTargetLanguages

    fun byCode(code: String): LanguageOption =
        allSourceLanguages.firstOrNull { it.code == code } ?: PERSIAN
}

enum class TranslationStyle(val labelFa: String) {
    NATURAL("طبیعی و روان"),
    FORMAL("رسمی و اداری"),
    CASUAL("محاوره‌ای"),
    CONCISE("کوتاه و خلاصه")
}

enum class TranslationType {
    TEXT,
    PHOTO
}

data class TranslationResult(
    val detectedSourceLanguageCode: String,
    val extractedSourceText: String,
    val translatedText: String,
    val notes: String,
    val isPlaceholder: Boolean = true
)

data class SamplePhrase(
    val label: String,
    val text: String,
    val sourceCode: String,
    val targetCode: String
)

object SamplePhrases {
    val defaults = listOf(
        SamplePhrase(
            label = "سفر و مسیر",
            text = "Excuse me, could you tell me the way to the nearest metro station?",
            sourceCode = "en",
            targetCode = "fa"
        ),
        SamplePhrase(
            label = "معرفی فارسی",
            text = "سلام! خیلی خوشحالم که امروز با هم درباره این پروژه صحبت می‌کنیم.",
            sourceCode = "fa",
            targetCode = "en"
        ),
        SamplePhrase(
            label = "سفارش کافه",
            text = "Bonjour, je voudrais un café au lait et un croissant, s'il vous plaît.",
            sourceCode = "fr",
            targetCode = "fa"
        )
    )
}
