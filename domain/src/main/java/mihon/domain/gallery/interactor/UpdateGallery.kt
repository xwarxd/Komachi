package mihon.domain.gallery.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import mihon.domain.gallery.model.Gallery
import mihon.domain.gallery.repository.GalleryRepository
import tachiyomi.core.common.util.system.logcat

@Inject
class UpdateGallery(
    private val galleryRepository: GalleryRepository,
) {

    /** Whether it worked. */
    suspend fun await(gallery: Gallery): Boolean {
        return try {
            galleryRepository.update(gallery.id, gallery.name, gallery.type)
            true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.ERROR, e)
            false
        }
    }
}
