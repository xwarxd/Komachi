package mihon.feature.translation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import mihon.core.translator.BubbleSheet
import mihon.core.translator.TranslationProject
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import java.io.File

@Composable
internal fun SheetsTab(
    project: TranslationProject,
    parts: Int,
    isBusy: Boolean,
    contentPadding: PaddingValues,
    onChangeParts: (Int) -> Unit,
    onUpdate: () -> Unit,
    onShare: () -> Unit,
    onCopyPrompt: () -> Unit,
    onSave: () -> Unit,
    onOpenSheet: (BubbleSheet) -> Unit,
) {
    LazyColumn(
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (project.sheetsStale) {
            item {
                Card(modifier = Modifier.padding(horizontal = MaterialTheme.padding.medium)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(MaterialTheme.padding.medium),
                    ) {
                        Text(
                            text = stringResource(MR.strings.translation_sheets_outdated),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onUpdate, enabled = !isBusy) {
                            Text(text = stringResource(MR.strings.translation_action_update))
                        }
                    }
                }
            }
        }
        item {
            Column(
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                modifier = Modifier.padding(horizontal = MaterialTheme.padding.medium),
            ) {
                Text(
                    text = stringResource(MR.strings.translation_sheets_help),
                    style = MaterialTheme.typography.bodyMedium,
                )
                ShareSheetsButtons(isBusy = isBusy, onShare = onShare, onCopyPrompt = onCopyPrompt)
            }
        }
        if (project.sheetParts.isNotEmpty()) {
            item {
                ChoiceItem(
                    title = stringResource(MR.strings.translation_split),
                    value = parts,
                    entries = project.sheetParts.toPartEntries(),
                    onValueChange = onChangeParts,
                )
            }
        }
        item {
            Column(modifier = Modifier.padding(horizontal = MaterialTheme.padding.medium)) {
                OutlinedButton(
                    onClick = onSave,
                    enabled = !isBusy && (project.sheets.isNotEmpty() || project.sheetsStale),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = stringResource(MR.strings.translation_save_sheets))
                }
                Text(
                    text = stringResource(MR.strings.translation_save_sheets_summary),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        items(items = project.sheets, key = { it.index }) { sheet ->
            Card(
                onClick = { onOpenSheet(sheet) },
                modifier = Modifier.padding(horizontal = MaterialTheme.padding.medium),
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(File(sheet.file))
                        // The file is written again when the sheets are updated
                        .memoryCacheKey("${sheet.file}:${sheet.updatedAt}")
                        .build(),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(sheet.width.toFloat() / sheet.height),
                )
                Text(
                    text = stringResource(
                        MR.strings.translation_sheet_label,
                        sheet.index + 1,
                        sheet.bubbleIds.size,
                        sheet.bubbleIds.firstOrNull().orEmpty(),
                        sheet.bubbleIds.lastOrNull().orEmpty(),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(MaterialTheme.padding.small),
                )
            }
        }
    }
}

@Composable
internal fun ShareSheetsButtons(isBusy: Boolean, onShare: () -> Unit, onCopyPrompt: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small)) {
        Button(onClick = onShare, enabled = !isBusy, modifier = Modifier.weight(1f)) {
            Text(text = stringResource(MR.strings.translation_share_sheets))
        }
        OutlinedButton(onClick = onCopyPrompt, modifier = Modifier.weight(1f)) {
            Text(text = stringResource(MR.strings.translation_copy_prompt))
        }
    }
}
