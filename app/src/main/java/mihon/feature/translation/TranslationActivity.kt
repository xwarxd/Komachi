package mihon.feature.translation

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.base.activity.BaseActivity
import eu.kanade.tachiyomi.util.view.setComposeContent
import mihon.core.navigation.AssistContentManager
import mihon.core.navigation.LocalAssistContentManager
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.NavigatorDisplay
import mihon.core.navigation.TranslationProjectRoute
import mihon.core.navigation.TranslationSettingsRoute
import mihon.core.navigation.TranslationsRoute
import mihon.core.navigation.appEntries
import mihon.core.navigation.predictiveBackPop
import mihon.core.navigation.rememberNavigator
import mihon.core.navigation.rememberPredictiveBackNavEntryDecorator
import soup.compose.material.motion.animation.materialSharedAxisX
import soup.compose.material.motion.animation.rememberSlideDistance

/**
 * Shows the translator's screens on top of the reader or from a notification, so going back returns there.
 */
class TranslationActivity : BaseActivity() {

    init {
        registerSecureActivity(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(
                OVERRIDE_TRANSITION_OPEN,
                R.anim.shared_axis_x_push_enter,
                R.anim.shared_axis_x_push_exit,
            )
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.shared_axis_x_push_enter, R.anim.shared_axis_x_push_exit)
        }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val work = intent.getStringExtra(WORK_KEY)
        val root = when {
            work != null -> TranslationProjectRoute(work)
            intent.getBooleanExtra(SETTINGS_KEY, false) -> TranslationSettingsRoute
            else -> TranslationsRoute
        }

        setComposeContent {
            val navigator = rememberNavigator(root)
            val slideDistance = rememberSlideDistance()
            CompositionLocalProvider(
                LocalNavigator provides navigator,
                LocalAssistContentManager provides remember { AssistContentManager() },
            ) {
                NavigatorDisplay(
                    navigator = navigator,
                    transitionSpec = { materialSharedAxisX(forward = true, slideDistance = slideDistance) },
                    popTransitionSpec = { materialSharedAxisX(forward = false, slideDistance = slideDistance) },
                    predictivePopTransitionSpec = { predictiveBackPop() },
                    entryDecorators = listOf(
                        rememberSaveableStateHolderNavEntryDecorator(),
                        rememberViewModelStoreNavEntryDecorator(),
                        rememberPredictiveBackNavEntryDecorator(navigator),
                    ),
                    entryProvider = entryProvider { appEntries() },
                )
            }
        }
    }

    override fun finish() {
        super.finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(
                OVERRIDE_TRANSITION_CLOSE,
                R.anim.shared_axis_x_pop_enter,
                R.anim.shared_axis_x_pop_exit,
            )
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.shared_axis_x_pop_enter, R.anim.shared_axis_x_pop_exit)
        }
    }

    companion object {
        private const val WORK_KEY = "work"
        private const val SETTINGS_KEY = "settings"

        /** Opens the project in [work], or the list of projects when null. */
        fun newIntent(context: Context, work: String? = null): Intent =
            Intent(context, TranslationActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(WORK_KEY, work)
            }

        fun newSettingsIntent(context: Context): Intent = newIntent(context).putExtra(SETTINGS_KEY, true)
    }
}
