package mihon.domain.gallery.repository

import kotlinx.coroutines.flow.Flow
import mihon.domain.gallery.model.Gallery
import mihon.domain.gallery.model.GalleryType

interface GalleryRepository {

    suspend fun getAll(): List<Gallery>

    fun getAllAsFlow(): Flow<List<Gallery>>

    suspend fun getByMangaId(mangaId: Long): Gallery

    /** Gallery ids by manga id, without the manga in the main gallery. */
    suspend fun getMangaGalleries(): Map<Long, Long>

    fun getMangaGalleriesAsFlow(): Flow<Map<Long, Long>>

    suspend fun insert(name: String, type: GalleryType)

    suspend fun update(galleryId: Long, name: String, type: GalleryType)

    suspend fun updateAllOrders(orderedIds: List<Long>)

    /**
     * Deletes a gallery, which moves its entries to the main one. When it's the main one, the first of the others takes
     * its place. Fails for the only gallery.
     */
    suspend fun delete(galleryId: Long)

    suspend fun setMangaGallery(mangaIds: List<Long>, galleryId: Long)
}
