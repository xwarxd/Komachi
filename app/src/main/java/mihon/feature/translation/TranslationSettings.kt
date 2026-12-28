package mihon.feature.translation

import androidx.compose.runtime.Immutable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull

/**
 * The translator's settings, or the style of one bubble. Kept as the engine's own JSON, so options this app doesn't
 * know survive being saved.
 */
@Immutable
data class TranslationSettings(val values: JsonObject) {

    val usesGemini: Boolean get() = string(MODE) == MODE_GEMINI
    val targetLanguage: String get() = string(TARGET_LANGUAGE, "English")
    val geminiModel: String get() = string(GEMINI_MODEL)

    val isEmpty: Boolean get() = values.isEmpty()

    fun has(key: String): Boolean = key in values

    fun string(key: String, default: String = ""): String = primitive(key)?.contentOrNull ?: default

    fun float(key: String, default: Float): Float = primitive(key)?.floatOrNull ?: default

    fun boolean(key: String, default: Boolean): Boolean = booleanOrNull(key) ?: default

    fun booleanOrNull(key: String): Boolean? = primitive(key)?.booleanOrNull

    private fun primitive(key: String) = values[key] as? JsonPrimitive

    fun with(key: String, value: String): TranslationSettings = with(key, JsonPrimitive(value))

    fun with(key: String, value: Number): TranslationSettings = with(key, JsonPrimitive(value))

    fun with(key: String, value: Boolean): TranslationSettings = with(key, JsonPrimitive(value))

    fun without(key: String): TranslationSettings = TranslationSettings(JsonObject(values - key))

    private fun with(key: String, value: JsonPrimitive) = TranslationSettings(JsonObject(values + (key to value)))

    companion object {
        val EMPTY = TranslationSettings(JsonObject(emptyMap()))

        const val MODE = "mode"
        const val MODE_MANUAL = "manual"
        const val MODE_GEMINI = "gemini"
        const val SOURCE_LANGUAGE = "source_language"
        const val TARGET_LANGUAGE = "target_language"
        const val EXTRA_INSTRUCTIONS = "extra_instructions"
        const val GEMINI_MODEL = "gemini_model"
        const val GEMINI_FALLBACK_MODEL = "gemini_fallback_model"

        const val DETECTOR = "detector_preset"
        const val DETECTION_CONFIDENCE = "det_confidence"
        const val READING_DIRECTION = "reading_direction"
        const val SKIP_EMPTY_BUBBLES = "skip_empty_bubbles"

        const val FONT = "font_path"
        const val FONT_MIN_SIZE = "font_min_size"
        const val FONT_MAX_SIZE = "font_max_size"
        const val UNIFORM_FONT_SIZE = "uniform_font_size"
        const val TEXT_CASE = "text_case"
        const val TEXT_ALIGN = "text_align"
        const val BOLD = "bold"
        const val ITALIC = "italic"
        const val LETTER_SPACING = "letter_spacing"
        const val LINE_SPACING = "line_spacing"
        const val PADDING = "padding_ratio"
        const val TEXT_COLOR = "text_color"
        const val OUTLINE_WIDTH = "stroke_width"
        const val OUTLINE_COLOR = "stroke_color"
        const val HYPHENATE = "hyphenate"

        const val BUBBLE_SIZE_SCALE = "size_scale"
        const val BUBBLE_ALIGN = "align"

        const val CLEAN_METHOD = "clean_method"
        const val JPEG_QUALITY = "jpeg_quality"
        const val EXPORT_IMAGE_FORMAT = "export_image_format"
        const val EXPORT_CONTAINER = "export_container"

        const val COLOR_AUTO = "auto"
    }
}

/** The groups of settings the engine can reset on their own. */
enum class TranslationSettingsSection(val key: String) {
    TRANSLATION("translation"),
    GEMINI("gemini"),
    LETTERING("lettering"),
    DETECTION("detection"),
    OUTPUT("output"),
    ALL("all"),
}
