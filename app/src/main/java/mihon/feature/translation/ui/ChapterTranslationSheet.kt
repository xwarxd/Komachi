package mihon.feature.translation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.more.settings.widget.SwitchPreferenceWidget
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import mihon.core.translator.TranslatorException
import mihon.feature.translation.ChapterKey
import mihon.feature.translation.ChapterTranslation
import mihon.feature.translation.ChapterTranslations
import mihon.feature.translation.TranslationActivity
import mihon.feature.translation.TranslationManager
import mihon.feature.translation.TranslationSettings
import mihon.feature.translation.TranslationSettingsStore
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Delete
import mihon.icons.materialsymbols.rounded.Edit
import mihon.icons.materialsymbols.rounded.Settings
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.HeadingItem
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class ChapterTranslationViewModel(
    private val manager: TranslationManager,
    private val chapterTranslations: ChapterTranslations,
    private val settingsStore: TranslationSettingsStore,
) : ViewModel() {

    val translations = chapterTranslations.translations
    val settings = settingsStore.state
    val job = manager.job
    val queue = manager.queue

    private val _error = MutableStateFlow<String?>(null)

    /** Why the translator can't be used. */
    val error = _error.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                settingsStore.load()
                chapterTranslations.load()
            } catch (e: TranslatorException) {
                _error.value = e.message
            }
        }
    }

    fun updateSettings(transform: (TranslationSettings) -> TranslationSettings) =
        settingsStore.update(transform = transform)

    fun translate(manga: Manga, chapter: Chapter) = manager.translateChapters(manga, listOf(chapter))

    fun cancel() = manager.cancel()

    fun setShown(chapter: ChapterKey, isShown: Boolean) {
        viewModelScope.launch { chapterTranslations.setShown(chapter, isShown) }
    }

    fun delete(translation: ChapterTranslation) {
        viewModelScope.launch { manager.deleteProject(translation.work) }
    }
}

/** Translates the chapter being read, or switches between its translated and original pages. */
@Composable
fun ChapterTranslationSheet(
    manga: Manga,
    chapter: Chapter,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    val viewModel = metroViewModel<ChapterTranslationViewModel>()
    val key = remember(manga, chapter) { ChapterKey(manga, chapter) }
    val translations by viewModel.translations.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val job by viewModel.job.collectAsStateWithLifecycle()
    val queue by viewModel.queue.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()

    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(vertical = MaterialTheme.padding.small),
        ) {
            HeadingItem(MR.strings.translation_chapter)

            val translatorSettings = settings
            val translation = translations[key]
            val isWorkingOnThis = job?.chapter == key || key in queue
            when {
                error != null -> Text(
                    text = error.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = MaterialTheme.padding.large),
                )
                translatorSettings == null -> LoadingScreen(Modifier.padding(MaterialTheme.padding.large))
                isWorkingOnThis -> {
                    if (key in queue) {
                        Text(
                            text = stringResource(MR.strings.translation_waiting),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = MaterialTheme.padding.large),
                        )
                    }
                    JobProgress(job = job, onCancel = viewModel::cancel)
                }
                else -> {
                    if (translation != null) {
                        TranslatedChapter(
                            translation = translation,
                            onSetShown = { viewModel.setShown(key, it) },
                            onEdit = {
                                context.startActivity(TranslationActivity.newIntent(context, translation.work))
                            },
                            onDelete = { viewModel.delete(translation) },
                        )
                    }
                    if (translation == null || translation.letteredAt == 0L) {
                        TranslateChapter(
                            settings = translatorSettings,
                            isPrepared = translation != null,
                            onUpdateSettings = viewModel::updateSettings,
                            onOpenSettings = { context.startActivity(TranslationActivity.newSettingsIntent(context)) },
                            onTranslate = { viewModel.translate(manga, chapter) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TranslatedChapter(
    translation: ChapterTranslation,
    onSetShown: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var isConfirmingDelete by rememberSaveable { mutableStateOf(false) }
    if (translation.letteredAt > 0) {
        SwitchPreferenceWidget(
            title = stringResource(MR.strings.translation_show_translated),
            subtitle = stringResource(MR.strings.translation_show_translated_summary),
            checked = translation.isShown,
            onCheckedChanged = onSetShown,
        )
    }
    TextPreferenceWidget(
        title = stringResource(MR.strings.translation_edit),
        subtitle = stringResource(MR.strings.translation_edit_summary),
        icon = MaterialSymbols.Rounded.Edit,
        onPreferenceClick = onEdit,
    )
    TextPreferenceWidget(
        title = stringResource(MR.strings.translation_delete_title),
        icon = MaterialSymbols.Rounded.Delete,
        onPreferenceClick = { isConfirmingDelete = true },
    )
    if (isConfirmingDelete) {
        ConfirmDialog(
            title = stringResource(MR.strings.translation_delete_title),
            text = stringResource(MR.strings.translation_delete_chapter_summary),
            confirmLabel = stringResource(MR.strings.action_delete),
            onConfirm = onDelete,
            onDismissRequest = { isConfirmingDelete = false },
        )
    }
}

@Composable
private fun TranslateChapter(
    settings: TranslationSettingsStore.State,
    isPrepared: Boolean,
    onUpdateSettings: ((TranslationSettings) -> TranslationSettings) -> Unit,
    onOpenSettings: () -> Unit,
    onTranslate: () -> Unit,
) {
    val usesGemini = settings.settings.usesGemini
    Column(
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
        modifier = Modifier.padding(horizontal = MaterialTheme.padding.large),
    ) {
        ModeChips(
            usesGemini = usesGemini,
            onSelect = { mode -> onUpdateSettings { it.with(TranslationSettings.MODE, mode) } },
        )
        Text(
            text = stringResource(
                if (usesGemini) {
                    MR.strings.translation_chapter_gemini_help
                } else {
                    MR.strings.translation_chapter_chat_help
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    ChoiceItem(
        title = stringResource(MR.strings.translation_to),
        value = settings.settings.targetLanguage,
        entries = settings.options.languages.filter { it != "Auto-detect" }.associateWith { it },
        onValueChange = { choice -> onUpdateSettings { it.with(TranslationSettings.TARGET_LANGUAGE, choice) } },
    )
    TextPreferenceWidget(
        title = stringResource(MR.strings.translation_settings),
        icon = MaterialSymbols.Rounded.Settings,
        onPreferenceClick = onOpenSettings,
    )
    val needsKey = usesGemini && !settings.hasApiKey
    // Once prepared for a chat, the rest is done where the translation is edited
    if (!needsKey && (usesGemini || !isPrepared)) {
        Button(
            onClick = onTranslate,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MaterialTheme.padding.large),
        ) {
            Text(
                text = stringResource(
                    if (usesGemini) MR.strings.translation_translate_chapter else MR.strings.translation_find_bubbles,
                ),
            )
        }
    }
    if (needsKey) {
        OutlinedButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MaterialTheme.padding.large),
        ) {
            Text(text = stringResource(MR.strings.translation_add_key))
        }
    }
}
