package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AudioSourceMode
import com.example.recording.ScreenCaptureService
import com.example.ui.screens.ClipsScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.RecordScreen
import com.example.ui.screens.TuningScreen
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TurboOrange
import com.example.ui.theme.TurboRecTheme
import com.example.ui.theme.VoidBlack
import com.example.viewmodel.TurboRecViewModel
import com.example.viewmodel.TurboTab

class MainActivity : ComponentActivity() {
    private val viewModel: TurboRecViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TurboRecTheme {
                TurboRecAppRoot(
                    viewModel = viewModel,
                    onMoveToBackground = { moveTaskToBack(true) },
                )
            }
        }
    }
}

@Composable
private fun TurboRecAppRoot(
    viewModel: TurboRecViewModel,
    onMoveToBackground: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    fun checkOverlay(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

    fun checkMic(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun checkNotifications(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    var hasOverlay by remember { mutableStateOf(checkOverlay()) }
    var hasMic by remember { mutableStateOf(checkMic()) }
    var hasNotifications by remember { mutableStateOf(checkNotifications()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlay = checkOverlay()
                hasMic = checkMic()
                hasNotifications = checkNotifications()
                viewModel.refreshTelemetryNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            ScreenCaptureService.startCapture(context, result.resultCode, data)
        }
    }

    fun launchCaptureConsent() {
        val projectionManager = context.getSystemService(MediaProjectionManager::class.java) ?: return
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && uiState.settings.optOutSingleAppShare) {
            projectionManager.createScreenCaptureIntent(
                MediaProjectionConfig.createConfigForDefaultDisplay(),
            )
        } else {
            projectionManager.createScreenCaptureIntent()
        }
        mediaProjectionLauncher.launch(intent)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasMic = granted
        if (!granted) {
            viewModel.showMessage("Mic permission denied — switching to silent if needed")
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotifications = granted
    }

    val overlaySettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        hasOverlay = checkOverlay()
        if (hasOverlay) {
            ScreenCaptureService.showFloatingPill(context)
        }
    }

    fun requestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            )
            overlaySettingsLauncher.launch(intent)
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.importAndEditVideo(uri)
        }
    }

    LaunchedEffect(uiState.snackMessage) {
        val msg = uiState.snackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeMessage()
    }

    fun requestStartRecording() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifications) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (uiState.settings.audioMode != AudioSourceMode.NONE && !hasMic) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        launchCaptureConsent()
    }

    fun handleToggleFloatingPill() {
        if (!hasOverlay) {
            requestOverlayPermission()
            return
        }
        if (uiState.session.isFloatingPillActive) {
            ScreenCaptureService.hideFloatingPill(context)
        } else {
            ScreenCaptureService.showFloatingPill(context)
            viewModel.showMessage("Floating pill active — open BGMI and tap the edge pill")
        }
    }

    // Full-screen Video Editor Overlay
    val editorState = uiState.editor
    if (editorState != null) {
        EditorScreen(
            state = editorState,
            onBack = { viewModel.closeEditor() },
            onUpdateTrimRange = viewModel::updateTrimRange,
            onQuickTrimTail = viewModel::applyQuickTrimTail,
            onExportTrim = viewModel::exportTrimmedClip,
            onShareOriginal = {
                val shareIntent = Intent.createChooser(
                    viewModel.buildShareIntent(editorState.clip),
                    "Share recording",
                )
                runCatching { context.startActivity(shareIntent) }
            },
        )
        return
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBlack),
        containerColor = VoidBlack,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = CarbonElevated,
                    contentColor = TextPrimary,
                    actionColor = TurboOrange,
                )
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = ObsidianSurface,
                tonalElevation = 0.dp,
            ) {
                NavigationBarItem(
                    selected = uiState.activeTab == TurboTab.RECORD,
                    onClick = { viewModel.selectTab(TurboTab.RECORD) },
                    icon = {
                        Icon(
                            if (uiState.activeTab == TurboTab.RECORD) Icons.Default.FiberManualRecord else Icons.Outlined.FiberManualRecord,
                            contentDescription = stringResource(R.string.nav_record),
                        )
                    },
                    label = { Text(stringResource(R.string.nav_record)) },
                    colors = navBarColors(),
                    modifier = Modifier.testTag("nav_record"),
                )
                NavigationBarItem(
                    selected = uiState.activeTab == TurboTab.CLIPS,
                    onClick = { viewModel.selectTab(TurboTab.CLIPS) },
                    icon = {
                        Icon(
                            if (uiState.activeTab == TurboTab.CLIPS) Icons.Default.VideoLibrary else Icons.Outlined.VideoLibrary,
                            contentDescription = stringResource(R.string.nav_clips),
                        )
                    },
                    label = { Text(stringResource(R.string.nav_clips)) },
                    colors = navBarColors(),
                    modifier = Modifier.testTag("nav_clips"),
                )
                NavigationBarItem(
                    selected = uiState.activeTab == TurboTab.TUNING,
                    onClick = { viewModel.selectTab(TurboTab.TUNING) },
                    icon = {
                        Icon(
                            if (uiState.activeTab == TurboTab.TUNING) Icons.Default.Tune else Icons.Outlined.Tune,
                            contentDescription = stringResource(R.string.nav_settings),
                        )
                    },
                    label = { Text(stringResource(R.string.nav_settings)) },
                    colors = navBarColors(),
                    modifier = Modifier.testTag("nav_tuning"),
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
            ) {
                AnimatedContent(
                    targetState = uiState.activeTab,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "tab_content",
                ) { tab ->
                    when (tab) {
                        TurboTab.RECORD -> RecordScreen(
                            settings = uiState.settings,
                            session = uiState.session,
                            telemetry = uiState.telemetry,
                            hasOverlayPermission = hasOverlay,
                            hasMicPermission = hasMic,
                            onStartRecord = { requestStartRecording() },
                            onStopRecord = { ScreenCaptureService.stopCapture(context) },
                            onTogglePause = { ScreenCaptureService.togglePause(context) },
                            onToggleMic = { ScreenCaptureService.toggleMic(context) },
                            onBookmark = { ScreenCaptureService.addBookmark(context) },
                            onToggleFloatingPill = { handleToggleFloatingPill() },
                            onLaunchPillAndMinimize = {
                                if (!hasOverlay) {
                                    requestOverlayPermission()
                                } else {
                                    ScreenCaptureService.showFloatingPill(context)
                                    onMoveToBackground()
                                }
                            },
                            onApplyProfile = viewModel::applyProfile,
                            onSelectAudioMode = viewModel::setAudioMode,
                            onSelectCountdown = viewModel::setCountdown,
                            onOpenTuning = { viewModel.selectTab(TurboTab.TUNING) },
                            onRequestMicPermission = {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            onDismissError = viewModel::clearError,
                        )

                        TurboTab.CLIPS -> ClipsScreen(
                            clips = uiState.filteredClips,
                            totalClipsCount = uiState.clips.size,
                            totalBytes = uiState.totalClipsSizeBytes,
                            activeFilter = uiState.clipFilter,
                            isLoading = uiState.isLoadingClips,
                            loadThumbnail = viewModel::loadThumbnail,
                            onSelectFilter = viewModel::setClipFilter,
                            onRefresh = viewModel::refreshClips,
                            onImportVideo = {
                                videoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                                )
                            },
                            onEditClip = viewModel::openEditor,
                            onShareClip = { clip ->
                                val chooser = Intent.createChooser(
                                    viewModel.buildShareIntent(clip),
                                    "Share recording",
                                )
                                runCatching { context.startActivity(chooser) }
                            },
                            onRenameClip = viewModel::renameClip,
                            onDeleteClip = viewModel::deleteClip,
                        )

                        TurboTab.TUNING -> TuningScreen(
                            settings = uiState.settings,
                            telemetry = uiState.telemetry,
                            hasOverlayPermission = hasOverlay,
                            hasMicPermission = hasMic,
                            hasNotificationPermission = hasNotifications,
                            onSetResolution = viewModel::setResolution,
                            onSetFps = viewModel::setFps,
                            onSetBitrate = viewModel::setBitrate,
                            onSetCodec = viewModel::setCodec,
                            onSetInternalGain = viewModel::setInternalGain,
                            onSetMicGain = viewModel::setMicGain,
                            onSetLowRamMode = viewModel::setLowRamMode,
                            onSetStealthOnRecord = viewModel::setStealthOnRecord,
                            onSetStealthAlpha = viewModel::setStealthAlpha,
                            onSetHidePillDuringRecord = viewModel::setHidePillDuringRecord,
                            onSetPillSizeDp = viewModel::setPillSizeDp,
                            onSetShakeToRecord = viewModel::setShakeToRecord,
                            onSetShakeSensitivity = viewModel::setShakeSensitivity,
                            onSetPillDoubleTapAction = viewModel::setPillDoubleTapAction,
                            onSetSwipeUpLaunchesPill = viewModel::setSwipeUpLaunchesPill,
                            onSetVibrateFeedback = viewModel::setVibrateFeedback,
                            onSetOptOutSingleApp = viewModel::setOptOutSingleApp,
                            onRequestOverlayPermission = { requestOverlayPermission() },
                            onRequestMicPermission = {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun navBarColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = VoidBlack,
    selectedTextColor = TurboOrange,
    indicatorColor = TurboOrange,
    unselectedIconColor = TextSecondary,
    unselectedTextColor = TextSecondary,
)
