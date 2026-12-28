package mihon.core.translator

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

/** Reads replies recorded from the engine, which has no schema to check the models against. */
@Execution(ExecutionMode.CONCURRENT)
class TranslatorModelsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `start and options`() {
        val info = reply<TranslatorInfo>("init")
        info.version shouldBe "2.0.0"
        info.models.size shouldBe 2

        val options = reply<TranslatorOptions>("options")
        options.detectors.map { it.key } shouldBe
            listOf("combined", "ogkalu-yolov8m", "kitsumed-yolov8m-seg", "heuristic")
        options.containers.map { it.key } shouldBe listOf("same", "folder", "cbz", "zip")
        options.languages.first() shouldBe "Auto-detect"
        options.geminiModels.shouldNotBeEmpty()
        options.cases.shouldNotBeEmpty()
        options.aligns.shouldNotBeEmpty()
        options.imageFormats.shouldNotBeEmpty()
        options.stylePresets.shouldNotBeEmpty()

        reply<StoredSettings>("settings_get").settings["mode"] shouldNotBe null
        reply<TranslatorFonts>("fonts").fonts.first().path shouldBe "bundled:ComicNeue-Bold.ttf"
    }

    @Test
    fun `progress of a call`() {
        val progress = reply<TranslatorProgress>("progress")
        progress.current shouldBe 2
        progress.total shouldBe 2
        progress.message shouldBe "Detection done"
        progress.log.shouldNotBeEmpty()
    }

    @Test
    fun `project without translations`() {
        val stored = reply<List<StoredProject>>("projects").single()
        val project = reply<TranslationProject>("project_open")

        stored.work shouldBe project.work
        stored.pages shouldBe 2
        stored.bubbles shouldBe 4
        project.pages.map { it.fileName } shouldBe listOf("0001.png", "0002.png")
        project.pages.map { it.rendered } shouldBe listOf(null, null)
        project.pages.flatMap { it.bubbleIds } shouldBe project.bubbles.keys.toList()
        project.bubbles.values.forEach { bubble ->
            bubble.bbox.size shouldBe 4
            bubble.polygons.flatten().forEach { it.size shouldBe 2 }
        }
        project.translated shouldBe 0
        project.sheets.flatMap { it.bubbleIds } shouldBe project.bubbles.keys.toList()
    }

    @Test
    fun `bubble added by hand`() {
        val added = reply<AddedBubble>("add_bubble")
        added.id shouldBe "B005"
        added.project.bubbles.getValue(added.id).manual shouldBe true
        added.project.sheetsStale shouldBe true
    }

    @Test
    fun `reply of an AI chat`() {
        val checked = reply<ImportResult>("import_check")
        checked.matched shouldBe 4
        checked.project shouldBe null

        val applied = reply<ImportResult>("import_apply")
        val project = applied.project!!
        applied.render!!.errors.shouldBeEmpty()
        project.pages.all { it.rendered != null && it.renderedAt > 0 } shouldBe true
        project.translations.getValue("B001").translation shouldBe "¿Adónde vas ahora? 😀"
        project.translations.getValue("B001").renders shouldBe true
        project.translations.getValue("B005").style shouldNotBe null
        project.translated shouldBe 5
    }

    @Test
    fun `lettering, Gemini and saving`() {
        reply<RenderResult>("render_all").report!!.pagesWritten shouldBe 2

        val translated = reply<GeminiResult>("gemini")
        translated.matched shouldBe 4
        translated.missing shouldBe 0

        reply<SheetsZip>("sheets_zip").zips.size shouldBe 1

        val exported = reply<ExportResult>("export_cbz")
        exported.files.single().endsWith(".cbz") shouldBe true
        exported.pages shouldBe 2
        exported.translatedPages shouldBe 2
    }

    private inline fun <reified T> reply(name: String): T {
        val text = javaClass.getResource("/replies/$name.json")!!.readText()
        return json.decodeFromString(serializer(), text)
    }
}
