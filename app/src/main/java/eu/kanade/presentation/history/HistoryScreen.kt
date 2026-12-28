package eu.kanade.presentation.history

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.AppBarTitle
import eu.kanade.presentation.components.SearchToolbar
import eu.kanade.presentation.components.relativeDateText
import eu.kanade.presentation.gallery.visualName
import eu.kanade.presentation.history.components.HistoryItem
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import eu.kanade.presentation.util.rememberIs24HourSystem
import eu.kanade.tachiyomi.ui.history.HistoryGroup
import eu.kanade.tachiyomi.ui.history.HistoryViewModel
import kotlinx.datetime.LocalDate
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.DeleteSweep
import mihon.icons.materialsymbols.rounded.FilterList
import tachiyomi.domain.history.model.HistoryWithRelations
import tachiyomi.domain.library.service.LibraryPreferences.HistoryGrouping
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.components.HeadingItem
import tachiyomi.presentation.core.components.ListGroupHeader
import tachiyomi.presentation.core.components.RadioItem
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.TabText
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.theme.active
import tachiyomi.presentation.core.util.collectAsState

@Composable
fun HistoryScreen(
    state: HistoryViewModel.State,
    snackbarHostState: SnackbarHostState,
    onSearchQueryChange: (String?) -> Unit,
    onClickCover: (mangaId: Long) -> Unit,
    onClickResume: (mangaId: Long, chapterId: Long) -> Unit,
    onClickFavorite: (mangaId: Long) -> Unit,
    onDialogChange: (HistoryViewModel.Dialog?) -> Unit,
    onChangeGrouping: (HistoryGrouping) -> Unit,
    onSelectGroup: (HistoryGroup?) -> Unit,
) {
    var isChoosingGrouping by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = { scrollBehavior ->
            Column {
                SearchToolbar(
                    titleContent = { AppBarTitle(stringResource(MR.strings.history)) },
                    searchQuery = state.searchQuery,
                    onChangeSearchQuery = onSearchQueryChange,
                    actions = {
                        AppBarActions(
                            listOf(
                                AppBar.Action(
                                    title = stringResource(MR.strings.action_separate_history),
                                    icon = MaterialSymbols.Rounded.FilterList,
                                    iconTint = MaterialTheme.colorScheme.active
                                        .takeIf { state.grouping != HistoryGrouping.None },
                                    onClick = { isChoosingGrouping = true },
                                ),
                                AppBar.Action(
                                    title = stringResource(MR.strings.pref_clear_history),
                                    icon = MaterialSymbols.Rounded.DeleteSweep,
                                    onClick = {
                                        onDialogChange(HistoryViewModel.Dialog.DeleteAll)
                                    },
                                ),
                            ),
                        )
                    },
                    scrollBehavior = scrollBehavior,
                )
                if (state.groups.isNotEmpty()) {
                    HistoryGroupTabs(
                        groups = state.groups,
                        selected = state.selectedGroup,
                        onSelect = onSelectGroup,
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { contentPadding ->
        state.list.let {
            if (it == null) {
                LoadingScreen(Modifier.padding(contentPadding))
            } else if (it.isEmpty()) {
                val msg = if (!state.searchQuery.isNullOrEmpty()) {
                    MR.strings.no_results_found
                } else {
                    MR.strings.information_no_recent_manga
                }
                EmptyScreen(
                    stringRes = msg,
                    modifier = Modifier.padding(contentPadding),
                )
            } else {
                HistoryScreenContent(
                    history = it,
                    contentPadding = contentPadding,
                    onClickCover = { history -> onClickCover(history.mangaId) },
                    onClickResume = { history -> onClickResume(history.mangaId, history.chapterId) },
                    onClickDelete = { item -> onDialogChange(HistoryViewModel.Dialog.Delete(item)) },
                    onClickFavorite = { history -> onClickFavorite(history.mangaId) },
                )
            }
        }
    }

    if (isChoosingGrouping) {
        AdaptiveSheet(onDismissRequest = { isChoosingGrouping = false }) {
            Column(modifier = Modifier.padding(vertical = MaterialTheme.padding.small)) {
                HeadingItem(MR.strings.action_separate_history)
                HistoryGrouping.entries.forEach { grouping ->
                    RadioItem(
                        label = stringResource(grouping.nameRes),
                        selected = grouping == state.grouping,
                        onClick = {
                            onChangeGrouping(grouping)
                            isChoosingGrouping = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryGroupTabs(
    groups: List<HistoryGroup>,
    selected: HistoryGroup?,
    onSelect: (HistoryGroup?) -> Unit,
) {
    val tabs = listOf(null) + groups
    PrimaryScrollableTabRow(
        selectedTabIndex = tabs.indexOf(selected).coerceAtLeast(0),
        edgePadding = 0.dp,
    ) {
        tabs.forEach { group ->
            Tab(
                selected = group == selected,
                onClick = { onSelect(group) },
                text = { TabText(text = group?.name() ?: stringResource(MR.strings.all)) },
                unselectedContentColor = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

private val HistoryGrouping.nameRes: StringResource
    get() = when (this) {
        HistoryGrouping.None -> MR.strings.history_grouping_none
        HistoryGrouping.ReadingMode -> MR.strings.history_grouping_reading_mode
        HistoryGrouping.Source -> MR.strings.history_grouping_source
        HistoryGrouping.Gallery -> MR.strings.history_grouping_gallery
    }

@Composable
private fun HistoryGroup.name(): String = when (this) {
    is HistoryGroup.InReadingMode -> stringResource(readingMode.stringRes)
    is HistoryGroup.FromSource -> name
    is HistoryGroup.InGallery -> gallery.visualName
}

@Composable
private fun HistoryScreenContent(
    history: List<HistoryUiModel>,
    contentPadding: PaddingValues,
    onClickCover: (HistoryWithRelations) -> Unit,
    onClickResume: (HistoryWithRelations) -> Unit,
    onClickDelete: (HistoryWithRelations) -> Unit,
    onClickFavorite: (HistoryWithRelations) -> Unit,
) {
    val context = LocalContext.current
    val locale = LocalLocale.current
    val is24HourSystem = rememberIs24HourSystem()
    val timeFormat by remember { context.appGraph.uiPreferences.timeFormat }.collectAsState()
    val timeFormatter = remember(timeFormat, locale, is24HourSystem) {
        UiPreferences.timeFormat(timeFormat, locale.platformLocale, is24HourSystem)
    }
    val timeZone = context.appGraph.timeZoneContext.currentTimeZone()

    FastScrollLazyColumn(
        contentPadding = contentPadding,
    ) {
        items(
            items = history,
            key = { it.key },
            contentType = {
                when (it) {
                    is HistoryUiModel.Header -> "header"
                    is HistoryUiModel.Item -> "item"
                }
            },
        ) { item ->
            when (item) {
                is HistoryUiModel.Header -> {
                    ListGroupHeader(
                        modifier = Modifier.animateItem(),
                        text = relativeDateText(item.date),
                    )
                }
                is HistoryUiModel.Item -> {
                    val value = item.item
                    HistoryItem(
                        modifier = Modifier.animateItem(),
                        history = value,
                        timeFormatter = timeFormatter,
                        timeZone = timeZone,
                        onClickCover = { onClickCover(value) },
                        onClickResume = { onClickResume(value) },
                        onClickDelete = { onClickDelete(value) },
                        onClickFavorite = { onClickFavorite(value) },
                    )
                }
            }
        }
    }
}

sealed interface HistoryUiModel {
    val key: String

    data class Header(val date: LocalDate) : HistoryUiModel {
        override val key: String get() = "history-header-$date"
    }

    data class Item(val item: HistoryWithRelations) : HistoryUiModel {
        override val key: String get() = "history-${item.id}"
    }
}

@PreviewLightDark
@Composable
internal fun HistoryScreenPreviews(
    @PreviewParameter(HistoryviewModelStateProvider::class)
    historyState: HistoryViewModel.State,
) {
    TachiyomiPreviewTheme {
        HistoryScreen(
            state = historyState,
            snackbarHostState = SnackbarHostState(),
            onSearchQueryChange = {},
            onClickCover = {},
            onClickResume = { _, _ -> run {} },
            onDialogChange = {},
            onClickFavorite = {},
            onChangeGrouping = {},
            onSelectGroup = {},
        )
    }
}
