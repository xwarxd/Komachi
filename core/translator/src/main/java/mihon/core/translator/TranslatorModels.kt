package mihon.core.translator

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class TranslatorInfo(
    val version: String,
    val models: Map<String, Boolean>,
)

@Serializable
data class TranslatorOption(
    val key: String,
    val label: String,
)

@Serializable
data class TranslatorOptions(
    val detectors: List<TranslatorOption> = emptyList(),
    val languages: List<String> = emptyList(),
    @SerialName("gemini_models") val geminiModels: List<String> = emptyList(),
    val cases: List<TranslatorOption> = emptyList(),
    val aligns: List<TranslatorOption> = emptyList(),
    @SerialName("image_formats") val imageFormats: List<TranslatorOption> = emptyList(),
    val containers: List<TranslatorOption> = emptyList(),
    @SerialName("style_presets") val stylePresets: List<TranslatorOption> = emptyList(),
)

@Serializable
data class StoredSettings(
    val settings: JsonObject,
    @SerialName("has_api_key") val hasApiKey: Boolean,
)

@Serializable
data class TranslatorFont(
    val label: String,
    val path: String,
)

@Serializable
data class TranslatorFonts(
    val fonts: List<TranslatorFont> = emptyList(),
    val default: String? = null,
)

@Serializable
data class TranslatorProgress(
    @SerialName("cur") val current: Int = 0,
    val total: Int = 0,
    @SerialName("msg") val message: String = "",
    val log: List<String> = emptyList(),
)

@Serializable
data class StoredProject(
    val work: String,
    val name: String,
    val pages: Int,
    val bubbles: Int,
    val modified: Long,
    val size: Long,
    val cover: String? = null,
)

@Serializable
data class TranslationProject(
    val work: String,
    val name: String,
    @SerialName("sheets_stale") val sheetsStale: Boolean = false,
    val pages: List<TranslationPage> = emptyList(),
    val bubbles: Map<String, TranslationBubble> = emptyMap(),
    val translations: Map<String, BubbleTranslation> = emptyMap(),
    val sheets: List<BubbleSheet> = emptyList(),
    @SerialName("page_parts") val pageParts: List<PartChoice> = emptyList(),
    @SerialName("sheet_parts") val sheetParts: List<PartChoice> = emptyList(),
    val translated: Int = 0,
)

@Serializable
data class TranslationPage(
    val id: String,
    @SerialName("rel") val relativePath: String,
    val source: String,
    val width: Int,
    val height: Int,
    val rendered: String? = null,
    @SerialName("rendered_at") val renderedAt: Long = 0,
    @SerialName("bubble_ids") val bubbleIds: List<String> = emptyList(),
) {
    val fileName: String get() = relativePath.substringAfterLast('/')
}

@Serializable
data class TranslationBubble(
    @SerialName("page_id") val pageId: String,
    /** x, y, width and height in page pixels. */
    val bbox: List<Float>,
    val polygons: List<List<List<Float>>> = emptyList(),
    val manual: Boolean = false,
) {
    val area: Float get() = bbox[2] * bbox[3]
}

@Serializable
data class BubbleTranslation(
    val translation: String = "",
    @SerialName("original_text") val originalText: String = "",
    @SerialName("erase_only") val eraseOnly: Boolean = false,
    val style: JsonObject? = null,
) {
    /** Whether the bubble changes the page, by lettering or erasing. */
    val renders: Boolean get() = eraseOnly || translation.isNotBlank()
}

@Serializable
data class BubbleSheet(
    val index: Int,
    val file: String,
    val width: Int,
    val height: Int,
    @SerialName("bubble_ids") val bubbleIds: List<String> = emptyList(),
    @SerialName("updated_at") val updatedAt: Long = 0,
)

@Serializable
data class PartChoice(
    val parts: Int,
    val label: String,
)

@Serializable
data class RenderReport(
    @SerialName("pages_written") val pagesWritten: Int = 0,
    val bubbles: Int = 0,
    val overflow: List<String> = emptyList(),
    val errors: List<String> = emptyList(),
)

@Serializable
data class RenderResult(
    val report: RenderReport? = null,
    val project: TranslationProject,
)

@Serializable
data class ImportResult(
    val summary: String,
    val matched: Int,
    val render: RenderReport? = null,
    val project: TranslationProject? = null,
)

@Serializable
data class GeminiResult(
    val summary: String,
    val matched: Int,
    val missing: Int,
    val render: RenderReport? = null,
    val project: TranslationProject,
)

@Serializable
data class AddedBubble(
    val id: String,
    val project: TranslationProject,
)

@Serializable
data class SheetsZip(
    val zips: List<String>,
    val sheets: Int,
    val project: TranslationProject,
)

@Serializable
data class ExportResult(
    val outputs: List<String>,
    val files: List<String>,
    val pages: Int,
    @SerialName("translated_pages") val translatedPages: Int,
)
