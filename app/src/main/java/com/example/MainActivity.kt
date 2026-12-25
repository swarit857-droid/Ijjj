package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.editor.ai.configureAppCheck
import com.example.editor.data.CloudRecentEditsRepository
import com.example.editor.data.RecentEditsRepository
import com.example.editor.ui.screens.AuthScreen
import com.example.editor.ui.screens.EditorScreen
import com.example.editor.ui.screens.HomeScreen
import com.example.editor.ui.screens.signOutFromStudio
import com.example.editor.viewmodel.AppScreen
import com.example.editor.viewmodel.EditorEvent
import com.example.editor.viewmodel.EditorViewModel
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.ChromaLabTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurfaceHigh
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE any UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        setContent {
            ChromaLabTheme {
                ChromaLabRoot()
            }
        }
    }
}

@Composable
private fun ChromaLabRoot() {
    val auth = remember { Firebase.auth }
    var currentUser by remember { mutableStateOf<FirebaseUser?>(auth.currentUser) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
        ) { innerPadding ->
            AuthScreen(
                contentPadding = innerPadding,
                onAuthSuccess = { currentUser = auth.currentUser },
            )
        }
    } else {
        // Key composition and ViewModel by uid so signing out or switching accounts
        // cleanly tears down Firestore snapshot listeners and state.
        key(user.uid) {
            AuthenticatedStudio(
                currentUser = user,
                onSignedOut = { currentUser = null },
            )
        }
    }
}

@Composable
private fun AuthenticatedStudio(
    currentUser: FirebaseUser,
    onSignedOut: () -> Unit,
) {
    val uid = currentUser.uid
    val viewModel: EditorViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                EditorViewModel(
                    appContext = app.applicationContext,
                    repository = RecentEditsRepository(app.applicationContext),
                    cloudRepository = CloudRecentEditsRepository(db),
                    currentUserId = uid,
                )
            }
        },
    )

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    // Zero-permission Android Photo Picker (Google Play compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                viewModel.openGalleryUri(uri)
            }
        },
    )

    LaunchedEffect(viewModel) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is EditorEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(
                        message = event.message,
                        duration = SnackbarDuration.Short,
                    )
                }
                is EditorEvent.LaunchShare -> {
                    runCatching { context.startActivity(event.intent) }
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = ObsidianBg,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = if (state.screen == AppScreen.Editor) 156.dp else 12.dp),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = ObsidianSurfaceHigh,
                    contentColor = Color.White,
                    actionColor = AmberAccent,
                    shape = RoundedCornerShape(14.dp),
                )
            }
        },
    ) { innerPadding: PaddingValues ->
        AnimatedContent(
            targetState = state.screen,
            transitionSpec = {
                if (targetState == AppScreen.Editor) {
                    (fadeIn() + slideInHorizontally { it / 6 }) togetherWith fadeOut()
                } else {
                    fadeIn() togetherWith (fadeOut() + slideOutHorizontally { it / 6 })
                }
            },
            label = "chromalab_screen_transition",
        ) { screen ->
            when (screen) {
                AppScreen.Home -> HomeScreen(
                    recentEdits = state.recentEdits,
                    isCloudSynced = state.isCloudSynced,
                    userDisplayName = currentUser.displayName ?: currentUser.email,
                    onSignOut = {
                        signOutFromStudio(
                            credentialManager = credentialManager,
                            scope = scope,
                            onSignOutComplete = onSignedOut,
                        )
                    },
                    onPickPhoto = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onOpenSample = viewModel::openSamplePhoto,
                    onOpenRecent = viewModel::openRecentEdit,
                    onDeleteRecent = viewModel::deleteRecentEdit,
                    contentPadding = innerPadding,
                )
                AppScreen.Editor -> EditorScreen(
                    state = state,
                    contentPadding = innerPadding,
                    onBack = viewModel::requestLeaveEditor,
                    onUndo = viewModel::undo,
                    onRedo = viewModel::redo,
                    onRequestReset = viewModel::showResetDialog,
                    onConfirmReset = viewModel::confirmResetAll,
                    onDismissReset = viewModel::dismissResetDialog,
                    onOpenExport = viewModel::openExportSheet,
                    onDismissExport = viewModel::dismissExportSheet,
                    onSelectExportFormat = viewModel::setExportFormat,
                    onExportQualityChange = viewModel::setExportQuality,
                    onSaveToGallery = viewModel::exportToGallery,
                    onShare = viewModel::shareEditedPhoto,
                    onSelectTool = viewModel::selectTool,
                    onAiPromptChange = viewModel::updateAiPromptDraft,
                    onRunCustomAiPrompt = viewModel::runCustomAiPrompt,
                    onRunAiMagicAction = viewModel::runAiMagicAction,
                    onSelectBgBackdrop = viewModel::selectBgBackdrop,
                    onRetryAi = viewModel::retryLastAiAction,
                    onDismissAiError = viewModel::dismissAiError,
                    onCancelAi = viewModel::cancelAiProcessing,
                    onAnalyzePhoto = viewModel::analyzeWithAi,
                    onApplyAiRecipe = viewModel::applyAiRecipe,
                    onDismissAiRecipe = viewModel::dismissAiRecipe,
                    onSelectPreset = viewModel::selectPreset,
                    onPresetIntensityChange = viewModel::updatePresetIntensity,
                    onSelectAdjustParam = viewModel::selectAdjustParam,
                    onAdjustValueChange = viewModel::updateAdjustmentLive,
                    onAdjustResetParam = viewModel::resetAdjustmentParam,
                    onSliderDragStart = viewModel::beginSliderEdit,
                    onSliderDragEnd = viewModel::endSliderEdit,
                    onSelectCropAspect = viewModel::selectCropAspect,
                    onCropRectChange = viewModel::updatePendingCropRect,
                    onStraightenChange = viewModel::updateStraightenLive,
                    onRotate90 = viewModel::rotate90,
                    onFlipH = viewModel::flipHorizontal,
                    onFlipV = viewModel::flipVertical,
                    onResetCrop = viewModel::resetCrop,
                    onApplyCrop = viewModel::applyPendingCrop,
                    onSelectBrushColor = viewModel::setBrushColor,
                    onBrushWidthChange = viewModel::setBrushWidth,
                    onStrokeStart = viewModel::startStroke,
                    onStrokeAppend = viewModel::appendStrokePoint,
                    onStrokeEnd = viewModel::finishStroke,
                    onUndoStroke = viewModel::undoLastStroke,
                    onClearStrokes = viewModel::clearAllStrokes,
                    onOpenAddText = viewModel::openAddTextDialog,
                    onOpenEditText = viewModel::openEditTextDialog,
                    onDismissTextDialog = viewModel::dismissTextDialog,
                    onSaveText = viewModel::saveTextOverlay,
                    onSelectText = viewModel::selectTextOverlay,
                    onMoveText = viewModel::moveTextOverlayLive,
                    onTextScaleChange = viewModel::updateSelectedTextScaleLive,
                    onTextStyleChange = viewModel::updateSelectedTextStyle,
                    onTextColorChange = viewModel::updateSelectedTextColor,
                    onDeleteSelectedText = viewModel::deleteSelectedText,
                    onComparingHoldChange = viewModel::setComparingHold,
                    onToggleSplitCompare = viewModel::toggleSplitCompare,
                    onSplitPositionChange = viewModel::updateSplitPosition,
                )
            }
        }
    }
}
