package mihon.feature.translation.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.more.settings.widget.ListPreferenceWidget
import eu.kanade.presentation.more.settings.widget.SwitchPreferenceWidget
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import kotlinx.coroutines.delay
import mihon.core.translator.TranslatorFonts
import mihon.core.translator.TranslatorOption
import mihon.feature.translation.TranslationSettings
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Refresh
import mihon.icons.materialsymbols.rounded.UploadFile
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.SliderItem
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/** Edits how all pages are lettered, which is part of the translator's settings. */
@Composable
internal fun PageStyleEditor(onReset: () -> Unit) {
    val viewModel = metroViewModel<LetteringViewModel>()
    val state = viewModel.state.collectAsStateWithLifecycle().value ?: return
    val fonts by viewModel.fonts.collectAsStateWithLifecycle()
    val settings = state.settings
    val update = viewModel::updatePageStyle

    Column {
        StylePreview(viewModel, settings)
        val defaultLabel = stringResource(MR.strings.label_default)
        ChoiceItem(
            title = stringResource(MR.strings.translation_style_preset),
            value = null,
            entries = mapOf<String?, String>("" to defaultLabel) + state.options.stylePresets.toEntries(),
            subtitle = stringResource(MR.strings.translation_style_preset_summary),
            onValueChange = { if (it.isNullOrEmpty()) onReset() else viewModel.applyPreset(it) },
        )
        FontItem(
            viewModel = viewModel,
            fonts = fonts,
            path = settings.string(TranslationSettings.FONT),
            defaultLabel = automaticFontLabel(fonts),
            onChange = { path -> update { it.with(TranslationSettings.FONT, path) } },
        )
        val minSize = settings.float(TranslationSettings.FONT_MIN_SIZE, 11f).roundToInt()
        val maxSize = settings.float(TranslationSettings.FONT_MAX_SIZE, 44f).roundToInt()
        SliderItem(
            value = minSize,
            valueRange = 6..90,
            label = stringResource(MR.strings.translation_style_min_size),
            onChange = { size ->
                update {
                    it.with(TranslationSettings.FONT_MIN_SIZE, size)
                        .with(TranslationSettings.FONT_MAX_SIZE, maxOf(size, maxSize))
                }
            },
        )
        SliderItem(
            value = maxSize,
            valueRange = 6..90,
            label = stringResource(MR.strings.translation_style_max_size),
            onChange = { size ->
                update {
                    it.with(TranslationSettings.FONT_MAX_SIZE, size)
                        .with(TranslationSettings.FONT_MIN_SIZE, minOf(size, minSize))
                }
            },
        )
        SwitchPreferenceWidget(
            title = stringResource(MR.strings.translation_style_uniform_size),
            checked = settings.boolean(TranslationSettings.UNIFORM_FONT_SIZE, true),
            onCheckedChanged = { checked -> update { it.with(TranslationSettings.UNIFORM_FONT_SIZE, checked) } },
        )
        ChoiceItem(
            title = stringResource(MR.strings.translation_style_case),
            value = settings.string(TranslationSettings.TEXT_CASE, "upper"),
            entries = state.options.cases.toEntries(),
            onValueChange = { choice -> update { it.with(TranslationSettings.TEXT_CASE, choice) } },
        )
        ChoiceItem(
            title = stringResource(MR.strings.translation_style_align),
            value = settings.string(TranslationSettings.TEXT_ALIGN, "center"),
            entries = state.options.aligns.toEntries(),
            onValueChange = { choice -> update { it.with(TranslationSettings.TEXT_ALIGN, choice) } },
        )
        SwitchPreferenceWidget(
            title = stringResource(MR.strings.translation_style_bold),
            checked = settings.boolean(TranslationSettings.BOLD, false),
            onCheckedChanged = { checked -> update { it.with(TranslationSettings.BOLD, checked) } },
        )
        SwitchPreferenceWidget(
            title = stringResource(MR.strings.translation_style_italic),
            checked = settings.boolean(TranslationSettings.ITALIC, false),
            onCheckedChanged = { checked -> update { it.with(TranslationSettings.ITALIC, checked) } },
        )
        SwitchPreferenceWidget(
            title = stringResource(MR.strings.translation_style_hyphenate),
            checked = settings.boolean(TranslationSettings.HYPHENATE, true),
            onCheckedChanged = { checked -> update { it.with(TranslationSettings.HYPHENATE, checked) } },
        )
        HundredthsSlider(
            settings = settings,
            key = TranslationSettings.LETTER_SPACING,
            default = 0f,
            range = -10..30,
            label = stringResource(MR.strings.translation_style_letter_spacing),
            onChange = { update(it) },
        )
        HundredthsSlider(
            settings = settings,
            key = TranslationSettings.LINE_SPACING,
            default = 1f,
            range = 70..160,
            label = stringResource(MR.strings.translation_style_line_spacing),
            onChange = { update(it) },
        )
        HundredthsSlider(
            settings = settings,
            key = TranslationSettings.PADDING,
            default = 0.1f,
            range = 0..30,
            label = stringResource(MR.strings.translation_style_padding),
            onChange = { update(it) },
        )
        ColorItem(
            title = stringResource(MR.strings.translation_style_text_color),
            value = settings.string(TranslationSettings.TEXT_COLOR, TranslationSettings.COLOR_AUTO),
            allowAutomatic = true,
            onChange = { color -> update { it.with(TranslationSettings.TEXT_COLOR, color) } },
        )
        val outlineWidth = settings.float(TranslationSettings.OUTLINE_WIDTH, 0f).roundToInt()
        SliderItem(
            value = outlineWidth,
            valueRange = 0..8,
            label = stringResource(MR.strings.translation_style_outline),
            onChange = { width -> update { it.with(TranslationSettings.OUTLINE_WIDTH, width) } },
        )
        if (outlineWidth > 0) {
            ColorItem(
                title = stringResource(MR.strings.translation_style_outline_color),
                value = settings.string(TranslationSettings.OUTLINE_COLOR, TranslationSettings.COLOR_AUTO),
                allowAutomatic = true,
                onChange = { color -> update { it.with(TranslationSettings.OUTLINE_COLOR, color) } },
            )
        }
    }
}

