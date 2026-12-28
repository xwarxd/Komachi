package mihon.feature.translation.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hippo.unifile.UniFile
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.core.translator.TranslationEngine
import mihon.core.translator.TranslatorException
import mihon.feature.translation.TranslationSettings
import mihon.feature.translation.TranslationSettingsStore
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import java.io.File
import java.io.IOException

/** What the editors of the page style and of one bubble's style share. */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class LetteringViewModel(
    private val context: Context,
    private val engine: TranslationEngine,
    private val settingsStore: TranslationSettingsStore,
) : ViewModel() {

    val state = settingsStore.state
    val fonts = settingsStore.fonts

    init {
        launchReportingErrors {
            settingsStore.load()
            if (fonts.value == null) settingsStore.loadFonts()
        }
    }

    fun updatePageStyle(transform: (TranslationSettings) -> TranslationSettings) =
        settingsStore.update(changesLettering = true, transform)

    fun applyPreset(key: String) = launchReportingErrors { settingsStore.applyPreset(key) }

    fun importFont(uri: Uri, onImported: (path: String) -> Unit) = launchReportingErrors {
        val directory = File(context.cacheDir, "translator_font")
        try {
            val file = withContext(Dispatchers.IO) {
                directory.mkdirs()
                val picked = UniFile.fromUri(context, uri) ?: throw IOException("Can't open $uri")
                File(directory, picked.name?.replace('/', '_') ?: "font.ttf").also { file ->
                    picked.openInputStream().use { input -> file.outputStream().use { input.copyTo(it) } }
                }
            }
            onImported(settingsStore.importFont(file).path)
        } finally {
            directory.deleteRecursively()
        }
    }

    suspend fun renderPreview(settings: TranslationSettings, style: TranslationSettings?, text: String): ImageBitmap? {
        val file = withContext(Dispatchers.IO) { File.createTempFile("translator_preview", ".png", context.cacheDir) }
        return try {
            engine.renderPreview(settings.values, style?.values, text, PREVIEW_WIDTH, PREVIEW_HEIGHT, file)
            withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }
        } catch (e: TranslatorException) {
            logcat(LogPriority.ERROR, e)
            null
        } finally {
            file.delete()
        }
    }

    private fun launchReportingErrors(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: TranslatorException) {
                context.toast(e.message)
            } catch (e: IOException) {
                logcat(LogPriority.ERROR, e)
                context.toast(MR.strings.unknown_error)
            }
        }
    }

    companion object {
        const val PREVIEW_WIDTH = 560
        const val PREVIEW_HEIGHT = 260
    }
}
