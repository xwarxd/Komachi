package mihon.feature.translation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.components.DropdownMenu
import mihon.core.translator.BubbleTranslation
import mihon.core.translator.TranslationBubble
import mihon.core.translator.TranslationPage
import mihon.core.translator.TranslationProject
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.KeyboardArrowLeft
import mihon.icons.materialsymbols.rounded.KeyboardArrowRight
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

private enum class PageView(val title: StringResource) {
    ORIGINAL(MR.strings.translation_view_original),
    BUBBLES(MR.strings.translation_view_bubbles),
    TRANSLATED(MR.strings.translation_view_translated),
}

private enum class PageTool(val title: StringResource, val hint: StringResource) {
    SELECT(MR.strings.translation_tool_select, MR.strings.translation_tool_select_hint),
    ADD(MR.strings.translation_tool_add, MR.strings.translation_tool_add_hint),
    ERASE(MR.strings.translation_tool_erase, MR.strings.translation_tool_erase_hint),
}

@Composable
internal fun PagesTab(
    project: TranslationProject,
    pageIndex: Int,
    selectedBubble: String?,
    isBusy: Boolean,
    contentPadding: PaddingValues,
    onOpenPage: (Int) -> Unit,
    onOpenBubble: (String) -> Unit,
    onAddBubble: (box: List<Float>, eraseOnly: Boolean, onAdded: () -> Unit) -> Unit,
) {
    val page = project.pages.getOrNull(pageIndex) ?: return
    var view by rememberSaveable { mutableStateOf(PageView.TRANSLATED) }
    var tool by rememberSaveable { mutableStateOf(PageTool.SELECT) }
    val bubbles = remember(project, page) {
        page.bubbleIds.mapNotNull { id -> project.bubbles[id]?.let { id to it } }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
    ) {
        PagePicker(pages = project.pages, pageIndex = pageIndex, onOpenPage = onOpenPage)
        SegmentedRow(entries = PageView.entries, selected = view, title = { it.title }, onSelect = { view = it })
        SegmentedRow(entries = PageTool.entries, selected = tool, title = { it.title }, onSelect = { tool = it })
        Text(
            text = if (view == PageView.TRANSLATED && page.rendered == null) {
                stringResource(MR.strings.translation_page_not_translated)
            } else {
                stringResource(tool.hint)
            },
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(
                horizontal = MaterialTheme.padding.medium,
                vertical = MaterialTheme.padding.extraSmall,
            ),
        )

        val rendered = page.rendered.takeIf { view == PageView.TRANSLATED }
        val showsOutlines = view == PageView.BUBBLES || tool != PageTool.SELECT
        val textMeasurer = rememberTextMeasurer()
        key(page.id) {
            PageCanvas(
                file = rendered ?: page.source,
                version = if (rendered != null) page.renderedAt else 0,
                pageSize = Size(page.width.toFloat(), page.height.toFloat()),
                boxColor = when (tool) {
                    PageTool.SELECT -> null
                    PageTool.ADD -> SelectedColor
                    PageTool.ERASE -> EraseColor
                },
                onTap = { position -> bubbles.findAt(position)?.let(onOpenBubble) },
                onBox = { box ->
                    if (!isBusy) {
                        onAddBubble(
                            listOf(box.left, box.top, box.right, box.bottom),
                            tool == PageTool.ERASE,
                        ) { tool = PageTool.SELECT }
                    }
                },
                drawOverlay = { transform ->
                    bubbles.forEach { (id, bubble) ->
                        val isSelected = id == selectedBubble
                        if (showsOutlines || isSelected) {
                            drawBubble(id, bubble, project.translations[id], isSelected, transform, textMeasurer)
                        }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PagePicker(
    pages: List<TranslationPage>,
    pageIndex: Int,
    onOpenPage: (Int) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onOpenPage(pageIndex - 1) }, enabled = pageIndex > 0) {
            Icon(
                imageVector = MaterialSymbols.Rounded.KeyboardArrowLeft,
                contentDescription = stringResource(MR.strings.translation_previous_page),
            )
        }
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            TextButton(onClick = { isOpen = true }) {
                Text(
                    text = pageLabel(pages, pageIndex),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
                pages.indices.forEach { index ->
                    DropdownMenuItem(
                        text = { Text(text = pageLabel(pages, index)) },
                        onClick = {
                            onOpenPage(index)
                            isOpen = false
                        },
                    )
                }
            }
        }
        IconButton(onClick = { onOpenPage(pageIndex + 1) }, enabled = pageIndex < pages.lastIndex) {
            Icon(
                imageVector = MaterialSymbols.Rounded.KeyboardArrowRight,
                contentDescription = stringResource(MR.strings.translation_next_page),
            )
        }
    }
}

@Composable
private fun pageLabel(pages: List<TranslationPage>, index: Int): String {
    val page = pages[index]
    val label = if (page.rendered != null) {
        MR.strings.translation_page_label_lettered
    } else {
        MR.strings.translation_page_label
    }
    return stringResource(label, index + 1, pages.size, page.bubbleIds.size)
}

@Composable
private fun <T> SegmentedRow(
    entries: List<T>,
    selected: T,
    title: (T) -> StringResource,
    onSelect: (T) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MaterialTheme.padding.small),
        space = SegmentedButtonDefaults.BorderWidth,
    ) {
        entries.forEachIndexed { index, entry ->
            SegmentedButton(
                selected = entry == selected,
                onClick = { onSelect(entry) },
                shape = SegmentedButtonDefaults.itemShape(index, entries.size),
                icon = {},
                label = { Text(text = stringResource(title(entry)), maxLines = 1) },
            )
        }
    }
}

/** The smallest bubble there, as outlines may overlap or hold each other. */
private fun List<Pair<String, TranslationBubble>>.findAt(position: Offset): String? =
    filter { (_, bubble) ->
        val (x, y, width, height) = bubble.bbox
        position.x in x..(x + width) && position.y in y..(y + height)
    }
        .minByOrNull { (_, bubble) -> bubble.area }
        ?.first

private fun DrawScope.drawBubble(
    id: String,
    bubble: TranslationBubble,
    translation: BubbleTranslation?,
    isSelected: Boolean,
    transform: PageTransform,
    textMeasurer: TextMeasurer,
) {
    val color = when {
        isSelected -> SelectedColor
        translation == null || !translation.renders -> UntranslatedColor
        translation.eraseOnly -> EraseColor
        else -> TranslatedColor
    }
    val stroke = Stroke(if (isSelected) 3.dp.toPx() else 2.dp.toPx())
    val (x, y, width, height) = bubble.bbox
    val topLeft = transform.toScreen(x, y)
    if (bubble.polygons.isEmpty()) {
        drawRect(color, topLeft, Size(width, height) * transform.scale, style = stroke)
    }
    bubble.polygons.forEach { polygon ->
        val outline = Path()
        polygon.forEachIndexed { index, (pointX, pointY) ->
            val point = transform.toScreen(pointX, pointY)
            if (index == 0) outline.moveTo(point.x, point.y) else outline.lineTo(point.x, point.y)
        }
        outline.close()
        drawPath(outline, color, style = stroke)
    }

    val label = textMeasurer.measure(id, LabelStyle)
    val padding = 3.dp.toPx()
    val labelSize = Size(label.size.width + 2 * padding, label.size.height + 2 * padding)
    val labelTopLeft = topLeft - Offset(0f, labelSize.height)
    drawRoundRect(color, labelTopLeft, labelSize, CornerRadius(padding))
    drawText(label, topLeft = labelTopLeft + Offset(padding, padding))
}

private val LabelStyle = TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

private val SelectedColor = Color(0xFF3498FF)
private val UntranslatedColor = Color(0xFFE64A19)
private val TranslatedColor = Color(0xFF388E3C)
private val EraseColor = Color(0xFF8E24AA)
