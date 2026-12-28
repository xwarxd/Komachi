package mihon.data.gallery

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import mihon.domain.gallery.model.Gallery
import mihon.domain.gallery.model.GalleryType
import mihon.domain.gallery.repository.GalleryRepository
import tachiyomi.data.Database
import tachiyomi.data.subscribeToList

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class GalleryRepositoryImpl(
    private val database: Database,
) : GalleryRepository {

    override suspend fun getAll(): List<Gallery> {
        return database.galleryQueries
            .getGalleries(::mapGallery)
            .awaitAsList()
    }

    override fun getAllAsFlow(): Flow<List<Gallery>> {
        return database.galleryQueries
            .getGalleries(::mapGallery)
            .subscribeToList()
    }

    override suspend fun getByMangaId(mangaId: Long): Gallery {
        return database.galleryQueries
            .getGalleryByMangaId(mangaId, ::mapGallery)
            .awaitAsOne()
    }

    override suspend fun getMangaGalleries(): Map<Long, Long> {
        return database.manga_galleryQueries
            .getMangaGalleries(::Pair)
            .awaitAsList()
            .toMap()
    }

    override fun getMangaGalleriesAsFlow(): Flow<Map<Long, Long>> {
        return database.manga_galleryQueries
            .getMangaGalleries(::Pair)
            .subscribeToList()
            .map { it.toMap() }
    }

    override suspend fun insert(name: String, type: GalleryType) {
        database.galleryQueries.insert(name = name, type = type.code)
    }

    override suspend fun update(galleryId: Long, name: String, type: GalleryType) {
        database.galleryQueries.update(name = name, type = type.code, id = galleryId)
    }

    override suspend fun updateAllOrders(orderedIds: List<Long>) {
        database.transaction {
            val current = getAll().map { it.id }
            val ids = orderedIds.filter { it in current } + current.filterNot { it in orderedIds }
            // The order is unique, so every gallery first leaves the range the new positions are in
            ids.forEachIndexed { index, galleryId ->
                database.galleryQueries.updateOrder(order = -index - 1L, id = galleryId)
            }
            ids.forEachIndexed { index, galleryId ->
                database.galleryQueries.updateOrder(order = index.toLong(), id = galleryId)
            }
        }
    }

    override suspend fun delete(galleryId: Long) {
        database.transaction {
            if (galleryId != Gallery.MAIN_ID) {
                database.galleryQueries.delete(id = galleryId)
                return@transaction
            }

            val next = getAll().firstOrNull { it.id != Gallery.MAIN_ID } ?: error("The only gallery can't be deleted")
            // Deleting it leaves its entries without a gallery of their own, so in the main one
            database.galleryQueries.delete(id = next.id)
            database.galleryQueries.update(name = next.name, type = next.type.code, id = Gallery.MAIN_ID)
            database.galleryQueries.updateOrder(order = next.order, id = Gallery.MAIN_ID)
        }
    }

    override suspend fun setMangaGallery(mangaIds: List<Long>, galleryId: Long) {
        database.transaction {
            mangaIds.forEach { mangaId ->
                if (galleryId == Gallery.MAIN_ID) {
                    database.manga_galleryQueries.deleteByMangaId(mangaId)
                } else {
                    database.manga_galleryQueries.upsert(mangaId = mangaId, galleryId = galleryId)
                }
            }
        }
    }

    private fun mapGallery(
        id: Long,
        name: String,
        type: Long,
        order: Long,
    ): Gallery {
        return Gallery(
            id = id,
            name = name,
            type = GalleryType.fromCode(type),
            order = order,
        )
    }
}
