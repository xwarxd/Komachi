package eu.kanade.tachiyomi.ui.history

import eu.kanade.tachiyomi.ui.reader.setting.ReaderOrientation
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import mihon.domain.gallery.model.Gallery
import mihon.domain.gallery.model.GalleryType
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import tachiyomi.domain.history.model.HistoryWithRelations
import tachiyomi.domain.library.service.LibraryPreferences.HistoryGrouping
import tachiyomi.domain.manga.model.MangaCover

@Execution(ExecutionMode.CONCURRENT)
class HistoryClassifierTest {

    private val main = Gallery(id = Gallery.MAIN_ID, name = "", type = GalleryType.OTHER, order = -1)
    private val webtoons = Gallery(id = 5, name = "Webtoons", type = GalleryType.WEBTOON, order = 0)
    private val others = Gallery(id = 6, name = "Others", type = GalleryType.OTHER, order = 1)
    private val mangas = Gallery(id = 7, name = "Manga", type = GalleryType.MANGA, order = 2)

    @Test
    fun `not separated`() = runBlocking<Unit> {
        classifier(HistoryGrouping.None).groupOf(history()) shouldBe null
    }

    @Test
    fun `by the reading mode the reader would use`() = runBlocking<Unit> {
        val classifier = classifier(HistoryGrouping.ReadingMode)
        val vertical = ReadingMode.VERTICAL.flagValue.toLong()

        suspend fun modeOf(history: HistoryWithRelations) =
            (classifier.groupOf(history) as HistoryGroup.InReadingMode).readingMode

        // Its own, whatever else is in the flags, then the gallery's, then the default
        modeOf(history(mangaId = 1, viewerFlags = vertical)) shouldBe ReadingMode.VERTICAL
        modeOf(history(viewerFlags = vertical or ReaderOrientation.PORTRAIT.flagValue.toLong())) shouldBe
            ReadingMode.VERTICAL
        modeOf(history(mangaId = 1)) shouldBe ReadingMode.WEBTOON
        modeOf(history(mangaId = 2)) shouldBe ReadingMode.LEFT_TO_RIGHT
        modeOf(history(mangaId = 3)) shouldBe ReadingMode.LEFT_TO_RIGHT
        modeOf(history(mangaId = 4)) shouldBe ReadingMode.LEFT_TO_RIGHT
    }

    @Test
    fun `by source and gallery`() = runBlocking<Unit> {
        classifier(HistoryGrouping.Source).groupOf(history(sourceId = 9)) shouldBe
            HistoryGroup.FromSource(9, "Source 9")

        val byGallery = classifier(HistoryGrouping.Gallery)
        byGallery.groupOf(history(mangaId = 1)) shouldBe HistoryGroup.InGallery(webtoons)
        byGallery.groupOf(history(mangaId = 3)) shouldBe HistoryGroup.InGallery(main)
    }

    @Test
    fun `order of the tabs`() {
        listOf(webtoons, main, others).map { HistoryGroup.InGallery(it) }.sorted<HistoryGroup>() shouldBe
            listOf(main, webtoons, others).map { HistoryGroup.InGallery(it) }
        listOf("b", "A", "c").map { HistoryGroup.FromSource(1, it) }.sorted<HistoryGroup>() shouldBe
            listOf("A", "b", "c").map { HistoryGroup.FromSource(1, it) }
    }

    private fun classifier(grouping: HistoryGrouping) = HistoryClassifier(
        grouping = grouping,
        defaultReadingMode = ReadingMode.LEFT_TO_RIGHT,
        galleries = listOf(main, webtoons, others, mangas),
        mangaGalleries = mapOf(1L to webtoons.id, 2L to others.id, 4L to mangas.id),
        getSourceName = { "Source $it" },
    )

    private fun history(mangaId: Long = 3, sourceId: Long = 1, viewerFlags: Long = 0) = HistoryWithRelations(
        id = mangaId,
        chapterId = mangaId,
        mangaId = mangaId,
        title = "Title",
        chapterNumber = 1.0,
        readAt = null,
        readDuration = 0,
        coverData = MangaCover(
            mangaId = mangaId,
            sourceId = sourceId,
            isMangaFavorite = true,
            url = null,
            lastModified = null,
        ),
        viewerFlags = viewerFlags,
    )
}
