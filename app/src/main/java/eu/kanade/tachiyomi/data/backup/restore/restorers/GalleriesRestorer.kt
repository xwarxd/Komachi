package eu.kanade.tachiyomi.data.backup.restore.restorers

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.backup.models.BackupGallery
import mihon.domain.gallery.interactor.CreateGallery
import mihon.domain.gallery.interactor.GetGalleries
import mihon.domain.gallery.interactor.ReorderGallery
import mihon.domain.gallery.interactor.UpdateGallery
import mihon.domain.gallery.model.GalleryType

@Inject
class GalleriesRestorer(
    private val getGalleries: GetGalleries,
    private val createGallery: CreateGallery,
    private val updateGallery: UpdateGallery,
    private val reorderGallery: ReorderGallery,
) {

    suspend operator fun invoke(backupGalleries: List<BackupGallery>) {
        if (backupGalleries.isEmpty()) return

        val existing = getGalleries.await()
        val existingNames = existing.mapTo(HashSet()) { it.name }
        val (backupMain, backupOthers) = backupGalleries.partition { it.isMain }
        backupOthers
            .filter { it.name !in existingNames }
            .sortedBy { it.order }
            .forEach { val _ = createGallery.await(it.name, GalleryType.fromCode(it.type)) }

        // Only galleries nobody set up here take the main one and the order of the backup
        val main = existing.singleOrNull()?.takeIf { it.name.isEmpty() } ?: return
        backupMain.firstOrNull()?.let {
            val _ = updateGallery.await(main.copy(name = it.name, type = GalleryType.fromCode(it.type)))
            val orders = backupOthers.associate { other -> other.name to other.order }
            val orderedIds = getGalleries.await()
                .sortedBy { gallery -> if (gallery.id == main.id) it.order else orders[gallery.name] }
                .map { gallery -> gallery.id }
            val _ = reorderGallery.await(orderedIds)
        }
    }
}
