package mihon.domain.gallery.model

/**
 * A separate section of the library, holding entries of one [type]. The main one has an empty [name] until the user
 * gives it one.
 */
data class Gallery(
    val id: Long,
    val name: String,
    val type: GalleryType,
    val order: Long,
) {

    companion object {
        /** The main gallery, of every manga that isn't set to be in another one. It always exists. */
        const val MAIN_ID = 0L
    }
}
