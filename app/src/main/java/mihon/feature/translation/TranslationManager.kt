package mihon.feature.translation

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import com.hippo.unifile.UniFile
import dev.icerock.moko.resources.StringResource
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.core.metro.AppCoroutineScope
import mihon.core.translator.BubbleChanges
import mihon.core.translator.RenderReport
import mihon.core.translator.StoredProject
import mihon.core.translator.TranslationEngine
import mihon.core.translator.TranslationProject
import mihon.core.translator.TranslatorException
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.ImageUtil
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.storage.service.StorageManager
import tachiyomi.i18n.MR
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

@Immutable
data class TranslationJob(
    val title: String,
    /** Short work started from an open screen, which needs neither a notification nor a log heading. */
    val isQuiet: Boolean = false,
    val chapter: ChapterKey? = null,
    val message: String = "",
    val current: Int = 0,
    val total: Int = 0,
) {
    /** Between 0 and 1, or null while there's no telling. */
    val progress: Float? get() = if (total > 0) (current.toFloat() / total).coerceIn(0f, 1f) else null
}

data class TranslationMessage(
    val text: String,
    val kind: Kind,
    /** The project this is about, for a notification to open. */
    val work: String? = null,
    /** What the message offers to share. */
    val files: List<File> = emptyList(),
) {
    enum class Kind { SUCCESS, WARNING, ERROR }
}

/**
 * Runs everything that changes a translation. The engine does one thing at a time, so edits and chapters wait for their
 * turn, and longer work from a screen is refused meanwhile. Work keeps going when the screen that started it is left.
 */