/** Edits how one bubble differs from the page style. What [style] leaves out follows the page. */
@Composable
internal fun BubbleStyleEditor(
    style: TranslationSettings,
    text: String,
    onChange: (TranslationSettings) -> Unit,
) {
    val viewModel = metroViewModel<LetteringViewModel>()
    val state = viewModel.state.collectAsStateWithLifecycle().value ?: return
    val fonts by viewModel.fonts.collectAsStateWithLifecycle()
    val sameAsPage = stringResource(MR.strings.translation_style_same_as_page)

    fun change(key: String, value: String?) = onChange(
        if (value ==
            null
        ) {
            style.without(key)
        } else {
            style.with(key, value)
        },
    )
    fun change(key: String, value: Boolean?) = onChange(
        if (value ==
            null
        ) {
            style.without(key)
        } else {
            style.with(key, value)
        },
    )

    Column {
        StylePreview(viewModel, state.settings, style, text)
        if (!style.isEmpty) {
            TextPreferenceWidget(
                title = stringResource(MR.strings.translation_style_reset_bubble),
                icon = MaterialSymbols.Rounded.Refresh,
                onPreferenceClick = { onChange(TranslationSettings.EMPTY) },
            )
        }
        FontItem(
            viewModel = viewModel,
            fonts = fonts,
            path = style.string(TranslationSettings.FONT),
            defaultLabel = sameAsPage,
            onChange = { change(TranslationSettings.FONT, it.ifEmpty { null }) },
        )
        val sizePercent = (style.float(TranslationSettings.BUBBLE_SIZE_SCALE, 1f) * 100).roundToInt()
        SliderItem(
            value = sizePercent,
            valueRange = 30..300,
            label = stringResource(MR.strings.translation_style_size),
            valueString = "$sizePercent%",
            steps = 0,
            onChange = { percent ->
                onChange(
                    if (percent == 100) {
                        style.without(TranslationSettings.BUBBLE_SIZE_SCALE)
                    } else {
                        style.with(TranslationSettings.BUBBLE_SIZE_SCALE, percent / 100f)
                    },
                )
            },
        )
        ChoiceItem(
            title = stringResource(MR.strings.translation_style_case),
            value = style.string(TranslationSettings.TEXT_CASE).ifEmpty { null },
            entries = mapOf<String?, String>(null to sameAsPage) + state.options.cases.toEntries(),
            onValueChange = { change(TranslationSettings.TEXT_CASE, it) },
        )
        ChoiceItem(
            title = stringResource(MR.strings.translation_style_align),
            value = style.string(TranslationSettings.BUBBLE_ALIGN).ifEmpty { null },
            entries = mapOf<String?, String>(null to sameAsPage) + state.options.aligns.toEntries(),
            onValueChange = { change(TranslationSettings.BUBBLE_ALIGN, it) },
        )
        val onOff = mapOf(
            null to sameAsPage,
            true to stringResource(MR.strings.on),
            false to stringResource(MR.strings.off),
        )
        ChoiceItem(
            title = stringResource(MR.strings.translation_style_bold),
            value = style.booleanOrNull(TranslationSettings.BOLD),
            entries = onOff,
            onValueChange = { change(TranslationSettings.BOLD, it) },
        )
        ChoiceItem(
            title = stringResource(MR.strings.translation_style_italic),
            value = style.booleanOrNull(TranslationSettings.ITALIC),
            entries = onOff,
            onValueChange = { change(TranslationSettings.ITALIC, it) },
        )
        val hasOwnColor = style.has(TranslationSettings.TEXT_COLOR)
        SwitchPreferenceWidget(
            title = stringResource(MR.strings.translation_style_own_text_color),
            checked = hasOwnColor,
            onCheckedChanged = { change(TranslationSettings.TEXT_COLOR, if (it) "#000000" else null) },
        )
        if (hasOwnColor) {
            ColorItem(
                title = stringResource(MR.strings.translation_style_text_color),
                value = style.string(TranslationSettings.TEXT_COLOR),
                allowAutomatic = false,
                onChange = { change(TranslationSettings.TEXT_COLOR, it) },
            )
        }
        val hasOwnOutline = style.has(TranslationSettings.OUTLINE_WIDTH)
        SwitchPreferenceWidget(
            title = stringResource(MR.strings.translation_style_own_outline),
            checked = hasOwnOutline,
            onCheckedChanged = {
                onChange(
                    if (it) {
                        style.with(TranslationSettings.OUTLINE_WIDTH, 3)
                            .with(TranslationSettings.OUTLINE_COLOR, "#FFFFFF")
                    } else {
                        style.without(TranslationSettings.OUTLINE_WIDTH)
                            .without(TranslationSettings.OUTLINE_COLOR)
                    },
                )
            },
        )
        if (hasOwnOutline) {
            SliderItem(
                value = style.float(TranslationSettings.OUTLINE_WIDTH, 0f).roundToInt(),
                valueRange = 0..8,
                label = stringResource(MR.strings.translation_style_outline),
                onChange = { onChange(style.with(TranslationSettings.OUTLINE_WIDTH, it)) },
            )
            ColorItem(
                title = stringResource(MR.strings.translation_style_outline_color),
                value = style.string(TranslationSettings.OUTLINE_COLOR, "#FFFFFF"),
                allowAutomatic = false,
                onChange = { change(TranslationSettings.OUTLINE_COLOR, it) },
            )
        }
    }
}

