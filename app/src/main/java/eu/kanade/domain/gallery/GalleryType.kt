package eu.kanade.domain.gallery

import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import mihon.domain.gallery.model.GalleryType

/** What entries without a reading mode of their own open in, null for the app's default. */
val GalleryType.defaultReadingMode: ReadingMode?
    get() = when (this) {
        GalleryType.WEBTOON -> ReadingMode.WEBTOON
        GalleryType.COMIC -> ReadingMode.LEFT_TO_RIGHT
        // Not right to left for manga, as the app's default is already the user's pick for it
        GalleryType.MANGA, GalleryType.OTHER -> null
    }
