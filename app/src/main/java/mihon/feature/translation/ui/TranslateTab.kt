package mihon.feature.translation.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.content.getSystemService
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import eu.kanade.tachiyomi.util.system.toast
import mihon.core.translator.BubbleChanges
import mihon.core.translator.BubbleTranslation
import mihon.core.translator.TranslationProject
import mihon.feature.translation.TranslationSettings
import mihon.feature.translation.TranslationSettingsStore
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Close
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

@Composable
internal fun TranslateTab(
    project: TranslationProject,
    settings: TranslationSettingsStore.State,
    reply: String,
    replyReport: String?,
    isBusy: Boolean,
    contentPadding: PaddingValues,
    viewModel: TranslationProjectViewModel,
    onOpenSettings: () -> Unit,
) {
    val usesGemini = settings.settings.usesGemini
    var isConfirmingClear by rememberSaveable { mutableStateOf(false) }
    val bubbleIds = remember(project) { project.pages.flatMap { it.bubbleIds } }

    LazyColumn(
        contentPadding = contentPadding,
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Column(
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                modifier = Modifier.padding(horizontal = MaterialTheme.padding.medium),
            ) {
                ModeChips(usesGemini = usesGemini, onSelect = viewModel::setMode)
                if (usesGemini) {
                    GeminiControls(
                        settings = settings,
                        hasTranslations = project.translations.values.any { it.renders },
                        isBusy = isBusy,
                        onTranslate = viewModel::translateWithGemini,
                        onOpenSettings = onOpenSettings,
                    )
                } else {
                    ReplyControls(reply = reply, report = replyReport, isBusy = isBusy, viewModel = viewModel)
                }
            }
        }
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(
                    start = MaterialTheme.padding.medium,
                    top = MaterialTheme.padding.medium,
                    end = MaterialTheme.padding.small,
                ),
            ) {
                Text(
                    text = stringResource(
                        MR.strings.translation_bubbles_translated,
                        project.translated,
                        project.bubbles.size,
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { isConfirmingClear = true },
                    enabled = !isBusy && project.translations.isNotEmpty(),
                ) {
                    Text(text = stringResource(MR.strings.translation_clear_all))
                }
            }
        }
        items(items = bubbleIds, key = { it }) { id ->
            BubbleItem(
                id = id,
                translation = project.translations[id],
                isBusy = isBusy,
                onClick = { viewModel.openBubble(id) },
                onClear = {
                    viewModel.changeBubble(id, BubbleChanges(translation = "", clear = true))
                },
            )
        }
    }

    if (isConfirmingClear) {
        ConfirmDialog(
            title = stringResource(MR.strings.translation_clear_all_title),
            text = stringResource(MR.strings.translation_clear_all_summary),
            confirmLabel = stringResource(MR.strings.translation_clear_all),
            onConfirm = viewModel::clearTranslations,
            onDismissRequest = { isConfirmingClear = false },
        )
    }
}

@Composable
internal fun ModeChips(usesGemini: Boolean, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small)) {
        FilterChip(
            selected = usesGemini,
            onClick = { onSelect(TranslationSettings.MODE_GEMINI) },
            label = { Text(text = stringResource(MR.strings.translation_mode_gemini)) },
        )
        FilterChip(
            selected = !usesGemini,
            onClick = { onSelect(TranslationSettings.MODE_MANUAL) },
            label = { Text(text = stringResource(MR.strings.translation_mode_chat)) },
        )
    }
}

@Composable
private fun GeminiControls(
    settings: TranslationSettingsStore.State,
    hasTranslations: Boolean,
    isBusy: Boolean,
    onTranslate: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var isConfirming by rememberSaveable { mutableStateOf(false) }
    if (!settings.hasApiKey) {
        TextPreferenceWidget(
            title = stringResource(MR.strings.translation_add_key),
            subtitle = stringResource(MR.strings.translation_add_key_summary),
            onPreferenceClick = onOpenSettings,
        )
    }
    Text(
        text = stringResource(
            MR.strings.translation_gemini_help,
            settings.settings.targetLanguage,
            settings.settings.geminiModel,
        ),
        style = MaterialTheme.typography.bodyMedium,
    )
    Button(
        onClick = { if (hasTranslations) isConfirming = true else onTranslate() },
        enabled = !isBusy && settings.hasApiKey,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(
                if (hasTranslations) {
                    MR.strings.translation_translate_again
                } else {
                    MR.strings.translation_translate_gemini
                },
            ),
        )
    }
    if (isConfirming) {
        ConfirmDialog(
            title = stringResource(MR.strings.translation_translate_again),
            text = stringResource(MR.strings.translation_translate_again_summary),
            confirmLabel = stringResource(MR.strings.action_translate),
            onConfirm = onTranslate,
            onDismissRequest = { isConfirming = false },
        )
    }
}

