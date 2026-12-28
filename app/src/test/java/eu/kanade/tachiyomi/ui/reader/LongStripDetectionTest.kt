package eu.kanade.tachiyomi.ui.reader

import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

@Execution(ExecutionMode.CONCURRENT)
class LongStripDetectionTest {

    @Test
    fun `tall pages are a long strip`() = check(true, "TTTTT")

    @Test
    fun `book pages aren't`() = check(false, "BBBBB")

    @Test
    fun `cover before a webtoon`() = check(true, "BTTTT")

    @Test
    fun `tall credits before a book`() = check(false, "TBBBB")

    @Test
    fun `chapter of a single tall page`() = check(true, "T")

    @Test
    fun `opened in the middle`() = check(true, "BBBTTT", firstPage = 3)

    @Test
    fun `opened too close to the end to tell`() = check(false, "BBBBT", firstPage = 4)

    @Test
    fun `waits for the pages to load`() = runBlocking<Unit> {
        val pages = pages("TTT").onEach { it.status = Page.State.Queue }
        val result = async { detect(pages, 0) }

        yield()
        result.isCompleted shouldBe false

        pages.take(2).forEach { it.status = Page.State.Ready }
        result.await() shouldBe true
    }

    private fun check(expected: Boolean, shapes: String, firstPage: Int = 0) = runBlocking<Unit> {
        detect(pages(shapes), firstPage) shouldBe expected
    }

    private suspend fun detect(pages: List<ReaderPage>, firstPage: Int) =
        isLongStrip(pages, firstPage) { it.read() == 'T'.code }

    /** One page for each letter, T for tall and B for the shape of a book's. */
    private fun pages(shapes: String) = shapes.mapIndexed { index, shape ->
        ReaderPage(index) { byteArrayOf(shape.code.toByte()).inputStream() }.apply { status = Page.State.Ready }
    }
}
