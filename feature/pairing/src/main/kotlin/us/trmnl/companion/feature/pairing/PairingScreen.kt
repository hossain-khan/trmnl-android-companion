package us.trmnl.companion.feature.pairing

import android.content.ClipboardManager
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import us.trmnl.companion.core.model.CompanionDefaults
import us.trmnl.companion.core.model.PairingCredentials
import us.trmnl.companion.core.model.PairingLinkParser
import us.trmnl.companion.core.model.PairingNetworkPolicy
import us.trmnl.companion.core.network.CompanionApiClient
import us.trmnl.companion.core.network.PairApiResult
import us.trmnl.companion.core.security.CredentialStore
import us.trmnl.companion.core.sync.SyncPreferencesRepository
import us.trmnl.companion.core.sync.SyncScheduler
import us.trmnl.companion.core.sync.SyncStateLock
import us.trmnl.companion.core.ui.components.TrmnlBackIconButton
import us.trmnl.companion.core.ui.components.TrmnlChevronRight
import us.trmnl.companion.core.ui.components.TrmnlPaperCard
import us.trmnl.companion.core.ui.components.TrmnlSectionIconPlate
import us.trmnl.companion.core.ui.components.TrmnlStatusBanner
import us.trmnl.companion.core.ui.components.TrmnlStatusPill
import us.trmnl.companion.core.ui.preview.TrmnlScreenPreviews
import us.trmnl.companion.core.ui.theme.TRMNLCompanionAppTheme
import us.trmnl.companion.core.ui.theme.TrmnlMonoTextStyle
import us.trmnl.companion.core.ui.theme.TrmnlTheme
import us.trmnl.companion.core.ui.R as UiR

/**
 * Circuit screen for pairing a TRMNL display via Google Code Scanner QR or manual 8-character code,
 * and for managing or disconnecting an already-paired device.
 */
@Serializable
@CircuitSerializable(AppScope::class)
data class PairingScreen(
    val prefilledCode: String? = null,
    val prefilledApiUrl: String? = null,
) : Screen {
    @Immutable
    data class State(
        val isCheckingPairing: Boolean,
        val pairedDeviceId: String?,
        val pairedBaseUrl: String?,
        val syncIntervalMinutes: Long,
        val pairingCode: String,
        val serverUrl: String,
        val showAdvancedUrl: Boolean,
        val allowHttp: Boolean,
        val pendingCustomServerUrl: String?,
        val isSubmitting: Boolean,
        val errorMessage: String?,
        val eventSink: (Event) -> Unit,
    ) : CircuitUiState

    sealed interface Event : CircuitUiEvent {
        data class PairingCodeChanged(
            val value: String,
        ) : Event

        data class ServerUrlChanged(
            val value: String,
        ) : Event

        data object ToggleAdvancedUrl : Event

        data class QrCodeScanned(
            val rawValue: String,
        ) : Event

        data class QrScanFailed(
            val message: String,
        ) : Event

        data object SubmitPairing : Event

        data object ConfirmCustomServerPairing : Event

        data object DismissCustomServerPairing : Event

        data object Disconnect : Event

        data object OpenSyncSettings : Event

        data object NavigateBack : Event
    }
}

