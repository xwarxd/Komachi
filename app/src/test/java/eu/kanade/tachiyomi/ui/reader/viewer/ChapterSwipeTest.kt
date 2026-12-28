package eu.kanade.tachiyomi.ui.reader.viewer

import androidx.compose.ui.geometry.Offset
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

@Execution(ExecutionMode.CONCURRENT)
class ChapterSwipeTest {

    @Test
    fun `tells swipes to either side from scrolls`() {
        swipeDirection(Offset(20f, 8f)) shouldBe 1
        swipeDirection(Offset(-20f, -8f)) shouldBe -1
        swipeDirection(Offset(8f, -20f)) shouldBe 0
    }
}