@Composable
private fun ReplyControls(
    reply: String,
    report: String?,
    isBusy: Boolean,
    viewModel: TranslationProjectViewModel,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var isAskingLink by rememberSaveable { mutableStateOf(false) }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importReply(uri)
    }

    Text(text = stringResource(MR.strings.translation_step_send), style = MaterialTheme.typography.titleSmall)
    ShareSheetsButtons(isBusy = isBusy, onShare = viewModel::shareSheets, onCopyPrompt = viewModel::copyPrompt)
    Text(text = stringResource(MR.strings.translation_step_reply), style = MaterialTheme.typography.titleSmall)
    OutlinedTextField(
        value = reply,
        onValueChange = viewModel::setReply,
        placeholder = { Text(text = REPLY_EXAMPLE) },
        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        minLines = 4,
        maxLines = 10,
        modifier = Modifier.fillMaxWidth(),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small)) {
        OutlinedButton(
            onClick = {
                val copied = context.copiedText()
                if (copied.isBlank()) {
                    context.toast(MR.strings.translation_clipboard_empty)
                } else {
                    viewModel.setReply(copied)
                }
            },
        ) {
            Text(text = stringResource(MR.strings.translation_action_paste))
        }
        OutlinedButton(
            onClick = { importFile.launch(arrayOf("application/json", "text/*", "application/octet-stream")) },
            enabled = !isBusy,
        ) {
            Text(text = stringResource(MR.strings.translation_import_file))
        }
        OutlinedButton(onClick = { isAskingLink = true }, enabled = !isBusy) {
            Text(text = stringResource(MR.strings.translation_import_link))
        }
        OutlinedButton(onClick = { viewModel.setReply("") }, enabled = reply.isNotEmpty()) {
            Text(text = stringResource(MR.strings.translation_action_clear))
        }
        OutlinedButton(
            onClick = {
                focusManager.clearFocus()
                viewModel.checkReply(apply = false)
            },
            enabled = !isBusy && reply.isNotBlank(),
        ) {
            Text(text = stringResource(MR.strings.translation_check_reply))
        }
    }
    Button(
        onClick = {
            focusManager.clearFocus()
            viewModel.checkReply(apply = true)
        },
        enabled = !isBusy && reply.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text = stringResource(MR.strings.translation_apply_reply))
    }
    if (report != null) {
        Text(text = report, style = MaterialTheme.typography.bodySmall)
    }

    if (isAskingLink) {
        LinkDialog(
            initial = remember { context.copiedText().trim().takeIf { DPASTE_LINK.matches(it) }.orEmpty() },
            onConfirm = viewModel::importReplyFrom,
            onDismissRequest = { isAskingLink = false },
        )
    }
}

@Composable
private fun LinkDialog(
    initial: String,
    onConfirm: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var link by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(text = stringResource(MR.strings.translation_import_link_title)) },
        text = {
            OutlinedTextField(
                value = link,
                onValueChange = { link = it },
                placeholder = { Text(text = "https://dpaste.com/…") },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(link)
                    onDismissRequest()
                },
                enabled = link.isNotBlank(),
            ) {
                Text(text = stringResource(MR.strings.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
    )
}

@Composable
internal fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(text = title) },
        text = { Text(text = text) },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm()
                    onDismissRequest()
                },
            ) {
                Text(text = confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
    )
}

@Composable
private fun BubbleItem(
    id: String,
    translation: BubbleTranslation?,
    isBusy: Boolean,
    onClick: () -> Unit,
    onClear: () -> Unit,
) {
    val renders = translation?.renders == true
    ListItem(
        leadingContent = { Text(text = id, style = MaterialTheme.typography.labelLarge) },
        content = {
            Text(
                text = when {
                    translation == null || !renders -> stringResource(MR.strings.translation_bubble_untranslated)
                    translation.eraseOnly -> stringResource(MR.strings.translation_erase_only)
                    else -> translation.translation
                },
                color = if (renders) Color.Unspecified else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = translation?.originalText?.takeIf { it.isNotEmpty() }?.let {
            { Text(text = it, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        },
        trailingContent = if (renders) {
            {
                IconButton(onClick = onClear, enabled = !isBusy) {
                    Icon(
                        imageVector = MaterialSymbols.Rounded.Close,
                        contentDescription = stringResource(MR.strings.translation_clear_bubble),
                    )
                }
            }
        } else {
            null
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

private fun Context.copiedText(): String =
    getSystemService<ClipboardManager>()?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()

private val DPASTE_LINK = """(https?://)?(www\.)?dpaste\.com/\S+""".toRegex()
private const val REPLY_EXAMPLE = """{"translations": [{"id": "B001", …}]}"""
