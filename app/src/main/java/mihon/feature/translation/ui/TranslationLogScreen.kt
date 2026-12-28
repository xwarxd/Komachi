package mihon.feature.translation.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.tachiyomi.util.system.copyToClipboard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import mihon.feature.translation.TranslationManager
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.ContentCopy
import mihon.icons.materialsymbols.rounded.DeleteSweep
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class TranslationLogViewModel(
    private val manager: TranslationManager,
) : ViewModel() {
    val log = manager.log

    init {
        viewModelScope.launch(Dispatchers.IO) { manager.readLog() }
    }

    fun clear() = manager.clearLog()
}

@Composable
fun TranslationLogScreen() {
    val context = LocalContext.current
    val viewModel = metroViewModel<TranslationLogViewModel>()
    val log by viewModel.log.collectAsStateWithLifecycle()

    val title = stringResource(MR.strings.translation_log)
    TranslationScaffold(
        title = title,
        actions = {
            AppBarActions(
                listOf(
                    AppBar.Action(
                        title = stringResource(MR.strings.action_copy_to_clipboard),
                        icon = MaterialSymbols.Rounded.ContentCopy,
                        onClick = { context.copyToClipboard(title, log.joinToString("\n")) },
                        enabled = log.isNotEmpty(),
                    ),
                    AppBar.Action(
                        title = stringResource(MR.strings.translation_action_clear),
                        icon = MaterialSymbols.Rounded.DeleteSweep,
                        onClick = viewModel::clear,
                        enabled = log.isNotEmpty(),
                    ),
                ),
            )
        },
    ) { contentPadding ->
        if (log.isEmpty()) {
            EmptyScreen(MR.strings.translation_log_empty, modifier = Modifier.padding(contentPadding))
            return@TranslationScaffold
        }
        val listState = rememberLazyListState()
        LaunchedEffect(log.size) { listState.scrollToItem(log.lastIndex) }
        LazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            items(log) { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.padding(horizontal = MaterialTheme.padding.medium),
                )
            }
        }
    }
}
