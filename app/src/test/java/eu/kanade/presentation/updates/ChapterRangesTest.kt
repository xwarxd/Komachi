package eu.kanade.presentation.updates

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

@Execution(ExecutionMode.CONCURRENT)
class ChapterRangesTest {

    @Test
    fun `chapters in a row`() {
        formatChapterRanges((30 downTo 21).map { it.toDouble() }) shouldBe "21–30"
    }

    @Test
    fun `chapters missing in between`() {
        formatChapterRanges(listOf(35.0, 23.0, 22.0, 21.0, 30.0, 31.0)) shouldBe "21–23, 30–31, 35"
    }

    @Test
    fun `extra chapters are part of the row`() {
        formatChapterRanges(listOf(21.0, 21.5, 22.0)) shouldBe "21–22"
        formatChapterRanges(listOf(10.1, 10.2)) shouldBe "10.1–10.2"
    }

    @Test
    fun `same chapter from two groups`() {
        formatChapterRanges(listOf(21.0, 21.0)) shouldBe "21"
    }

    @Test
    fun `unknown numbers`() {
        formatChapterRanges(listOf(21.0, -1.0)) shouldBe null
        formatChapterRanges(emptyList()) shouldBe null
    }
}
