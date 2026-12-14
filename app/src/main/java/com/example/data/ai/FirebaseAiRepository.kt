package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.model.LanguageOption
import com.example.model.SupportedLanguages
import com.example.model.TranslationResult
import com.example.model.TranslationStyle
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "FirebaseAiRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_IMAGE_DIMENSION_PX = 1536

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class FirebaseAiRepository(
    private val context: Context
) : AiRepository {

    override val isLiveAiEnabled: Boolean = true

    private val translationSchema = Schema.obj(
        properties = mapOf(
            "detectedSourceLanguageCode" to Schema.string(
                description = "ISO 639-1 two-letter code of the detected source language (e.g. fa, en, ar, fr, de, es, tr, ja, zh, ru)"
            ),
            "extractedSourceText" to Schema.string(
                description = "For text input, the cleaned source text. For image input, the exact text extracted from the image."
            ),
            "translatedText" to Schema.string(
                description = "Accurate, natural translation into the requested target language."
            ),
            "notes" to Schema.string(
                description = "Brief helpful cultural, grammar, or context note in Persian (empty string if unnecessary)."
            )
        ),
        optionalProperties = listOf("notes")
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = translationSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun buildSystemInstruction(): Content = content {
        text(
            "You are Tarjoman, a precise, natural, context-aware multilingual translator. " +
                "Translate text and text visible in photos faithfully while preserving meaning, formatting, and requested tone. " +
                "Always populate detectedSourceLanguageCode as a 2-letter lowercase ISO 639-1 code (like fa, en, ar, fr, de, es, tr, ja, zh, ru). " +
                "Keep notes concise and written in Persian."
        )
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = buildSystemInstruction()
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = buildSystemInstruction()
        )
    }

    override suspend fun translateText(
        text: String,
        sourceLang: LanguageOption,
        targetLang: LanguageOption,
        style: TranslationStyle
    ): TranslationResult {
        val sourceSpec = if (sourceLang.code == SupportedLanguages.AUTO.code) {
            "Auto-detect the source language"
        } else {
            "Source language: ${sourceLang.nativeName} (${sourceLang.code})"
        }
        val promptText = """
            $sourceSpec
            Target language: ${targetLang.nativeName} (${targetLang.code})
            Requested style/tone: ${style.labelFa}
            
            Translate the following text accurately:
            $text
        """.trimIndent()

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        return parseTranslationJson(
            jsonString = jsonString,
            fallbackSourceCode = sourceLang.code,
            fallbackSourceText = text
        )
    }

    override suspend fun translateImage(
        imageUri: Uri,
        contextHint: String,
        sourceLang: LanguageOption,
        targetLang: LanguageOption
    ): TranslationResult {
        val bitmap = decodeScaledBitmap(imageUri)
            ?: throw IllegalArgumentException("امکان خواندن تصویر انتخاب‌شده وجود ندارد.")

        val sourceSpec = if (sourceLang.code == SupportedLanguages.AUTO.code) {
            "Auto-detect the language in the image"
        } else {
            "Expected source language: ${sourceLang.nativeName} (${sourceLang.code})"
        }
        val hintLine = if (contextHint.isNotBlank()) {
            "User context hint: $contextHint"
        } else {
            "No extra context hint provided."
        }

        val prompt = content {
            image(bitmap)
            text(
                """
                Examine the image carefully, extract all readable text in logical reading order, and translate it.
                $sourceSpec
                Target language: ${targetLang.nativeName} (${targetLang.code})
                $hintLine
                If the image contains no readable text, explain briefly in extractedSourceText and translatedText in ${targetLang.nativeName}.
                """.trimIndent()
            )
        }

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        return parseTranslationJson(
            jsonString = jsonString,
            fallbackSourceCode = sourceLang.code,
            fallbackSourceText = ""
        )
    }

    private fun parseTranslationJson(
        jsonString: String,
        fallbackSourceCode: String,
        fallbackSourceText: String
    ): TranslationResult {
        if (jsonString.isBlank()) {
            throw IllegalStateException("پاسخی از مدل هوش مصنوعی دریافت نشد.")
        }
        val json = JSONObject(jsonString)
        val detectedCode = json.optString("detectedSourceLanguageCode", fallbackSourceCode)
            .ifBlank { fallbackSourceCode }
            .lowercase()
        val extractedText = json.optString("extractedSourceText", fallbackSourceText)
            .ifBlank { fallbackSourceText }
        val translatedText = json.optString("translatedText", "")
        if (translatedText.isBlank()) {
            throw IllegalStateException("ترجمه‌ای در خروجی مدل یافت نشد.")
        }
        val notes = json.optString("notes", "")
        return TranslationResult(
            detectedSourceLanguageCode = detectedCode,
            extractedSourceText = extractedText,
            translatedText = translatedText,
            notes = notes,
            isPlaceholder = false
        )
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun decodeScaledBitmap(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        }
        val width = boundsOptions.outWidth
        val height = boundsOptions.outHeight
        if (width <= 0 || height <= 0) return@withContext null

        var sampleSize = 1
        while ((width / sampleSize) > MAX_IMAGE_DIMENSION_PX ||
            (height / sampleSize) > MAX_IMAGE_DIMENSION_PX
        ) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    }
}
