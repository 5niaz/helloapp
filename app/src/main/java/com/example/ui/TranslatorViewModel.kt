package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiRepository
import com.example.data.ai.FirebaseAiRepository
import com.example.data.local.HistoryRepository
import com.example.data.local.TarjomanDatabase
import com.example.data.local.TranslationHistoryEntity
import com.example.model.LanguageOption
import com.example.model.SamplePhrase
import com.example.model.SupportedLanguages
import com.example.model.TranslationResult
import com.example.model.TranslationStyle
import com.example.model.TranslationType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class AppTab {
    TEXT,
    PHOTO,
    HISTORY
}

enum class HistoryFilter(val labelFa: String) {
    ALL("همه"),
    TEXT("متن"),
    PHOTO("عکس"),
    FAVORITES("نشان‌شده‌ها")
}

sealed interface TranslationUiState {
    data object Idle : TranslationUiState
    data object Loading : TranslationUiState
    data class Success(val result: TranslationResult, val savedHistoryId: Long? = null) : TranslationUiState
    data class Error(val message: String) : TranslationUiState
}

private const val TAG = "TranslatorViewModel"

class TranslatorViewModel(application: Application) : AndroidViewModel(application) {

    private val aiRepository: AiRepository = FirebaseAiRepository(application.applicationContext)
    private val historyRepository: HistoryRepository = HistoryRepository(
        TarjomanDatabase.getInstance(application.applicationContext).translationHistoryDao()
    )

    val isLiveAiEnabled: Boolean = aiRepository.isLiveAiEnabled

    private val _selectedTab = MutableStateFlow(AppTab.TEXT)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    // Text Translator State
    private val _textSourceLang = MutableStateFlow(SupportedLanguages.AUTO)
    val textSourceLang: StateFlow<LanguageOption> = _textSourceLang.asStateFlow()

    private val _textTargetLang = MutableStateFlow(SupportedLanguages.PERSIAN)
    val textTargetLang: StateFlow<LanguageOption> = _textTargetLang.asStateFlow()

    private val _sourceText = MutableStateFlow("")
    val sourceText: StateFlow<String> = _sourceText.asStateFlow()

    private val _selectedStyle = MutableStateFlow(TranslationStyle.NATURAL)
    val selectedStyle: StateFlow<TranslationStyle> = _selectedStyle.asStateFlow()

    private val _textUiState = MutableStateFlow<TranslationUiState>(TranslationUiState.Idle)
    val textUiState: StateFlow<TranslationUiState> = _textUiState.asStateFlow()

    // Photo Translator State
    private val _photoSourceLang = MutableStateFlow(SupportedLanguages.AUTO)
    val photoSourceLang: StateFlow<LanguageOption> = _photoSourceLang.asStateFlow()

    private val _photoTargetLang = MutableStateFlow(SupportedLanguages.PERSIAN)
    val photoTargetLang: StateFlow<LanguageOption> = _photoTargetLang.asStateFlow()

    private val _selectedPhotoUri = MutableStateFlow<Uri?>(null)
    val selectedPhotoUri: StateFlow<Uri?> = _selectedPhotoUri.asStateFlow()

    private val _photoContextHint = MutableStateFlow("")
    val photoContextHint: StateFlow<String> = _photoContextHint.asStateFlow()

    private val _photoUiState = MutableStateFlow<TranslationUiState>(TranslationUiState.Idle)
    val photoUiState: StateFlow<TranslationUiState> = _photoUiState.asStateFlow()

    // History State
    private val _historyFilter = MutableStateFlow(HistoryFilter.ALL)
    val historyFilter: StateFlow<HistoryFilter> = _historyFilter.asStateFlow()

    private val _historySearch = MutableStateFlow("")
    val historySearch: StateFlow<String> = _historySearch.asStateFlow()

