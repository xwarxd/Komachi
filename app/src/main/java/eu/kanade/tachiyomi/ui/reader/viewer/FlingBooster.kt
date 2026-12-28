// Adapted from https://github.com/chromium/chromium
// Copyright The Chromium Authors, BSD-3-Clause

package eu.kanade.tachiyomi.ui.reader.viewer

import kotlin.math.abs
import kotlin.math.pow

/**
 * Makes flings of a long strip feel like those of a browser: one made while the strip still moves from the last adds
 * to its speed, instead of starting over. The finger's own speed also counts for less when slow and more when fast,
 * so a small flick stays small and a big one goes far.
 *
 * Positions and velocities are the finger's, in pixels, and times are in milliseconds.
 */
class FlingBooster(
    private val density: Float,
    private val touchSlop: Float,
) {

    /** What the last fling started with, or 0 when the next one can't add to it. */
    private var lastFling = 0f

    /** When the finger will have been too slow to keep the last fling going. */
    private var deadline = 0L

    private var isScrolling = false
    private var lastY = 0f
    private var lastTime = 0L

    /**
     * @param flingSpeed how fast the strip was still moving from a fling, or 0 if it wasn't.
     */
    fun onDown(y: Float, time: Long, flingSpeed: Float) {
        if (flingSpeed < MIN_FLING_SPEED * density) cancel()
        // All of the last fling in a quick row of them, but only what's left of one that has mostly died down
        lastFling = lastFling.coerceIn(-flingSpeed * 2, flingSpeed * 2)
        isScrolling = false
        lastY = y
        lastTime = time
        deadline = time + HOLD_TIMEOUT_MS
    }

    fun onMove(y: Float, time: Long) {
        val distance = y - lastY
        if (lastFling == 0f || distance == 0f) return
        if (!isScrolling && abs(distance) <= touchSlop) return

        if (time > deadline) {
            cancel()
            return
        }
        deadline = time + TIMEOUT_MS
        val elapsed = time - lastTime
        // Too short to tell the speed, as a single step can be tiny even in a quick flick
        if (isScrolling && elapsed < SPEED_WINDOW_MS) return

        val isTooSlow = isScrolling && abs(distance) * 1000 / elapsed < MIN_SCROLL_SPEED * density
        if (distance * lastFling < 0 || isTooSlow) {
            cancel()
            return
        }
        isScrolling = true
        lastY = y
        lastTime = time
    }

    /** Returns the velocity to fling with, or 0 if the strip should stay where the finger left it. */
    fun onFling(velocity: Float, time: Long): Float {
        val speed = abs(velocity) / density
        if (speed <= MIN_GLIDE_SPEED) {
            cancel()
            return 0f
        }
        val isBoosted = isScrolling &&
            time <= deadline &&
            velocity * lastFling > 0
        val factor = if (speed < NEUTRAL_SPEED) {
            ((speed - MIN_GLIDE_SPEED) / (NEUTRAL_SPEED - MIN_GLIDE_SPEED)).pow(SLOW_EXPONENT)
        } else {
            (speed / NEUTRAL_SPEED).coerceAtMost(MAX_RATIO).pow(FAST_EXPONENT)
        }
        val ownVelocity = velocity * factor
        val boost = if (isBoosted) lastFling * (speed / FULL_BOOST_SPEED).coerceAtMost(1f) else 0f
        lastFling = ownVelocity + boost
        isScrolling = false
        return lastFling
    }

    /** Keeps the next fling from adding to the last. */
    fun cancel() {
        lastFling = 0f
    }
}

/** How long a finger can rest on the strip before it scrolls and still add to the last fling. */
private const val HOLD_TIMEOUT_MS = 200L
private const val TIMEOUT_MS = 100L
private const val SPEED_WINDOW_MS = 32L

// In dp per second
private const val MIN_FLING_SPEED = 350f
private const val MIN_SCROLL_SPEED = 150f

/** Up to this speed the strip stops with the finger, as a small movement is for placing it. */
private const val MIN_GLIDE_SPEED = 600f

/** The speed at which a fling goes as far as Android's own. */
private const val NEUTRAL_SPEED = 3000f

/** The speed from which a fling adds to all of the last one, as a slight flick shouldn't set off a long scroll. */
private const val FULL_BOOST_SPEED = 2000f

/** How fast flings get longer from the slowest ones to those at the neutral speed. */
private const val SLOW_EXPONENT = 0.4f

/** How much longer faster flings get. */
private const val FAST_EXPONENT = 0.7f

/** How many times the neutral speed a fling can be before it stops getting longer by even more. */
private const val MAX_RATIO = 2.7f
