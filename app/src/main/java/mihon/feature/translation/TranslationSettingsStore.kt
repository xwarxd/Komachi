package mihon.feature.translation

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import logcat.LogPriority
import mihon.core.metro.AppCoroutineScope
import mihon.core.translator.TranslationEngine
import mihon.core.translator.TranslatorException
import mihon.core.translator.TranslatorFont
import mihon.core.translator.TranslatorFonts
import mihon.core.translator.TranslatorInfo
import mihon.core.translator.TranslatorOptions
import tachiyomi.core.common.util.system.logcat
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

@Inject
@SingleIn(AppScope::class)
class TranslationSettingsStore(
    @AppCoroutineScope private val appScope: CoroutineScope,
    private val engine: TranslationEngine,
) {

    data class State(
        val settings: TranslationSettings,
        val hasApiKey: Boolean,
        val options: TranslatorOptions,
        val info: TranslatorInfo,
        /** Grows with every change to how pages are lettered, which leaves the ones already lettered out of date. */
        val styleVersion: Int = 0,
    )

    private val _state = MutableStateFlow<State?>(null)

    /** Null until [load] has finished. */
    val state = _state.asStateFlow()

    private val _fonts = MutableStateFlow<TranslatorFonts?>(null)
    val fonts = _fonts.asStateFlow()

    private val loadMutex = Mutex()
    private val saveMutex = Mutex()
    private var saveJob: Job? = null

    @Volatile
    private var hasUnsavedChanges = false

    @IgnorableReturnValue
    suspend fun load(): State = loadMutex.withLock {
        _state.value ?: run {
            val info = engine.start()
            val options = engine.options()
            val stored = engine.getSettings()
            State(TranslationSettings(stored.settings), stored.hasApiKey, options, info)
                .also { _state.value = it }
        }
    }

    /** Saves shortly after, so dragging a slider doesn't save every step. */
    fun update(changesLettering: Boolean = false, transform: (TranslationSettings) -> TranslationSettings) {
        _state.update {
            it?.copy(
                settings = transform(it.settings),
                styleVersion = if (changesLettering) it.styleVersion + 1 else it.styleVersion,
            )
        }
        hasUnsavedChanges = true
        saveJob?.cancel()
        saveJob = appScope.launch {
            delay(250.milliseconds)
            try {
                saveChanges()
            } catch (e: TranslatorException) {
                logcat(LogPriority.ERROR, e) { "Couldn't save the translator's settings" }
            }
        }
    }

    /** Saves what [update] hasn't yet. The engine reads its settings from disk, so needed before it uses them. */
    suspend fun saveChanges() = saveMutex.withLock {
        if (!hasUnsavedChanges) return@withLock
        // Before reading them, so a change made meanwhile is saved again
        hasUnsavedChanges = false
        val settings = _state.value?.settings ?: return@withLock
        engine.setSettings(settings.values)
    }

    suspend fun reset(section: TranslationSettingsSection) = replaceSettings { engine.resetSettings(section.key, it) }

    suspend fun applyPreset(key: String) = replaceSettings { engine.applyPreset(key, it) }

    private suspend fun replaceSettings(block: suspend (JsonObject) -> JsonObject) {
        val current = load()
        saveMutex.withLock {
            hasUnsavedChanges = false
            val replaced = block(current.settings.values)
            _state.update {
                it?.copy(settings = TranslationSettings(replaced), styleVersion = it.styleVersion + 1)
            }
        }
    }

    suspend fun setApiKey(key: String) {
        engine.setApiKey(key)
        _state.update { it?.copy(hasApiKey = key.isNotBlank()) }
    }

    suspend fun loadFonts() {
        _fonts.value = engine.getFonts()
    }

    @IgnorableReturnValue
    suspend fun importFont(file: File): TranslatorFont {
        val font = engine.importFont(file)
        loadFonts()
        return font
    }
}
