package mihon.domain.gallery.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import mihon.domain.gallery.model.Gallery
import mihon.domain.gallery.repository.GalleryRepository
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.library.service.LibraryPreferences

/**
 * Deletes a gallery, which moves its entries to the main one, or to the first of the others when it is the main one.
 */
@Inject
class DeleteGallery(
    private val galleryRepository: GalleryRepository,
    private val libraryPreferences: LibraryPreferences,
) {

    /** Whether it worked. */
    suspend fun await(galleryId: Long): Boolean {
        return try {
            galleryRepository.delete(galleryId)
            // The gallery that takes the place of a deleted main one has its id from then on
            val activeId = libraryPreferences.activeGallery.get()
            if (galleryRepository.getAll().none { it.id == activeId }) {
                libraryPreferences.activeGallery.set(Gallery.MAIN_ID)
            }
            true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.ERROR, e)
            false
        }
    }
}