@Inject
@SingleIn(AppScope::class)
class TranslationManager(
    private val context: Context,
    @AppCoroutineScope private val appScope: CoroutineScope,
    private val engine: TranslationEngine,
    private val settingsStore: TranslationSettingsStore,
    private val chapterTranslations: ChapterTranslations,
    private val chapterPageFetcher: ChapterPageFetcher,
    private val storageManager: StorageManager,
) {

    private class ChapterRequest(val key: ChapterKey, val manga: Manga, val chapter: Chapter)

    private val _job = MutableStateFlow<TranslationJob?>(null)
    val job = _job.asStateFlow()

    private val _queue = MutableStateFlow<Set<ChapterKey>>(emptySet())

    /** Chapters waiting to be translated. */
    val queue = _queue.asStateFlow()

    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log = _log.asStateFlow()

    private val _messages = MutableSharedFlow<TranslationMessage>(extraBufferCapacity = 16)

    /** What came of the work. Shown as notifications while nothing collects this. */
    val messages = _messages.asSharedFlow()

    private val _projectUpdates = MutableSharedFlow<TranslationProject>(extraBufferCapacity = 16)

    /** Every project as it is after a change to it. */
    val projectUpdates = _projectUpdates.asSharedFlow()

    private val _projects = MutableStateFlow<List<StoredProject>?>(null)

    /** Null until [refreshProjects] has finished once. */
    val projects = _projects.asStateFlow()

    val isSupported: Boolean get() = engine.isSupported

    val isWorking: Boolean get() = _job.value?.isQuiet == false || _queue.value.isNotEmpty()

    private val jobMutex = Mutex()
    private val chapterRequests = Channel<ChapterRequest>(Channel.UNLIMITED)

    @Volatile
    private var runningWork: Deferred<*>? = null

    /** Whether the engine's own progress is what the job shows. */
    @Volatile
    private var isEngineWorking = true

    init {
        appScope.launch {
            for (request in chapterRequests) translateNext(request)
        }
    }

    suspend fun refreshProjects() {
        _projects.value = engine.getProjects()
    }

    suspend fun openProject(work: String): TranslationProject = engine.openProject(work)

    fun cancel() {
        _queue.value = emptySet()
        runningWork?.cancel()
        engine.cancel()
    }

    /** Queues chapters to be translated, or only prepared for it if translating is left to an AI chat. */
    fun translateChapters(manga: Manga, chapters: List<Chapter>) {
        chapters.forEach { chapter ->
            val key = ChapterKey(manga, chapter)
            if (key in _queue.value || _job.value?.chapter == key) return@forEach
            _queue.update { it + key }
            val _ = chapterRequests.trySend(ChapterRequest(key, manga, chapter))
        }
        TranslationWorker.start(context)
    }

    private suspend fun translateNext(request: ChapterRequest) {
        jobMutex.lock()
        try {
            if (request.key !in _queue.value) return
            val title = "${request.manga.title} - ${request.chapter.name}"
            perform(TranslationJob(title, chapter = request.key)) {
                _queue.update { it - request.key }
                translateChapter(request, title)
            }
        } finally {
            // Also when the job was cancelled before it got to do this
            _queue.update { it - request.key }
            jobMutex.unlock()
        }
    }

    private suspend fun translateChapter(request: ChapterRequest, title: String) {
        val project = chapterTranslations.get(request.key)
            ?.let { engine.openProject(it.work) }
            ?: createChapterProject(request, title)
        val settings = settingsStore.load()
        when {
            project.bubbles.isEmpty() -> {
                show(MR.strings.translation_no_bubbles, TranslationMessage.Kind.WARNING, project.work)
            }
            project.translated > 0 -> {
                show(MR.strings.translation_already_done, TranslationMessage.Kind.SUCCESS, project.work)
            }
            !settings.settings.usesGemini -> {
                show(MR.strings.translation_ready_for_chat, TranslationMessage.Kind.SUCCESS, project.work)
            }
            !settings.hasApiKey -> {
                show(MR.strings.translation_ready_needs_key, TranslationMessage.Kind.WARNING, project.work)
            }
            else -> translateWithEngine(project.work)
        }
    }

    private suspend fun createChapterProject(request: ChapterRequest, title: String): TranslationProject {
        val pagesDir = File(context.cacheDir, "translator_pages")
        try {
            isEngineWorking = false
            withContext(Dispatchers.IO) { pagesDir.deleteRecursively() }
            val pages = chapterPageFetcher.fetch(request.manga, request.chapter, pagesDir) { fetched, total ->
                val message = context.stringResource(MR.strings.translation_loading_pages)
                _job.update { it?.copy(message = message, current = fetched, total = total) }
            }
            isEngineWorking = true
            // Once made, a project without its chapter would be lost to the reader
            return withContext(NonCancellable) {
                engine.detect(pages, title).also { chapterTranslations.link(request.key, it) }
            }
                .also { publish(it) }
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { pagesDir.deleteRecursively() }
        }
    }

    /** Makes a project from picked images or archives. */
    suspend fun createProject(uris: List<Uri>): TranslationProject? = runJob(MR.strings.translation_job_detect) {
        val inputDir = File(context.cacheDir, "translator_pages")
        try {
            val (name, inputs) = withContext(Dispatchers.IO) { copyInputs(uris, inputDir) }
            if (inputs.isEmpty()) {
                throw TranslatorException(context.stringResource(MR.strings.translation_error_no_images))
            }
            if (inputs.size < uris.size) {
                val skipped = uris.size - inputs.size
                show(MR.strings.translation_skipped_files, TranslationMessage.Kind.WARNING, args = arrayOf(skipped))
            }
            val project = engine.detect(inputs, name)
            publish(project)
            show(
                MR.strings.translation_found_bubbles,
                TranslationMessage.Kind.SUCCESS,
                project.work,
                args = arrayOf(project.bubbles.size, project.pages.size),
            )
            project
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { inputDir.deleteRecursively() }
        }
    }

    private fun copyInputs(uris: List<Uri>, inputDir: File): Pair<String, List<File>> {
        inputDir.deleteRecursively()
        inputDir.mkdirs()
        var archiveName: String? = null
        val inputs = uris.mapIndexedNotNull { index, uri ->
            val picked = UniFile.fromUri(context, uri) ?: return@mapIndexedNotNull null
            val fileName = picked.name ?: index.toString()
            val name = fileName.substringBeforeLast('.').replace('/', '_')
            val extension = fileName.substringAfterLast('.', "").lowercase()
            when {
                extension in ARCHIVE_EXTENSIONS -> {
                    if (archiveName == null) archiveName = name
                    uniqueFile(inputDir, name, extension).also { file ->
                        picked.openInputStream().use { input -> file.outputStream().use { input.copyTo(it) } }
                    }
                }
                ImageUtil.findImageType { picked.openInputStream() } != null -> {
                    val isTaken = inputDir.list().orEmpty().any { it.substringBeforeLast('.') == name }
                    writeTranslatorImage(
                        openStream = { picked.openInputStream() },
                        outputDir = inputDir,
                        name = if (isTaken) "$name ($index)" else name,
                    )
                }
                else -> null
            }
        }
        return (archiveName ?: context.stringResource(MR.strings.translation_default_name)) to inputs
    }

    suspend fun deleteProject(work: String) {
        runJob(MR.strings.translation_job_delete, isQuiet = true) {
            engine.deleteProject(work)
            chapterTranslations.remove(work)
            refreshProjects()
        }
    }

    /** Letters the pages with these ids. */
    suspend fun letterPages(work: String, pageIds: List<String>) {
        runJob(MR.strings.translation_job_letter, isQuiet = true) {
            val _ = letter(work, pageIds)
        }
    }

    /** Letters every page, returning whether it worked. */
    suspend fun letterAllPages(work: String): Boolean = runJob(MR.strings.translation_job_letter) {
        val report = letter(work, pageIds = null)
        if (report != null && report.errors.isEmpty()) {
            val tight = report.overflow
            if (tight.isEmpty()) {
                show(
                    MR.strings.translation_lettered,
                    TranslationMessage.Kind.SUCCESS,
                    work,
                    args = arrayOf(report.bubbles, report.pagesWritten),
                )
            } else {
                show(
                    MR.strings.translation_lettered_tight,
                    TranslationMessage.Kind.WARNING,
                    work,
                    args = arrayOf(report.bubbles, report.pagesWritten, tight.take(6).joinToString()),
                )
            }
        }
        true
    } == true

    private suspend fun letter(work: String, pageIds: List<String>?): RenderReport? {
        val result = engine.render(work, pageIds)
        publish(result.project)
        result.report?.let(::showErrors)
        return result.report
    }

    private fun showErrors(report: RenderReport) {
        val error = report.errors.firstOrNull() ?: return
        show(MR.strings.translation_error_lettering, TranslationMessage.Kind.ERROR, args = arrayOf(error))
    }

    /** Changes a bubble and letters its page again. */
    suspend fun changeBubble(work: String, id: String, changes: BubbleChanges) {
        runJob(MR.strings.translation_job_letter, isQuiet = true) {
            val project = engine.setBubble(work, id, changes)
            publish(project)
            val bubble = project.bubbles[id]
            if (bubble != null) {
                val _ = letter(work, listOf(bubble.pageId))
            }
        }
    }

    /** Adds a bubble in a box given in page pixels, returning its id. */
    suspend fun addBubble(work: String, pageIndex: Int, box: List<Float>, eraseOnly: Boolean): String? =
        runJob(MR.strings.translation_job_add_bubble, isQuiet = true) {
            val added = engine.addBubble(work, pageIndex, box, eraseOnly)
            publish(added.project)
            if (eraseOnly) {
                show(MR.strings.translation_area_erased, TranslationMessage.Kind.SUCCESS, args = arrayOf(added.id))
            }
            added.id
        }

    suspend fun deleteBubble(work: String, id: String) {
        runJob(MR.strings.translation_job_delete_bubble, isQuiet = true) {
            publish(engine.deleteBubble(work, id))
            show(MR.strings.translation_bubble_deleted, TranslationMessage.Kind.SUCCESS, args = arrayOf(id))
        }
    }

    suspend fun clearTranslations(work: String) {
        runJob(MR.strings.translation_job_clear) {
            publish(engine.clearTranslations(work))
            show(MR.strings.translation_cleared, TranslationMessage.Kind.SUCCESS, work)
        }
    }

    suspend fun rebuildSheets(work: String): TranslationProject? = runJob(MR.strings.translation_job_sheets) {
        engine.rebuildSheets(work).also {
            publish(it)
            show(MR.strings.translation_sheets_updated, TranslationMessage.Kind.SUCCESS, work)
        }
    }

    /** Matches an AI chat's reply to the bubbles, returning what was found. With [apply], letters the pages too. */
    suspend fun importReply(work: String, text: String, apply: Boolean): String? {
        val title = if (apply) MR.strings.translation_job_apply else MR.strings.translation_job_check
        return runJob(title) {
            val result = engine.importReply(work, text, apply)
            result.project?.let { publish(it) }
            result.render?.let(::showErrors)
            when {
                !apply -> {}
                result.matched == 0 -> {
                    show(MR.strings.translation_reply_no_match, TranslationMessage.Kind.WARNING, work)
                }
                result.render?.errors.isNullOrEmpty() -> {
                    show(
                        MR.strings.translation_reply_applied,
                        TranslationMessage.Kind.SUCCESS,
                        work,
                        args = arrayOf(result.matched),
                    )
                }
            }
            result.summary
        }
    }

    suspend fun fetchReply(link: String): String? = runJob(MR.strings.translation_job_link) { engine.fetchLink(link) }

    suspend fun translateWithGemini(work: String) {
        runJob(MR.strings.translation_job_gemini) { translateWithEngine(work) }
    }

    private suspend fun translateWithEngine(work: String) {
        val result = engine.translateWithGemini(work)
        publish(result.project)
        val errors = result.render?.errors.orEmpty()
        when {
            errors.isNotEmpty() -> result.render?.let(::showErrors)
            result.missing > 0 -> show(
                MR.strings.translation_done_missing,
                TranslationMessage.Kind.WARNING,
                work,
                args = arrayOf(result.matched, result.missing),
            )
            else -> show(
                MR.strings.translation_done,
                TranslationMessage.Kind.SUCCESS,
                work,
                args = arrayOf(result.matched),
            )
        }
    }

    /** Saves the bubble sheets and the AI prompt as archives in the app's storage. */
    suspend fun saveSheets(work: String, parts: Int) {
        runJob(MR.strings.translation_job_save_sheets) {
            val result = engine.zipSheets(work, newExportDir(), parts)
            publish(result.project)
            showSaved(result.zips.map(::File), result.zips.map(::File), work)
        }
    }

    /** Saves all pages in the app's storage, returning whether it worked. */
    suspend fun export(
        work: String,
        imageFormat: String,
        container: String,
        parts: Int,
        letterFirst: Boolean,
    ): Boolean = runJob(MR.strings.translation_job_export) {
        val result = engine.export(work, newExportDir(), imageFormat, container, parts, letterFirst)
        val outputs = result.outputs.map(::File)
        // Archives are shared as they are, folders as the images in them
        val shareable = if (outputs.all { it.isFile }) outputs else result.files.map(::File)
        showSaved(outputs, shareable, work)
        if (letterFirst) publish(engine.openProject(work))
        true
    } == true

    private suspend fun newExportDir() = withContext(Dispatchers.IO) {
        File(context.cacheDir, "translator_export").also {
            it.deleteRecursively()
            it.mkdirs()
        }
    }

    private suspend fun showSaved(outputs: List<File>, shareable: List<File>, work: String) {
        val folder = withContext(Dispatchers.IO) {
            storageManager.getTranslationsDirectory()?.also { target ->
                outputs.forEach { copyToStorage(it, target) }
            }
        }
        val message = if (folder != null) {
            val path = folder.filePath ?: folder.name.orEmpty()
            context.stringResource(MR.strings.translation_saved, path)
        } else {
            context.stringResource(MR.strings.translation_saved_no_storage)
        }
        val kind = if (folder != null) TranslationMessage.Kind.SUCCESS else TranslationMessage.Kind.WARNING
        show(TranslationMessage(message, kind, work, shareable))
    }

    private fun copyToStorage(source: File, target: UniFile) {
        val name = generateSequence(1) { it + 1 }
            .map { if (it == 1) source.name else "${source.baseName} ($it)${source.dottedExtension}" }
            .first { target.findFile(it) == null }
        if (source.isDirectory) {
            val directory = target.createDirectory(name) ?: throw storageError()
            source.listFiles().orEmpty().forEach { copyToStorage(it, directory) }
        } else {
            val file = target.createFile(name) ?: throw storageError()
            source.inputStream().use { input -> file.openOutputStream().use { input.copyTo(it) } }
        }
    }

    private fun storageError() = TranslatorException(context.stringResource(MR.strings.translation_error_storage))

    /** Adds what the engine logged since it was last read. */
    fun readLog() {
        appendLog(engine.progress().log)
    }

    fun clearLog() {
        _log.value = emptyList()
    }

    private fun appendLog(lines: List<String>) {
        if (lines.isNotEmpty()) _log.update { (it + lines).takeLast(MAX_LOG_LINES) }
    }

    private suspend fun publish(project: TranslationProject) {
        chapterTranslations.update(project)
        _projectUpdates.emit(project)
    }

    /**
     * Runs [block], returning null if it was refused, failed or was cancelled. The user is told why. A quiet job waits
     * for its turn, so an edit isn't lost to the page before it still being lettered. Others are refused while
     * something else is running.
     */
    @IgnorableReturnValue
    private suspend fun <T : Any> runJob(
        title: StringResource,
        isQuiet: Boolean = false,
        block: suspend () -> T,
    ): T? {
        if (!isQuiet && !jobMutex.tryLock()) {
            show(MR.strings.translation_busy, TranslationMessage.Kind.WARNING)
            return null
        }
        return appScope.async {
            if (isQuiet) jobMutex.lock()
            try {
                perform(TranslationJob(context.stringResource(title), isQuiet), block)
            } finally {
                jobMutex.unlock()
            }
        }
            .await()
    }

    /** Runs [block] as the current job. Needs [jobMutex]. */
    @IgnorableReturnValue
    private suspend fun <T : Any> perform(job: TranslationJob, block: suspend () -> T): T? = supervisorScope {
        _job.value = job
        isEngineWorking = true
        if (!job.isQuiet) {
            appendLog(listOf("--- ${job.title} ---"))
            TranslationWorker.start(context)
        }
        val progress = launch {
            while (true) {
                delay(300.milliseconds)
                readProgress()
            }
        }
        val work = async {
            settingsStore.saveChanges()
            block()
        }
        runningWork = work
        try {
            work.await()
        } catch (e: CancellationException) {
            ensureActive()
            show(MR.strings.translation_cancelled, TranslationMessage.Kind.WARNING)
            null
        } catch (e: Exception) {
            if (e is TranslatorException && e.isCancelled) {
                show(MR.strings.translation_cancelled, TranslationMessage.Kind.WARNING)
            } else {
                logcat(LogPriority.ERROR, e) { "Translation job failed" }
                if (e !is TranslatorException) appendLog(listOf("ERROR: $e"))
                show(
                    TranslationMessage(
                        text = e.message ?: context.stringResource(MR.strings.unknown_error),
                        kind = TranslationMessage.Kind.ERROR,
                    ),
                )
            }
            null
        } finally {
            progress.cancel()
            readLog()
            runningWork = null
            _job.value = null
        }
    }

    private fun readProgress() {
        val progress = engine.progress()
        appendLog(progress.log)
        if (!isEngineWorking) return
        _job.update {
            it?.copy(message = progress.message, current = progress.current, total = progress.total)
        }
    }

    private fun show(
        text: StringResource,
        kind: TranslationMessage.Kind,
        work: String? = null,
        args: Array<Any> = emptyArray(),
    ) {
        show(TranslationMessage(context.stringResource(text, *args), kind, work))
    }

    private fun show(message: TranslationMessage) {
        if (_messages.subscriptionCount.value == 0) {
            TranslationNotifier.showResult(context, message, _job.value?.title)
        } else {
            val _ = _messages.tryEmit(message)
        }
    }

    private fun uniqueFile(directory: File, name: String, extension: String): File =
        generateSequence(1) { it + 1 }
            .map { File(directory, if (it == 1) "$name.$extension" else "$name ($it).$extension") }
            .first { !it.exists() }
}

// A folder's name may have a dot in it too
private val File.dottedExtension: String get() = if (isDirectory || extension.isEmpty()) "" else ".$extension"
private val File.baseName: String get() = name.removeSuffix(dottedExtension)

private val ARCHIVE_EXTENSIONS = setOf("zip", "cbz")
private const val MAX_LOG_LINES = 3000
