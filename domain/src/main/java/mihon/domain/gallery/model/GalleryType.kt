package mihon.domain.gallery.model

/**
 * What a gallery holds. [code] is what's stored, so it must not change.
 */
enum class GalleryType(val code: Long) {
    MANGA(1),
    WEBTOON(2),
    COMIC(3),
    OTHER(0),
    ;

    companion object {
        fun fromCode(code: Long): GalleryType = entries.find { it.code == code } ?: OTHER
    }
}
