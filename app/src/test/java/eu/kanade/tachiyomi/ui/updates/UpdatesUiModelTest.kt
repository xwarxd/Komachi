package eu.kanade.tachiyomi.ui.updates

import eu.kanade.presentation.updates.UpdatesUiModel
import eu.kanade.tachiyomi.data.download.model.Download
import io.kotest.matchers.shouldBe
import kotlinx.datetime.TimeZone
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.updates.model.UpdatesWithRelations
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

@Execution(ExecutionMode.CONCURRENT)
class UpdatesUiModelTest {

    private val today = Instant.parse("2026-12-25T12:00:00Z")

    // Chapters of manga 1 with one of manga 2 in between, and one of manga 1 from the day before
    private val state = UpdatesViewModel.State(
        items = listOf(
            item(chapterId = 13, mangaId = 1),
            item(chapterId = 20, mangaId = 2),
            item(chapterId = 12, mangaId = 1),
            item(chapterId = 11, mangaId = 1, dateFetch = today - 1.days),
        ).inDisplayOrder(TimeZone.UTC),
    )

    @Test
    fun `chapters of a manga from the same day are grouped`() {
        describe(state.getUiModel(TimeZone.UTC, emptySet())) shouldBe listOf("day", "group 13 12", "20", "day", "11")
    }

    @Test
    fun `chapters are listed below an expanded group`() {
        val group = state.getUiModel(TimeZone.UTC, emptySet()).filterIsInstance<UpdatesUiModel.Group>().single()

        describe(state.getUiModel(TimeZone.UTC, setOf(group.key))) shouldBe
            listOf("day", "group 13 12", "in group 13", "in group 12", "20", "day", "11")
    }

    @Test
    fun `items are in the order they are shown in`() {
        // Selecting a range goes by it
        state.items.map { it.update.chapterId } shouldBe listOf(13, 12, 20, 11)
    }

    private fun describe(models: List<UpdatesUiModel>) = models.map { model ->
        when (model) {
            is UpdatesUiModel.Header -> "day"
            is UpdatesUiModel.Group -> model.items.joinToString(" ", prefix = "group ") { "${it.update.chapterId}" }
            is UpdatesUiModel.Item -> (if (model.isInGroup) "in group " else "") + model.item.update.chapterId
        }
    }

    private fun item(chapterId: Long, mangaId: Long, dateFetch: Instant = today) = UpdatesItem(
        update = UpdatesWithRelations(
            mangaId = mangaId,
            mangaTitle = "Manga $mangaId",
            chapterId = chapterId,
            chapterName = "Chapter $chapterId",
            chapterNumber = chapterId.toDouble(),
            scanlator = null,
            chapterUrl = "",
            read = false,
            bookmark = false,
            lastPageRead = 0,
            sourceId = 1,
            dateFetch = dateFetch,
            coverData = MangaCover(
                mangaId = mangaId,
                sourceId = 1,
                isMangaFavorite = true,
                url = null,
                lastModified = null,
            ),
        ),
        downloadStateProvider = { Download.State.NOT_DOWNLOADED },
        downloadProgressProvider = { 0 },
    )
}
