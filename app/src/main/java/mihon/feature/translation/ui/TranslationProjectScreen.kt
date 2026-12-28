package mihon.feature.translation.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.icerock.moko.resources.StringResource
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import mihon.core.navigation.BubbleSheetRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.TranslationLogRoute
import mihon.core.navigation.TranslationSettingsRoute
import mihon.core.translator.PartChoice
import mihon.core.translator.TranslatorOptions
import mihon.feature.translation.TranslationSettings
import mihon.feature.translation.ui.TranslationProjectViewModel.Tab
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.AutoStories
import mihon.icons.materialsymbols.rounded.GridView
import mihon.icons.materialsymbols.rounded.Save
import mihon.icons.materialsymbols.rounded.Translate
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.HeadingItem
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen

@Composable
fun TranslationProjectScreen(work: String) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val viewModel = assistedMetroViewModel<TranslationProjectViewModel, TranslationProjectViewModel.Factory> {
        create(work = work)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val job by viewModel.job.collectAsStateWithLifecycle()
    val chapter by viewModel.chapter.collectAsStateWithLifecycle()
    val isBusy = job != null
    var isExporting by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.filesToShare.collect(context::shareFiles)
    }

    val project = state.project
    TranslationScaffold(
        title = project?.name ?: stringResource(MR.strings.translations),
        subtitle = project?.let {
            stringResource(MR.strings.translation_project_stats, it.pages.size, it.translated, it.bubbles.size)
        },
        actions = {
            if (project == null) return@TranslationScaffold
            AppBarActions(
                buildList {
                    add(
                        AppBar.Action(
                            title = stringResource(MR.strings.translation_export),
                            icon = MaterialSymbols.Rounded.Save,
                            onClick = { isExporting = true },
                            enabled = !isBusy,
                        ),
                    )
                    chapter?.let {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(
                                    if (it.isShown) {
                                        MR.strings.translation_hide_in_reader
                                    } else {
                                        MR.strings.translation_show_in_reader
                                    },
                                ),
                                onClick = { viewModel.setShownInReader(!it.isShown) },
                            ),
                        )
                    }
                    add(
                        AppBar.OverflowAction(
                            title = stringResource(MR.strings.translation_letter_all),
                            onClick = viewModel::letterAllPages,
                        ),
                    )
                    add(
                        AppBar.OverflowAction(
                            title = stringResource(MR.strings.translation_update_sheets),
                            onClick = viewModel::rebuildSheets,
                        ),
                    )
                    add(
                        AppBar.OverflowAction(
                            title = stringResource(MR.strings.action_settings),
                            onClick = { navigator.push(TranslationSettingsRoute) },
                        ),
                    )
                    add(
                        AppBar.OverflowAction(
                            title = stringResource(MR.strings.translation_log),
                            onClick = { navigator.push(TranslationLogRoute) },
                        ),
                    )
                },
            )
        },
        bottomBar = {
            NavigationBar {
                TabItem(
                    Tab.PAGES,
                    MR.strings.translation_tab_pages,
                    MaterialSymbols.Rounded.AutoStories,
                    state,
                    viewModel,
                )
                TabItem(
                    Tab.SHEETS,
                    MR.strings.translation_tab_sheets,
                    MaterialSymbols.Rounded.GridView,
                    state,
                    viewModel,
                )
                TabItem(Tab.TRANSLATE, MR.strings.action_translate, MaterialSymbols.Rounded.Translate, state, viewModel)
            }
        },
    ) { contentPadding ->
        val translatorSettings = settings
        val error = state.error
        when {
            error != null -> EmptyScreen(message = error, modifier = Modifier.padding(contentPadding))
            project == null || translatorSettings == null -> LoadingScreen(Modifier.padding(contentPadding))
            else -> when (state.tab) {
                Tab.PAGES -> PagesTab(
                    project = project,
                    pageIndex = state.pageIndex,
                    selectedBubble = state.selectedBubble,
                    isBusy = isBusy,
                    contentPadding = contentPadding,
                    onOpenPage = viewModel::openPage,
                    onOpenBubble = viewModel::openBubble,
                    onAddBubble = viewModel::addBubble,
                )
                Tab.SHEETS -> SheetsTab(
                    project = project,
                    parts = state.sheetParts,
                    isBusy = isBusy,
                    contentPadding = contentPadding,
                    onChangeParts = viewModel::setSheetParts,
                    onUpdate = viewModel::rebuildSheets,
                    onShare = viewModel::shareSheets,
                    onCopyPrompt = viewModel::copyPrompt,
                    onSave = viewModel::saveSheets,
                    onOpenSheet = {
                        navigator.push(BubbleSheetRoute(it.index, it.file, it.width, it.height, it.updatedAt))
                    },
                )
                Tab.TRANSLATE -> TranslateTab(
                    project = project,
                    settings = translatorSettings,
                    reply = state.reply,
                    replyReport = state.replyReport,
                    isBusy = isBusy,
                    contentPadding = contentPadding,
                    viewModel = viewModel,
                    onOpenSettings = { navigator.push(TranslationSettingsRoute) },
                )
            }
        }
    }

    val bubbleId = state.selectedBubble
    val bubble = project?.bubbles?.get(bubbleId)
    if (bubbleId != null && bubble != null) {
        BubbleEditor(
            id = bubbleId,
            isManual = bubble.manual,
            translation = project.translations[bubbleId],
            onDismissRequest = viewModel::closeBubble,
            onChange = { viewModel.changeBubble(bubbleId, it) },
            onDelete = { viewModel.deleteBubble(bubbleId) },
        )
    }

    val currentSettings = settings
    if (isExporting && project != null && currentSettings != null) {
        ExportSheet(
            settings = currentSettings.settings,
            options = currentSettings.options,
            partChoices = project.pageParts,
            isStyleOutdated = state.isStyleOutdated,
            onDismissRequest = { isExporting = false },
            onExport = { imageFormat, container, parts ->
                isExporting = false
                viewModel.export(imageFormat, container, parts)
            },
        )
    }
}

