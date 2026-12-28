package eu.kanade.tachiyomi.ui.reader.viewer.webtoon

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.ColorFilter
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidColorFilter
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.getSystemService
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.WebtoonLayoutManager
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Dimension
import coil3.size.Precision
import coil3.size.Size
import eu.kanade.tachiyomi.data.coil.ImageDecoder
import eu.kanade.tachiyomi.data.coil.cropBorders
import eu.kanade.tachiyomi.data.coil.webtoonStrips
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.reader.model.ChapterTransition
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.model.ViewerChapters
import eu.kanade.tachiyomi.ui.reader.setting.GeneralSettings
import eu.kanade.tachiyomi.ui.reader.viewer.LocalPageColorFilter
import eu.kanade.tachiyomi.ui.reader.viewer.LongStripSettings
import eu.kanade.tachiyomi.ui.reader.viewer.ReaderPageImageView
import eu.kanade.tachiyomi.ui.reader.viewer.Viewer
import eu.kanade.tachiyomi.ui.reader.viewer.chapterSwipe
import eu.kanade.tachiyomi.ui.reader.viewer.collectChanges
import eu.kanade.tachiyomi.ui.reader.viewer.mouseWheelInput
import eu.kanade.tachiyomi.ui.reader.viewer.processStripImage
import eu.kanade.tachiyomi.ui.reader.viewer.rememberChapterSwipeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import logcat.LogPriority
import mihon.app.di.appGraph
import okio.Buffer
import okio.BufferedSource
import tachiyomi.core.common.util.system.ImageUtil
import tachiyomi.core.common.util.system.logcat
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.max
import kotlin.math.min

/**
 * Implementation of a [Viewer] to display pages with a [RecyclerView].
 */
class WebtoonViewer(val activity: ReaderActivity, val isContinuous: Boolean = true) : Viewer {

    val graph by lazy { activity.appGraph }
    val downloadManager by lazy { graph.downloadManager }
    val readerPreferences by lazy { graph.readerPreferences }

    private val scope = MainScope()

    /**
     * Recycler view used by this viewer.
     */
    val recycler = WebtoonRecyclerView(activity)

    /**
     * Frame containing the recycler view.
     */
    private val frame = WebtoonFrame(activity)

    /**
     * Distance to scroll when the user taps on one side of the recycler view.
     */
    private val scrollDistance = activity.resources.displayMetrics.heightPixels * 3 / 4

    /**
     * Layout manager of the recycler view.
     */
    private val layoutManager = WebtoonLayoutManager(activity, scrollDistance)

    private val settingsViewModel = activity.settingsViewModel

    /**
     * Settings every long strip viewer uses, like crop image borders.
     */
    val longStrip: LongStripSettings
        get() = settingsViewModel.longStrip.value

    /**
     * Settings only the webtoon viewers use, like splitting double pages or tap zones.
     */
    val simpleLongStrip: SimpleLongStripSettings
        get() = settingsViewModel.simpleLongStrip.value

    /**
     * Settings shared by every viewer, like allow taps or page transitions.
     */
    val general: GeneralSettings
        get() = settingsViewModel.general.value

    /** Decoded images of the chapter's pages, so scrolling fast doesn't run into pages that aren't ready. */
    val pageCache = PageImageCache(
        scope = scope,
        maxBytes = pageCacheSize(activity),
        sizeOf = ImageDecoder.StripsImage::size,
        // They can be hundreds of MB, which would otherwise wait for a garbage collection to be freed
        free = { image -> image.strips.forEach(Bitmap::recycle) },
        decode = ::decodePage,
    )

    private val memoryCallbacks = object : ComponentCallbacks2 {
        override fun onTrimMemory(level: Int) {
            if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) pageCache.pause()
        }

        override fun onConfigurationChanged(newConfig: Configuration) {}

