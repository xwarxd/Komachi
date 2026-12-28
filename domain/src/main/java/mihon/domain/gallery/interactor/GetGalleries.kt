package mihon.domain.gallery.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import mihon.domain.gallery.model.Gallery
import mihon.domain.gallery.repository.GalleryRepository

@Inject
class GetGalleries(
    private val galleryRepository: GalleryRepository,
) {

    fun subscribe(): Flow<List<Gallery>> = galleryRepository.getAllAsFlow()

    suspend fun await(): List<Gallery> = galleryRepository.getAll()

    suspend fun await(mangaId: Long): Gallery = galleryRepository.getByMangaId(mangaId)
}