@Composable
private fun StylePreview(
    viewModel: LetteringViewModel,
    settings: TranslationSettings,
    style: TranslationSettings? = null,
    text: String = "",
) {
    val preview by produceState<ImageBitmap?>(null, settings, style, text) {
        // Rendering can't keep up with a slider being dragged
        delay(150.milliseconds)
        value = viewModel.renderPreview(settings, style, text) ?: value
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MaterialTheme.padding.medium, vertical = MaterialTheme.padding.small)
            .widthIn(max = 480.dp)
            .aspectRatio(LetteringViewModel.PREVIEW_WIDTH.toFloat() / LetteringViewModel.PREVIEW_HEIGHT)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        preview?.let {
            Image(
                bitmap = it,
                contentDescription = stringResource(MR.strings.translation_style_preview),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun <T> ChoiceItem(
    title: String,
    value: T,
    entries: Map<T, String>,
    subtitle: String? = entries[value],
    onValueChange: (T) -> Unit,
) {
    ListPreferenceWidget(
        value = value,
        title = title,
        subtitle = subtitle,
        icon = null,
        entries = entries,
        onValueChange = onValueChange,
    )
}

internal fun List<TranslatorOption>.toEntries(): Map<String, String> = associate { it.key to it.label }

/** Slider for a setting kept as a fraction, in steps of a hundredth. */
@Composable
private fun HundredthsSlider(
    settings: TranslationSettings,
    key: String,
    default: Float,
    range: IntRange,
    label: String,
    onChange: ((TranslationSettings) -> TranslationSettings) -> Unit,
) {
    val hundredths = (settings.float(key, default) * 100).roundToInt()
    SliderItem(
        value = hundredths,
        valueRange = range,
        label = label,
        valueString = "$hundredths%",
        steps = 0,
        onChange = { value -> onChange { it.with(key, value / 100f) } },
    )
}

@Composable
private fun automaticFontLabel(fonts: TranslatorFonts?): String {
    val automatic = fonts?.fonts?.find { it.path == fonts.default }
        ?: return stringResource(MR.strings.translation_automatic)
    return stringResource(MR.strings.translation_automatic_font, automatic.label)
}

@Composable
private fun FontItem(
    viewModel: LetteringViewModel,
    fonts: TranslatorFonts?,
    path: String,
    defaultLabel: String,
    onChange: (path: String) -> Unit,
) {
    var isPicking by remember { mutableStateOf(false) }
    TextPreferenceWidget(
        title = stringResource(MR.strings.translation_style_font),
        subtitle = if (path.isEmpty()) {
            defaultLabel
        } else {
            fonts?.fonts?.find { it.path == path }?.label ?: path.substringAfterLast('/').removePrefix("bundled:")
        },
        onPreferenceClick = { isPicking = true },
    )
    if (isPicking) {
        FontPicker(
            fonts = fonts,
            defaultLabel = defaultLabel,
            onImport = viewModel::importFont,
            onPick = {
                onChange(it)
                isPicking = false
            },
            onDismissRequest = { isPicking = false },
        )
    }
}

@Composable
private fun FontPicker(
    fonts: TranslatorFonts?,
    defaultLabel: String,
    onImport: (Uri, onImported: (path: String) -> Unit) -> Unit,
    onPick: (path: String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val importFont = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImport(uri, onPick)
    }
    val shownFonts = remember(fonts, query) {
        fonts?.fonts.orEmpty().filter { it.label.contains(query, ignoreCase = true) }
    }
    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        Column {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(text = stringResource(MR.strings.action_search)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(MaterialTheme.padding.medium),
            )
            LazyColumn {
                item {
                    SheetItem(
                        text = stringResource(MR.strings.translation_import_font),
                        icon = { Icon(imageVector = MaterialSymbols.Rounded.UploadFile, contentDescription = null) },
                        onClick = {
                            importFont.launch(arrayOf("font/*", "application/x-font-ttf", "application/octet-stream"))
                        },
                    )
                }
                item {
                    SheetItem(text = defaultLabel, onClick = { onPick("") })
                }
                items(items = shownFonts, key = { it.path }) { font ->
                    SheetItem(text = font.label, onClick = { onPick(font.path) })
                }
            }
        }
    }
}

@Composable
internal fun SheetItem(
    text: String,
    icon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    ListItem(
        leadingContent = icon,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
        content = { Text(text = text) },
    )
}

@Composable
private fun ColorItem(
    title: String,
    value: String,
    allowAutomatic: Boolean,
    onChange: (String) -> Unit,
) {
    var isPicking by remember { mutableStateOf(false) }
    val color = parseColor(value)
    TextPreferenceWidget(
        title = title,
        subtitle = if (color == null) stringResource(MR.strings.translation_automatic) else value.uppercase(),
        widget = color?.let { { ColorSwatch(color = it) } },
        onPreferenceClick = { isPicking = true },
    )
    if (isPicking) {
        ColorDialog(
            title = title,
            initial = if (color == null) "#" else value,
            allowAutomatic = allowAutomatic,
            onDismissRequest = { isPicking = false },
            onPick = {
                onChange(it)
                isPicking = false
            },
        )
    }
}

@Composable
private fun ColorDialog(
    title: String,
    initial: String,
    allowAutomatic: Boolean,
    onDismissRequest: () -> Unit,
    onPick: (String) -> Unit,
) {
    var hex by remember { mutableStateOf(initial) }
    val typed = "#" + hex.trim().removePrefix("#")
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(text = title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                    verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                ) {
                    COLORS.forEach { colorHex ->
                        ColorSwatch(
                            color = parseColor(colorHex)!!,
                            modifier = Modifier
                                .size(40.dp)
                                .clickable(onClickLabel = colorHex) { onPick(colorHex) },
                        )
                    }
                }
                OutlinedTextField(
                    value = hex,
                    onValueChange = { hex = it },
                    label = { Text(text = stringResource(MR.strings.translation_color_hex)) },
                    singleLine = true,
                )
                if (allowAutomatic) {
                    TextButton(onClick = { onPick(TranslationSettings.COLOR_AUTO) }) {
                        Text(text = stringResource(MR.strings.translation_color_automatic))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onPick(typed.uppercase()) },
                enabled = parseColor(typed) != null,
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
private fun ColorSwatch(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(24.dp)
            .clip(MaterialTheme.shapes.small)
            .background(color)
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small),
    )
}

private fun parseColor(hex: String): Color? {
    val digits = hex.removePrefix("#")
    if (digits.length != 6) return null
    return digits.toIntOrNull(16)?.let { Color(it or (0xFF shl 24)) }
}

private val COLORS = listOf(
    "#000000",
    "#FFFFFF",
    "#808080",
    "#D32F2F",
    "#F57C00",
    "#FBC02D",
    "#388E3C",
    "#0288D1",
    "#1A237E",
    "#7B1FA2",
    "#E91E63",
    "#5D4037",
)
