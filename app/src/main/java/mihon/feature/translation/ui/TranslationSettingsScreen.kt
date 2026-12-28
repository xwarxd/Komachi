package mihon.feature.translation.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.icerock.moko.resources.StringResource
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.more.settings.widget.SwitchPreferenceWidget
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.TranslationLogRoute
import mihon.core.translator.TranslationEngine
import mihon.core.translator.TranslatorException
import mihon.feature.translation.TranslationSettings
import mihon.feature.translation.TranslationSettingsSection
import mihon.feature.translation.TranslationSettingsStore
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Refresh
import mihon.icons.materialsymbols.roundedfilled.Visibility
import mihon.icons.materialsymbols.roundedfilled.VisibilityOff
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.HeadingItem
import tachiyomi.presentation.core.components.SliderItem
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import kotlin.math.roundToInt

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class TranslationSettingsViewModel(
    private val context: Context,
    private val engine: TranslationEngine,
    private val store: TranslationSettingsStore,
) : ViewModel() {

    val state = store.state

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    private val _isTestingKey = MutableStateFlow(false)
    val isTestingKey = _isTestingKey.asStateFlow()

    private val _availableModels = MutableStateFlow<List<String>>(emptyList())

    /** The Gemini models the saved key can use. */
    val availableModels = _availableModels.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                store.load()
            } catch (e: TranslatorException) {
                _error.value = e.message
            }
        }
    }

    fun update(transform: (TranslationSettings) -> TranslationSettings) = store.update(transform = transform)

    fun updateLettering(transform: (TranslationSettings) -> TranslationSettings) =
        store.update(changesLettering = true, transform)

    /** Returns whether it worked. */
    suspend fun reset(section: TranslationSettingsSection): Boolean = try {
        store.reset(section)
        true
    } catch (e: TranslatorException) {
        context.toast(e.message)
        false
    }

    fun saveKey(key: String) {
        viewModelScope.launch {
            try {
                store.setApiKey(key.trim())
                context.toast(
                    if (key.isBlank()) MR.strings.translation_key_removed else MR.strings.translation_key_saved,
                )
            } catch (e: TranslatorException) {
                context.toast(e.message)
            }
        }
    }

    fun testKey(key: String) {
        viewModelScope.launch {
            _isTestingKey.value = true
            try {
                context.toast(engine.testApiKey(key.trim()))
            } catch (e: TranslatorException) {
                context.toast(e.message)
            } finally {
                _isTestingKey.value = false
            }
        }
    }

    fun loadModels() {
        viewModelScope.launch {
            if (!store.state.first { it != null }!!.hasApiKey) return@launch
            try {
                _availableModels.value = engine.getGeminiModels()
            } catch (_: TranslatorException) {
                // The suggested ones are still there to pick from
            }
        }
    }
}

