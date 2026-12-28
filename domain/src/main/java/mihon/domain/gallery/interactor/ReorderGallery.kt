package mihon.domain.gallery.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import mihon.domain.gallery.repository.GalleryRepository
import tachiyomi.core.common.util.system.logcat

@Inject
class ReorderGallery(
    private val galleryRepository: GalleryRepository,
) {

    /** Whether it worked. */
    suspend fun await(orderedIds: List<Long>): Boolean {
        return try {
            galleryRepository.updateAllOrders(orderedIds)
            true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.ERROR, e)
            false
        }
    }
}
