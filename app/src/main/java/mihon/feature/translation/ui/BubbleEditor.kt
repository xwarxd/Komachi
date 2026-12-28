package mihon.feature.translation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.more.settings.widget.SwitchPreferenceWidget
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import mihon.core.translator.BubbleChanges
import mihon.core.translator.BubbleTranslation
import mihon.feature.translation.TranslationSettings
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.HeadingItem
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

/** Edits one bubble. Changes are applied when it's closed. */
@Composable
internal fun BubbleEditor(
    id: String,
    isManual: Boolean,
    translation: BubbleTranslation?,
    onDismissRequest: () -> Unit,
    onChange: (BubbleChanges) -> Unit,
    onDelete: () -> Unit,
) {
    // What it was when opened, so lettering a page meanwhile doesn't undo what's typed
    val before = remember(id) { translation ?: BubbleTranslation() }
    val styleBefore = remember(id) { before.style?.let(::TranslationSettings) ?: TranslationSettings.EMPTY }
    var originalText by rememberSaveable(id) { mutableStateOf(before.originalText) }
    var text by rememberSaveable(id) { mutableStateOf(before.translation) }
    var eraseOnly by rememberSaveable(id) { mutableStateOf(before.eraseOnly) }
    var style by remember(id) { mutableStateOf(styleBefore) }
    var isStyleOpen by rememberSaveable(id) { mutableStateOf(false) }

    val applyAndClose = {
        val changes = BubbleChanges(
            translation = text.takeIf { it != before.translation },
            originalText = originalText.takeIf { it != before.originalText },
            eraseOnly = eraseOnly.takeIf { it != before.eraseOnly },
            style = style.values.takeIf { style != styleBefore },
        )
        if (changes != BubbleChanges()) onChange(changes)
        onDismissRequest()
    }

    AdaptiveSheet(onDismissRequest = applyAndClose) {
        Column(
            modifier = Modifier
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(vertical = MaterialTheme.padding.small),
        ) {
            HeadingItem(if (isManual) stringResource(MR.strings.translation_bubble_manual, id) else id)
            OutlinedTextField(
                value = originalText,
                onValueChange = { originalText = it },
                label = { Text(text = stringResource(MR.strings.translation_original_text)) },
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MaterialTheme.padding.medium),
            )
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(text = stringResource(MR.strings.translation_translated_text)) },
                enabled = !eraseOnly,
                minLines = 2,
                maxLines = 6,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MaterialTheme.padding.medium, vertical = MaterialTheme.padding.small),
            )
            SwitchPreferenceWidget(
                title = stringResource(MR.strings.translation_erase_only),
                subtitle = stringResource(MR.strings.translation_erase_only_summary),
                checked = eraseOnly,
                onCheckedChanged = { eraseOnly = it },
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                modifier = Modifier.padding(horizontal = MaterialTheme.padding.medium),
            ) {
                OutlinedButton(
                    onClick = {
                        text = ""
                        eraseOnly = false
                    },
                    enabled = text.isNotEmpty() || eraseOnly,
                ) {
                    Text(text = stringResource(MR.strings.translation_clear_bubble))
                }
                TextButton(
                    onClick = {
                        onDelete()
                        onDismissRequest()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(text = stringResource(MR.strings.translation_delete_bubble))
                }
            }
            TextPreferenceWidget(
                title = stringResource(MR.strings.translation_bubble_style),
                subtitle = stringResource(
                    if (style.isEmpty) {
                        MR.strings.translation_style_same_as_page
                    } else {
                        MR.strings.translation_bubble_style_custom
                    },
                ),
                onPreferenceClick = { isStyleOpen = !isStyleOpen },
            )
            if (isStyleOpen) {
                BubbleStyleEditor(style = style, text = text, onChange = { style = it })
            }
            Button(
                onClick = applyAndClose,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(MaterialTheme.padding.medium),
            ) {
                Text(text = stringResource(MR.strings.action_apply))
            }
        }
    }
}