@Composable
fun TranslationSettingsScreen() {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val viewModel = metroViewModel<TranslationSettingsViewModel>()
    val state = viewModel.state.collectAsStateWithLifecycle().value
    val error by viewModel.error.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var isConfirmingReset by rememberSaveable { mutableStateOf(false) }

    fun reset(section: TranslationSettingsSection) {
        val before = state?.settings ?: return
        scope.launch {
            if (!viewModel.reset(section)) return@launch
            val result = snackbarHostState.showSnackbar(
                message = context.stringResource(MR.strings.translation_settings_reset),
                actionLabel = context.stringResource(MR.strings.translation_action_undo),
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.updateLettering { before }
        }
    }

    TranslationScaffold(
        title = stringResource(MR.strings.translation_settings),
        snackbarHostState = snackbarHostState,
    ) { contentPadding ->
        val startError = error
        if (startError != null) {
            EmptyScreen(message = startError, modifier = Modifier.padding(contentPadding))
            return@TranslationScaffold
        }
        if (state == null) {
            LoadingScreen(Modifier.padding(contentPadding))
            return@TranslationScaffold
        }
        val settings = state.settings
        val options = state.options
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(contentPadding),
        ) {
            Section(MR.strings.translation_section_translation) { reset(TranslationSettingsSection.TRANSLATION) }
            Column(modifier = Modifier.padding(horizontal = MaterialTheme.padding.medium)) {
                ModeChips(
                    usesGemini = settings.usesGemini,
                    onSelect = { mode -> viewModel.update { it.with(TranslationSettings.MODE, mode) } },
                )
            }
            ChoiceItem(
                title = stringResource(MR.strings.translation_from),
                value = settings.string(TranslationSettings.SOURCE_LANGUAGE, AUTO_DETECT),
                entries = options.languages.associateWith { it },
                onValueChange = { choice -> viewModel.update { it.with(TranslationSettings.SOURCE_LANGUAGE, choice) } },
            )
            ChoiceItem(
                title = stringResource(MR.strings.translation_to),
                value = settings.targetLanguage,
                entries = (options.languages - AUTO_DETECT).associateWith { it },
                onValueChange = { choice -> viewModel.update { it.with(TranslationSettings.TARGET_LANGUAGE, choice) } },
            )
            OutlinedTextField(
                value = settings.string(TranslationSettings.EXTRA_INSTRUCTIONS),
                onValueChange = { text -> viewModel.update { it.with(TranslationSettings.EXTRA_INSTRUCTIONS, text) } },
                label = { Text(text = stringResource(MR.strings.translation_extra_instructions)) },
                placeholder = { Text(text = stringResource(MR.strings.translation_extra_instructions_example)) },
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MaterialTheme.padding.medium),
            )

            Section(MR.strings.translation_section_gemini) { reset(TranslationSettingsSection.GEMINI) }
            GeminiKey(viewModel = viewModel, hasKey = state.hasApiKey)
            ModelItem(
                viewModel = viewModel,
                title = stringResource(MR.strings.translation_model),
                key = TranslationSettings.GEMINI_MODEL,
                state = state,
            )
            ModelItem(
                viewModel = viewModel,
                title = stringResource(MR.strings.translation_fallback_model),
                key = TranslationSettings.GEMINI_FALLBACK_MODEL,
                state = state,
            )

            Section(MR.strings.translation_section_lettering) { reset(TranslationSettingsSection.LETTERING) }
            PageStyleEditor(onReset = { reset(TranslationSettingsSection.LETTERING) })

            Section(MR.strings.translation_section_detection) { reset(TranslationSettingsSection.DETECTION) }
            DetectionSettings(viewModel = viewModel, state = state)

            Section(MR.strings.translation_section_output) { reset(TranslationSettingsSection.OUTPUT) }
            ChoiceItem(
                title = stringResource(MR.strings.translation_clean_method),
                value = settings.string(TranslationSettings.CLEAN_METHOD, "fill"),
                entries = mapOf(
                    "fill" to stringResource(MR.strings.translation_clean_fill),
                    "inpaint" to stringResource(MR.strings.translation_clean_inpaint),
                ),
                onValueChange = { choice ->
                    viewModel.updateLettering { it.with(TranslationSettings.CLEAN_METHOD, choice) }
                },
            )
            SliderItem(
                value = settings.float(TranslationSettings.JPEG_QUALITY, 95f).roundToInt(),
                valueRange = 60..100,
                label = stringResource(MR.strings.translation_jpeg_quality),
                onChange = { quality -> viewModel.update { it.with(TranslationSettings.JPEG_QUALITY, quality) } },
            )
            TextPreferenceWidget(
                title = stringResource(MR.strings.translation_reset_all),
                icon = MaterialSymbols.Rounded.Refresh,
                onPreferenceClick = { isConfirmingReset = true },
            )

            HeadingItem(MR.strings.pref_category_about)
            TextPreferenceWidget(
                title = "Bubble TL ${state.info.version}",
                subtitle = state.info.models.entries
                    .map { (model, isPresent) ->
                        val status = if (isPresent) {
                            MR.strings.translation_model_ok
                        } else {
                            MR.strings.translation_model_absent
                        }
                        stringResource(status, model)
                    }
                    .joinToString("\n"),
            )
            TextPreferenceWidget(
                title = stringResource(MR.strings.translation_log),
                onPreferenceClick = { navigator.push(TranslationLogRoute) },
            )
        }
    }

    if (isConfirmingReset) {
        ConfirmDialog(
            title = stringResource(MR.strings.translation_reset_all),
            text = stringResource(MR.strings.translation_reset_all_summary),
            confirmLabel = stringResource(MR.strings.action_reset),
            onConfirm = { reset(TranslationSettingsSection.ALL) },
            onDismissRequest = { isConfirmingReset = false },
        )
    }
}

@Composable
private fun Section(title: StringResource, onReset: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(end = MaterialTheme.padding.small),
    ) {
        Column(modifier = Modifier.weight(1f)) { HeadingItem(title) }
        TextButton(onClick = onReset) {
            Text(text = stringResource(MR.strings.action_reset))
        }
    }
}

