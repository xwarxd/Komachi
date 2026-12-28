package mihon.feature.translation.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.flowWithLifecycle
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AppBar
import eu.kanade.tachiyomi.util.storage.getUriCompat
import eu.kanade.tachiyomi.util.system.startActivityOrToast
import kotlinx.coroutines.flow.collectLatest
import mihon.core.navigation.LocalNavigator
import mihon.feature.translation.TranslationJob
import mihon.feature.translation.TranslationManager
import mihon.feature.translation.TranslationMessage
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import java.io.File

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class TranslationJobViewModel(
    private val manager: TranslationManager,
) : ViewModel() {
    val job = manager.job
    val messages = manager.messages

    fun cancel() = manager.cancel()
}

/** Screen that shows what the translator is doing and what came of it, whichever screen started that. */
@Composable
internal fun TranslationScaffold(
    title: String,
    subtitle: String? = null,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val navigator = LocalNavigator.current
    val viewModel = metroViewModel<TranslationJobViewModel>()
    val job by viewModel.job.collectAsStateWithLifecycle()

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        viewModel.messages.flowWithLifecycle(lifecycle).collectLatest { message ->
            val result = snackbarHostState.showSnackbar(
                message = message.text,
                actionLabel = context.stringResource(MR.strings.action_share).takeIf { message.files.isNotEmpty() },
                withDismissAction = message.kind == TranslationMessage.Kind.ERROR,
                duration = when {
                    message.kind == TranslationMessage.Kind.ERROR -> SnackbarDuration.Indefinite
                    message.kind == TranslationMessage.Kind.WARNING -> SnackbarDuration.Long
                    message.files.isNotEmpty() -> SnackbarDuration.Long
                    else -> SnackbarDuration.Short
                },
            )
            if (result == SnackbarResult.ActionPerformed) context.shareFiles(message.files)
        }
    }

    Scaffold(
        topBar = { scrollBehavior ->
            Column {
                AppBar(
                    title = title,
                    subtitle = subtitle,
                    navigateUp = { if (!navigator.pop()) activity?.finish() },
                    actions = actions,
                    scrollBehavior = scrollBehavior,
                )
                JobProgress(job = job, onCancel = viewModel::cancel)
            }
        },
        bottomBar = bottomBar,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = floatingActionButton,
        content = content,
    )
}

/** Always takes up the line's height, so short work doesn't move the content. */
@Composable
internal fun JobProgress(job: TranslationJob?, onCancel: () -> Unit) {
    Column {
        if (job != null && !job.isQuiet) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = MaterialTheme.padding.medium, end = MaterialTheme.padding.small),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = job.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = job.message.ifEmpty { stringResource(MR.strings.loading) },
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(onClick = onCancel) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp),
        ) {
            val progress = job?.progress
            when {
                job == null -> {}
                progress == null -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                else -> LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

internal fun Context.shareFiles(files: List<File>) {
    if (files.isEmpty()) return
    val uris = files.map { it.getUriCompat(this) }
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.single())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }
    val isArchive = files.all { it.extension.lowercase() in setOf("zip", "cbz") }
    intent.type = if (isArchive) "application/zip" else "image/*"
    // The permission to read only covers what's in the clip data
    intent.clipData = ClipData.newRawUri(null, uris.first()).apply {
        uris.drop(1).forEach { addItem(ClipData.Item(it)) }
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    startActivityOrToast(Intent.createChooser(intent, stringResource(MR.strings.action_share)))
}