@AssistedInject
class PairingPresenter(
    @Assisted private val screen: PairingScreen,
    @Assisted private val navigator: Navigator,
    private val apiClient: CompanionApiClient,
    private val credentialStore: CredentialStore,
    private val syncPreferences: SyncPreferencesRepository,
    private val syncScheduler: SyncScheduler,
    private val networkPolicy: PairingNetworkPolicy,
    private val pairingConfirmation: PairingConfirmation,
    private val syncSettingsRouteProvider: SyncSettingsRouteProvider,
    private val syncStateLock: SyncStateLock,
) : Presenter<PairingScreen.State> {
    @Composable
    override fun present(): PairingScreen.State {
        val credentialSnapshot by remember(credentialStore) {
            credentialStore.credentials.map { CredentialSnapshot(it) }
        }.collectAsState(initial = null)
        val credentials = credentialSnapshot?.credentials
        val syncIntervalMinutes by syncPreferences.syncIntervalMinutes.collectAsState(
            initial = SyncScheduler.DEFAULT_INTERVAL_MINUTES,
        )
        var pairingCode by remember { mutableStateOf(screen.prefilledCode.orEmpty()) }
        var serverUrl by remember {
            mutableStateOf(screen.prefilledApiUrl ?: CompanionDefaults.DEFAULT_BASE_URL)
        }
        var showAdvancedUrl by remember {
            mutableStateOf(
                screen.prefilledApiUrl != null && screen.prefilledApiUrl != CompanionDefaults.DEFAULT_BASE_URL,
            )
        }
        var pendingCustomServerUrl by remember { mutableStateOf<String?>(null) }
        var isSubmitting by remember { mutableStateOf(false) }
        var errorMessage by remember { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()

        fun executePairing(
            normalizedUrl: String,
            normalizedCode: String,
        ) {
            isSubmitting = true
            errorMessage = null
            scope.launch {
                val deviceName = (Build.MODEL ?: "Android Device").ifBlank { "Android Device" }
                when (val result = apiClient.pair(normalizedUrl, normalizedCode, deviceName)) {
                    is PairApiResult.Success -> {
                        val pairedAt = System.currentTimeMillis()
                        syncStateLock.updatePairing {
                            syncScheduler.cancelAll()
                            credentialStore.save(
                                PairingCredentials(
                                    deviceId = result.deviceId,
                                    ingestToken = result.ingestToken,
                                    baseUrl = normalizedUrl,
                                    pairedAtEpochMs = pairedAt,
                                ),
                            )
                            syncPreferences.resetPairingState()
                            syncPreferences.setUnpairedReason(null)
                            syncScheduler.schedulePeriodicSync(intervalMinutes = syncPreferences.syncIntervalMinutes.first())
                        }
                        pairingConfirmation.publish(PairingConfirmation.Receipt(result.deviceId, pairedAt))
                        isSubmitting = false
                        navigator.pop()
                    }

                    is PairApiResult.InvalidPairCode -> {
                        isSubmitting = false
                        errorMessage = result.message
                    }

                    is PairApiResult.RateLimited -> {
                        isSubmitting = false
                        errorMessage =
                            result.retryAfterSeconds?.let {
                                "${result.message} Retry in ${it}s."
                            } ?: result.message
                    }

                    is PairApiResult.Error -> {
                        isSubmitting = false
                        errorMessage = result.message
                    }
                }
            }
        }

        return PairingScreen.State(
            isCheckingPairing = credentialSnapshot == null,
            pairedDeviceId = credentials?.deviceId,
            pairedBaseUrl = credentials?.baseUrl,
            syncIntervalMinutes = syncIntervalMinutes,
            pairingCode = pairingCode,
            serverUrl = serverUrl,
            showAdvancedUrl = showAdvancedUrl,
            allowHttp = networkPolicy.allowHttp,
            pendingCustomServerUrl = pendingCustomServerUrl,
            isSubmitting = isSubmitting,
            errorMessage = errorMessage,
        ) { event ->
            when (event) {
                is PairingScreen.Event.PairingCodeChanged -> {
                    pairingCode = event.value
                    errorMessage = null
                }

                is PairingScreen.Event.ServerUrlChanged -> {
                    serverUrl = event.value
                    errorMessage = null
                }

                PairingScreen.Event.ToggleAdvancedUrl -> {
                    showAdvancedUrl = !showAdvancedUrl
                }

                is PairingScreen.Event.QrCodeScanned -> {
                    val parsed =
                        PairingLinkParser.parseDeepLink(
                            raw = event.rawValue,
                            allowHttp = networkPolicy.allowHttp,
                        )
                    if (parsed != null) {
                        Snapshot.withMutableSnapshot {
                            pairingCode = parsed.code
                            serverUrl = parsed.apiBaseUrl
                            showAdvancedUrl = parsed.apiBaseUrl != CompanionDefaults.DEFAULT_BASE_URL
                            errorMessage = null
                        }
                    } else {
                        val fallbackCode = PairingLinkParser.normalizeCode(event.rawValue)
                        if (fallbackCode != null) {
                            pairingCode = fallbackCode
                            errorMessage = null
                        } else {
                            errorMessage = "QR code is not a valid TRMNL Companion pairing link."
                        }
                    }
                }

                is PairingScreen.Event.QrScanFailed -> {
                    errorMessage = event.message
                }

                PairingScreen.Event.SubmitPairing -> {
                    if (isSubmitting) return@State
                    val normalizedCode = PairingLinkParser.normalizeCode(pairingCode)
                    if (normalizedCode == null) {
                        errorMessage = "Enter a valid 8-character pairing code (e.g. K7M9-P2QR)."
                        return@State
                    }
                    val normalizedUrl =
                        PairingLinkParser.normalizeBaseUrl(
                            raw = serverUrl,
                            allowHttp = networkPolicy.allowHttp,
                        )
                    if (normalizedUrl == null) {
                        errorMessage = "Enter a valid https:// gateway origin URL."
                        return@State
                    }
                    if (normalizedUrl != CompanionDefaults.DEFAULT_BASE_URL) {
                        // Require explicit user confirmation before sending a pairing code or future
                        // telemetry to any non-default gateway origin.
                        pendingCustomServerUrl = normalizedUrl
                    } else {
                        executePairing(normalizedUrl = normalizedUrl, normalizedCode = normalizedCode)
                    }
                }

                PairingScreen.Event.ConfirmCustomServerPairing -> {
                    if (isSubmitting) return@State
                    val targetUrl = pendingCustomServerUrl ?: return@State
                    pendingCustomServerUrl = null
                    val normalizedCode = PairingLinkParser.normalizeCode(pairingCode)
                    if (normalizedCode == null) {
                        errorMessage = "Enter a valid 8-character pairing code (e.g. K7M9-P2QR)."
                        return@State
                    }
                    executePairing(normalizedUrl = targetUrl, normalizedCode = normalizedCode)
                }

                PairingScreen.Event.DismissCustomServerPairing -> {
                    pendingCustomServerUrl = null
                }

                PairingScreen.Event.Disconnect -> {
                    if (isSubmitting) return@State
                    scope.launch {
                        syncStateLock.updatePairing {
                            syncScheduler.cancelAll()
                            credentialStore.clear()
                            syncPreferences.resetPairingState()
                            syncPreferences.setUnpairedReason(null)
                        }
                    }
                }

                PairingScreen.Event.OpenSyncSettings -> {
                    navigator.pop()
                    navigator.goTo(syncSettingsRouteProvider.create())
                }

                PairingScreen.Event.NavigateBack -> {
                    navigator.pop()
                }
            }
        }
    }

    @CircuitInject(PairingScreen::class, AppScope::class)
    @AssistedFactory
    fun interface Factory {
        fun create(
            screen: PairingScreen,
            navigator: Navigator,
        ): PairingPresenter
    }
}

private data class CredentialSnapshot(
    val credentials: PairingCredentials?,
)

@OptIn(ExperimentalMaterial3Api::class)
@CircuitInject(PairingScreen::class, AppScope::class)
@Composable
fun PairingContent(
    state: PairingScreen.State,
    modifier: Modifier = Modifier,
) {
    val extendedColors = TrmnlTheme.extendedColors
    var showGatewayInfo by remember { mutableStateOf(false) }
    var showReplacementForm by rememberSaveable { mutableStateOf(state.pairingCode.isNotBlank()) }
    val showForm = !state.isCheckingPairing && (state.pairedDeviceId == null || showReplacementForm)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when {
                            state.isCheckingPairing -> "TRMNL Display"
                            state.pairedDeviceId != null -> "Manage TRMNL Display"
                            else -> "Pair TRMNL Display"
                        },
                    )
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                navigationIcon = {
                    TrmnlBackIconButton(
                        onClick = { state.eventSink(PairingScreen.Event.NavigateBack) },
                    )
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state.pairedDeviceId != null) {
                TrmnlPaperCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrmnlSectionIconPlate(
                            containerColor = extendedColors.sectionSand,
                            iconRes = UiR.drawable.ic_display_frame,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Connected Device",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            state.pairedBaseUrl?.let { url ->
                                Text(
                                    text = url,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        TrmnlStatusPill(
                            text = "Paired",
                            colors = extendedColors.success,
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = state.pairedDeviceId,
                        style =
                            TrmnlMonoTextStyle.copy(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                letterSpacing = 0.sp,
                            ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = { showReplacementForm = !showReplacementForm },
                        enabled = !state.isSubmitting,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        AnimatedContent(
                            targetState = showReplacementForm,
                            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                            label = "toggleReplacementFormLabel",
                        ) { expanded ->
                            Text(if (expanded) "Hide pairing form" else "Pair another device")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            showReplacementForm = false
                            state.eventSink(PairingScreen.Event.Disconnect)
                        },
                        enabled = !state.isSubmitting,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Disconnect This Device")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text =
                            "Removes credentials from this phone and stops syncing. " +
                                "To revoke the device or delete synced history immediately, manage it in the TRMNL portal.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                TrmnlPaperCard(
                    onClick = { state.eventSink(PairingScreen.Event.OpenSyncSettings) },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrmnlSectionIconPlate(
                            containerColor = extendedColors.sectionSand.copy(alpha = 0.7f),
                            iconRes = UiR.drawable.ic_settings,
                            size = 38.dp,
                            iconSize = 19.dp,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Data Sync Settings",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Syncs ${formatPairingCadenceLabel(state.syncIntervalMinutes)} · Alerts & activity",
                                style =
                                    MaterialTheme.typography.bodySmall.copy(
                                        fontFeatureSettings = "tnum",
                                    ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TrmnlChevronRight()
                    }
                }
            }

            if (state.isCheckingPairing) {
                Text("Checking connection…", style = MaterialTheme.typography.bodyMedium)
            }

            if (state.pairedDeviceId != null) {
                AnimatedVisibility(
                    visible = showReplacementForm,
                    enter =
                        expandVertically(
                            expandFrom = Alignment.Top,
                            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                        ) + fadeIn(tween(durationMillis = 220)),
                    exit =
                        shrinkVertically(
                            shrinkTowards = Alignment.Top,
                            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                        ) + fadeOut(tween(durationMillis = 150)),
                    label = "replacementPairingForm",
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        state.errorMessage?.let { error ->
                            TrmnlStatusBanner(
                                title = "Pairing issue",
                                message = error,
                                colors = extendedColors.errorStatus,
                            )
                        }
                        PairingForm(state, onGatewayInfo = { showGatewayInfo = true })
                    }
                }
            } else if (showForm) {
                state.errorMessage?.let { error ->
                    TrmnlStatusBanner(
                        title = "Pairing issue",
                        message = error,
                        colors = extendedColors.errorStatus,
                    )
                }
                PairingForm(state, onGatewayInfo = { showGatewayInfo = true })
            }
        }
    }

    if (showForm && showGatewayInfo) {
        GatewayInfoBottomSheet(
            isCustomUrl = state.serverUrl.trim() != CompanionDefaults.DEFAULT_BASE_URL,
            endpointUrl = state.serverUrl,
            onResetToDefault = {
                state.eventSink(
                    PairingScreen.Event.ServerUrlChanged(CompanionDefaults.DEFAULT_BASE_URL),
                )
            },
            onDismiss = { showGatewayInfo = false },
        )
    }

    state.pendingCustomServerUrl?.let { customUrl ->
        AlertDialog(
            onDismissRequest = {
                state.eventSink(PairingScreen.Event.DismissCustomServerPairing)
            },
            title = { Text("Pair with custom server?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text =
                            "You are about to send your pairing code and future enabled wellness " +
                                "summaries to a non-default server instead of ${CompanionDefaults.DEFAULT_BASE_URL}:",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = customUrl,
                        style = TrmnlMonoTextStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Only continue if you trust and control this server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        state.eventSink(PairingScreen.Event.ConfirmCustomServerPairing)
                    },
                    shape = CircleShape,
                ) {
                    Text("Pair with Server")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        state.eventSink(PairingScreen.Event.DismissCustomServerPairing)
                    },
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

private const val TRMNL_PLUGINS_URL = "https://trmnl.com/plugins"

private fun formatPairingCadenceLabel(minutes: Long): String =
    when (minutes) {
        30L -> "every 30 min"
        60L -> "hourly"
        else -> "every ${minutes / 60L} hours"
    }

@Composable
private fun PairingForm(
    state: PairingScreen.State,
    onGatewayInfo: () -> Unit,
) {
    val context = LocalContext.current
    val extendedColors = TrmnlTheme.extendedColors

    TrmnlPaperCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrmnlSectionIconPlate(
                containerColor = extendedColors.sectionSand,
                iconRes = UiR.drawable.ic_qr_code,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Scan or Enter Code",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Single-use 8-character pairing code",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val linkColor = MaterialTheme.colorScheme.primary
        val pairingInstructions =
            remember(linkColor) {
                buildAnnotatedString {
                    append("Open your TRMNL Companion ")
                    withLink(
                        LinkAnnotation.Url(
                            url = TRMNL_PLUGINS_URL,
                            styles =
                                TextLinkStyles(
                                    style =
                                        SpanStyle(
                                            color = linkColor,
                                            fontWeight = FontWeight.Medium,
                                            textDecoration = TextDecoration.Underline,
                                        ),
                                ),
                        ),
                    ) {
                        append("plugin\u00A0settings")
                    }
                    append(" and scan the QR code, or type the 8-character code below.")
                }
            }

        Text(
            text = pairingInstructions,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))

        OutlinedButton(
            onClick = {
                val options =
                    GmsBarcodeScannerOptions
                        .Builder()
                        .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                        .enableAutoZoom()
                        .build()
                GmsBarcodeScanning
                    .getClient(context, options)
                    .startScan()
                    .addOnSuccessListener { barcode ->
                        val raw = barcode.rawValue
                        if (!raw.isNullOrBlank()) {
                            state.eventSink(PairingScreen.Event.QrCodeScanned(raw))
                        } else {
                            state.eventSink(
                                PairingScreen.Event.QrScanFailed("QR code did not contain text."),
                            )
                        }
                    }.addOnFailureListener { e ->
                        state.eventSink(
                            PairingScreen.Event.QrScanFailed(
                                e.message ?: "QR scanner unavailable. Enter the 8-character code manually.",
                            ),
                        )
                    }
            },
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isSubmitting,
        ) {
            Icon(
                painter = painterResource(UiR.drawable.ic_qr_code),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Scan Pairing QR Code")
        }

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = state.pairingCode,
            onValueChange = { state.eventSink(PairingScreen.Event.PairingCodeChanged(it)) },
            label = { Text("8-Character Code") },
            placeholder = { Text("K7M9-P2QR") },
            textStyle = TrmnlMonoTextStyle,
            singleLine = true,
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Done,
                ),
            keyboardActions =
                KeyboardActions(
                    onDone = {
                        if (!state.isSubmitting && state.pairingCode.isNotBlank()) {
                            state.eventSink(PairingScreen.Event.SubmitPairing)
                        }
                    },
                ),
            trailingIcon =
                if (PairingLinkParser.normalizeCode(state.pairingCode) != null) {
                    {
                        Icon(
                            painter = painterResource(R.drawable.ic_pairing_code_check),
                            contentDescription = "Valid code format",
                            tint = extendedColors.success.content,
                        )
                    }
                } else if (state.pairingCode.isBlank()) {
                    {
                        IconButton(
                            onClick = {
                                val clipboard =
                                    context.getSystemService(ClipboardManager::class.java)
                                val pasted =
                                    clipboard
                                        ?.primaryClip
                                        ?.takeIf { it.itemCount > 0 }
                                        ?.getItemAt(0)
                                        ?.coerceToText(context)
                                        ?.toString()
                                        ?.trim()
                                        .orEmpty()
                                if (pasted.isNotEmpty()) {
                                    if (
                                        PairingLinkParser.parseDeepLink(
                                            raw = pasted,
                                            allowHttp = state.allowHttp,
                                        ) != null
                                    ) {
                                        state.eventSink(PairingScreen.Event.QrCodeScanned(pasted))
                                    } else {
                                        val normalized =
                                            PairingLinkParser.normalizeCode(pasted) ?: pasted
                                        state.eventSink(PairingScreen.Event.PairingCodeChanged(normalized))
                                    }
                                }
                            },
                            enabled = !state.isSubmitting,
                        ) {
                            Icon(
                                painter = painterResource(UiR.drawable.ic_content_paste),
                                contentDescription = "Paste pairing code",
                            )
                        }
                    }
                } else {
                    null
                },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isSubmitting,
        )

        Spacer(modifier = Modifier.height(4.dp))

        val chevronRotation by animateFloatAsState(
            targetValue = if (state.showAdvancedUrl) 180f else 0f,
            label = "gatewayChevronRotation",
        )

        TextButton(
            onClick = { state.eventSink(PairingScreen.Event.ToggleAdvancedUrl) },
            contentPadding = PaddingValues(horizontal = 0.dp),
        ) {
            Text(if (state.showAdvancedUrl) "Hide gateway URL" else "Custom gateway URL")
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                painter = painterResource(UiR.drawable.ic_expand_more),
                contentDescription = null,
                modifier =
                    Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = chevronRotation },
            )
        }

        AnimatedVisibility(
            visible = state.showAdvancedUrl,
            enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = state.serverUrl,
                    onValueChange = { state.eventSink(PairingScreen.Event.ServerUrlChanged(it)) },
                    label = { Text("Gateway Server URL") },
                    supportingText = {
                        val defaultHost =
                            CompanionDefaults.DEFAULT_BASE_URL
                                .removePrefix("https://")
                                .removePrefix("http://")
                                .trimEnd('/')
                        Text("Default: $defaultHost - tap info to learn more")
                    },
                    trailingIcon = {
                        IconButton(onClick = { onGatewayInfo() }) {
                            Icon(
                                painter = painterResource(UiR.drawable.ic_info),
                                contentDescription = "About Gateway Server URL",
                            )
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.isSubmitting,
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = { state.eventSink(PairingScreen.Event.SubmitPairing) },
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.isSubmitting && state.pairingCode.isNotBlank(),
        ) {
            if (state.isSubmitting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Text("Connect Device")
            }
        }
    }
}

@TrmnlScreenPreviews
@Composable
private fun PairingUnpairedPreview() {
    TRMNLCompanionAppTheme {
        PairingContent(
            state =
                PairingScreen.State(
                    isCheckingPairing = false,
                    pairedDeviceId = null,
                    pairedBaseUrl = null,
                    syncIntervalMinutes = 60L,
                    pairingCode = "ABCD1234",
                    serverUrl = "https://companion.trmnl.us/",
                    showAdvancedUrl = false,
                    allowHttp = false,
                    pendingCustomServerUrl = null,
                    isSubmitting = false,
                    errorMessage = null,
                    eventSink = {},
                ),
        )
    }
}

@TrmnlScreenPreviews
@Composable
private fun PairingManagePairedPreview() {
    TRMNLCompanionAppTheme {
        PairingContent(
            state =
                PairingScreen.State(
                    isCheckingPairing = false,
                    pairedDeviceId = "c43e9fdb-a8c3-4024-acf6-550dac46e9b6",
                    pairedBaseUrl = "https://companion.trmnl.us/",
                    syncIntervalMinutes = 180L,
                    pairingCode = "",
                    serverUrl = "https://companion.trmnl.us/",
                    showAdvancedUrl = false,
                    allowHttp = false,
                    pendingCustomServerUrl = null,
                    isSubmitting = false,
                    errorMessage = null,
                    eventSink = {},
                ),
        )
    }
}
