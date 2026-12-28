package mihon.feature.translation

import android.content.Context
import android.graphics.Bitmap
import ca.mpreg.imagedecoder.ImageDecoder
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.download.DownloadProvider
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.loader.ChapterLoader
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import mihon.core.metro.AppCoroutineScope
import mihon.data.cache.ChapterCache
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.ImageUtil
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.MR
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * Gets a chapter's original pages the way the reader does, whether they're downloaded, local or online, as files the
 * translator can read.
 */
@Inject
class ChapterPageFetcher(
    private val context: Context,
    private val downloadManager: DownloadManager,
    private val downloadProvider: DownloadProvider,
    private val chapterCache: ChapterCache,
    private val sourceManager: SourceManager,
    @AppCoroutineScope private val appScope: CoroutineScope,
) {

    suspend fun fetch(
        manga: Manga,
        chapter: Chapter,
        outputDir: File,
        onProgress: (fetched: Int, total: Int) -> Unit,
    ): List<File> {
        val loader = ChapterLoader(
            context = context,
            downloadManager = downloadManager,
            downloadProvider = downloadProvider,
            chapterCache = chapterCache,
            appScope = appScope,
            canLoadAhead = { true },
            isBeingRead = { true },
            manga = manga,
            source = sourceManager.getOrStub(manga.source),
        )
        val readerChapter = ReaderChapter(chapter)
        try {
            loader.loadChapter(readerChapter)
            val pages = readerChapter.pages.orEmpty()
            onProgress(0, pages.size)
            // A few at a time, like the reader, to go easy on the source
            return pages.chunked(PARALLEL_PAGES).flatMap { chunk ->
                val files = coroutineScope {
                    chunk.map { page -> async { fetchPage(readerChapter, page, outputDir) } }.awaitAll()
                }
                onProgress(chunk.last().number, pages.size)
                files
            }
        } finally {
            readerChapter.pageLoader?.recycle()
        }
    }

    private suspend fun fetchPage(chapter: ReaderChapter, page: ReaderPage, outputDir: File): File {
        if (page.status != Page.State.Ready) {
            chapter.pageLoader!!.loadPage(page)
            val result = page.statusFlow.first { it == Page.State.Ready || it is Page.State.Error }
            if (result is Page.State.Error) {
                val reason = result.error.message ?: context.stringResource(MR.strings.unknown_error)
                throw IOException(
                    context.stringResource(MR.strings.translation_error_page, page.number, reason),
                    result.error,
                )
            }
        }
        return withContext(Dispatchers.IO) {
            // Numbered with the same width, so the pages keep their order when sorted by name
            writeTranslatorImage(page.stream!!, outputDir, page.number.toString().padStart(4, '0'))
        }
    }
}

/**
 * Writes an image to [outputDir] in a format the translator can read, converting it if needed.
 */
internal fun writeTranslatorImage(openStream: () -> InputStream, outputDir: File, name: String): File {
    outputDir.mkdirs()
    val type = ImageUtil.findImageType(openStream)
    if (type in TRANSLATOR_IMAGE_TYPES) {
        return File(outputDir, "$name.${type!!.extension}").also { file ->
            openStream().use { input -> file.outputStream().use { input.copyTo(it) } }
        }
    }
    val bitmap = openStream().use { input ->
        ImageDecoder.open(input).use { it.decodeToBitmap(null, 1) }
    }
    return File(outputDir, "$name.png").also { file ->
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        bitmap.recycle()
    }
}

private val TRANSLATOR_IMAGE_TYPES = setOf(
    ImageUtil.ImageType.PNG,
    ImageUtil.ImageType.JPEG,
    ImageUtil.ImageType.WEBP,
    ImageUtil.ImageType.GIF,
)

private const val PARALLEL_PAGES = 4
