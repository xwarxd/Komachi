package eu.kanade.tachiyomi.ui.reader.viewer

import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

@Execution(ExecutionMode.CONCURRENT)
class FlingBoosterTest {

    private fun booster() = FlingBooster(density = 1f, touchSlop = 8f)

    @Test
    fun `slow flings get slower and fast ones faster`() {
        booster().onFling(1000f, 0) shouldBeLessThan 550f
        booster().onFling(2000f, 0) shouldBeLessThan 1700f
        booster().onFling(3000f, 0) shouldBe 3000f
        booster().onFling(-4000f, 0) shouldBeLessThan -4500f
        booster().onFling(-8000f, 0) shouldBeLessThan -15000f
    }

    @Test
    fun `small movements don't glide`() {
        booster().onFling(500f, 0) shouldBe 0f
        booster().onFling(-600f, 0) shouldBe 0f
    }

    @Test
    fun `screens of any density behave the same`() {
        val dense = FlingBooster(density = 3f, touchSlop = 24f)
        dense.onFling(4500f, 0) shouldBe (booster().onFling(1500f, 0) * 3 plusOrMinus 0.1f)
    }

    @Test
    fun `flings in a row add up`() {
        val booster = booster()
        booster.onFling(-3000f, 0) shouldBe -3000f
        booster.flick(from = 1000, flingSpeed = 1500f) shouldBe -6000f
        booster.flick(from = 2000, flingSpeed = 3000f) shouldBe -9000f
    }

    @Test
    fun `adding up has no limit`() {
        val booster = booster()
        val velocities = (1..100).map { booster.flick(from = it * 1000L, flingSpeed = it * 3000f) }
        velocities shouldBe (1..100).map { it * -3000f }
    }

    @Test
    fun `adds up when the finger's last step is tiny`() {
        val booster = booster()
        booster.onFling(-3000f, 0) shouldBe -3000f
        booster.onDown(y = 500f, time = 1000, flingSpeed = 1500f)
        (1..10).forEach { booster.onMove(y = 500f - 16 * it, time = 1000L + 8 * it) }
        booster.onMove(y = 339.8f, time = 1088)
        booster.onFling(-3000f, 1092) shouldBe -6000f
    }

    @Test
    fun `adds only to what's left of a fling that has mostly died down`() {
        val booster = booster()
        booster.onFling(-8000f, 0) shouldBeLessThan -15000f
        booster.flick(from = 3000, flingSpeed = 400f) shouldBe -3800f
    }

    @Test
    fun `slight flicks in a row don't run away`() {
        val booster = booster()
        val velocities = (1..100).map { booster.flick(from = it * 1000L, flingSpeed = 5000f, velocity = -1000f) }
        velocities.last() shouldBeGreaterThan -2000f
    }

    @Test
    fun `starts over once the strip has nearly stopped`() {
        val booster = booster()
        booster.onFling(-3000f, 0) shouldBe -3000f
        booster.flick(from = 1000, flingSpeed = 300f) shouldBe -3000f
    }

    @Test
    fun `starts over in the other direction`() {
        val booster = booster()
        booster.onFling(3000f, 0) shouldBe 3000f
        booster.flick(from = 1000, flingSpeed = 1500f) shouldBe -3000f
    }

    @Test
    fun `starts over after the strip was held`() {
        val booster = booster()
        booster.onFling(-3000f, 0) shouldBe -3000f
        booster.onDown(y = 500f, time = 1000, flingSpeed = 1500f)
        booster.onMove(y = 480f, time = 1250)
        booster.onMove(y = 450f, time = 1266)
        booster.onFling(-3000f, 1266) shouldBe -3000f
    }

    @Test
    fun `starts over after dragging slowly`() {
        val booster = booster()
        booster.onFling(-3000f, 0) shouldBe -3000f
        booster.onDown(y = 500f, time = 1000, flingSpeed = 1500f)
        booster.onMove(y = 480f, time = 1016)
        booster.onMove(y = 479f, time = 1056)
        booster.onMove(y = 440f, time = 1072)
        booster.onFling(-3000f, 1072) shouldBe -3000f
    }

    @Test
    fun `a slow fling doesn't add to the last`() {
        val booster = booster()
        booster.onFling(-3000f, 0) shouldBe -3000f
        booster.flick(from = 1000, flingSpeed = 1500f, velocity = -300f) shouldBeGreaterThan -300f
    }

    /** A quick flick up the screen, at 3000 pixels per second unless given another [velocity] to end with. */
    private fun FlingBooster.flick(from: Long, flingSpeed: Float, velocity: Float = -3000f): Float {
        onDown(y = 500f, time = from, flingSpeed = flingSpeed)
        (1..5).forEach { onMove(y = 500f - 32 * it, time = from + 16 * it) }
        return onFling(velocity, from + 84)
    }
}
