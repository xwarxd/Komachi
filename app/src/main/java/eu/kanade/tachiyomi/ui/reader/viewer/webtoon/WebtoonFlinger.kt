package eu.kanade.tachiyomi.ui.reader.viewer.webtoon

import android.view.animation.AnimationUtils
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.DecayAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.splineBasedDecay
import androidx.compose.ui.unit.Density
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.absorbFling
import androidx.recyclerview.widget.setSettling
import kotlin.math.roundToInt

/**
 * Flings a [recycler] without the system's scroller, as some devices limit how fast that one goes and
 * [RecyclerView.fling] always does.
 */
class WebtoonFlinger(private val recycler: RecyclerView) {

    private val decay = splineBasedDecay<Float>(Density(recycler.context))
    private val step = Runnable { onFrame() }

    private var animation: DecayAnimation<Float, AnimationVector1D>? = null
    private var startTime = 0L
    private var distance = 0
    private var scrolled = 0

    /** How fast the list is going, or 0 when it isn't flinging. */
    var speed = 0f
        private set

    /** Flings with [velocity] pixels per second, which is positive towards the end of the list. */
    fun fling(velocity: Float) {
        stop()
        animation = DecayAnimation(decay, Float.VectorConverter, 0f, velocity)
        startTime = AnimationUtils.currentAnimationTimeMillis()
        distance = 0
        speed = velocity
        recycler.setSettling(true)
        recycler.postOnAnimation(step)
    }

    fun stop() {
        recycler.removeCallbacks(step)
        animation = null
        speed = 0f
    }

    /** Tells how far the list has moved, to know when it can't any further. */
    fun onScrolled(dy: Int) {
        scrolled += dy
    }

    private fun onFrame() {
        val animation = animation ?: return
        val playTime = (AnimationUtils.currentAnimationTimeMillis() - startTime).coerceAtLeast(0) * 1_000_000
        speed = animation.getVelocityVectorFromNanos(playTime).value
        val target = animation.getValueFromNanos(playTime).roundToInt()
        val dy = target - distance
        distance = target

        scrolled = 0
        if (dy != 0) recycler.scrollBy(0, dy)
        // Moving to a page or closing the reader can stop the fling from within the scroll
        if (this.animation !== animation) return

        val isAtEnd = scrolled != dy
        if (isAtEnd) recycler.absorbFling(speed)
        if (isAtEnd || animation.isFinishedFromNanos(playTime)) {
            stop()
            recycler.setSettling(false)
        } else {
            recycler.postOnAnimation(step)
        }
    }
}
