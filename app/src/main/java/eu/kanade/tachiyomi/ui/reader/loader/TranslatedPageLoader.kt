package eu.kanade.tachiyomi.ui.reader.loader

import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import mihon.core.translator.TranslationEngine
import mihon.feature.translation.ChapterTranslation
import java.io.File

/**
 * Loader used to load a chapter's translated pages, and the original ones where nothing was translated.
 */
internal class TranslatedPageLoader(
    val translation: ChapterTranslation,
    private val engine: TranslationEngine,
) : PageLoader() {

    override var isLocal: Boolean = true

    override suspend fun getPages(): List<ReaderPage> {
        return engine.openProject(translation.work).pages.mapIndexed { index, page ->
            val file = File(page.rendered ?: page.source)
            ReaderPage(index) { file.inputStream() }.apply {
                status = Page.State.Ready
            }
        }
    }
}
