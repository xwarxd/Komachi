package eu.kanade.tachiyomi.ui.reader.viewer.webtoon

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import eu.kanade.tachiyomi.ui.reader.model.ChapterTransition
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.ui.reader.model.ViewerChapters

/**
 * Items of a webtoon viewer, where [ViewerChapters] updates are posted.
 */
class WebtoonItems {

    /**
     * List of currently set items.
     */
    var items: List<Any> by mutableStateOf(emptyList())
        private set

    var currentChapter: ReaderChapter? = null
        private set

    /**
     * Updates the items with the current one of the given [chapters], between its transitions. The other chapters'
     * pages are left out, so a long scroll can't run into them.
     */
    fun setChapters(chapters: ViewerChapters) {
        currentChapter = chapters.currChapter
        items = buildList {
            add(ChapterTransition.Prev(chapters.currChapter, chapters.prevChapter))
            addAll(chapters.currChapter.pages.orEmpty())
            add(ChapterTransition.Next(chapters.currChapter, chapters.nextChapter))
        }
    }
}
