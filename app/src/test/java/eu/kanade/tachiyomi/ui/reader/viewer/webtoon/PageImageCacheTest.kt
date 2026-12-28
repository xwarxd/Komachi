package eu.kanade.tachiyomi.ui.reader.viewer.webtoon

import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

@Execution(ExecutionMode.CONCURRENT)
class PageImageCacheTest {

    private class Image(val index: Int)

    private val decoded = mutableListOf<Int>()
    private val freed = mutableListOf<Int>()

    private fun TestScope.cache(maxImages: Int) = PageImageCache(
        scope = backgroundScope,
        maxBytes = maxImages * 10L,
        sizeOf = { 10L },
        free = { image: Image -> freed += image.index },
        decode = { page ->
            delay(10)
            decoded += page.index
            Image(page.index)
        },
    )

    private fun pages(count: Int) = List(count) { ReaderPage(it).apply { status = Page.State.Ready } }

    private fun <T : Any> PageImageCache<T>.kept(pages: List<ReaderPage>) =
        pages.filter { get(it) != null }.map { it.index }

    private fun TestScope.settle() {
        testScheduler.advanceTimeBy(10_000)
        runCurrent()
    }

    @Test
    fun `decodes the whole chapter if it fits`() = runTest {
        val cache = cache(maxImages = 20)
        val pages = pages(10)
        cache.setPages(pages)
        settle()
        decoded shouldContainExactly (0..9).toList()
        freed.shouldBeEmpty()
    }

    @Test
    fun `keeps the pages ahead of the current one if not all fit, without decoding over and over`() = runTest {
        val cache = cache(maxImages = 4)
        val pages = pages(20)
        cache.setPages(pages)
        settle()
        cache.kept(pages) shouldBe listOf(0, 1, 2, 3)
        decoded.size shouldBe 4

        cache.setCurrent(pages[10])
        settle()
        cache.kept(pages).size shouldBe 4
        cache.kept(pages).first() shouldBe 9
        val count = decoded.size
        settle()
        decoded.size shouldBe count
    }

    @Test
    fun `waits for pages to download`() = runTest {
        val cache = cache(maxImages = 4)
        val pages = List(2) { ReaderPage(it) }
        cache.setPages(pages)
        settle()
        decoded.shouldBeEmpty()

        pages[1].status = Page.State.Ready
        settle()
        cache.kept(pages) shouldBe listOf(1)
    }

    @Test
    fun `never frees an image on screen`() = runTest {
        val cache = cache(maxImages = 2)
        val pages = pages(10)
        cache.setPages(pages)
        val image = cache.load(pages[0])!!
        cache.onShown(image)
        cache.setCurrent(pages[9])
        settle()
        cache.clear()
        cache.setPages(pages(3))
        settle()
        freed shouldNotContain 0

        cache.onHidden(image)
        freed.count { it == 0 } shouldBe 1
    }

    @Test
    fun `shares a decode in progress`() = runTest {
        val cache = cache(maxImages = 4)
        val pages = pages(1)
        cache.setPages(pages)
        runCurrent()
        cache.load(pages[0])?.index shouldBe 0
        decoded shouldContainExactly listOf(0)
    }
}
