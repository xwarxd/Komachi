package mihon.feature.translation.ui

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallExtendedFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute
import mihon.core.navigation.TranslationLogRoute
import mihon.core.navigation.TranslationProjectRoute
import mihon.core.navigation.TranslationSettingsRoute
import mihon.core.translator.StoredProject
import mihon.feature.translation.isLettered
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Add
import mihon.icons.materialsymbols.rounded.Delete
import mihon.icons.materialsymbols.rounded.Edit
import mihon.icons.materialsymbols.rounded.KeyboardArrowDown
import mihon.icons.materialsymbols.rounded.KeyboardArrowUp
import mihon.icons.materialsymbols.rounded.Settings
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.ListGroupHeader
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.plus
import java.io.File

@Composable
fun TranslationsScreen() {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val viewModel = metroViewModel<TranslationsViewModel>()
    val translations by viewModel.translations.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val job by viewModel.job.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val isBusy = job != null
    var projectToDelete by remember { mutableStateOf<StoredProject?>(null) }

    val pickPages = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) viewModel.create(uris)
    }

    // Also after a job, which may have made or changed a project
    LaunchedEffect(isBusy) {
        if (!isBusy) viewModel.refresh()
    }
    LaunchedEffect(Unit) {
        viewModel.createdProjects.collect { navigator.push(TranslationProjectRoute(it)) }
    }

    TranslationScaffold(
        title = stringResource(MR.strings.translations),
        actions = {
            AppBarActions(
                listOf(
                    AppBar.Action(
                        title = stringResource(MR.strings.action_settings),
                        icon = MaterialSymbols.Rounded.Settings,
                        onClick = { navigator.push(TranslationSettingsRoute) },
                        enabled = settings != null,
                    ),
                    AppBar.OverflowAction(
                        title = stringResource(MR.strings.translation_log),
                        onClick = { navigator.push(TranslationLogRoute) },
                    ),
                ),
            )
        },
        floatingActionButton = {
            if (settings != null && !isBusy) {
                SmallExtendedFloatingActionButton(
                    text = { Text(text = stringResource(MR.strings.translation_new)) },
                    icon = { Icon(imageVector = MaterialSymbols.Rounded.Add, contentDescription = null) },
                    onClick = { pickPages.launch(PICKED_TYPES) },
                )
            }
        },
    ) { contentPadding ->
        val startError = error
        val shownTranslations = translations
        when {
            startError != null -> EmptyScreen(message = startError, modifier = Modifier.padding(contentPadding))
            shownTranslations == null -> LoadingScreen(Modifier.padding(contentPadding))
            shownTranslations.isEmpty -> EmptyScreen(
                stringRes = MR.strings.translations_empty,
                modifier = Modifier.padding(contentPadding),
            )
            else -> TranslationList(
                translations = shownTranslations,
                missingModels = settings?.info?.models.orEmpty().filterValues { !it }.keys,
                isBusy = isBusy,
                contentPadding = contentPadding,
                onOpenManga = { navigator.push(MangaRoute(it.id)) },
                onRead = { context.startActivity(ReaderActivity.newIntent(context, it.mangaId, it.id)) },
                onOpen = { navigator.push(TranslationProjectRoute(it.work)) },
                onDelete = { projectToDelete = it },
            )
        }
    }

    projectToDelete?.let { project ->
        ConfirmDialog(
            title = stringResource(MR.strings.translation_delete_title),
            text = stringResource(
                MR.strings.translation_delete_summary,
                project.name,
                Formatter.formatShortFileSize(context, project.size),
            ),
            confirmLabel = stringResource(MR.strings.action_delete),
            onConfirm = { viewModel.delete(project) },
            onDismissRequest = { projectToDelete = null },
        )
    }
}

