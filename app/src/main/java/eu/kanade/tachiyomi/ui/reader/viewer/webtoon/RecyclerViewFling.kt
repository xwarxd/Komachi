@file:Suppress("PackageDirectoryMismatch")

package androidx.recyclerview.widget

// In the support library's package to reach what its own flings use

/** Marks the list as flinging or not, which is also what makes a touch stop the fling. */
internal fun RecyclerView.setSettling(isSettling: Boolean) {
    setScrollState(if (isSettling) RecyclerView.SCROLL_STATE_SETTLING else RecyclerView.SCROLL_STATE_IDLE)
}

/** Shows the glow of a fling that hit the end of the list. */
internal fun RecyclerView.absorbFling(velocityY: Float) {
    if (overScrollMode != RecyclerView.OVER_SCROLL_NEVER) absorbGlows(0, velocityY.toInt())
}
