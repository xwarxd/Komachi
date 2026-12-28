package mihon.feature.translation.ui

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hippo.unifile.UniFile
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import eu.kanade.tachiyomi.util.system.copyToClipboard
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.core.translator.BubbleChanges
import mihon.core.translator.TranslationEngine
import mihon.core.translator.TranslationPage
import mihon.core.translator.TranslationProject
import mihon.core.translator.TranslatorException
import mihon.feature.translation.ChapterTranslations
import mihon.feature.translation.TranslationManager
import mihon.feature.translation.TranslationSettings
import mihon.feature.translation.TranslationSettingsStore
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@AssistedInject
class TranslationProjectViewModel(
    @Assisted private val work: String,
    private val context: Context,
    private val manager: TranslationManager,
    private val engine: TranslationEngine,
    private val settingsStore: TranslationSettingsStore,
    private val chapterTranslations: ChapterTranslations,
) : ViewModel() {

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(work: String): TranslationProjectViewModel
    }

    private val _state = MutableStateFlow(State())
    val state = _state.asStateFlow()

    val settings = settingsStore.state
    val job = manager.job

    private val _filesToShare = Channel<List<File>>(Channel.CONFLATED)
    val filesToShare = _filesToShare.receiveAsFlow()

    /** The chapter this was made from, if it was. */
    val chapter = chapterTranslations.translations
        .map { all -> all.values.find { it.work == work } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), null)

    init {
        viewModelScope.launch {
            manager.projectUpdates.filter { it.work == work }.collect(::show)
        }
        viewModelScope.launch {
            try {
                chapterTranslations.load()
                val usesGemini = settingsStore.load().settings.usesGemini
                val project = manager.openProject(work)
                show(project)
                if (project.translated == 0) {
                    _state.update { it.copy(tab = if (usesGemini) Tab.TRANSLATE else Tab.SHEETS) }
                }
            } catch (e: TranslatorException) {
                _state.update { it.copy(error = e.message) }
            }
            letterOnStyleChanges()
        }
    }

    /** Letters the page on screen again after a change to the style, and leaves the others for when they're needed. */
    private suspend fun letterOnStyleChanges() {
        settingsStore.state.filterNotNull()
            .map { it.styleVersion }
            .distinctUntilChanged()
            .drop(1)
            .collectLatest {
                if (_state.value.project?.pages.orEmpty().none { it.rendered != null }) return@collectLatest
                _state.update { it.copy(isStyleOutdated = true) }
                delay(600.milliseconds)
                manager.job.first { it == null }
                val page = _state.value.page
                if (page?.rendered != null) manager.letterPages(work, listOf(page.id))
            }
    }

    private fun show(project: TranslationProject) {
        _state.update { state ->
            state.copy(
                project = project,
                pageIndex = state.pageIndex.coerceIn(0, maxOf(0, project.pages.lastIndex)),
                selectedBubble = state.selectedBubble?.takeIf { it in project.bubbles },
                sheetParts = state.sheetParts.takeIf { parts -> project.sheetParts.any { it.parts == parts } } ?: 1,
            )
        }
    }

    fun openTab(tab: Tab) = _state.update { it.copy(tab = tab) }

    fun openPage(index: Int) = _state.update { it.copy(pageIndex = index, selectedBubble = null) }

    /** Opens the bubble's page and its editor. */
    fun openBubble(id: String) = _state.update { state ->
        val pageId = state.project?.bubbles?.get(id)?.pageId ?: return@update state
        val pageIndex = state.project.pages.indexOfFirst { it.id == pageId }
        state.copy(tab = Tab.PAGES, pageIndex = maxOf(0, pageIndex), selectedBubble = id)
    }

    fun closeBubble() = _state.update { it.copy(selectedBubble = null) }

    fun changeBubble(id: String, changes: BubbleChanges) = launch { manager.changeBubble(work, id, changes) }

    fun deleteBubble(id: String) = launch { manager.deleteBubble(work, id) }

    /** Adds a bubble in a box given in page pixels, and opens it unless it only erases. */
    fun addBubble(box: List<Float>, eraseOnly: Boolean, onAdded: () -> Unit) = launch {
        val id = manager.addBubble(work, state.value.pageIndex, box, eraseOnly) ?: return@launch
        if (!eraseOnly) {
            onAdded()
            openBubble(id)
        }
    }

    fun letterAllPages() = launch {
        if (manager.letterAllPages(work)) _state.update { it.copy(isStyleOutdated = false) }
    }

    fun setShownInReader(isShown: Boolean) = launch {
        chapter.value?.let { chapterTranslations.setShown(it.chapter, isShown) }
    }

    fun rebuildSheets() = launch { val _ = manager.rebuildSheets(work) }

    fun setSheetParts(parts: Int) = _state.update { it.copy(sheetParts = parts) }

    fun saveSheets() = launch { manager.saveSheets(work, state.value.sheetParts) }

    /** Shares the sheets, with the prompt on the clipboard since many chat apps drop text shared with images. */
    fun shareSheets() = launch {
        val opened = state.value.project ?: return@launch
        val project = if (opened.sheetsStale) manager.rebuildSheets(work) ?: return@launch else opened
        if (project.sheets.isEmpty()) {
            context.toast(MR.strings.translation_no_bubbles)
            return@launch
        }
        val copies = withContext(Dispatchers.IO) {
            val directory = File(context.cacheDir, "translator_share")
            directory.deleteRecursively()
            project.sheets.map { File(it.file).copyTo(File(directory, File(it.file).name)) }
        }
        copyPrompt()
        _filesToShare.send(copies)
    }

    fun copyPrompt() = launch {
        try {
            settingsStore.saveChanges()
            context.copyToClipboard("Prompt", engine.getPrompt())
            context.toast(MR.strings.translation_prompt_copied)
        } catch (e: TranslatorException) {
            context.toast(e.message)
        }
    }

    fun setMode(mode: String) = settingsStore.update { it.with(TranslationSettings.MODE, mode) }

    fun setReply(text: String) = _state.update { it.copy(reply = text, replyReport = null) }

    fun checkReply(apply: Boolean) = launch {
        val report = manager.importReply(work, state.value.reply, apply)
        if (report != null) _state.update { it.copy(replyReport = report) }
    }

    /** Applies an AI chat's reply that was saved as a file. */
    fun importReply(uri: Uri) = launch {
        val text = try {
            withContext(Dispatchers.IO) { readReply(uri) }
        } catch (e: IOException) {
            logcat(LogPriority.ERROR, e) { "Couldn't read a reply" }
            null
        }
        if (text.isNullOrBlank()) {
            context.toast(MR.strings.translation_reply_not_text)
            return@launch
        }
        setReply(text)
        checkReply(apply = true)
    }

    private fun readReply(uri: Uri): String? {
        val file = UniFile.fromUri(context, uri) ?: return null
        if (file.length() > MAX_REPLY_BYTES) return null
        val bytes = file.openInputStream().use { it.readBytes() }
        // Only a file that isn't text has zeros
        if (0.toByte() in bytes) return null
        return bytes.decodeToString().removePrefix("\uFEFF")
    }

    /** Applies an AI chat's reply that was put on dpaste.com. */
    fun importReplyFrom(link: String) = launch {
        val text = manager.fetchReply(link.trim()) ?: return@launch
        setReply(text)
        checkReply(apply = true)
    }

    fun translateWithGemini() = launch { manager.translateWithGemini(work) }

    fun clearTranslations() = launch { manager.clearTranslations(work) }

    fun export(imageFormat: String, container: String, parts: Int) = launch {
        settingsStore.update {
            it.with(TranslationSettings.EXPORT_IMAGE_FORMAT, imageFormat)
                .with(TranslationSettings.EXPORT_CONTAINER, container)
        }
        val succeeded = manager.export(work, imageFormat, container, parts, letterFirst = state.value.isStyleOutdated)
        if (succeeded) _state.update { it.copy(isStyleOutdated = false) }
    }

    private fun launch(block: suspend CoroutineScope.() -> Unit) {
        viewModelScope.launch(block = block)
    }

    enum class Tab { PAGES, SHEETS, TRANSLATE }

    @Immutable
    data class State(
        /** Null until opened. */
        val project: TranslationProject? = null,
        val error: String? = null,
        val tab: Tab = Tab.PAGES,
        val pageIndex: Int = 0,
        /** The bubble whose editor is open. */
        val selectedBubble: String? = null,
        /** Whether pages were lettered before the style last changed. */
        val isStyleOutdated: Boolean = false,
        /** How many archives to split the sheets into. */
        val sheetParts: Int = 1,
        val reply: String = "",
        /** What was found in the reply, once checked. */
        val replyReport: String? = null,
    ) {
        val page: TranslationPage? get() = project?.pages?.getOrNull(pageIndex)
    }
}

private const val MAX_REPLY_BYTES = 20L * 1024 * 1024
