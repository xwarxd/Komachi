package eu.kanade.tachiyomi.ui.reader.viewer.webgpu

import android.view.animation.AnimationUtils
import androidx.compose.animation.core.DecayAnimation
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.splineBasedDecay
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.unit.Velocity
import ca.mpreg.webgpuviewer.viewer.ImageViewerContinuousState
import eu.kanade.tachiyomi.ui.reader.viewer.FlingBooster
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * Replaces the flings of the library, which offers no way to change them, with ones that go through [FlingBooster].
 */
internal fun Modifier.boostedFling(state: ImageViewerContinuousState): Modifier = pointerInput(state) {
    val minVelocity = viewConfiguration.minimumFlingVelocity
    val booster = FlingBooster(density, viewConfiguration.touchSlop)
    val decay = splineBasedDecay<Float>(this)
    val velocityTracker = VelocityTracker()

    coroutineScope {
        var flingSpeed = 0f
        var isSingleFinger = false
        var startScale = 0f

        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.first()
                val previousJob = state.animationJob
                when {
                    event.changes.size > 1 -> {
                        isSingleFinger = false
                        booster.cancel()
                    }
                    change.changedToDownIgnoreConsumed() -> {
                        isSingleFinger = true
                        startScale = state.scale
                        velocityTracker.resetTracking()
                        velocityTracker.addPointerInputChange(change)
                        booster.onDown(change.position.y, change.uptimeMillis, flingSpeed)
                        flingSpeed = 0f
                    }
                    change.previousPressed -> {
                        velocityTracker.addPointerInputChange(change)
                        booster.onMove(change.position.y, change.uptimeMillis)
                    }
                }

                // The library has handled the event by the final pass, so it has started its fling if there's one
                val _ = awaitPointerEvent(PointerEventPass.Final)
                if (!isSingleFinger || !change.changedToUpIgnoreConsumed()) continue
                val libraryFling = state.animationJob
                // A changed scale is from a double tap and drag, which ends in a zoom instead
                if (libraryFling == null || libraryFling === previousJob || state.scale != startScale) continue
                val velocity = velocityTracker.calculateVelocity()
                if (max(abs(velocity.x), abs(velocity.y)) <= minVelocity) continue

                libraryFling.cancel()
                val boosted = Velocity(velocity.x, booster.onFling(velocity.y, change.uptimeMillis))
                state.animationJob = launch {
                    state.fling(boosted, decay) { flingSpeed = it }
                }
            }
        }
    }
}

private suspend fun ImageViewerContinuousState.fling(
    velocity: Velocity,
    decay: DecayAnimationSpec<Float>,
    onSpeedChange: (Float) -> Unit,
) {
    val speed = hypot(velocity.x, velocity.y)
    if (speed == 0f) return
    val animation = DecayAnimation(decay, Float.VectorConverter, 0f, speed)
    val startNanos = AnimationUtils.currentAnimationTimeMillis() * 1_000_000
    var lastDistance = 0f
    isFlinging = true
    try {
        do {
            val playTime = withFrameNanos { (it - startNanos).coerceAtLeast(0) }
            val distance = animation.getValueFromNanos(playTime)
            val step = (distance - lastDistance) / speed / scale
            lastDistance = distance
            onSpeedChange(abs(animation.getVelocityVectorFromNanos(playTime).value * velocity.y / speed))

            val previousX = offsetX
            val previousY = scrollY
            val maxOffsetX = max(0f, (scale - 1) / (2 * scale))
            offsetX = (offsetX - step * velocity.x / width).coerceIn(-maxOffsetX, maxOffsetX)
            scrollBy(-step * velocity.y)
            invalidate()
            val isStuck = step != 0f && offsetX == previousX && scrollY == previousY
        } while (!isStuck && !animation.isFinishedFromNanos(playTime))
    } finally {
        onSpeedChange(0f)
        isFlinging = false
        invalidate()
    }
}