        @Deprecated("Deprecated in Java")
        override fun onLowMemory() {}
    }

    private val webtoonItems = WebtoonItems()

    /**
     * Adapter of the recycler view.
     */
    private val adapter = WebtoonAdapter(this, webtoonItems)

    private val tracker = WebtoonPageTracker(
        activity,
        webtoonItems,
        readerPreferences.readerHideThreshold.get().threshold,
    )

    init {
        activity.registerComponentCallbacks(memoryCallbacks)
        recycler.setItemViewCacheSize(RECYCLER_VIEW_CACHE_SIZE)
        recycler.isVisible = false // Don't let the recycler layout yet
        recycler.layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
        recycler.isFocusable = false
        recycler.itemAnimator = null
        recycler.layoutManager = layoutManager
        recycler.adapter = adapter
        recycler.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {
                override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                    if (newState != RecyclerView.SCROLL_STATE_IDLE) isHeldAtEnd = false
                }

                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    onScrolled()
                    tracker.onScrolledBy(
                        dy = dy.toFloat(),
                        firstVisible = layoutManager.findFirstVisibleItemPosition(),
                        lastEndVisible = layoutManager.findLastEndVisibleItemPosition(),
                    )
                }
            },
        )
        recycler.tapListener = { event ->
            val viewPosition = IntArray(2)
            recycler.getLocationOnScreen(viewPosition)
            val viewPositionRelativeToWindow = IntArray(2)
            recycler.getLocationInWindow(viewPositionRelativeToWindow)
            val pos = Offset(
                (event.rawX - viewPosition[0] + viewPositionRelativeToWindow[0]) / recycler.width,
                (event.rawY - viewPosition[1] + viewPositionRelativeToWindow[1]) / recycler.originalHeight,
            )
            activity.onViewerTap(pos)
        }
        recycler.longTapListener = { event ->
            val item = recycler.findChildViewUnder(event.x, event.y)
                ?.let { adapter.items.getOrNull(recycler.getChildAdapterPosition(it)) }
            activity.onLongTap(item as? ReaderPage)
        }

        settingsViewModel.general.collectChanges(scope) { old, new ->
            if (old != null && old.theme != new.theme) {
                ActivityCompat.recreate(activity)
            }
        }
        settingsViewModel.longStrip.collectChanges(scope) { old, new ->
            if (old != null && old.cropBorders != new.cropBorders) {
                refreshAdapter()
            }
            if (old?.zoomOutDisabled != new.zoomOutDisabled) {
                frame.zoomOutDisabled = new.zoomOutDisabled
            }
        }
        val sidePaddingSetting = settingsViewModel.viewerSidePadding
        recycler.sidePadding = sidePaddingSetting.value
        sidePaddingSetting.collectChanges(scope) { old, new ->
            if (old != null) {
                recycler.sidePadding = new
                refreshAdapter()
            }
        }
        settingsViewModel.simpleLongStrip.collectChanges(scope) { old, new ->
            if (old != null && old.page != new.page) {
                refreshAdapter()
            }
            if (old?.doubleTapZoom != new.doubleTapZoom) {
                frame.doubleTapZoom = new.doubleTapZoom
            }
        }

        frame.layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
        frame.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        frame.addView(recycler)
    }

    /** The page images' colours, for pages bound later - see [LocalPageColorFilter]. */
    var pageColorFilter: ColorFilter? = null
        private set

    /** Every page view made, as the recycler's cached ones are neither children nor always bound again. */
    private val pageViews = Collections.newSetFromMap(WeakHashMap<ReaderPageImageView, Boolean>())

    fun onPageViewCreated(view: ReaderPageImageView) {
        pageViews += view
    }

    @Composable
    override fun Content(modifier: Modifier) {
        val filter = LocalPageColorFilter.current
        val pageFilter = remember(filter) { filter?.asAndroidColorFilter() }
        SideEffect {
            pageColorFilter = pageFilter
            pageViews.forEach { it.pageColorFilter = pageFilter }
        }
        AndroidView(
            factory = { frame },
            modifier = modifier
                .mouseWheelInput(this)
                .chapterSwipe(rememberChapterSwipeState(activity, ::canSwipeChapter)),
        )
    }

    /** Whether the chapter's end, or its start if not [toNext], is on screen with a chapter to go to from there. */
    private fun canSwipeChapter(toNext: Boolean): Boolean {
        // A sideways swipe moves a zoomed page
        if (recycler.isZoomedIn) return false
        val items = adapter.items
        val transition = (if (toNext) items.lastOrNull() else items.firstOrNull()) as? ChapterTransition
        if (transition?.to == null) return false
        // Or at the very end of the pages, with the transition right below the screen
        if (toNext) {
            val last = layoutManager.findLastVisibleItemPosition()
            return last == items.lastIndex ||
                (last == items.lastIndex - 1 && layoutManager.findViewByPosition(last)?.bottom == recycler.height)
        }
        // Or opened at its first page, with the transition right above the screen
        val first = layoutManager.findFirstVisibleItemPosition()
        return first == 0 || (first == 1 && layoutManager.findViewByPosition(1)?.top == 0)
    }

    // The pinch's own step, which zooms around the centre rather than the focus
    override fun zoomBy(factor: Float, focus: Offset) = recycler.onScale(factor)

    override val isScrollable = true

    /** The fraction of a pixel [scrollBy] couldn't scroll yet, as the recycler only scrolls whole ones. */
    private var scrollRemainder = 0f

    override fun scrollBy(distance: Float) {
        isHeldAtEnd = false
        scrollRemainder += distance
        val pixels = scrollRemainder.toInt()
        scrollRemainder -= pixels
        recycler.scrollBy(0, pixels)
    }

    /**
     * Destroys this viewer. Called when leaving the reader or swapping viewers.
     */
    override fun destroy() {
        super.destroy()
        activity.unregisterComponentCallbacks(memoryCallbacks)
        scope.cancel()
        pageCache.pause()
    }

    /**
     * Tells this viewer to set the given [chapters] as active.
     */
    override fun setChapters(chapters: ViewerChapters) {
        nextPages = chapters.nextChapter?.pages.orEmpty().take(NEXT_CHAPTER_PAGES)
        pageCache.setPages(chapters.currChapter.pages.orEmpty() + nextPages)
        adapter.setChapters(chapters)
        loadNextPagesNearEnd()

        if (recycler.isGone) {
            logcat { "Recycler first layout" }
            val pages = chapters.currChapter.pages ?: return
            moveToPage(pages[min(chapters.currChapter.requestedPage, pages.lastIndex)])
            recycler.isVisible = true
        }
    }

    /**
     * Tells this viewer to move to the given [page].
     */
    override fun moveToPage(page: ReaderPage) {
        isHeldAtEnd = false
        val position = adapter.items.indexOf(page)
        if (position != -1) {
            pageCache.setCurrent(page)
            layoutManager.scrollToPositionWithOffset(position, 0)
            if (layoutManager.findLastEndVisibleItemPosition() == -1) {
                onScrolled(pos = position)
            }
        } else {
            logcat { "Page $page not found in adapter" }
        }
    }

    /** Whether to stay at the end while the pages above it load and grow, until scrolled. */
    private var isHeldAtEnd = false

    override suspend fun moveToEnd(chapter: ReaderChapter) {
        val page = chapter.pages?.lastOrNull() ?: return
        val position = adapter.items.indexOf(page)
        if (position == -1) return
        pageCache.setCurrent(page)
        try {
            // Usually takes a moment, and then the page is there from the start
            val _ = withTimeoutOrNull(PAGE_WAIT_MS) { pageCache.load(page) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR, e)
        }
        onScrolled(pos = position)
        isHeldAtEnd = true
        scrollToEnd()
    }

    private fun scrollToEnd() {
        // The transition goes right below the screen, which the pages then fill from their end
        layoutManager.scrollToPositionWithOffset(adapter.items.lastIndex, recycler.height)
    }

    /** Called when the image of a page already in the list is shown, which changes its height. */
    fun onPageShown() {
        if (isHeldAtEnd) scrollToEnd()
    }

    private fun onScrolled(pos: Int? = null) {
        val previous = tracker.currentPage
        tracker.onScrolled(pos ?: layoutManager.findLastEndVisibleItemPosition())
        val current = tracker.currentPage as? ReaderPage ?: return
        if (current !== previous) {
            pageCache.setCurrent(current)
            loadNextPagesNearEnd()
        }
    }

    /** The next chapter's first pages, which are loaded near the end of this one so they're there when swiping to it. */
    private var nextPages: List<ReaderPage> = emptyList()

    private fun loadNextPagesNearEnd() {
        val current = tracker.currentPage as? ReaderPage ?: return
        if (current.chapter != webtoonItems.currentChapter) return
        if (current.chapter.pages.orEmpty().size - current.number >= NEXT_CHAPTER_LOAD_RANGE) return
        nextPages.filter { it.status == Page.State.Queue }.forEach { page ->
            scope.launch(Dispatchers.IO) { page.chapter.pageLoader?.loadPage(page) }
        }
    }

    /** Returns the image of [page] as it's to be shown, or null if it has none yet. */
    suspend fun readPage(page: ReaderPage): BufferedSource? {
        val stream = page.stream ?: return null
        val buffer = withContext(Dispatchers.IO) { stream().use { Buffer().readFrom(it) } }
        // Splitting and merging decode the image, which is CPU work
        return withContext(Dispatchers.Default) { simpleLongStrip.page.processStripImage(buffer) }
    }

    private suspend fun decodePage(page: ReaderPage): ImageDecoder.StripsImage? {
        val source = readPage(page) ?: return null
        if (withContext(Dispatchers.Default) { ImageUtil.isAnimatedAndSupported(source) }) return null
        // The list has no width before it's first laid out
        val listWidth = if (recycler.width > 0) recycler.width else activity.resources.displayMetrics.widthPixels
        val width = (listWidth - 2 * recycler.sidePaddingPixels).coerceAtLeast(1)
        val request = ImageRequest.Builder(activity)
            .data(source)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.DISABLED)
            .size(Size(Dimension(width), Dimension.Undefined))
            .precision(Precision.INEXACT)
            .cropBorders(longStrip.cropBorders)
            .webtoonStrips(true)
            .build()
        return when (val result = activity.imageLoader.execute(request)) {
            is SuccessResult -> result.image as ImageDecoder.StripsImage
            is ErrorResult -> throw result.throwable
        }
    }

    /**
     * Scrolls up by [scrollDistance].
     */
    override fun moveBackward() {
        isHeldAtEnd = false
        if (general.usePageTransitions) {
            recycler.smoothScrollBy(0, -scrollDistance)
        } else {
            recycler.scrollBy(0, -scrollDistance)
        }
    }

    /**
     * Scrolls down by [scrollDistance].
     */
    override fun moveForward() {
        isHeldAtEnd = false
        if (general.usePageTransitions) {
            recycler.smoothScrollBy(0, scrollDistance)
        } else {
            recycler.scrollBy(0, scrollDistance)
        }
    }

    /**
     * Notifies adapter of changes around the current page to trigger a relayout in the recycler.
     * Used when an image configuration is changed.
     */
    private fun refreshAdapter() {
        val position = layoutManager.findLastEndVisibleItemPosition()
        pageCache.clear()
        adapter.refresh()
        adapter.notifyItemRangeChanged(
            max(0, position - 3),
            min(position + 3, adapter.itemCount - 1),
        )
    }
}

// Double the cache size to reduce rebinds/recycles incurred by the extra layout space on scroll direction changes
private const val RECYCLER_VIEW_CACHE_SIZE = 4

private const val PAGE_WAIT_MS = 1000L

private const val NEXT_CHAPTER_PAGES = 2
private const val NEXT_CHAPTER_LOAD_RANGE = 5

/** Enough for most chapters as a whole, while leaving the rest of the device's memory to others. */
private fun pageCacheSize(context: Context): Long {
    val memory = ActivityManager.MemoryInfo()
    context.getSystemService<ActivityManager>()?.getMemoryInfo(memory)
    return (memory.totalMem / 8).coerceIn(MIN_PAGE_CACHE_BYTES, MAX_PAGE_CACHE_BYTES)
}

private const val MIN_PAGE_CACHE_BYTES = 128L * 1024 * 1024
private const val MAX_PAGE_CACHE_BYTES = 1024L * 1024 * 1024
