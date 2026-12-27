package us.trmnl.companion.feature.privacy

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slack.circuit.codegen.annotations.CircuitInject
import com.slack.circuit.runtime.CircuitUiEvent
import com.slack.circuit.runtime.CircuitUiState
import com.slack.circuit.runtime.Navigator
import com.slack.circuit.runtime.presenter.Presenter
import com.slack.circuit.runtime.screen.Screen
import com.slack.circuit.serialization.CircuitSerializable
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.serialization.Serializable
import us.trmnl.companion.core.model.AppBuildInfo
import us.trmnl.companion.core.ui.components.TrmnlBackIconButton
import us.trmnl.companion.core.ui.components.TrmnlChevronRight
import us.trmnl.companion.core.ui.components.TrmnlPaperCard
import us.trmnl.companion.core.ui.components.TrmnlSectionIconPlate
import us.trmnl.companion.core.ui.components.TrmnlStatusPill
import us.trmnl.companion.core.ui.preview.TrmnlScreenPreviews
import us.trmnl.companion.core.ui.theme.TRMNLCompanionAppTheme
import us.trmnl.companion.core.ui.theme.TrmnlMonoTextStyle
import us.trmnl.companion.core.ui.theme.TrmnlTheme
import java.util.Locale
import us.trmnl.companion.core.ui.R as UiR

private const val REPO_URL = "https://github.com/hossain-khan/trmnl-android-companion"
private const val GATEWAY_REPO_URL = "https://github.com/hossain-khan/trmnl-companion-worker"
private const val RELEASES_URL = "$REPO_URL/releases"
private const val ISSUES_URL = "$REPO_URL/issues"
private const val TRMNL_PLUGINS_URL = "https://trmnl.com/plugins"

/**
 * Dedicated About screen displaying an animated TRMNL OG e-paper hero frame,
 * build/version/commit metadata, and open-source repository links.
 */
@Serializable
@CircuitSerializable(AppScope::class)
data object AboutAppScreen : Screen {
    @Immutable
    data class State(
        val buildInfo: AppBuildInfo,
        val eventSink: (Event) -> Unit,
    ) : CircuitUiState

    sealed interface Event : CircuitUiEvent {
        data object NavigateBack : Event

        data object OpenAppIntro : Event
    }
}

