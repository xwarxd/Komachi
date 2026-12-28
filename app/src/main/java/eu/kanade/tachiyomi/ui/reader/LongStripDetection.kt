package eu.kanade.tachiyomi.ui.reader

import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import kotlinx.coroutines.flow.first
import okio.buffer
import okio.source
import tachiyomi.core.common.util.system.ImageUtil
import java.io.InputStream

/**
 * Whether most of the pages the reader opens at are tall, as in a webtoon cut into images. Waits for them to load.
 *
 * One tall page isn't enough, since a chapter may have one for its credits, and neither is one that isn't, since a
 * webtoon may start with a cover.
 */
internal suspend fun isLongStrip(
    pages: List<ReaderPage>,
    firstPage: Int,
    isTall: (InputStream) -> Boolean = { ImageUtil.isTallImage(it.source().buffer()) },
): Boolean {
    val sample = pages.drop(firstPage).take(SAMPLE_SIZE)
    // Too close to the chapter's end to tell
    if (sample.size < minOf(SAMPLE_SIZE, pages.size)) return false

    val majority = sample.size / 2 + 1
    var tallPages = 0
    for (page in sample) {
        val _ = page.statusFlow.first { it == Page.State.Ready }
        if (page.stream!!().use(isTall)) tallPages++
        if (tallPages == majority) return true
    }
    return false
}

private const val SAMPLE_SIZE = 3
