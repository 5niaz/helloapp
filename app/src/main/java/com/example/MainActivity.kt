package com.example

import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.ai.configureAppCheck
import com.example.model.LanguageOption
import com.example.ui.AppTab
import com.example.ui.TranslatorViewModel
import com.example.ui.components.TarjomanHeader
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.PhotoTranslateScreen
import com.example.ui.screens.TextTranslateScreen
import com.example.ui.theme.TarjomanTheme
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            TarjomanTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    TarjomanApp()
                }
            }
        }
    }
}

@Composable
fun TarjomanApp(
    viewModel: TranslatorViewModel = viewModel()
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()

    // Text screen states
    val textSourceLang by viewModel.textSourceLang.collectAsStateWithLifecycle()
    val textTargetLang by viewModel.textTargetLang.collectAsStateWithLifecycle()
    val sourceText by viewModel.sourceText.collectAsStateWithLifecycle()
    val selectedStyle by viewModel.selectedStyle.collectAsStateWithLifecycle()
    val textUiState by viewModel.textUiState.collectAsStateWithLifecycle()

    // Photo screen states
    val photoSourceLang by viewModel.photoSourceLang.collectAsStateWithLifecycle()
    val photoTargetLang by viewModel.photoTargetLang.collectAsStateWithLifecycle()
    val selectedPhotoUri by viewModel.selectedPhotoUri.collectAsStateWithLifecycle()
    val photoContextHint by viewModel.photoContextHint.collectAsStateWithLifecycle()
    val photoUiState by viewModel.photoUiState.collectAsStateWithLifecycle()

    // History screen states
    val historyItems by viewModel.filteredHistory.collectAsStateWithLifecycle()
    val historyFilter by viewModel.historyFilter.collectAsStateWithLifecycle()
    val historySearch by viewModel.historySearch.collectAsStateWithLifecycle()

    // On-device Text-to-Speech
    var ttsReady by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }
    var ttsInstance by remember { mutableStateOf<TextToSpeech?>(null) }

    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context.applicationContext) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
        }.apply {
            setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    isSpeaking = true
                }

                override fun onDone(utteranceId: String?) {
                    isSpeaking = false
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    isSpeaking = false
                }
            })
        }
        ttsInstance = engine
        onDispose {
            engine.stop()
            engine.shutdown()
            ttsInstance = null
        }
    }

    val copiedMessage = stringResource(R.string.copied_snackbar)
    val ttsUnavailableMessage = stringResource(R.string.tts_unavailable)

    val handleCopy: (String) -> Unit = { text ->
        clipboard.setText(AnnotatedString(text))
        coroutineScope.launch {
            snackbarHostState.showSnackbar(copiedMessage)
        }
    }

    val handleShare: (String) -> Unit = { text ->
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(shareIntent, null))
    }

    val handleToggleSpeak: (String, LanguageOption) -> Unit = { text, lang ->
        val tts = ttsInstance
        if (tts == null || !ttsReady) {
            coroutineScope.launch { snackbarHostState.showSnackbar(ttsUnavailableMessage) }
        } else if (isSpeaking) {
            tts.stop()
            isSpeaking = false
        } else {
            val locale = Locale.forLanguageTag(lang.localeTag)
            val availability = tts.setLanguage(locale)
            if (availability == TextToSpeech.LANG_MISSING_DATA ||
                availability == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                coroutineScope.launch { snackbarHostState.showSnackbar(ttsUnavailableMessage) }
            } else {
                tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tarjoman_tts")
            }
        }
    }

    // Return to Text tab on back press when viewing secondary tabs
    BackHandler(enabled = selectedTab != AppTab.TEXT) {
        viewModel.selectTab(AppTab.TEXT)
    }

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.surfaceContainerLow
        )
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
    ) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        tonalElevation = 3.dp
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = null
                                    )
                                },
                                label = { Text(tabLabel(tab)) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = null
                                    )
                                },
                                label = { Text(tabLabel(tab)) },
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    TarjomanHeader(isLiveAiEnabled = viewModel.isLiveAiEnabled)

                    Box(modifier = Modifier.weight(1f)) {
                        when (selectedTab) {
                            AppTab.TEXT -> TextTranslateScreen(
                                sourceLang = textSourceLang,
                                targetLang = textTargetLang,
                                sourceText = sourceText,
                                selectedStyle = selectedStyle,
                                uiState = textUiState,
                                isSpeaking = isSpeaking,
                                onSelectSourceLang = viewModel::selectTextSourceLang,
                                onSelectTargetLang = viewModel::selectTextTargetLang,
                                onSwapLanguages = viewModel::swapTextLanguages,
                                onSourceTextChange = viewModel::updateSourceText,
                                onSelectStyle = viewModel::selectStyle,
                                onApplySample = viewModel::applySamplePhrase,
                                onTranslate = viewModel::translateText,
                                onCopyResult = handleCopy,
                                onShareResult = handleShare,
                                onToggleSpeak = handleToggleSpeak
                            )

                            AppTab.PHOTO -> PhotoTranslateScreen(
                                sourceLang = photoSourceLang,
                                targetLang = photoTargetLang,
                                selectedPhotoUri = selectedPhotoUri,
                                contextHint = photoContextHint,
                                uiState = photoUiState,
                                isSpeaking = isSpeaking,
                                onSelectSourceLang = viewModel::selectPhotoSourceLang,
                                onSelectTargetLang = viewModel::selectPhotoTargetLang,
                                onSwapLanguages = viewModel::swapPhotoLanguages,
                                onCreateCameraUri = viewModel::createCameraPhotoUri,
                                onPhotoSelected = viewModel::setSelectedPhoto,
                                onContextHintChange = viewModel::updatePhotoContextHint,
                                onTranslatePhoto = viewModel::translatePhoto,
                                onCopyResult = handleCopy,
                                onShareResult = handleShare,
                                onToggleSpeak = handleToggleSpeak
                            )

                            AppTab.HISTORY -> HistoryScreen(
                                items = historyItems,
                                selectedFilter = historyFilter,
                                searchQuery = historySearch,
                                onSelectFilter = viewModel::selectHistoryFilter,
                                onSearchQueryChange = viewModel::updateHistorySearch,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onCopy = handleCopy,
                                onDeleteItem = viewModel::deleteHistoryEntry,
                                onClearAll = viewModel::clearHistory,
                                onOpenItem = viewModel::openHistoryItemInTextTranslator
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun tabLabel(tab: AppTab): String = when (tab) {
    AppTab.TEXT -> stringResource(R.string.nav_text)
    AppTab.PHOTO -> stringResource(R.string.nav_photo)
    AppTab.HISTORY -> stringResource(R.string.nav_history)
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.TEXT -> if (selected) Icons.Rounded.Translate else Icons.Outlined.Translate
    AppTab.PHOTO -> if (selected) Icons.Rounded.PhotoCamera else Icons.Outlined.PhotoCamera
    AppTab.HISTORY -> if (selected) Icons.Rounded.History else Icons.Outlined.History
}