@AssistedInject
class AboutAppPresenter(
    @Assisted private val navigator: Navigator,
    private val appBuildInfo: AppBuildInfo,
    private val appIntroRouteProvider: AppIntroRouteProvider,
) : Presenter<AboutAppScreen.State> {
    @Composable
    override fun present(): AboutAppScreen.State =
        AboutAppScreen.State(
            buildInfo = appBuildInfo,
        ) { event ->
            when (event) {
                AboutAppScreen.Event.NavigateBack -> navigator.pop()
                AboutAppScreen.Event.OpenAppIntro -> navigator.goTo(appIntroRouteProvider.create())
            }
        }

    @CircuitInject(AboutAppScreen::class, AppScope::class)
    @AssistedFactory
    fun interface Factory {
        fun create(navigator: Navigator): AboutAppPresenter
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@CircuitInject(AboutAppScreen::class, AppScope::class)
@Composable
fun AboutAppContent(
    state: AboutAppScreen.State,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("About") },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                navigationIcon = {
                    TrmnlBackIconButton(
                        onClick = { state.eventSink(AboutAppScreen.Event.NavigateBack) },
                    )
                },
            )
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
        ) {
            val isWideLayout = maxWidth >= 600.dp

            if (isWideLayout) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(0.44f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AboutHeroSection(isCompact = true)
                    }
                    Column(
                        modifier =
                            Modifier
                                .weight(0.56f)
                                .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        AboutBuildInfoCard(
                            buildInfo = state.buildInfo,
                        )
                        AboutAppIntroCard(
                            onClick = { state.eventSink(AboutAppScreen.Event.OpenAppIntro) },
                        )
                        AboutLinksCard(
                            onOpenUrl = { url -> uriHandler.openUri(url) },
                        )
                    }
                }
            } else {
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    AboutHeroSection(isCompact = false)
                    AboutBuildInfoCard(
                        buildInfo = state.buildInfo,
                    )
                    AboutAppIntroCard(
                        onClick = { state.eventSink(AboutAppScreen.Event.OpenAppIntro) },
                    )
                    AboutLinksCard(
                        onOpenUrl = { url -> uriHandler.openUri(url) },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun AboutHeroSection(
    isCompact: Boolean,
    modifier: Modifier = Modifier,
) {
    var refreshTrigger by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedTrmnlAboutFrame(
            refreshTrigger = refreshTrigger,
            isCompact = isCompact,
            onTapRefresh = { refreshTrigger++ },
        )
        Spacer(modifier = Modifier.height(if (isCompact) 10.dp else 14.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = painterResource(UiR.drawable.ic_trmnl_glyph),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = "TRMNL Companion",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Privacy-first wellness bridge for TRMNL e-paper displays.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Tap display to preview e-paper refresh",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
        )
    }
}

/**
 * Interactive TRMNL OG e-paper display illustration used as the About screen hero.
 *
 * Motion choreography:
 * 1. **Entrance / tap-to-refresh**: Staggered 7-day wellness bars rise left-to-right; tapping
 *    the frame plays a brief negative ink flash (mimicking a real e-paper full refresh) before
 *    redrawing the bars.
 * 2. **Breathing status dot**: A gentle infinite alpha pulse signals an active display.
 * 3. **Periodic 1-bit dither flicker (easter egg)**: Real TRMNL e-paper hardware renders
 *    low-resolution, ordered-dithered monochrome frames. Just for fun and as a subtle homage to
 *    that retro hardware aesthetic, once the smooth vector bars settle, the screen periodically
 *    flickers (~every 4.2s) for a double-beat ~400ms glimpse of the same chart quantized into a
 *    2x2 Bayer ordered-dithered 1-bit pixel grid before snapping back to the crisp vector view.
 *
 * All frame-rate animation states ([barProgress], [flashAlpha], [ditherGlitchAlpha], [pulseAlpha])
 * are read exclusively inside the [Canvas] draw scope to avoid recomposition overhead.
 */
@Composable
private fun AnimatedTrmnlAboutFrame(
    refreshTrigger: Int,
    isCompact: Boolean,
    onTapRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val surface = MaterialTheme.colorScheme.surface
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val onSurface = MaterialTheme.colorScheme.onSurface
    val lineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val accentColor = TrmnlTheme.extendedColors.brandOrange
    val successColor = TrmnlTheme.extendedColors.success.rail
    val haloColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
    val ogFramePainter = painterResource(UiR.drawable.ic_trmnl_og_frame)

    val barProgress = remember { Animatable(0f) }
    val flashAlpha = remember { Animatable(0f) }
    val ditherGlitchAlpha = remember { Animatable(0f) }
    val infiniteTransition = rememberInfiniteTransition(label = "aboutStatusPulse")
    val pulseAlpha =
        infiniteTransition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 1_800, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "statusDotAlpha",
        )

    LaunchedEffect(refreshTrigger) {
        ditherGlitchAlpha.snapTo(0f)
        if (refreshTrigger > 0) {
            // Brief e-paper flash-invert feel on user tap before redrawing bars.
            flashAlpha.snapTo(0.85f)
            barProgress.snapTo(0f)
            flashAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            )
        } else {
            barProgress.snapTo(0f)
        }
        barProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing),
        )

        // Periodically flash a pixelated, ordered-dithered 1-bit e-paper preview of the
        // display like a retro e-paper partial refresh / CRT flicker.
        while (isActive) {
            delay(4_200L)
            ditherGlitchAlpha.snapTo(1f)
            delay(150L)
            ditherGlitchAlpha.snapTo(0.15f)
            delay(55L)
            ditherGlitchAlpha.snapTo(1f)
            delay(240L)
            ditherGlitchAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing),
            )
        }
    }

    val frameWidth = if (isCompact) 204.dp else 232.dp
    val frameHeight = if (isCompact) 135.dp else 154.dp
    val barHeights = remember { listOf(0.42f, 0.72f, 0.56f, 0.94f, 0.64f, 0.80f, 0.50f) }

    Box(
        modifier =
            modifier
                .clip(MaterialTheme.shapes.large)
                .background(haloColor)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onTapRefresh,
                ).semantics {
                    contentDescription = "TRMNL e-paper display illustration. Tap to refresh."
                }.padding(horizontal = 24.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(width = frameWidth, height = frameHeight)) {
            val w = size.width
            val h = size.height

            // Chassis fill + recessed e-paper window aligned with ic_trmnl_og_frame (124:82)
            drawRoundRect(
                color = surface,
                topLeft = Offset(w * 0.01f, h * 0.012f),
                size = Size(w * 0.98f, h * 0.976f),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
            )
            val windowLeft = w * 0.040f
            val windowTop = h * 0.058f
            val windowW = w * 0.920f
            val windowH = h * 0.816f
            drawRoundRect(
                color = surfaceVariant,
                topLeft = Offset(windowLeft, windowTop),
                size = Size(windowW, windowH),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            )

            val padX = windowW * 0.08f
            val padY = windowH * 0.12f
            val contentLeft = windowLeft + padX
            val contentTop = windowTop + padY
            val contentW = windowW - padX * 2

            // Editorial header bar + breathing status dot
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(contentLeft, contentTop),
                size = Size(contentW * 0.30f, 5.dp.toPx()),
                cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
            )
            drawCircle(
                color = successColor.copy(alpha = pulseAlpha.value),
                radius = 4.dp.toPx(),
                center = Offset(windowLeft + windowW - padX - 4.dp.toPx(), contentTop + 2.5.dp.toPx()),
            )

            // Secondary metric lines
            drawRoundRect(
                color = lineColor,
                topLeft = Offset(contentLeft, contentTop + 12.dp.toPx()),
                size = Size(contentW * 0.68f, 3.5.dp.toPx()),
                cornerRadius = CornerRadius(1.8.dp.toPx(), 1.8.dp.toPx()),
            )
            drawRoundRect(
                color = lineColor.copy(alpha = 0.32f),
                topLeft = Offset(contentLeft, contentTop + 20.dp.toPx()),
                size = Size(contentW * 0.44f, 3.5.dp.toPx()),
                cornerRadius = CornerRadius(1.8.dp.toPx(), 1.8.dp.toPx()),
            )

            // Animated 7-day wellness bar chart inside the e-paper screen
            val chartTop = contentTop + 34.dp.toPx()
            val chartBottom = windowTop + windowH - padY
            val chartMaxH = (chartBottom - chartTop).coerceAtLeast(8.dp.toPx())
            val barGap = 6.dp.toPx()
            val barCount = barHeights.size
            val barW = ((contentW - barGap * (barCount - 1)) / barCount).coerceAtLeast(4.dp.toPx())
            val progress = barProgress.value

            barHeights.forEachIndexed { index, targetRatio ->
                // Subtle left-to-right stagger across the 7 bars
                val staggerStart = index * 0.07f
                val localProgress = ((progress - staggerStart) / (1f - staggerStart)).coerceIn(0f, 1f)
                val barH = chartMaxH * targetRatio * localProgress
                if (barH > 0.5f) {
                    val left = contentLeft + index * (barW + barGap)
                    drawRoundRect(
                        color = if (index == 3) accentColor else lineColor.copy(alpha = 0.72f),
                        topLeft = Offset(left, chartBottom - barH),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    )
                }
            }

            // Retro pixelated / ordered-dithered 1-bit e-paper flash overlay
            val ditherAlpha = ditherGlitchAlpha.value
            if (ditherAlpha > 0.05f) {
                val px = 2.6.dp.toPx()
                val inkColor = onSurface.copy(alpha = 0.92f * ditherAlpha)
                val paperColor = surfaceVariant.copy(alpha = ditherAlpha)

                // Replace smooth interior with monochrome dithered frame
                drawRoundRect(
                    color = paperColor,
                    topLeft = Offset(windowLeft, windowTop),
                    size = Size(windowW, windowH),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                )

                // Subtle 1-bit e-paper background stipple + horizontal scanline feel
                val bgCols = (windowW / px).toInt()
                val bgRows = (windowH / px).toInt()
                val stippleColor = onSurface.copy(alpha = 0.08f * ditherAlpha)
                for (row in 0 until bgRows step 3) {
                    for (col in (row % 2) until bgCols step 4) {
                        drawRect(
                            color = stippleColor,
                            topLeft = Offset(windowLeft + col * px, windowTop + row * px),
                            size = Size(px, px),
                        )
                    }
                }

                // Pixelated header bar (dense 75% Bayer dither) & square status pixel
                val headerCols = ((contentW * 0.30f) / px).toInt().coerceAtLeast(2)
                for (r in 0..1) {
                    for (c in 0 until headerCols) {
                        if (r == 0 || c % 2 == 0) {
                            drawRect(
                                color = inkColor,
                                topLeft = Offset(contentLeft + c * px, contentTop + r * px),
                                size = Size(px, px),
                            )
                        }
                    }
                }
                drawRect(
                    color = inkColor,
                    topLeft = Offset(windowLeft + windowW - padX - px * 2.5f, contentTop),
                    size = Size(px * 2.5f, px * 2.5f),
                )

                // Pixelated secondary lines (1-pixel tall dotted/dashed rules)
                val line1Cols = ((contentW * 0.68f) / px).toInt()
                for (c in 0 until line1Cols step 2) {
                    drawRect(
                        color = onSurface.copy(alpha = 0.65f * ditherAlpha),
                        topLeft = Offset(contentLeft + c * px, contentTop + 12.dp.toPx()),
                        size = Size(px, px),
                    )
                }
                val line2Cols = ((contentW * 0.44f) / px).toInt()
                for (c in 0 until line2Cols step 2) {
                    drawRect(
                        color = onSurface.copy(alpha = 0.45f * ditherAlpha),
                        topLeft = Offset(contentLeft + c * px, contentTop + 20.dp.toPx()),
                        size = Size(px, px),
                    )
                }

                // Pixelated 7-day bars with 2x2 ordered Bayer dithering
                barHeights.forEachIndexed { index, targetRatio ->
                    val barH = chartMaxH * targetRatio
                    val left = contentLeft + index * (barW + barGap)
                    val cols = (barW / px).toInt().coerceAtLeast(2)
                    val rows = (barH / px).toInt().coerceAtLeast(2)
                    val isPeak = index == 3
                    for (row in 0 until rows) {
                        for (col in 0 until cols) {
                            // Top cap solid; peak bar uses dense 75% dither, others 50% checkerboard
                            val drawPixel =
                                row == 0 ||
                                    if (isPeak) {
                                        (col % 2 == 0) || (row % 2 == 0)
                                    } else {
                                        (col + row) % 2 == 0
                                    }
                            if (drawPixel) {
                                drawRect(
                                    color = inkColor,
                                    topLeft = Offset(left + col * px, chartBottom - (rows - row) * px),
                                    size = Size(px, px),
                                )
                            }
                        }
                    }
                }
            }

            // Brief e-paper ink flash overlay during tap-to-refresh
            val flash = flashAlpha.value
            if (flash > 0.01f) {
                drawRoundRect(
                    color = onSurface.copy(alpha = flash * 0.75f),
                    topLeft = Offset(windowLeft, windowTop),
                    size = Size(windowW, windowH),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                )
            }

            // Iconic TRMNL OG bezel & bottom-chin branding overlay
            with(ogFramePainter) {
                draw(
                    size = size,
                    colorFilter = ColorFilter.tint(onSurface),
                )
            }
        }
    }
}