    val filteredHistory: StateFlow<List<TranslationHistoryEntity>> = combine(
        historyRepository.allHistory,
        _historyFilter,
        _historySearch
    ) { items, filter, query ->
        val trimmedQuery = query.trim().lowercase()
        items.filter { item ->
            val matchesFilter = when (filter) {
                HistoryFilter.ALL -> true
                HistoryFilter.TEXT -> item.type == TranslationType.TEXT.name
                HistoryFilter.PHOTO -> item.type == TranslationType.PHOTO.name
                HistoryFilter.FAVORITES -> item.isFavorite
            }
            val matchesQuery = trimmedQuery.isEmpty() ||
                item.sourceText.lowercase().contains(trimmedQuery) ||
                item.translatedText.lowercase().contains(trimmedQuery)
            matchesFilter && matchesQuery
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    // Text actions
    fun updateSourceText(value: String) {
        _sourceText.value = value
        if (value.isBlank() && _textUiState.value !is TranslationUiState.Loading) {
            _textUiState.value = TranslationUiState.Idle
        }
    }

    fun selectTextSourceLang(lang: LanguageOption) {
        _textSourceLang.value = lang
        if (_textTargetLang.value.code == lang.code && lang.code != SupportedLanguages.AUTO.code) {
            _textTargetLang.value = if (lang.code == "fa") SupportedLanguages.ENGLISH else SupportedLanguages.PERSIAN
        }
    }

    fun selectTextTargetLang(lang: LanguageOption) {
        _textTargetLang.value = lang
        if (_textSourceLang.value.code == lang.code) {
            _textSourceLang.value = SupportedLanguages.AUTO
        }
    }

    fun swapTextLanguages() {
        val currentSource = _textSourceLang.value
        val currentTarget = _textTargetLang.value
        if (currentSource.code == SupportedLanguages.AUTO.code) {
            val inferred = (_textUiState.value as? TranslationUiState.Success)
                ?.result?.detectedSourceLanguageCode
                ?.let { SupportedLanguages.byCode(it) }
                ?: if (currentTarget.code == "fa") SupportedLanguages.ENGLISH else SupportedLanguages.PERSIAN
            _textSourceLang.value = currentTarget
            _textTargetLang.value = inferred
        } else {
            _textSourceLang.value = currentTarget
            _textTargetLang.value = currentSource
        }
        val currentResult = (_textUiState.value as? TranslationUiState.Success)?.result
        if (currentResult != null && _sourceText.value.isNotBlank()) {
            _sourceText.value = currentResult.translatedText
            _textUiState.value = TranslationUiState.Idle
        }
    }

    fun selectStyle(style: TranslationStyle) {
        _selectedStyle.value = style
    }

    fun applySamplePhrase(sample: SamplePhrase) {
        _sourceText.value = sample.text
        _textSourceLang.value = SupportedLanguages.byCode(sample.sourceCode)
        _textTargetLang.value = SupportedLanguages.byCode(sample.targetCode)
        translateText()
    }

    fun translateText() {
        val input = _sourceText.value.trim()
        if (input.isEmpty()) {
            _textUiState.value = TranslationUiState.Error("لطفاً ابتدا متنی را برای ترجمه وارد کنید.")
            return
        }
        viewModelScope.launch {
            _textUiState.value = TranslationUiState.Loading
            try {
                val result = aiRepository.translateText(
                    text = input,
                    sourceLang = _textSourceLang.value,
                    targetLang = _textTargetLang.value,
                    style = _selectedStyle.value
                )
                val insertedId = historyRepository.saveEntry(
                    TranslationHistoryEntity(
                        type = TranslationType.TEXT.name,
                        sourceLangCode = result.detectedSourceLanguageCode,
                        targetLangCode = _textTargetLang.value.code,
                        sourceText = result.extractedSourceText,
                        translatedText = result.translatedText,
                        styleLabel = _selectedStyle.value.labelFa,
                        isPlaceholder = result.isPlaceholder
                    )
                )
                _textUiState.value = TranslationUiState.Success(result, insertedId)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Text translation timed out", e)
                _textUiState.value = TranslationUiState.Error(
                    "زمان پاسخ‌گویی به پایان رسید. لطفاً دوباره تلاش کنید."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Text translation failed", e)
                _textUiState.value = TranslationUiState.Error(
                    e.localizedMessage ?: "خطا در ترجمه متن. لطفاً دوباره تلاش کنید."
                )
            }
        }
    }

    // Photo actions
    fun selectPhotoSourceLang(lang: LanguageOption) {
        _photoSourceLang.value = lang
        if (_photoTargetLang.value.code == lang.code && lang.code != SupportedLanguages.AUTO.code) {
            _photoTargetLang.value = if (lang.code == "fa") SupportedLanguages.ENGLISH else SupportedLanguages.PERSIAN
        }
    }

    fun selectPhotoTargetLang(lang: LanguageOption) {
        _photoTargetLang.value = lang
        if (_photoSourceLang.value.code == lang.code) {
            _photoSourceLang.value = SupportedLanguages.AUTO
        }
    }

    fun swapPhotoLanguages() {
        val currentSource = _photoSourceLang.value
        val currentTarget = _photoTargetLang.value
        if (currentSource.code == SupportedLanguages.AUTO.code) {
            _photoSourceLang.value = currentTarget
            _photoTargetLang.value = if (currentTarget.code == "fa") SupportedLanguages.ENGLISH else SupportedLanguages.PERSIAN
        } else {
            _photoSourceLang.value = currentTarget
            _photoTargetLang.value = currentSource
        }
    }

    fun createCameraPhotoUri(): Uri {
        val app = getApplication<Application>()
        val photoDir = File(app.cacheDir, "photos").apply { mkdirs() }
        val photoFile = File(photoDir, "capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            app,
            "${app.packageName}.fileprovider",
            photoFile
        )
    }

    fun setSelectedPhoto(uri: Uri?) {
        _selectedPhotoUri.value = uri
        _photoUiState.value = TranslationUiState.Idle
    }

    fun updatePhotoContextHint(hint: String) {
        _photoContextHint.value = hint
    }

    fun translatePhoto() {
        val uri = _selectedPhotoUri.value
        if (uri == null) {
            _photoUiState.value = TranslationUiState.Error("لطفاً ابتدا یک عکس انتخاب کنید یا بگیرید.")
            return
        }
        viewModelScope.launch {
            _photoUiState.value = TranslationUiState.Loading
            try {
                val result = aiRepository.translateImage(
                    imageUri = uri,
                    contextHint = _photoContextHint.value,
                    sourceLang = _photoSourceLang.value,
                    targetLang = _photoTargetLang.value
                )
                val insertedId = historyRepository.saveEntry(
                    TranslationHistoryEntity(
                        type = TranslationType.PHOTO.name,
                        sourceLangCode = result.detectedSourceLanguageCode,
                        targetLangCode = _photoTargetLang.value.code,
                        sourceText = result.extractedSourceText,
                        translatedText = result.translatedText,
                        styleLabel = "تصویر",
                        isPlaceholder = result.isPlaceholder
                    )
                )
                _photoUiState.value = TranslationUiState.Success(result, insertedId)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Photo translation timed out", e)
                _photoUiState.value = TranslationUiState.Error(
                    "زمان تحلیل تصویر به پایان رسید. لطفاً دوباره تلاش کنید."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Photo translation failed", e)
                _photoUiState.value = TranslationUiState.Error(
                    e.localizedMessage ?: "خطا در تحلیل تصویر. لطفاً دوباره تلاش کنید."
                )
            }
        }
    }

    // History actions
    fun selectHistoryFilter(filter: HistoryFilter) {
        _historyFilter.value = filter
    }

    fun updateHistorySearch(query: String) {
        _historySearch.value = query
    }

    fun toggleFavorite(entry: TranslationHistoryEntity) {
        viewModelScope.launch {
            historyRepository.toggleFavorite(entry.id, entry.isFavorite)
        }
    }

    fun deleteHistoryEntry(id: Long) {
        viewModelScope.launch {
            historyRepository.deleteEntry(id)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            historyRepository.clearAll()
        }
    }

    fun openHistoryItemInTextTranslator(entry: TranslationHistoryEntity) {
        _sourceText.value = entry.sourceText
        _textSourceLang.value = SupportedLanguages.byCode(entry.sourceLangCode)
        _textTargetLang.value = SupportedLanguages.byCode(entry.targetLangCode)
        _textUiState.value = TranslationUiState.Success(
            result = TranslationResult(
                detectedSourceLanguageCode = entry.sourceLangCode,
                extractedSourceText = entry.sourceText,
                translatedText = entry.translatedText,
                notes = if (entry.isPlaceholder) {
                    "بازیابی‌شده از تاریخچه (حالت نمونه • نیازمند Firebase)"
                } else {
                    "بازیابی‌شده از تاریخچه"
                },
                isPlaceholder = entry.isPlaceholder
            ),
            savedHistoryId = entry.id
        )
        _selectedTab.value = AppTab.TEXT
    }
}