@Composable
private fun TranslationList(
    translations: Translations,
    missingModels: Set<String>,
    isBusy: Boolean,
    contentPadding: PaddingValues,
    onOpenManga: (Manga) -> Unit,
    onRead: (Chapter) -> Unit,
    onOpen: (StoredProject) -> Unit,
    onDelete: (StoredProject) -> Unit,
) {
    var collapsedManga by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    LazyColumn(
        contentPadding = contentPadding + PaddingValues(
            start = MaterialTheme.padding.medium,
            end = MaterialTheme.padding.medium,
            // Room for the floating button below the last project
            bottom = 80.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (missingModels.isNotEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Text(
                        text = stringResource(MR.strings.translation_model_missing, missingModels.joinToString()),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(MaterialTheme.padding.medium),
                    )
                }
            }
        }
        translations.manga.forEach { (manga, chapters) ->
            val isCollapsed = manga.id in collapsedManga
            item(key = "manga-${manga.id}") {
                TranslatedMangaItem(
                    manga = manga,
                    chapterCount = chapters.size,
                    isCollapsed = isCollapsed,
                    onClickCover = { onOpenManga(manga) },
                    onClick = {
                        collapsedManga = if (isCollapsed) collapsedManga - manga.id else collapsedManga + manga.id
                    },
                    modifier = Modifier.animateItem(),
                )
            }
            if (isCollapsed) return@forEach
            items(items = chapters, key = { it.project.work }) { translated ->
                TranslatedChapterItem(
                    translated = translated,
                    isBusy = isBusy,
                    onRead = { onRead(translated.chapter) },
                    onEdit = { onOpen(translated.project) },
                    onDelete = { onDelete(translated.project) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        if (translations.manga.isNotEmpty() && translations.others.isNotEmpty()) {
            item(key = "others") {
                ListGroupHeader(text = stringResource(MR.strings.translations_from_files))
            }
        }
        items(items = translations.others, key = { it.work }) { project ->
            ProjectItem(
                project = project,
                isBusy = isBusy,
                onOpen = { onOpen(project) },
                onDelete = { onDelete(project) },
                modifier = Modifier.animateItem(),
            )
        }
    }
}

@Composable
private fun TranslatedMangaItem(
    manga: Manga,
    chapterCount: Int,
    isCollapsed: Boolean,
    onClickCover: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ListItem(
        leadingContent = {
            MangaCover.Book(
                data = manga.asMangaCover(),
                modifier = Modifier.height(72.dp),
                onClick = onClickCover,
            )
        },
        supportingContent = {
            Text(text = pluralStringResource(MR.plurals.manga_num_chapters, chapterCount, chapterCount))
        },
        trailingContent = {
            Icon(
                imageVector = if (isCollapsed) {
                    MaterialSymbols.Rounded.KeyboardArrowDown
                } else {
                    MaterialSymbols.Rounded.KeyboardArrowUp
                },
                contentDescription = stringResource(
                    if (isCollapsed) MR.strings.manga_info_expand else MR.strings.manga_info_collapse,
                ),
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier.clickable(onClick = onClick),
        content = {
            Text(
                text = manga.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}

/** Opens the reader once there's something to read, and what's left to do before that. */
@Composable
private fun TranslatedChapterItem(
    translated: TranslatedChapter,
    isBusy: Boolean,
    onRead: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLettered = translated.translation.isLettered
    ListItem(
        supportingContent = {
            Text(
                text = stringResource(
                    if (isLettered) MR.strings.translated else MR.strings.translation_not_finished,
                ),
            )
        },
        trailingContent = {
            Row {
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = MaterialSymbols.Rounded.Edit,
                        contentDescription = stringResource(MR.strings.translation_edit),
                    )
                }
                IconButton(onClick = onDelete, enabled = !isBusy) {
                    Icon(
                        imageVector = MaterialSymbols.Rounded.Delete,
                        contentDescription = stringResource(MR.strings.action_delete),
                    )
                }
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier.clickable(onClick = if (isLettered) onRead else onEdit),
        content = {
            Text(text = translated.chapter.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
        },
    )
}

@Composable
private fun ProjectItem(
    project: StoredProject,
    isBusy: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Card(onClick = onOpen, modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium),
        ) {
            AsyncImage(
                model = project.cover?.let(::File),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 72.dp, height = 96.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(MR.strings.translation_project_size, project.pages, project.bubbles),
                    style = MaterialTheme.typography.bodySmall,
                )
                val modified = DateUtils.formatDateTime(
                    context,
                    project.modified,
                    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL,
                )
                Text(
                    text = "$modified • ${Formatter.formatShortFileSize(context, project.size)}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            IconButton(onClick = onDelete, enabled = !isBusy) {
                Icon(
                    imageVector = MaterialSymbols.Rounded.Delete,
                    contentDescription = stringResource(MR.strings.action_delete),
                )
            }
        }
    }
}

// Many file managers don't know what a CBZ is
private val PICKED_TYPES = arrayOf(
    "image/*",
    "application/zip",
    "application/x-cbz",
    "application/vnd.comicbook+zip",
    "application/octet-stream",
)
