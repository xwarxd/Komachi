package mihon.feature.translation

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import logcat.LogPriority
import mihon.core.translator.TranslationEngine
import mihon.core.translator.TranslationProject
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import java.io.File
import java.io.IOException

/** Identifies a chapter by what stays the same when the library is restored from a backup, unlike its id. */
@Serializable
data class ChapterKey(
    val sourceId: Long,
    val mangaUrl: String,
    val chapterUrl: String,
) {
    constructor(manga: Manga, chapter: Chapter) : this(manga.source, manga.url, chapter.url)
}

@Serializable
data class ChapterTranslation(
    val chapter: ChapterKey,
    /** The folder of the translator's project. */
    val work: String,
    /** Whether the reader shows the translated pages instead of the original ones. */
    val isShown: Boolean = true,
    /** When a page was last lettered, or 0 if none has been. */
    val letteredAt: Long = 0,
)

/**
 * Which chapters have a translation. Every project made from a chapter keeps a file saying which one, so deleting a
 * project or clearing the app's database can't leave the two out of step.
 */
@Inject
@SingleIn(AppScope::class)
class ChapterTranslations(
    private val engine: TranslationEngine,
    private val json: Json,
) {

    private val _translations = MutableStateFlow<Map<ChapterKey, ChapterTranslation>>(emptyMap())

    /** Empty until [load] has finished. */
    val translations = _translations.asStateFlow()

    private val loadMutex = Mutex()
    private var isLoaded = false

    suspend fun load() = loadMutex.withLock {
        if (isLoaded) return@withLock
        withContext(Dispatchers.IO) {
            _translations.value = engine.projectsDir.listFiles().orEmpty()
                .mapNotNull(::read)
                .associateBy { it.chapter }
        }
        isLoaded = true
    }

    suspend fun get(chapter: ChapterKey): ChapterTranslation? {
        load()
        return translations.value[chapter]
    }

    /** The translation the reader should show for the chapter, if there's one. */
    suspend fun getShown(chapter: ChapterKey): ChapterTranslation? = get(chapter)?.takeIf { it.isReadable }

    /** Records that the project was made from this chapter. */
    suspend fun link(chapter: ChapterKey, project: TranslationProject) {
        load()
        save(ChapterTranslation(chapter, project.work, letteredAt = project.letteredAt))
    }

    suspend fun setShown(chapter: ChapterKey, isShown: Boolean) {
        val translation = get(chapter) ?: return
        save(translation.copy(isShown = isShown))
    }

    /** Takes over what changed in the project, if it was made from a chapter. */
    suspend fun update(project: TranslationProject) {
        load()
        val translation = translations.value.values.find { it.work == project.work } ?: return
        if (translation.letteredAt != project.letteredAt) save(translation.copy(letteredAt = project.letteredAt))
    }

    suspend fun remove(work: String) {
        load()
        _translations.update { all -> all.filterValues { it.work != work } }
    }

    private suspend fun save(translation: ChapterTranslation) {
        withContext(Dispatchers.IO) {
            File(translation.work, FILE_NAME)
                .writeText(json.encodeToString(ChapterTranslation.serializer(), translation))
        }
        _translations.update { it + (translation.chapter to translation) }
    }

    private fun read(projectDir: File): ChapterTranslation? {
        val file = File(projectDir, FILE_NAME)
        if (!file.exists()) return null
        return try {
            json.decodeFromString(ChapterTranslation.serializer(), file.readText()).copy(work = projectDir.path)
        } catch (e: IOException) {
            logcat(LogPriority.ERROR, e) { "Couldn't read $file" }
            null
        } catch (e: IllegalArgumentException) {
            logcat(LogPriority.ERROR, e) { "Couldn't read $file" }
            null
        }
    }
}

/** Whether it has translated pages, and not only bubbles found. */
val ChapterTranslation.isLettered: Boolean get() = letteredAt > 0

val ChapterTranslation.isReadable: Boolean get() = isShown && isLettered

private val TranslationProject.letteredAt: Long
    get() = pages.maxOfOrNull { if (it.rendered != null) it.renderedAt else 0 } ?: 0

private const val FILE_NAME = "chapter.json"
