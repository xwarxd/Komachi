package mihon.core.migration.migrations

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mihon.core.migration.Migration
import mihon.core.migration.MigrationContext
import tachiyomi.core.common.preference.PreferenceStore

@Inject
@ContributesIntoSet(AppScope::class)
class SidePaddingMigration(
    private val preferenceStore: PreferenceStore,
    private val readerPreferences: ReaderPreferences,
) : Migration {
    override val version: Float = 40f

    override suspend fun invoke(migrationContext: MigrationContext): Boolean = withContext(Dispatchers.IO) {
        val oldLandscape = preferenceStore.getInt("landscape_padding", 0)
        val oldLongStrip = preferenceStore.getInt("webtoon_side_padding", 0)

        readerPreferences.sidePaddings.forEach { (readingMode, sidePadding) ->
            if (readingMode.type == ReadingMode.ViewerType.Webtoon) {
                sidePadding.portrait.set(oldLongStrip.get())
                sidePadding.landscape.set(oldLongStrip.get())
            } else {
                sidePadding.landscape.set(oldLandscape.get())
            }
        }

        oldLandscape.delete()
        oldLongStrip.delete()

        return@withContext true
    }
}