@Composable
private fun RowScope.TabItem(
    tab: Tab,
    label: StringResource,
    icon: ImageVector,
    state: TranslationProjectViewModel.State,
    viewModel: TranslationProjectViewModel,
) {
    NavigationBarItem(
        selected = state.tab == tab,
        onClick = { viewModel.openTab(tab) },
        icon = { Icon(imageVector = icon, contentDescription = null) },
        label = { Text(text = stringResource(label)) },
    )
}

@Composable
private fun ExportSheet(
    settings: TranslationSettings,
    options: TranslatorOptions,
    partChoices: List<PartChoice>,
    isStyleOutdated: Boolean,
    onDismissRequest: () -> Unit,
    onExport: (imageFormat: String, container: String, parts: Int) -> Unit,
) {
    var imageFormat by remember {
        mutableStateOf(settings.string(TranslationSettings.EXPORT_IMAGE_FORMAT, options.imageFormats.first().key))
    }
    var container by remember {
        mutableStateOf(settings.string(TranslationSettings.EXPORT_CONTAINER, options.containers.first().key))
    }
    var parts by remember { mutableIntStateOf(1) }
    AdaptiveSheet(onDismissRequest = onDismissRequest) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(vertical = MaterialTheme.padding.small),
        ) {
            HeadingItem(MR.strings.translation_export)
            Text(
                text = stringResource(MR.strings.translation_export_summary),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = MaterialTheme.padding.large),
            )
            ChoiceItem(
                title = stringResource(MR.strings.translation_export_container),
                value = container,
                entries = options.containers.toEntries(),
                onValueChange = { container = it },
            )
            ChoiceItem(
                title = stringResource(MR.strings.translation_export_images),
                value = imageFormat,
                entries = options.imageFormats.toEntries(),
                onValueChange = { imageFormat = it },
            )
            if (partChoices.isNotEmpty()) {
                ChoiceItem(
                    title = stringResource(MR.strings.translation_split),
                    value = parts,
                    entries = partChoices.toPartEntries(),
                    onValueChange = { parts = it },
                )
            }
            if (isStyleOutdated) {
                Text(
                    text = stringResource(MR.strings.translation_export_letter_first),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = MaterialTheme.padding.large),
                )
            }
            Button(
                onClick = { onExport(imageFormat, container, parts) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(MaterialTheme.padding.medium),
            ) {
                Text(text = stringResource(MR.strings.translation_export))
            }
        }
    }
}

@Composable
internal fun List<PartChoice>.toPartEntries(): Map<Int, String> =
    mapOf(1 to stringResource(MR.strings.translation_split_none)) + associate { it.parts to it.label }
