package us.trmnl.companion

import android.app.Activity
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.slack.circuit.foundation.Circuit
import com.slack.circuit.foundation.CircuitCompositionLocals
import com.slack.circuit.foundation.NavigableCircuitContent
import com.slack.circuit.foundation.navstack.rememberSaveableNavStack
import com.slack.circuit.foundation.rememberCircuitNavigator
import com.slack.circuit.overlay.ContentWithOverlays
import com.slack.circuit.sharedelements.SharedElementTransitionLayout
import com.slack.circuitx.gesturenavigation.GestureNavigationDecorationFactory
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.android.ActivityKey
import us.trmnl.companion.core.model.PairingLinkParser
import us.trmnl.companion.core.ui.theme.TRMNLCompanionAppTheme
import us.trmnl.companion.feature.dashboard.DashboardScreen
import us.trmnl.companion.feature.pairing.PairingScreen
import us.trmnl.companion.feature.privacy.PrivacyPolicyScreen

/**
 * Single-activity host for the Circuit nav stack, handling pairing deep links and Health Connect
 * permission rationale intents.
 */
@ActivityKey
@ContributesIntoMap(AppScope::class, binding = binding<Activity>())
class MainActivity(
    private val circuit: Circuit,
) : ComponentActivity() {
    @OptIn(ExperimentalSharedTransitionApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)

        val action = intent?.action
        val openPrivacyFromSystem =
            action == ACTION_SHOW_HEALTH_PERMISSIONS_RATIONALE ||
                action == ACTION_VIEW_PERMISSION_USAGE
        val deepLinkPairing =
            intent?.dataString?.let { raw ->
                PairingLinkParser.parseDeepLink(raw, allowHttp = BuildConfig.DEBUG)
            }

        setContent {
            TRMNLCompanionAppTheme {
                CircuitCompositionLocals(circuit) {
                    val navStack = rememberSaveableNavStack(root = DashboardScreen)
                    val navigator = rememberCircuitNavigator(navStack)
                    var handledLaunchIntent by rememberSaveable { mutableStateOf(false) }

                    LaunchedEffect(deepLinkPairing, openPrivacyFromSystem, handledLaunchIntent) {
                        if (!handledLaunchIntent) {
                            when {
                                openPrivacyFromSystem -> {
                                    handledLaunchIntent = true
                                    navigator.goTo(PrivacyPolicyScreen)
                                }

                                deepLinkPairing != null -> {
                                    handledLaunchIntent = true
                                    navigator.goTo(
                                        PairingScreen(
                                            prefilledCode = deepLinkPairing.code,
                                            prefilledApiUrl = deepLinkPairing.apiBaseUrl,
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    SharedElementTransitionLayout {
                        ContentWithOverlays {
                            NavigableCircuitContent(
                                navigator = navigator,
                                navStack = navStack,
                                decoratorFactory =
                                    remember {
                                        GestureNavigationDecorationFactory()
                                    },
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val ACTION_SHOW_HEALTH_PERMISSIONS_RATIONALE =
            "androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE"
        private const val ACTION_VIEW_PERMISSION_USAGE =
            "android.intent.action.VIEW_PERMISSION_USAGE"
    }
}
