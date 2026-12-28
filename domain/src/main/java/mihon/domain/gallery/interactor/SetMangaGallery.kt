package mihon.domain.gallery.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.gallery.model.Gallery
import mihon.domain.gallery.repository.GalleryRepository
import tachiyomi.domain.library.service.LibraryPreferences

@Inject
class SetMangaGallery(
    private val galleryRepository: GalleryRepository,
    private val libraryPreferences: LibraryPreferences,
) {

    suspend fun await(mangaIds: List<Long>, galleryId: Long) {
        galleryRepository.setMangaGallery(mangaIds, galleryId)
    }

    /** Moves a manga to the gallery the library is showing, where the user expects what they just added. */
    suspend fun awaitActive(mangaId: Long) {
        val activeId = libraryPreferences.activeGallery.get()
        val galleryId = galleryRepository.getAll().find { it.id == activeId }?.id ?: Gallery.MAIN_ID
        galleryRepository.setMangaGallery(listOf(mangaId), galleryId)
    }
}