@Composable
private fun GeminiKey(viewModel: TranslationSettingsViewModel, hasKey: Boolean) {
    val uriHandler = LocalUriHandler.current
    val isTesting by viewModel.isTestingKey.collectAsStateWithLifecycle()
    // Not saveable, so the key isn't written to the saved state
    val key = remember { TextFieldState() }
    val hasInput = key.text.isNotBlank()
    var isVisible by remember { mutableStateOf(false) }
    Column(modifier = Modifier.padding(horizontal = MaterialTheme.padding.medium)) {
        Text(
            text = stringResource(
                if (hasKey) MR.strings.translation_key_present else MR.strings.translation_key_absent,
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedSecureTextField(
            state = key,
            label = {
                Text(
                    text = stringResource(
                        if (hasKey) MR.strings.translation_key_new else MR.strings.translation_key,
                    ),
                )
            },
            textObfuscationMode = if (isVisible) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                IconButton(onClick = { isVisible = !isVisible }) {
                    Icon(
                        imageVector = if (isVisible) {
                            MaterialSymbols.RoundedFilled.VisibilityOff
                        } else {
                            MaterialSymbols.RoundedFilled.Visibility
                        },
                        contentDescription = null,
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small)) {
            Button(
                onClick = {
                    viewModel.saveKey(key.text.toString())
                    key.clearText()
                },
                enabled = hasInput,
            ) {
                Text(text = stringResource(MR.strings.action_save))
            }
            OutlinedButton(
                onClick = { viewModel.testKey(key.text.toString()) },
                enabled = !isTesting && (hasKey || hasInput),
            ) {
                Text(
                    text = stringResource(
                        if (isTesting) MR.strings.translation_key_testing else MR.strings.translation_key_test,
                    ),
                )
            }
            if (hasKey) {
                TextButton(onClick = { viewModel.saveKey("") }) {
                    Text(text = stringResource(MR.strings.translation_key_remove))
                }
            } else {
                TextButton(onClick = { uriHandler.openUri(KEY_URL) }) {
                    Text(text = stringResource(MR.strings.translation_key_get))
                }
            }
        }
    }
}

@Composable
private fun ModelItem(
    viewModel: TranslationSettingsViewModel,
    title: String,
    key: String,
    state: TranslationSettingsStore.State,
) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    val current = state.settings.string(key)
    TextPreferenceWidget(
        title = title,
        subtitle = current,
        onPreferenceClick = {
            viewModel.loadModels()
            isOpen = true
        },
    )
    if (!isOpen) return

    val available by viewModel.availableModels.collectAsStateWithLifecycle()
    var model by rememberSaveable { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = { isOpen = false },
        title = { Text(text = title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = model, onValueChange = { model = it }, singleLine = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small)) {
                    (state.options.geminiModels + available).distinct().forEach { suggestion ->
                        SuggestionChip(onClick = { model = suggestion }, label = { Text(text = suggestion) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    viewModel.update { it.with(key, model.trim()) }
                    isOpen = false
                },
                enabled = model.isNotBlank(),
            ) {
                Text(text = stringResource(MR.strings.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = { isOpen = false }) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
    )
}

@Composable
private fun DetectionSettings(viewModel: TranslationSettingsViewModel, state: TranslationSettingsStore.State) {
    val settings = state.settings
    ChoiceItem(
        title = stringResource(MR.strings.translation_detector),
        value = settings.string(TranslationSettings.DETECTOR, "combined"),
        entries = state.options.detectors.toEntries(),
        onValueChange = { choice -> viewModel.update { it.with(TranslationSettings.DETECTOR, choice) } },
    )
    val confidence = (settings.float(TranslationSettings.DETECTION_CONFIDENCE, 0.35f) * 100).roundToInt()
    SliderItem(
        value = confidence,
        valueRange = 10..90,
        label = stringResource(MR.strings.translation_confidence),
        valueString = "$confidence%",
        steps = 0,
        onChange = { percent ->
            viewModel.update { it.with(TranslationSettings.DETECTION_CONFIDENCE, percent / 100f) }
        },
    )
    ChoiceItem(
        title = stringResource(MR.strings.translation_reading_order),
        value = settings.string(TranslationSettings.READING_DIRECTION, "rtl"),
        entries = mapOf(
            "rtl" to stringResource(MR.strings.translation_reading_order_rtl),
            "ltr" to stringResource(MR.strings.translation_reading_order_ltr),
        ),
        onValueChange = { choice -> viewModel.update { it.with(TranslationSettings.READING_DIRECTION, choice) } },
    )
    SwitchPreferenceWidget(
        title = stringResource(MR.strings.translation_skip_empty),
        checked = settings.boolean(TranslationSettings.SKIP_EMPTY_BUBBLES, true),
        onCheckedChanged = { checked ->
            viewModel.update { it.with(TranslationSettings.SKIP_EMPTY_BUBBLES, checked) }
        },
    )
    Text(
        text = stringResource(MR.strings.translation_detection_note),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(horizontal = MaterialTheme.padding.medium),
    )
}

private const val AUTO_DETECT = "Auto-detect"
private const val KEY_URL = "https://aistudio.google.com/apikey"