@Composable
private fun AboutBuildInfoCard(buildInfo: AppBuildInfo) {
    val extendedColors = TrmnlTheme.extendedColors
    val isRelease = buildInfo.buildType.equals("release", ignoreCase = true)
    val buildLabel =
        buildInfo.buildType.replaceFirstChar { char ->
            if (char.isLowerCase()) char.titlecase(Locale.US) else char.toString()
        }

    TrmnlPaperCard {
        Text(
            text = "Build Information",
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(modifier = Modifier.height(12.dp))

        BuildInfoRow(
            label = "Version",
            trailing = {
                Text(
                    text = "${buildInfo.versionName} (${buildInfo.versionCode})",
                    style =
                        TrmnlMonoTextStyle.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
        )
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 10.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        BuildInfoRow(
            label = "Release Type",
            trailing = {
                TrmnlStatusPill(
                    text = buildLabel,
                    colors = if (isRelease) extendedColors.success else extendedColors.warning,
                )
            },
        )
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 10.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        BuildInfoRow(
            label = "Commit",
            trailing = {
                Text(
                    text = buildInfo.gitCommitSha,
                    style =
                        TrmnlMonoTextStyle.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
        )
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 10.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        BuildInfoRow(
            label = "License",
            trailing = {
                Text(
                    text = "Apache License 2.0",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
        )
    }
}

@Composable
private fun BuildInfoRow(
    label: String,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        trailing()
    }
}

@Composable
private fun AboutAppIntroCard(onClick: () -> Unit) {
    val extendedColors = TrmnlTheme.extendedColors

    TrmnlPaperCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrmnlSectionIconPlate(
                containerColor = extendedColors.sectionSage,
                iconRes = UiR.drawable.ic_trmnl_glyph,
                size = 38.dp,
                iconSize = 20.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "View App Intro",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Replay the quick overview of TRMNL Companion & privacy.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TrmnlChevronRight()
        }
    }
}

@Composable
private fun AboutLinksCard(onOpenUrl: (String) -> Unit) {
    val extendedColors = TrmnlTheme.extendedColors

    TrmnlPaperCard {
        Text(
            text = "Open Source & Resources",
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(modifier = Modifier.height(10.dp))

        AboutLinkRow(
            iconRes = UiR.drawable.ic_github,
            iconContainerColor = extendedColors.sectionSand,
            title = "Android App Repository",
            subtitle = "hossain-khan/trmnl-android-companion",
            onClick = { onOpenUrl(REPO_URL) },
        )
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 8.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        AboutLinkRow(
            iconRes = UiR.drawable.ic_cloud_sync,
            iconContainerColor = extendedColors.sectionSand,
            title = "API Gateway Repository",
            subtitle = "hossain-khan/trmnl-companion-worker",
            onClick = { onOpenUrl(GATEWAY_REPO_URL) },
        )
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 8.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        AboutLinkRow(
            iconRes = UiR.drawable.ic_trend,
            iconContainerColor = extendedColors.sectionSage,
            title = "Releases & Changelog",
            subtitle = "Download APKs and read version history",
            onClick = { onOpenUrl(RELEASES_URL) },
        )
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 8.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        AboutLinkRow(
            iconRes = UiR.drawable.ic_info,
            iconContainerColor = extendedColors.sectionRose,
            title = "Report an Issue",
            subtitle = "Share bugs or feature ideas on GitHub",
            onClick = { onOpenUrl(ISSUES_URL) },
        )
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 8.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        AboutLinkRow(
            iconRes = UiR.drawable.ic_display_frame,
            iconContainerColor = extendedColors.sectionLavender,
            title = "TRMNL Plugin Directory",
            subtitle = "Manage your TRMNL Companion plugin",
            onClick = { onOpenUrl(TRMNL_PLUGINS_URL) },
        )
    }
}

@Composable
private fun AboutLinkRow(
    @DrawableRes iconRes: Int,
    iconContainerColor: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .clickable(onClick = onClick)
                .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TrmnlSectionIconPlate(
            containerColor = iconContainerColor,
            iconRes = iconRes,
            size = 38.dp,
            iconSize = 20.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            painter = painterResource(UiR.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@TrmnlScreenPreviews
@Composable
private fun AboutAppPreview() {
    TRMNLCompanionAppTheme {
        AboutAppContent(
            state =
                AboutAppScreen.State(
                    buildInfo =
                        AppBuildInfo(
                            versionName = "0.8.0",
                            versionCode = 10,
                            buildType = "release",
                            gitCommitSha = "51ac03d",
                        ),
                    eventSink = {},
                ),
        )
    }
}
