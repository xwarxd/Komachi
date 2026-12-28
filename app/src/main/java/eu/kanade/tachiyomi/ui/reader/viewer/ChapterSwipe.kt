package eu.kanade.tachiyomi.ui.reader.viewer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun rememberChapterSwipeState(activity: ReaderActivity, canSwipe: (toNext: Boolean) -> Boolean): ChapterSwipeState {
    val scope = rememberCoroutineScope()
    return remember { ChapterSwipeState(activity, scope, canSwipe) }
}

/**
 * Slides a long strip, which ends with its chapter, out to one side and the next or previous chapter in from the other.
 */
class ChapterSwipeState(
    private val activity: ReaderActivity,
    private val scope: CoroutineScope,
    val canSwipe: (toNext: Boolean) -> Boolean,
) {

    private val animatedOffset = Animatable(0f)

    /** How far the strip is to the right of its place, in pixels. */
    val offset: Float
        get() = animatedOffset.value

    var isChangingChapter = false
        private set

    fun dragTo(offset: Float) {
        scope.launch { animatedOffset.snapTo(offset) }
    }

    fun slideBack() {
        scope.launch { animatedOffset.animateTo(0f, spring()) }
    }

    /** Changes the chapter, to the next one if [direction] is -1 and to the previous one if it's 1. */
    fun changeChapter(direction: Int, width: Float) {
        isChangingChapter = true
        scope.launch {
            try {
                animatedOffset.animateTo(direction * width, tween(SLIDE_OUT_MS, easing = FastOutSlowInEasing))
                val loading = if (direction < 0) {
                    activity.loadNextChapter()
                } else {
                    // Where it was left, when going back right after finishing it
                    activity.loadPreviousChapter(atEnd = true)
                }
                if (loading.await()) {
                    animatedOffset.snapTo(-direction * width)
                    // The first frames of the new chapter lay it out, which would make the slide stutter
                    repeat(2) { withFrameNanos {} }
                }
                animatedOffset.animateTo(0f, tween(SLIDE_IN_MS, easing = LinearOutSlowInEasing))
            } finally {
                isChangingChapter = false
            }
        }
    }
}

/**
 * Goes to the next chapter with a swipe to the left, and to the previous one with a swipe to the right. The strip
 * follows the finger, and slides back if it's let go too early.
 */
fun Modifier.chapterSwipe(state: ChapterSwipeState): Modifier = this
    // Outside the layer it moves, or the finger's position would move along
    .pointerInput(state) {
        awaitEachGesture {
            // The initial pass comes before the strip's own handling
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val isBlocked = state.isChangingChapter
            if (isBlocked) down.consume()

            var direction = 0
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.first()
                val distance = change.position - down.position
                when {
                    isBlocked -> {
                        event.changes.forEach { it.consume() }
                        if (event.changes.none { it.pressed }) return@awaitEachGesture
                        continue
                    }
                    event.changes.size > 1 -> {
                        if (direction != 0) state.slideBack()
                        return@awaitEachGesture
                    }
                    direction == 0 -> {
                        if (!change.pressed) return@awaitEachGesture
                        if (distance.getDistance() <= viewConfiguration.touchSlop) continue
                        direction = swipeDirection(distance)
                        if (direction == 0 || !state.canSwipe(direction < 0)) return@awaitEachGesture
                    }
                }

                // Keeps the strip from also scrolling, or taking this for a tap
                change.consume()
                val travel = (distance.x * direction).coerceAtLeast(0f)
                if (change.pressed) {
                    state.dragTo((travel - viewConfiguration.touchSlop).coerceAtLeast(0f) * direction)
                } else {
                    if (travel >= MIN_SWIPE_DISTANCE.toPx()) {
                        state.changeChapter(direction, size.width.toFloat())
                    } else {
                        state.slideBack()
                    }
                    return@awaitEachGesture
                }
            }
        }
    }
    .graphicsLayer { translationX = state.offset }

/** Returns 1 for a finger that moved right by [distance], -1 for left, or 0 if it's rather scrolling. */
fun swipeDirection(distance: Offset): Int = when {
    abs(distance.x) <= abs(distance.y) -> 0
    distance.x > 0 -> 1
    else -> -1
}

private val MIN_SWIPE_DISTANCE = 80.dp
private const val SLIDE_OUT_MS = 300
private const val SLIDE_IN_MS = 500
