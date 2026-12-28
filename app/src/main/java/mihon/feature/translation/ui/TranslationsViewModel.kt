package mihon.feature.translation.ui

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import mihon.core.translator.StoredProject
import mihon.core.translator.TranslatorException
import mihon.feature.translation.ChapterTranslation
import mihon.feature.translation.ChapterTranslations
import mihon.feature.translation.TranslationManager
import mihon.feature.translation.TranslationSettingsStore
import tachiyomi.domain.chapter.interactor.GetChapterByUrlAndMangaId
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.interactor.GetMangaByUrlAndSourceId
import tachiyomi.domain.manga.model.Manga
import java.io.File
import kotlin.time.Duration.Companion.seconds

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class TranslationsViewModel(
    private val manager: TranslationManager,
    private val settingsStore: TranslationSettingsStore,
    private val chapterTranslations: ChapterTranslations,
    private val getMangaByUrlAndSourceId: GetMangaByUrlAndSourceId,
    private val getChapterByUrlAndMangaId: GetChapterByUrlAndMangaId,
) : ViewModel() {

    val settings = settingsStore.state
    val job = manager.job

    /** Null until loaded. */
    val translations = combine(
        manager.projects.filterNotNull(),
        chapterTranslations.translations,
    ) { projects, translations -> sort(projects, translations.values) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), null)

    private val _error = MutableStateFlow<String?>(null)

    /** Why the translator couldn't start. */
    val error = _error.asStateFlow()

    private val _createdProjects = Channel<String>(Channel.CONFLATED)
    val createdProjects = _createdProjects.receiveAsFlow()

    fun refresh() {
        viewModelScope.launch {
            try {
                settingsStore.load()
                chapterTranslations.load()
                manager.refreshProjects()
            } catch (e: TranslatorException) {
                _error.value = e.message
            }
        }
    }

    fun create(uris: List<Uri>) {
        viewModelScope.launch {
            manager.createProject(uris)?.let { _createdProjects.send(it.work) }
        }
    }

    fun delete(project: StoredProject) {
        viewModelScope.launch { manager.deleteProject(project.work) }
    }

    /** Puts the projects made from chapters under their manga. */
    private suspend fun sort(
        projects: List<StoredProject>,
        translations: Collection<ChapterTranslation>,
    ): Translations {
        val projectsByFolder = projects.associateBy { File(it.work).name }
        val manga = translations.groupBy { it.chapter.sourceId to it.chapter.mangaUrl }
            .mapNotNull { (key, mangaTranslations) ->
                val (sourceId, mangaUrl) = key
                val manga = getMangaByUrlAndSourceId.await(mangaUrl, sourceId) ?: return@mapNotNull null
                val chapters = mangaTranslations.mapNotNull { translation ->
                    val project = projectsByFolder[File(translation.work).name] ?: return@mapNotNull null
                    val chapter = getChapterByUrlAndMangaId.await(translation.chapter.chapterUrl, manga.id)
                        ?: return@mapNotNull null
                    TranslatedChapter(chapter, translation, project)
                }
                TranslatedManga(manga, chapters.sortedBy { it.chapter.chapterNumber })
            }
            .filter { it.chapters.isNotEmpty() }
            .sortedByDescending { translated -> translated.chapters.maxOf { it.project.modified } }
        val shownProjects = manga.flatMapTo(HashSet()) { translated -> translated.chapters.map { it.project.work } }
        return Translations(manga = manga, others = projects.filterNot { it.work in shownProjects })
    }
}

@Immutable
data class Translations(
    /** Manga with translated chapters, the ones worked on last first. */
    val manga: List<TranslatedManga>,
    /** Projects made from the user's own files, or from chapters that are gone since. */
    val others: List<StoredProject>,
) {
    val isEmpty: Boolean get() = manga.isEmpty() && others.isEmpty()
}

@Immutable
data class TranslatedManga(
    val manga: Manga,
    /** In reading order. */
    val chapters: List<TranslatedChapter>,
)

@Immutable
data class TranslatedChapter(
    val chapter: Chapter,
    val translation: ChapterTranslation,
    val project: StoredProject,
)
