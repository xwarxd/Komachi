package eu.kanade.tachiyomi.data.backup.create.creators

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.backup.models.BackupGallery
import mihon.domain.gallery.interactor.GetGalleries
import mihon.domain.gallery.model.Gallery

@Inject
class GalleriesBackupCreator(
    private val getGalleries: GetGalleries,
) {

    suspend operator fun invoke(): List<BackupGallery> {
        return getGalleries.await()
            .map {
                BackupGallery(
                    name = it.name,
                    type = it.type.code,
                    order = it.order,
                    isMain = it.id == Gallery.MAIN_ID,
                )
            }
    }
}
