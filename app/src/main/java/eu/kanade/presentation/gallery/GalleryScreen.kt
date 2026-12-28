package eu.kanade.presentation.gallery

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import eu.kanade.presentation.category.components.CategoryFloatingActionButton
import eu.kanade.presentation.components.AppBar
import eu.kanade.tachiyomi.ui.gallery.GalleryScreenState
import mihon.domain.gallery.model.Gallery
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Delete
import mihon.icons.materialsymbols.rounded.DragHandle
import mihon.icons.materialsymbols.rounded.Edit
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.components.material.topSmallPaddingValues
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.plus

@Composable
fun GalleryScreen(
    state: GalleryScreenState.Success,
    onClickCreate: () -> Unit,
    onClickEdit: (Gallery) -> Unit,
    onClickDelete: (Gallery) -> Unit,
    onChangeOrder: (List<Long>) -> Unit,
    navigateUp: () -> Unit,
) {
    val lazyListState = rememberLazyListState()
    Scaffold(
        topBar = { scrollBehavior ->
            AppBar(
                title = stringResource(MR.strings.galleries),
                navigateUp = navigateUp,
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            CategoryFloatingActionButton(
                lazyListState = lazyListState,
                onCreate = onClickCreate,
            )
        },
    ) { paddingValues ->
        GalleryContent(
            galleries = state.galleries,
            lazyListState = lazyListState,
            paddingValues = paddingValues,
            onClickEdit = onClickEdit,
            onClickDelete = onClickDelete,
            onChangeOrder = onChangeOrder,
        )
    }
}

@Composable
private fun GalleryContent(
    galleries: List<Gallery>,
    lazyListState: LazyListState,
    paddingValues: PaddingValues,
    onClickEdit: (Gallery) -> Unit,
    onClickDelete: (Gallery) -> Unit,
    onChangeOrder: (List<Long>) -> Unit,
) {
    val galleriesState = remember { galleries.toMutableStateList() }
    val reorderableState = rememberReorderableLazyListState(lazyListState, paddingValues) { from, to ->
        galleriesState.add(to.index, galleriesState.removeAt(from.index))
        onChangeOrder(galleriesState.map { it.id })
    }

    LaunchedEffect(galleries) {
        if (!reorderableState.isAnyItemDragging) {
            galleriesState.clear()
            galleriesState.addAll(galleries)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = lazyListState,
        contentPadding = paddingValues +
            topSmallPaddingValues +
            PaddingValues(horizontal = MaterialTheme.padding.medium),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
    ) {
        items(
            items = galleriesState,
            key = { it.id },
        ) { gallery ->
            ReorderableItem(reorderableState, gallery.id) {
                GalleryListItem(
                    modifier = Modifier.animateItem(),
                    gallery = gallery,
                    canDelete = galleriesState.size > 1,
                    onEdit = { onClickEdit(gallery) },
                    onDelete = { onClickDelete(gallery) },
                )
            }
        }
    }
}

@Composable
private fun ReorderableCollectionItemScope.GalleryListItem(
    gallery: Gallery,
    canDelete: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onEdit)
                .padding(vertical = MaterialTheme.padding.small)
                .padding(
                    start = MaterialTheme.padding.small,
                    end = MaterialTheme.padding.medium,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = MaterialSymbols.Rounded.DragHandle,
                contentDescription = null,
                modifier = Modifier
                    .padding(MaterialTheme.padding.medium)
                    .draggableHandle(),
            )
            Icon(
                imageVector = gallery.type.icon,
                contentDescription = null,
                modifier = Modifier.padding(end = MaterialTheme.padding.medium),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(text = gallery.visualName)
                Text(
                    text = stringResource(gallery.type.nameRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Edit,
                    contentDescription = stringResource(MR.strings.action_edit_gallery),
                )
            }
            IconButton(onClick = onDelete, enabled = canDelete) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Delete,
                    contentDescription = stringResource(MR.strings.action_delete),
                )
            }
        }
    }
}
