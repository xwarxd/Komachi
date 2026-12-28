package eu.kanade.tachiyomi.ui.history

import eu.kanade.domain.gallery.defaultReadingMode
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import mihon.domain.gallery.model.Gallery
import tachiyomi.domain.history.model.HistoryWithRelations
import tachiyomi.domain.library.service.LibraryPreferences.HistoryGrouping

/** One of the parts the history is split into. All parts shown at once are of the same kind. */
sealed interface HistoryGroup : Comparable<HistoryGroup> {

    data class InReadingMode(val readingMode: ReadingMode) : HistoryGroup

    data class FromSource(val sourceId: Long, val name: String) : HistoryGroup

    data class InGallery(val gallery: Gallery) : HistoryGroup

    override fun compareTo(other: HistoryGroup): Int = when {
        this is InReadingMode && other is InReadingMode -> readingMode.compareTo(other.readingMode)
        this is FromSource && other is FromSource ->
            compareValuesBy(this, other, { it.name.lowercase() }, { it.sourceId })
        this is InGallery && other is InGallery -> gallery.order.compareTo(other.gallery.order)
        else -> 0
    }
}

/** Finds the part of the history an entry goes in. */
class HistoryClassifier(
    private val grouping: HistoryGrouping,
    private val defaultReadingMode: ReadingMode,
    galleries: List<Gallery>,
    private val mangaGalleries: Map<Long, Long>,
    private val getSourceName: suspend (Long) -> String,
) {

    private val galleries = galleries.associateBy { it.id }

    /** Null when the history isn't split. */
    suspend fun groupOf(history: HistoryWithRelations): HistoryGroup? = when (grouping) {
        HistoryGrouping.None -> null
        HistoryGrouping.ReadingMode -> HistoryGroup.InReadingMode(readingModeOf(history))
        HistoryGrouping.Source -> {
            val sourceId = history.coverData.sourceId
            HistoryGroup.FromSource(sourceId, getSourceName(sourceId))
        }
        HistoryGrouping.Gallery -> HistoryGroup.InGallery(galleryOf(history))
    }

    /** What the reader opens the entry in. */
    private fun readingModeOf(history: HistoryWithRelations): ReadingMode =
        ReadingMode.fromPreference(history.viewerFlags.toInt() and ReadingMode.MASK)
            .takeIf { it != ReadingMode.DEFAULT }
            ?: galleryOf(history).type.defaultReadingMode
            ?: defaultReadingMode

    private fun galleryOf(history: HistoryWithRelations): Gallery =
        mangaGalleries[history.mangaId]?.let(galleries::get) ?: galleries.getValue(Gallery.MAIN_ID)
}
