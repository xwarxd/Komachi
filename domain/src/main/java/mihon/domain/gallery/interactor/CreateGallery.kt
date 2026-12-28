package mihon.domain.gallery.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import mihon.domain.gallery.model.GalleryType
import mihon.domain.gallery.repository.GalleryRepository
import tachiyomi.core.common.util.system.logcat

@Inject
class CreateGallery(
    private val galleryRepository: GalleryRepository,
) {

    /** Whether it worked. */
    suspend fun await(name: String, type: GalleryType): Boolean {
        return try {
            galleryRepository.insert(name, type)
            true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.ERROR, e)
            false
        }
    }
}
