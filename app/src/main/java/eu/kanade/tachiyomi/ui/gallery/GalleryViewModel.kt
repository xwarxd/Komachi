package eu.kanade.tachiyomi.ui.gallery

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mihon.core.metro.AppCoroutineScope
import mihon.domain.gallery.interactor.CreateGallery
import mihon.domain.gallery.interactor.DeleteGallery
import mihon.domain.gallery.interactor.GetGalleries
import mihon.domain.gallery.interactor.ReorderGallery
import mihon.domain.gallery.interactor.UpdateGallery
import mihon.domain.gallery.model.Gallery
import mihon.domain.gallery.model.GalleryType
import kotlin.time.Duration.Companion.seconds

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class GalleryViewModel(
    @AppCoroutineScope private val appScope: CoroutineScope,
    private val getGalleries: GetGalleries,
    private val createGallery: CreateGallery,
    private val updateGallery: UpdateGallery,
    private val reorderGallery: ReorderGallery,
    private val deleteGallery: DeleteGallery,
) : ViewModel() {

    private val _errors = Channel<Unit>(Channel.CONFLATED)

    /** Emits when a change couldn't be saved. */
    val errors = _errors.receiveAsFlow()

    private val dialog = MutableStateFlow<GalleryDialog?>(null)

    val state: StateFlow<GalleryScreenState> = combine(
        getGalleries.subscribe(),
        dialog,
        GalleryScreenState::Success,
    )
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), GalleryScreenState.Loading)

    fun create(name: String, type: GalleryType) = save { createGallery.await(name, type) }

    fun update(gallery: Gallery) = save { updateGallery.await(gallery) }

    fun reorder(orderedIds: List<Long>) = save { reorderGallery.await(orderedIds) }

    fun delete(gallery: Gallery) = save { deleteGallery.await(gallery.id) }

    private fun save(block: suspend () -> Boolean) {
        viewModelScope.launch {
            // The change finishes even if the screen is left while it runs
            val succeeded = appScope.async { block() }.await()
            if (!succeeded) _errors.send(Unit)
        }
    }

    fun showDialog(dialog: GalleryDialog) {
        this.dialog.update { dialog }
    }

    fun dismissDialog() {
        dialog.update { null }
    }
}

sealed interface GalleryDialog {
    data object Create : GalleryDialog
    data class Edit(val gallery: Gallery) : GalleryDialog
    data class Delete(val gallery: Gallery) : GalleryDialog
}

sealed interface GalleryScreenState {

    @Immutable
    data object Loading : GalleryScreenState

    @Immutable
    data class Success(
        val galleries: List<Gallery>,
        val dialog: GalleryDialog? = null,
    ) : GalleryScreenState
}
