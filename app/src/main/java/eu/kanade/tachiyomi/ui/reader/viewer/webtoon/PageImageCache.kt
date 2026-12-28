package eu.kanade.tachiyomi.ui.reader.viewer.webtoon

import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat

/**
 * Keeps the decoded images of a chapter in memory, so its pages are there as soon as they're scrolled to. Pages are
 * decoded once they have downloaded, nearest to the current one first, until they take [maxBytes].
 *
 * Confined to the thread of [scope].
 *
 * @param sizeOf how many bytes an image takes.
 * @param free frees an image that's no longer needed.
 * @param decode returns the image of a page, or null for one that can't be kept here, like an animated one.
 */
class PageImageCache<T : Any>(
    private val scope: CoroutineScope,
    private val maxBytes: Long,
    private val sizeOf: (T) -> Long,
    private val free: (T) -> Unit,
    private val decode: suspend (ReaderPage) -> T?,
) {

    private var pages: Map<ReaderPage, Int> = emptyMap()
    private var currentIndex = 0

    private val images = HashMap<ReaderPage, T>()
    private val decoding = HashMap<ReaderPage, Deferred<Boolean>>()

    /** Known once decoded, so a page that didn't fit isn't tried again and again. */
    private val sizes = HashMap<ReaderPage, Long>()

    /** Pages not to decode ahead, as they failed or can't be kept. */
    private val skipped = HashSet<ReaderPage>()

    private val shown = mutableListOf<T>()
    private val awaited = mutableListOf<ReaderPage>()

    private val changes = MutableStateFlow(0)
    private var statusJob: Job? = null
    private var generation = 0
    private var isPaused = false

    init {
        repeat(DECODERS) {
            scope.launch {
                while (true) {
                    val change = changes.value
                    val page = nextPage()
                    if (page == null) {
                        val _ = changes.first { it != change }
                        continue
                    }
                    try {
                        val _ = startDecoding(page).await()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        logcat(LogPriority.ERROR, e)
                        skipped += page
                    }
                }
            }
        }
    }

    /** Sets the [pages] to keep, in reading order, and frees the others. */
    fun setPages(pages: List<ReaderPage>) {
        if (pages == this.pages.keys.toList()) return
        this.pages = pages.withIndex().associate { (index, page) -> page to index }
        statusJob?.cancel()
        statusJob = scope.launch {
            pages.forEach { page ->
                launch {
                    page.statusFlow.collect {
                        skipped -= page
                        notifyChange()
                    }
                }
            }
        }
        trim()
        notifyChange()
    }

    /** Sets the [page] being read, which the others are decoded and kept around. */
    fun setCurrent(page: ReaderPage) {
        currentIndex = pages[page] ?: return
        isPaused = false
        notifyChange()
    }

    /** Returns the image of [page] if it's there already. */
    fun get(page: ReaderPage): T? = images[page]

    /** Returns the image of [page], decoding it now if needed, or null if it can't be kept here. */
    suspend fun load(page: ReaderPage): T? {
        awaited += page
        try {
            while (true) {
                images[page]?.let { return it }
                val isKept = (decoding[page] ?: startDecoding(page)).await()
                if (!isKept) return null
            }
        } finally {
            awaited -= page
        }
    }

    /** Keeps [image] from being freed until [onHidden]. */
    fun onShown(image: T) {
        shown += image
    }

    fun onHidden(image: T) {
        shown -= image
        if (images.values.none { it === image }) {
            if (shown.none { it === image }) free(image)
        } else {
            trim()
        }
    }

    /** Frees every image, as they would be decoded differently now. */
    fun clear() {
        generation++
        images.values.filter { image -> shown.none { it === image } }.forEach(free)
        images.clear()
        sizes.clear()
        skipped.clear()
        notifyChange()
    }

    /** Frees what isn't on screen, and decodes nothing ahead until another page is read. */
    fun pause() {
        isPaused = true
        images.keys.filterNot(::isPinned).forEach(::evict)
    }

    private fun startDecoding(page: ReaderPage): Deferred<Boolean> {
        val job = scope.async {
            val generation = generation
            try {
                val image = decode(page)
                when {
                    image == null -> skipped += page
                    generation != this@PageImageCache.generation -> free(image)
                    else -> {
                        images[page] = image
                        sizes[page] = sizeOf(image)
                        trim()
                    }
                }
                image != null
            } finally {
                decoding -= page
            }
        }
        decoding[page] = job
        return job
    }

    private fun nextPage(): ReaderPage? {
        if (isPaused) return null
        val page = pages.keys
            .filter { it.status == Page.State.Ready && it !in images && it !in decoding && it !in skipped }
            .minByOrNull(::distance)
            ?: return null
        val size = sizes[page] ?: if (sizes.isEmpty()) 0 else sizes.values.average().toLong()
        if (usedBytes() + size <= maxBytes) return page
        // Worth it only in place of a page further away
        return page.takeIf { images.keys.any { !isPinned(it) && distance(it) > distance(page) } }
    }

    private fun trim() {
        images.keys.filter { it !in pages && !isPinned(it) }.forEach(::evict)
        while (usedBytes() > maxBytes) {
            evict(images.keys.filterNot(::isPinned).maxByOrNull(::distance) ?: return)
        }
    }

    private fun evict(page: ReaderPage) {
        images.remove(page)?.let(free)
    }

    private fun isPinned(page: ReaderPage) = page in awaited || shown.any { it === images[page] }

    private fun usedBytes() = images.values.sumOf(sizeOf)

    /** How far [page] is from being read. Pages behind count double, as reading mostly goes forward. */
    private fun distance(page: ReaderPage): Int {
        val distance = (pages[page] ?: return Int.MAX_VALUE) - currentIndex
        return if (distance >= 0) distance else -distance * 2
    }

    private fun notifyChange() = changes.update { it + 1 }
}

private const val DECODERS = 2
