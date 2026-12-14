package com.example.data.ai

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.model.LanguageOption
import com.example.model.SupportedLanguages
import com.example.model.TranslationResult
import com.example.model.TranslationStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Single AI gateway interface for text and multimodal image translation.
 * Backed by [PlaceholderAiRepository] while Firebase AI Logic is not enabled.
 */
interface AiRepository {
    val isLiveAiEnabled: Boolean

    suspend fun translateText(
        text: String,
        sourceLang: LanguageOption,
        targetLang: LanguageOption,
        style: TranslationStyle
    ): TranslationResult

    suspend fun translateImage(
        imageUri: Uri,
        contextHint: String,
        sourceLang: LanguageOption,
        targetLang: LanguageOption
    ): TranslationResult
}

class PlaceholderAiRepository(
    private val context: Context
) : AiRepository {

    override val isLiveAiEnabled: Boolean = false

    override suspend fun translateText(
        text: String,
        sourceLang: LanguageOption,
        targetLang: LanguageOption,
        style: TranslationStyle
    ): TranslationResult = withContext(Dispatchers.Default) {
        delay(450L)
        val trimmed = text.trim()
        val detectedCode = if (sourceLang.code == SupportedLanguages.AUTO.code) {
            detectScriptCode(trimmed)
        } else {
            sourceLang.code
        }
        val detectedLang = SupportedLanguages.byCode(detectedCode)
        val sampleTranslation = buildSampleTextTranslation(
            sourceText = trimmed,
            detectedLang = detectedLang,
            targetLang = targetLang,
            style = style
        )

        TranslationResult(
            detectedSourceLanguageCode = detectedLang.code,
            extractedSourceText = trimmed,
            translatedText = sampleTranslation,
            notes = "خروجی نمونه (حالت پیش‌نمایش) • لحن انتخابی: ${style.labelFa}. برای ترجمه هوشمند واقعی با مدل Gemini، راه‌اندازی Firebase را فعال کنید.",
            isPlaceholder = true
        )
    }

    override suspend fun translateImage(
        imageUri: Uri,
        contextHint: String,
        sourceLang: LanguageOption,
        targetLang: LanguageOption
    ): TranslationResult = withContext(Dispatchers.IO) {
        delay(550L)
        val dimensions = readImageDimensions(imageUri)
        val resolvedSource = if (sourceLang.code == SupportedLanguages.AUTO.code) {
            if (targetLang.code == "fa") SupportedLanguages.ENGLISH else SupportedLanguages.PERSIAN
        } else {
            sourceLang
        }

        val hintText = contextHint.trim()
        val extractedSample = when {
            hintText.isNotBlank() ->
                "[متن نمونه استخراج‌شده از تصویر (${dimensions}) با موضوع «$hintText»]\nWelcome! Today's Special Menu — Freshly Brewed Coffee & Pastries"
            resolvedSource.code == "fa" ->
                "[متن نمونه استخراج‌شده از تصویر (${dimensions})]\nخوش آمدید • ساعات کاری: ۹ صبح تا ۶ عصر"
            else ->
                "[متن نمونه استخراج‌شده از تصویر (${dimensions})]\nCentral Station • Exit B — City Museum 200m"
        }

        val translatedSample = when (targetLang.code) {
            "fa" -> if (hintText.isNotBlank()) {
                "[ترجمه نمونه برای «$hintText» به فارسی]\nخوش آمدید! منوی ویژه امروز — قهوه تازه دم و شیرینی‌های روز"
            } else {
                "[ترجمه نمونه تصویر به فارسی]\nایستگاه مرکزی • خروجی B — موزه شهر ۲۰۰ متر"
            }
            "en" -> "[Sample Image Translation to English]\nWelcome • Opening Hours: 9:00 AM to 6:00 PM"
            "ar" -> "[ترجمة عينة للصورة إلى العربية]\nالمحطة المركزية • المخرج B — متحف المدينة ٢٠٠ متر"
            else -> "[Sample ${targetLang.nativeName} Translation]\n${extractedSample.substringAfter('\n')}"
        }

        TranslationResult(
            detectedSourceLanguageCode = resolvedSource.code,
            extractedSourceText = extractedSample,
            translatedText = translatedSample,
            notes = "تحلیل و ترجمه تصویر در حالت نمونه نمایش داده شده است (${dimensions}). برای استخراج و ترجمه واقعی متن عکس‌ها با Gemini، Firebase لازم است.",
            isPlaceholder = true
        )
    }

    private fun readImageDimensions(uri: Uri): String {
        return try {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }
            if (options.outWidth > 0 && options.outHeight > 0) {
                "${options.outWidth}×${options.outHeight}"
            } else {
                "تصویر آماده"
            }
        } catch (_: Exception) {
            "تصویر آماده"
        }
    }

    private fun detectScriptCode(text: String): String {
        val hasPersianSpecific = text.any { it in listOf('پ', 'چ', 'ژ', 'گ', 'ک', 'ی') }
        if (hasPersianSpecific) return "fa"
        val hasArabicRange = text.any { it in '\u0600'..'\u06FF' }
        if (hasArabicRange) return "ar"
        val hasCyrillic = text.any { it in '\u0400'..'\u04FF' }
        if (hasCyrillic) return "ru"
        val hasJapanese = text.any { it in '\u3040'..'\u30FF' }
        if (hasJapanese) return "ja"
        val hasCjk = text.any { it in '\u4E00'..'\u9FFF' }
        if (hasCjk) return "zh"
        return "en"
    }

    private fun buildSampleTextTranslation(
        sourceText: String,
        detectedLang: LanguageOption,
        targetLang: LanguageOption,
        style: TranslationStyle
    ): String {
        val normalized = sourceText.lowercase()
        if (normalized.contains("metro station") && targetLang.code == "fa") {
            return when (style) {
                TranslationStyle.FORMAL -> "[نمونه ترجمه رسمی] ببخشید، ممکن است مسیر نزدیک‌ترین ایستگاه مترو را راهنمایی بفرمایید؟"
                TranslationStyle.CASUAL -> "[نمونه ترجمه محاوره‌ای] ببخشید، می‌شه بگید نزدیک‌ترین ایستگاه مترو کدوم طرفه؟"
                TranslationStyle.CONCISE -> "[نمونه ترجمه خلاصه] لطفاً مسیر نزدیک‌ترین ایستگاه مترو را بگویید."
                TranslationStyle.NATURAL -> "[نمونه ترجمه] ببخشید، می‌توانید مسیر نزدیک‌ترین ایستگاه مترو را به من نشان دهید؟"
            }
        }
        if (sourceText.contains("خوشحالم") && targetLang.code == "en") {
            return when (style) {
                TranslationStyle.FORMAL -> "[Sample Formal Translation] Greetings. It is a pleasure to discuss this project with you today."
                TranslationStyle.CASUAL -> "[Sample Casual Translation] Hey! So glad we get to chat about this project today."
                TranslationStyle.CONCISE -> "[Sample Concise Translation] Glad to discuss this project today."
                TranslationStyle.NATURAL -> "[Sample Translation] Hello! I'm really happy we're talking about this project together today."
            }
        }
        if (normalized.contains("croissant") && targetLang.code == "fa") {
            return "[نمونه ترجمه] سلام، لطفاً یک قهوه شیر و یک کروسان برایم بیاورید."
        }
        return "[نمونه ترجمه به ${targetLang.persianName} • لحن ${style.labelFa}]\n" +
            "متن مبدأ (${detectedLang.persianName}): «$sourceText»\n" +
            "(برای ترجمه واقعی با هوش مصنوعی Gemini، راه‌اندازی Firebase مورد نیاز است.)"
    }
}
