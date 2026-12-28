package mihon.domain.gallery.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import mihon.domain.gallery.repository.GalleryRepository

/**
 * Gallery ids by manga id. A manga in the main gallery is left out.
 */
@Inject
class GetMangaGalleries(
    private val galleryRepository: GalleryRepository,
) {

    fun subscribe(): Flow<Map<Long, Long>> = galleryRepository.getMangaGalleriesAsFlow()

    suspend fun await(): Map<Long, Long> = galleryRepository.getMangaGalleries()
}
