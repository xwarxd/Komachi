package eu.kanade.tachiyomi.ui.gallery

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.gallery.GalleryScreen
import eu.kanade.presentation.gallery.components.GalleryDeleteDialog
import eu.kanade.presentation.gallery.components.GalleryEditDialog
import eu.kanade.presentation.gallery.visualName
import eu.kanade.tachiyomi.util.system.toast
import mihon.core.navigation.LocalNavigator
import mihon.domain.gallery.model.Gallery
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.screens.LoadingScreen

@Composable
fun GalleryScreen() {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val viewModel = metroViewModel<GalleryViewModel>()

    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.errors.collect { context.toast(MR.strings.internal_error) }
    }

    val successState = state as? GalleryScreenState.Success
    if (successState == null) {
        LoadingScreen()
        return
    }

    GalleryScreen(
        state = successState,
        onClickCreate = { viewModel.showDialog(GalleryDialog.Create) },
        onClickEdit = { viewModel.showDialog(GalleryDialog.Edit(it)) },
        onClickDelete = { viewModel.showDialog(GalleryDialog.Delete(it)) },
        onChangeOrder = viewModel::reorder,
        navigateUp = navigator::pop,
    )

    when (val dialog = successState.dialog) {
        null -> {}
        GalleryDialog.Create -> {
            GalleryEditDialog(
                gallery = null,
                otherNames = successState.galleries.map { it.visualName },
                onDismissRequest = viewModel::dismissDialog,
                onConfirm = viewModel::create,
            )
        }
        is GalleryDialog.Edit -> {
            val currentName = dialog.gallery.visualName
            GalleryEditDialog(
                gallery = dialog.gallery,
                otherNames = successState.galleries.filter { it.id != dialog.gallery.id }.map { it.visualName },
                onDismissRequest = viewModel::dismissDialog,
                onConfirm = { name, type ->
                    // The main gallery has no name of its own until it's given another one
                    val newName = if (name == currentName) dialog.gallery.name else name
                    viewModel.update(dialog.gallery.copy(name = newName, type = type))
                },
            )
        }
        is GalleryDialog.Delete -> {
            val isMain = dialog.gallery.id == Gallery.MAIN_ID
            val destination = successState.galleries.find { (it.id == Gallery.MAIN_ID) != isMain }
            if (destination != null) {
                GalleryDeleteDialog(
                    gallery = dialog.gallery,
                    destination = destination,
                    onDismissRequest = viewModel::dismissDialog,
                    onDelete = { viewModel.delete(dialog.gallery) },
                )
            }
        }
    }
}
