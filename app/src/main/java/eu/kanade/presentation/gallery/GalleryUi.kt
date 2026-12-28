package eu.kanade.presentation.gallery

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import dev.icerock.moko.resources.StringResource
import eu.kanade.domain.gallery.defaultReadingMode
import mihon.domain.gallery.model.Gallery
import mihon.domain.gallery.model.GalleryType
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.AutoStories
import mihon.icons.materialsymbols.rounded.MenuBook
import mihon.icons.materialsymbols.rounded.PhotoLibrary
import mihon.icons.materialsymbols.rounded.ViewDay
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

val Gallery.visualName: String
    @Composable
    get() = name.ifEmpty { stringResource(MR.strings.gallery_main) }

val GalleryType.nameRes: StringResource
    get() = when (this) {
        GalleryType.MANGA -> MR.strings.gallery_type_manga
        GalleryType.WEBTOON -> MR.strings.gallery_type_webtoon
        GalleryType.COMIC -> MR.strings.gallery_type_comic
        GalleryType.OTHER -> MR.strings.gallery_type_other
    }

val GalleryType.icon: ImageVector
    get() = when (this) {
        GalleryType.MANGA -> MaterialSymbols.Rounded.MenuBook
        GalleryType.WEBTOON -> MaterialSymbols.Rounded.ViewDay
        GalleryType.COMIC -> MaterialSymbols.Rounded.AutoStories
        GalleryType.OTHER -> MaterialSymbols.Rounded.PhotoLibrary
    }

@Composable
fun GalleryType.readingModeSummary(): String {
    val readingMode = defaultReadingMode ?: return stringResource(MR.strings.gallery_type_summary_default)
    return stringResource(MR.strings.gallery_type_summary, stringResource(readingMode.stringRes))
}
