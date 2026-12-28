package mihon.core.translator

import android.content.Context
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.serializer
import java.io.File

class TranslatorException(message: String, val isCancelled: Boolean = false) : Exception(message)

/**
 * The Bubble TL engine, which finds speech bubbles, talks to the translation services and letters the pages.
 *
 * A project is a folder the engine keeps its pages, bubbles and translations in, and every call loads it from there.
 * Progress and cancelling are shared by all calls, so only one long call may run at a time.
 */
@Inject
@SingleIn(AppScope::class)
class TranslationEngine(
    private val context: Context,
) {

    private val json = Json { ignoreUnknownKeys = true }

    private val startMutex = Mutex()
    private var info: TranslatorInfo? = null

    @Volatile
    private var isStarted = false

    private val nativeDir = File(context.applicationInfo.nativeLibraryDir)
    private val filesDir = File(context.filesDir, "translator")

    val projectsDir = File(filesDir, "projects")

    /** Whether the engine was built for this device's processor. */
    val isSupported: Boolean by lazy { File(nativeDir, "libbubbletl_ffi.so").exists() }

    /** Starts the engine if it isn't running yet. */
    @IgnorableReturnValue
    suspend fun start(): TranslatorInfo = startMutex.withLock {
        info ?: withContext(Dispatchers.IO) {
            if (!isSupported || !NativeTranslator.load()) {
                throw TranslatorException("The translator doesn't support this device's processor")
            }
            deleteUnfinishedProjects()
            val args = buildJsonObject {
                put("files_dir", filesDir.path)
                put("native_dir", nativeDir.path)
                put("export_dir", File(context.cacheDir, "translator_export").path)
            }
            json.decodeFromJsonElement(TranslatorInfo.serializer(), callNative("init", args))
        }.also {
            info = it
            isStarted = true
        }
    }

    /** The app may have been killed while the engine was still creating these. */
    private fun deleteUnfinishedProjects() {
        projectsDir.listFiles()
            ?.filter { it.isDirectory && !File(it, PROJECT_FILE).exists() }
            ?.forEach { it.deleteRecursively() }
    }

    /** What the running call has got to, with the log lines written since the last time this was called. */
    fun progress(): TranslatorProgress {
        if (!isStarted) return TranslatorProgress()
        val bytes = NativeTranslator.progress() ?: return TranslatorProgress()
        return json.decodeFromString(TranslatorProgress.serializer(), bytes.decodeToString())
    }

    /** Asks the running call to stop, which then fails with a cancelled [TranslatorException]. */
    fun cancel() {
        if (isStarted) NativeTranslator.cancel()
    }

    suspend fun options(): TranslatorOptions = call("options", serializer())

    suspend fun getSettings(): StoredSettings = call("settings_get", serializer())

    suspend fun setSettings(settings: JsonObject) {
        execute("settings_set") { put("settings", settings) }
    }

    /** Puts one section of the settings, or "all", back to the defaults and saves the result. */
    suspend fun resetSettings(
        section: String,
        settings: JsonObject,
    ): JsonObject = call("settings_reset", serializer()) {
        put("section", section)
        put("settings", settings)
    }

    suspend fun applyPreset(key: String, settings: JsonObject): JsonObject = call("preset_apply", serializer()) {
        put("key", key)
        put("settings", settings)
    }

    /** Saves the Gemini key, or removes it when blank. */
    suspend fun setApiKey(key: String) {
        execute("api_key_set") { put("key", key) }
    }

    /** Tries [key], or the saved one when blank, returning what the service answered. */
    suspend fun testApiKey(key: String): String = call("api_key_test", serializer()) { put("key", key) }

    suspend fun getGeminiModels(): List<String> = call("gemini_models", serializer())

    suspend fun getFonts(): TranslatorFonts = call("fonts", serializer())

    suspend fun importFont(file: File): TranslatorFont = call("font_import", serializer()) { put("path", file.path) }

    /** Letters [text] into a sample bubble and writes it to [output] as a PNG. */
    suspend fun renderPreview(
        settings: JsonObject,
        style: JsonObject?,
        text: String,
        width: Int,
        height: Int,
        output: File,
    ) {
        execute("preview") {
            put("settings", settings)
            style?.let { put("style", it) }
            put("text", text)
            put("w", width)
            put("h", height)
            put("out", output.path)
        }
    }

    suspend fun getPrompt(): String = call("prompt", serializer())

    suspend fun fetchLink(link: String): String = call("fetch_link", serializer()) { put("link", link) }

    suspend fun getProjects(): List<StoredProject> = call("projects", ListSerializer(serializer()))

    suspend fun openProject(work: String): TranslationProject = callOn(work, "project_open", serializer())

    suspend fun deleteProject(work: String) {
        execute("project_delete") { put("work", work) }
    }

    /** Makes a project of images or archives by finding the bubbles on their pages. */
    suspend fun detect(inputs: List<File>, name: String): TranslationProject = call("detect", serializer()) {
        put("inputs", buildJsonArray { inputs.forEach { add(JsonPrimitive(it.path)) } })
        put("name", name)
    }

    /** Letters the pages with these ids, or every page when null. */
    suspend fun render(
        work: String,
        pageIds: List<String>? = null,
    ): RenderResult = callOn(work, "render", serializer()) {
        if (pageIds == null) {
            put("pages", "all")
        } else {
            put("pages", buildJsonArray { pageIds.forEach { add(JsonPrimitive(it)) } })
        }
    }

    suspend fun setBubble(work: String, id: String, changes: BubbleChanges): TranslationProject =
        callOn(work, "set_bubble", serializer()) {
            put("id", id)
            if (changes.clear) put("clear", true)
            changes.translation?.let { put("translation", it) }
            changes.originalText?.let { put("original_text", it) }
            changes.eraseOnly?.let { put("erase_only", it) }
            changes.style?.let { put("style", it) }
        }

    /** Adds a bubble in a box given in page pixels. */
    suspend fun addBubble(work: String, pageIndex: Int, box: List<Float>, eraseOnly: Boolean): AddedBubble =
        callOn(work, "add_bubble", serializer()) {
            put("page", pageIndex)
            put("rect", buildJsonArray { box.forEach { add(JsonPrimitive(it)) } })
            put("erase_only", eraseOnly)
        }

    suspend fun deleteBubble(work: String, id: String): TranslationProject =
        callOn(work, "delete_bubble", serializer()) { put("id", id) }

    suspend fun clearTranslations(work: String): TranslationProject = callOn(work, "clear_all", serializer())

    /** Matches an AI chat's reply to the bubbles, and letters the pages with it if [apply] is set. */
    suspend fun importReply(work: String, text: String, apply: Boolean): ImportResult =
        callOn(work, "import", serializer()) {
            put("text", text)
            put("apply", apply)
        }

    suspend fun translateWithGemini(work: String): GeminiResult = callOn(work, "gemini", serializer())

    suspend fun rebuildSheets(work: String): TranslationProject = callOn(work, "rebuild_sheets", serializer())

    suspend fun zipSheets(work: String, outputDir: File, parts: Int): SheetsZip =
        callOn(work, "sheets_zip", serializer()) {
            put("root", outputDir.path)
            put("parts", parts)
        }

    suspend fun export(
        work: String,
        outputDir: File,
        imageFormat: String,
        container: String,
        parts: Int,
        renderFirst: Boolean,
    ): ExportResult = callOn(work, "export", serializer()) {
        put("root", outputDir.path)
        put("image_format", imageFormat)
        put("container", container)
        put("parts", parts)
        if (renderFirst) put("render", "all")
    }

    private suspend fun <T> callOn(
        work: String,
        method: String,
        serializer: KSerializer<T>,
        args: JsonObjectBuilder.() -> Unit = {},
    ): T = call(method, serializer) {
        put("work", work)
        args()
    }

    private suspend fun execute(
        method: String,
        args: JsonObjectBuilder.() -> Unit,
    ) {
        start()
        withContext(Dispatchers.IO) { callNative(method, buildJsonObject(args)) }
    }

    private suspend fun <T> call(
        method: String,
        serializer: KSerializer<T>,
        args: JsonObjectBuilder.() -> Unit = {},
    ): T {
        start()
        return withContext(Dispatchers.IO) {
            json.decodeFromJsonElement(serializer, callNative(method, buildJsonObject(args)))
        }
    }

    @IgnorableReturnValue
    private fun callNative(method: String, args: JsonObject): JsonElement {
        val bytes = NativeTranslator.call(method.encodeToByteArray(), args.toString().encodeToByteArray())
            ?: throw TranslatorException("The translator ran out of memory")
        val reply = json.decodeFromString(Reply.serializer(), bytes.decodeToString())
        if (!reply.ok) throw TranslatorException(reply.error, reply.cancelled)
        return reply.data
    }
}

/** What to change about a bubble, leaving out what stays as it is. */
data class BubbleChanges(
    val translation: String? = null,
    val originalText: String? = null,
    val eraseOnly: Boolean? = null,
    val style: JsonObject? = null,
    val clear: Boolean = false,
)

@Serializable
private class Reply(
    val ok: Boolean,
    val data: JsonElement = JsonNull,
    val error: String = "",
    val cancelled: Boolean = false,
)

private const val PROJECT_FILE = "project.json"
