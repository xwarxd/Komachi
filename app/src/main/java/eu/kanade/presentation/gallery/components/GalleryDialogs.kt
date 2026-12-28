package eu.kanade.presentation.gallery.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import eu.kanade.presentation.gallery.icon
import eu.kanade.presentation.gallery.nameRes
import eu.kanade.presentation.gallery.readingModeSummary
import eu.kanade.presentation.gallery.visualName
import mihon.domain.gallery.model.Gallery
import mihon.domain.gallery.model.GalleryType
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Check
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

/**
 * Creates a gallery, or edits [gallery] when there is one.
 */
@Composable
fun GalleryEditDialog(
    gallery: Gallery?,
    otherNames: List<String>,
    onDismissRequest: () -> Unit,
    onConfirm: (String, GalleryType) -> Unit,
) {
    val nameState = rememberTextFieldState(gallery?.visualName.orEmpty())
    val name = nameState.text.toString().trim()
    var type by rememberSaveable { mutableStateOf(gallery?.type ?: GalleryType.MANGA) }
    val nameAlreadyExists = name in otherNames

    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(
                enabled = name.isNotEmpty() && !nameAlreadyExists,
                onClick = {
                    onConfirm(name, type)
                    onDismissRequest()
                },
            ) {
                Text(text = stringResource(if (gallery == null) MR.strings.action_add else MR.strings.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
        title = {
            Text(
                text = stringResource(
                    if (gallery == null) MR.strings.action_add_gallery else MR.strings.action_edit_gallery,
                ),
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    state = nameState,
                    label = { Text(text = stringResource(MR.strings.name)) },
                    supportingText = {
                        val message = if (nameAlreadyExists) {
                            MR.strings.error_gallery_exists
                        } else {
                            MR.strings.information_required_plain
                        }
                        Text(text = stringResource(message))
                    },
                    isError = nameAlreadyExists,
                    lineLimits = TextFieldLineLimits.SingleLine,
                )
                Text(
                    text = stringResource(MR.strings.gallery_type),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = MaterialTheme.padding.small),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small)) {
                    GalleryType.entries.forEach {
                        FilterChip(
                            selected = it == type,
                            onClick = { type = it },
                            label = { Text(text = stringResource(it.nameRes)) },
                            leadingIcon = { Icon(imageVector = it.icon, contentDescription = null) },
                        )
                    }
                }
                Text(
                    text = type.readingModeSummary(),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
    )
}

@Composable
fun GalleryDeleteDialog(
    gallery: Gallery,
    destination: Gallery,
    onDismissRequest: () -> Unit,
    onDelete: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(
                onClick = {
                    onDelete()
                    onDismissRequest()
                },
            ) {
                Text(text = stringResource(MR.strings.action_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
        title = { Text(text = stringResource(MR.strings.delete_gallery)) },
        text = {
            Text(
                text = stringResource(
                    MR.strings.delete_gallery_confirmation,
                    gallery.visualName,
                    destination.visualName,
                ),
            )
        },
    )
}

/**
 * Picks one of [galleries], given to [onSelect] by id. [selectedId] is marked, unless null.
 */
@Composable
fun GalleryPickerDialog(
    title: String,
    galleries: List<Gallery>,
    selectedId: Long?,
    onDismissRequest: () -> Unit,
    onSelect: (Long) -> Unit,
    onEditGalleries: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            Row(modifier = Modifier.fillMaxWidth()) {
                TextButton(
                    onClick = {
                        onDismissRequest()
                        onEditGalleries()
                    },
                ) {
                    Text(text = stringResource(MR.strings.action_edit_galleries))
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onDismissRequest) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
            }
        },
        title = { Text(text = title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                val select: (Long) -> Unit = {
                    onSelect(it)
                    onDismissRequest()
                }
                galleries.forEach { gallery ->
                    GalleryRow(
                        icon = gallery.type.icon,
                        name = gallery.visualName,
                        isSelected = selectedId == gallery.id,
                        onClick = { select(gallery.id) },
                    )
                }
            }
        },
    )
}

@Composable
private fun GalleryRow(
    icon: ImageVector,
    name: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = MaterialTheme.padding.medium),
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null)
        Text(
            text = name,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (isSelected) {
            Icon(
                imageVector = MaterialSymbols.Rounded.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
