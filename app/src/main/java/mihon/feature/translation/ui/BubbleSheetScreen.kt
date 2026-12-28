package mihon.feature.translation.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import mihon.core.navigation.BubbleSheetRoute
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun BubbleSheetScreen(route: BubbleSheetRoute) {
    TranslationScaffold(title = stringResource(MR.strings.translation_sheet_title, route.index + 1)) { contentPadding ->
        PageCanvas(
            file = route.file,
            version = route.version,
            pageSize = Size(route.width.toFloat(), route.height.toFloat()),
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
        )
    }
}
