package com.example

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.browser.BrowserActionId
import com.example.browser.BrowserActionRegistry
import com.example.browser.BrowserBarBlock
import com.example.browser.UrlUtils
import com.example.manga.PageTaskStatus
import com.example.ui.BrowserSheet
import com.example.ui.BrowserUiEvent
import com.example.ui.BrowserViewModel
import com.example.ui.components.BookmarksBottomSheet
import com.example.ui.components.BrowserBottomBar
import com.example.ui.components.BrowserMenuSheet
import com.example.ui.components.BrowserTopBar
import com.example.ui.components.CbzReformatDialog
import com.example.ui.components.CompareAndDeleteScreen
import com.example.ui.components.CustomDesignScreen
import com.example.ui.components.CustomLayoutScreen
import com.example.ui.components.DownloadsBottomSheet
import com.example.ui.components.ExcluderMangaViewerScreen
import com.example.ui.components.HistoryBottomSheet
import com.example.ui.components.InitialSetupScreen
import com.example.ui.components.LibraryDirectoryDialogs
import com.example.ui.components.MangaCaptureDialog
import com.example.ui.components.MangaLibraryScreen
import com.example.ui.components.MangaReaderScreen
import com.example.ui.components.PopupBlockedBanner
import com.example.ui.components.QuickConverterDialog
import com.example.ui.components.QuickMoveFailedDialog
import com.example.ui.components.ReFixDialog
import com.example.ui.components.SeriesEditDialog
import com.example.ui.components.SeriesMoveCasDialogs
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.components.ShieldDetailsSheet
import com.example.ui.components.TabStripBar
import com.example.ui.components.TabsBottomSheet
import com.example.ui.components.WebContentViewport
import com.example.ui.components.WebLongPressSheet
import com.example.ui.components.MEDIA_DROP_MAGNET_RADIUS_DP
import com.example.ui.components.MEDIA_DROP_TARGET_SIZE_DP
import com.example.ui.components.MEDIA_VIEW_FRAME_BOTTOM_INSET_DP
import com.example.ui.components.MEDIA_VIEW_FRAME_SIDE_INSET_DP
import com.example.ui.components.MEDIA_VIEW_FRAME_TOP_INSET_DP
import com.example.ui.components.MediaCardFlightState
import com.example.ui.components.MediaTabDragOverlay
import com.example.ui.components.MediaTabPopupFrameOverlay
import com.example.ui.components.MediaTabReturnButton
import com.example.ui.components.TabMediaDragState
import com.example.ui.components.isWithinMediaDropZone
import com.example.ui.design.LocalReducedMotion
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TrueSeekrBrowserTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: BrowserViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(ObsidianBackground.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(ObsidianBackground.toArgb()),
        )

        handleViewIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(state.settings.themeMode) {
                val isDark = state.settings.themeMode != ThemeMode.LIGHT
                if (isDark) {
                    val bg = when (state.settings.themeMode) {
                        ThemeMode.AMOLED -> android.graphics.Color.BLACK
                        else             -> ObsidianBackground.toArgb()
                    }
                    enableEdgeToEdge(
                        statusBarStyle     = SystemBarStyle.dark(bg),
                        navigationBarStyle = SystemBarStyle.dark(bg),
                    )
                } else {
                    enableEdgeToEdge()
                }
            }

            TrueSeekrBrowserTheme(
                themeMode      = state.settings.themeMode,
                accentPreset   = state.settings.themeAccentPreset,
                reducedMotion  = state.settings.reducedMotionEnabled,
            ) {
                TrueSeekrBrowserScreen(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleViewIntent(intent)
    }

    override fun onUserLeaveHint() {
        // Start/refresh the media FGS while the Activity is still eligible to do so.
        viewModel.prepareForBackgroundPlayback()
        super.onUserLeaveHint()
    }

    override fun onPause() {
        // Also cover exits/transitions that do not invoke onUserLeaveHint (for example Back).
        viewModel.prepareForBackgroundPlayback()
        super.onPause()
        // Keep GeckoSession active for background media playback; persist non-playing session states.
        viewModel.persistAllSessionStates()
    }

    override fun onResume() {
        super.onResume()
        viewModel.onHostActivityReturned()
    }

    private fun handleViewIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(com.example.manga.MangaBackgroundWorkService.EXTRA_OPEN_PROCESS_CENTER, false)) {
            val focusJobId = intent.getStringExtra(
                com.example.manga.MangaBackgroundWorkService.EXTRA_OPEN_PROCESS_CENTER_JOB_ID,
            )
            viewModel.openProcessCenter(focusJobId = focusJobId)
            intent.removeExtra(com.example.manga.MangaBackgroundWorkService.EXTRA_OPEN_PROCESS_CENTER)
            intent.removeExtra(com.example.manga.MangaBackgroundWorkService.EXTRA_OPEN_PROCESS_CENTER_JOB_ID)
            return
        }
        if (intent.action == Intent.ACTION_VIEW) {
            val url = intent.dataString
            if (!url.isNullOrBlank()) {
                viewModel.handleIncomingUrl(url)
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun TrueSeekrBrowserScreen(viewModel: BrowserViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val mangaState by viewModel.mangaState.collectAsStateWithLifecycle()
    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    val readerState by viewModel.readerState.collectAsStateWithLifecycle()
    val seriesPresets by viewModel.seriesPresets.collectAsStateWithLifecycle()
    val mangaTags by viewModel.mangaTags.collectAsStateWithLifecycle()
    val quickConverterState by viewModel.quickConverterState.collectAsStateWithLifecycle()
    val seriesEditState by viewModel.seriesEditState.collectAsStateWithLifecycle()
    val cbzReformatState by viewModel.cbzReformatState.collectAsStateWithLifecycle()
    val reFixState by viewModel.reFixState.collectAsStateWithLifecycle()
    val excluderViewerState by viewModel.excluderViewerState.collectAsStateWithLifecycle()
    val compareAndDeleteState by viewModel.compareAndDeleteState.collectAsStateWithLifecycle()
    val quickMoveFailedState by viewModel.quickMoveFailedState.collectAsStateWithLifecycle()
    val seriesMoveCasState by viewModel.seriesMoveCasState.collectAsStateWithLifecycle()
    val enhancerState by viewModel.enhancerState.collectAsStateWithLifecycle()
    val adFilterState by viewModel.adFilterState.collectAsStateWithLifecycle()
    val customBlockRules by viewModel.customBlockRules.collectAsStateWithLifecycle()
    val processCenterState by viewModel.processCenterState.collectAsStateWithLifecycle()
    val mediaState by viewModel.mediaState.collectAsStateWithLifecycle()
    val blockingLogEntries by viewModel.blockingLogEntries.collectAsStateWithLifecycle()
    val duplicateScannerState by viewModel.duplicateScannerState.collectAsStateWithLifecycle()
    val longPressTarget by viewModel.longPressTarget.collectAsStateWithLifecycle()
    val directoryDialogState by viewModel.directoryDialogState.collectAsStateWithLifecycle()
    val openTabsSheetInGroupOrganizer by viewModel.openTabsSheetInGroupOrganizer.collectAsStateWithLifecycle()
    val directoryHealth by viewModel.directoryHealth.collectAsStateWithLifecycle()
    val showInitialSetup by viewModel.showInitialSetup.collectAsStateWithLifecycle()
    val activeExtensionPopup by viewModel.extensionManager.activePopup.collectAsStateWithLifecycle()
    val pendingExtensionPrompt by viewModel.extensionManager.pendingPrompt.collectAsStateWithLifecycle()
    val pendingExtensionOpenUrl by viewModel.extensionManager.pendingOpenUrl.collectAsStateWithLifecycle()
    val extensionStatusMessage by viewModel.extensionManager.statusMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var isEditingAddress by remember { mutableStateOf(false) }

    var pendingCrashTrace by remember {
        mutableStateOf(com.example.crash.CrashRecorder.readPendingCrash(context))
    }
    if (pendingCrashTrace != null) {
        com.example.crash.CrashReportDialog(
            traceText = pendingCrashTrace,
            onDismiss = {
                com.example.crash.CrashRecorder.clearPendingCrash(context)
                pendingCrashTrace = null
            },
        )
    }

    var pendingFileRequest by remember {
        mutableStateOf<com.example.browser.engine.EngineFileChooserRequest?>(null)
    }

    LaunchedEffect(pendingExtensionOpenUrl) {
        if (!pendingExtensionOpenUrl.isNullOrBlank()) {
            val url = viewModel.extensionManager.consumePendingOpenUrl()
            if (!url.isNullOrBlank()) {
                viewModel.closeSheet()
                viewModel.openNewTab(url)
            }
        }
    }

    LaunchedEffect(extensionStatusMessage, state.activeSheet) {
        val msg = extensionStatusMessage
        if (!msg.isNullOrBlank() && state.activeSheet != BrowserSheet.EXTENSIONS) {
            snackbarHostState.showSnackbar(msg)
            viewModel.extensionManager.clearStatusMessage()
        }
    }

    LaunchedEffect(activeExtensionPopup?.extensionId, activeExtensionPopup?.session) {
        val active = activeExtensionPopup
        if (active != null) {
            android.util.Log.d("MainActivity", "popup_overlay_visible extId=${active.extensionId}")
        } else {
            android.util.Log.d("MainActivity", "popup_overlay_cleared")
        }
    }

    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.onSafTreePicked(treeUri)
        } else {
            viewModel.onSafPickerCancelled()
        }
    }

    val zipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { zipUri ->
        if (zipUri != null) {
            viewModel.onZipFilePicked(zipUri)
        }
    }

    val processLogExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { exportUri ->
        if (exportUri != null) {
            viewModel.onProcessLogsExportUriPicked(exportUri)
        }
    }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val req = pendingFileRequest
        pendingFileRequest = null
        if (req == null) return@rememberLauncherForActivityResult

        if (result.resultCode != Activity.RESULT_OK || result.data == null) {
            req.onResult(null)
            return@rememberLauncherForActivityResult
        }

        val data = result.data
        val uris = mutableListOf<Uri>()
        val clipData = data?.clipData
        if (clipData != null && clipData.itemCount > 0) {
            for (i in 0 until clipData.itemCount) {
                clipData.getItemAt(i)?.uri?.let { uris.add(it) }
            }
        } else {
            data?.data?.let { uris.add(it) }
        }
        req.onResult(if (uris.isEmpty()) null else uris.toTypedArray())
    }

    val downloadsActionLabel = androidx.compose.ui.res.stringResource(R.string.downloads_view)
    val switchTabActionLabel = androidx.compose.ui.res.stringResource(R.string.long_press_switch_tab)
    val undoBlockActionLabel = androidx.compose.ui.res.stringResource(R.string.long_press_undo)
    val changeFolderActionLabel = androidx.compose.ui.res.stringResource(R.string.bookmark_change_folder)
    val copiedLinkMsg = androidx.compose.ui.res.stringResource(R.string.long_press_copied_msg)

    var snackbarFolderPicker by remember { mutableStateOf<Triple<Long, String, String?>?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is BrowserUiEvent.ShowMessage -> {
                    val actionLabel = when {
                        event.openDownloadsAction -> downloadsActionLabel
                        event.switchTabId != null -> switchTabActionLabel
                        event.undoBlockRuleId != null -> undoBlockActionLabel
                        event.changeFolderBookmarkId != null -> changeFolderActionLabel
                        else -> null
                    }
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = actionLabel,
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        when {
                            event.openDownloadsAction -> viewModel.openSheet(BrowserSheet.DOWNLOADS)
                            event.switchTabId != null -> viewModel.switchTab(event.switchTabId)
                            event.undoBlockRuleId != null -> viewModel.removeCustomBlockRule(
                                ruleId = event.undoBlockRuleId,
                                fromUndo = true,
                            )
                            event.changeFolderBookmarkId != null -> {
                                snackbarFolderPicker = Triple(
                                    event.changeFolderBookmarkId,
                                    event.changeFolderCurrentId ?: com.example.data.db.BookmarkFolderEntity.SYSTEM_LOCAL_ID,
                                    event.changeFolderBookmarkTitle,
                                )
                            }
                        }
                    }
                }

                is BrowserUiEvent.LaunchFileChooser -> {
                    pendingFileRequest?.onResult(null)
                    pendingFileRequest = event.request
                    try {
                        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = event.request.mimeTypes.firstOrNull()?.takeIf { it.isNotBlank() } ?: "*/*"
                            if (event.request.mimeTypes.size > 1) {
                                putExtra(Intent.EXTRA_MIME_TYPES, event.request.mimeTypes)
                            }
                            if (event.request.allowMultiple) {
                                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                            }
                        }
                        fileChooserLauncher.launch(intent)
                    } catch (_: Exception) {
                        pendingFileRequest?.onResult(null)
                        pendingFileRequest = null
                    }
                }

                BrowserUiEvent.LaunchSafFolderPicker -> {
                    try {
                        safFolderLauncher.launch(null)
                    } catch (_: Exception) {
                        viewModel.onSafPickerCancelled()
                    }
                }

                is BrowserUiEvent.LaunchBackupExportPicker,
                BrowserUiEvent.LaunchBackupImportPicker -> Unit

                BrowserUiEvent.LaunchZipPicker -> {
                    try {
                        zipPickerLauncher.launch(
                            arrayOf(
                                "application/zip",
                                "application/x-zip-compressed",
                                "application/octet-stream",
                            ),
                        )
                    } catch (_: Exception) {
                    }
                }

                is BrowserUiEvent.LaunchProcessLogExportPicker -> {
                    try {
                        processLogExportLauncher.launch(event.suggestedFileName)
                    } catch (_: Exception) {
                    }
                }

                BrowserUiEvent.ClearAddressBarFocus -> {
                    if (isEditingAddress) {
                        isEditingAddress = false
                        keyboardController?.hide()
                        focusManager.clearFocus(force = true)
                    }
                }
            }
        }
    }

    val isViewingMediaTab by viewModel.isViewingMediaTab.collectAsStateWithLifecycle()
    val activeMediaTab = state.mediaTab
    val isShowingMediaTabInViewport = isViewingMediaTab && activeMediaTab != null
    val displayedTab = if (isShowingMediaTabInViewport) activeMediaTab else state.activeTab
    val displayedLiveState = if (isShowingMediaTabInViewport) state.mediaTabLiveState else state.activeLiveState
    val activeTab = displayedTab
    val activeUrl = activeTab?.url ?: UrlUtils.HOME_URL
    val isHomePage = UrlUtils.isHomeUrl(activeUrl)
    val displayedIsBookmarked = if (isShowingMediaTabInViewport && activeMediaTab != null) {
        UrlUtils.isHttpOrHttps(activeMediaTab.url) && state.bookmarks.any { it.url == activeMediaTab.url }
    } else {
        state.isCurrentPageBookmarked
    }
    val barDesign = state.settings.barDesignConfig
    val customLayout = state.settings.customLayoutConfig

    // System back: close sheet -> exit address edit -> go back in WebView -> leave media tab view
    BackHandler(enabled = state.activeSheet != BrowserSheet.NONE) {
        if (state.activeSheet == BrowserSheet.CUSTOM_LAYOUT ||
            state.activeSheet == BrowserSheet.CUSTOM_DESIGN
        ) {
            viewModel.openSheet(BrowserSheet.SETTINGS)
        } else {
            viewModel.closeSheet()
        }
    }
    BackHandler(enabled = state.activeSheet == BrowserSheet.NONE && isEditingAddress) {
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        isEditingAddress = false
    }
    BackHandler(
        enabled = state.activeSheet == BrowserSheet.NONE &&
            !isEditingAddress &&
            displayedLiveState.canGoBack &&
            !UrlUtils.isHomeUrl(displayedTab?.url),
    ) {
        viewModel.goBack()
    }
    // Declared before BackHandler below so leaving Level 3 lands directly on Level 2 (DECK)
    var floatingMedia by remember {
        mutableStateOf(com.example.ui.components.FloatingMediaControllerState())
    }
    val returnFromMediaTabToPlayer: () -> Unit = {
        floatingMedia = floatingMedia.onSwipeDown()
        viewModel.closeMediaTabView()
    }
    BackHandler(
        enabled = state.activeSheet == BrowserSheet.NONE &&
            !isEditingAddress &&
            isShowingMediaTabInViewport &&
            (!displayedLiveState.canGoBack || UrlUtils.isHomeUrl(displayedTab?.url)),
    ) {
        returnFromMediaTabToPlayer()
    }
    // At the browser root, Back should background (not destroy) a playing WebView session.
    BackHandler(
        enabled = mediaState.isPlaying &&
            mediaState.backgroundPlaybackEnabled &&
            state.activeSheet == BrowserSheet.NONE &&
            !isEditingAddress &&
            !isShowingMediaTabInViewport &&
            (!displayedLiveState.canGoBack || UrlUtils.isHomeUrl(displayedTab?.url)),
    ) {
        viewModel.prepareForBackgroundPlayback()
        context.findActivity()?.moveTaskToBack(true)
    }

    val executeBrowserAction: (String) -> Unit = { actionId ->
        val wasMenuOpen = state.activeSheet == BrowserSheet.MENU
        when (BrowserActionId.fromId(actionId)) {
            BrowserActionId.BACK -> {
                if (wasMenuOpen) viewModel.closeSheet()
                viewModel.goBack()
            }
            BrowserActionId.FORWARD -> {
                if (wasMenuOpen) viewModel.closeSheet()
                viewModel.goForward()
            }
            BrowserActionId.HOME -> {
                isEditingAddress = false
                if (wasMenuOpen) viewModel.closeSheet()
                viewModel.goHome()
            }
            BrowserActionId.SAVE_MANGA -> {
                viewModel.closeSheet()
                viewModel.openMangaCapture()
            }
            BrowserActionId.TABS -> viewModel.openSheet(BrowserSheet.TABS)
            BrowserActionId.TAB_GROUPS -> {
                if (wasMenuOpen) viewModel.closeSheet()
                viewModel.openGroupOrganizerSheet()
            }
            BrowserActionId.PROCESS_CENTER -> viewModel.openProcessCenter()
            BrowserActionId.PROCESS_LOGS -> viewModel.openProcessCenter(com.example.process.ProcessPanelTab.LOGS)
            BrowserActionId.MEDIA_PLAYER -> {
                viewModel.probeActiveTabMedia()
                viewModel.mediaController.openExpandedSheet()
            }
            BrowserActionId.RECENT_PAGES -> viewModel.openSheet(BrowserSheet.HISTORY)
            BrowserActionId.MENU -> viewModel.openSheet(BrowserSheet.MENU)
            BrowserActionId.LIBRARY -> viewModel.openMangaLibrary()
            BrowserActionId.BOOKMARKS -> viewModel.openSheet(BrowserSheet.BOOKMARKS)
            BrowserActionId.HISTORY -> viewModel.openSheet(BrowserSheet.HISTORY)
            BrowserActionId.DOWNLOADS -> viewModel.openSheet(BrowserSheet.DOWNLOADS)
            BrowserActionId.DESKTOP_MODE -> {
                viewModel.toggleDesktopMode()
                if (wasMenuOpen) viewModel.closeSheet()
            }
            BrowserActionId.ADBLOCK -> viewModel.openSheet(BrowserSheet.SHIELD)
            BrowserActionId.NEW_TAB -> {
                isEditingAddress = false
                viewModel.openNewTab()
            }
            BrowserActionId.RELOAD -> {
                if (wasMenuOpen) viewModel.closeSheet()
                viewModel.reloadOrStop()
            }
            BrowserActionId.SETTINGS -> viewModel.openSheet(BrowserSheet.SETTINGS)
            BrowserActionId.EXTENSIONS -> viewModel.openSheet(BrowserSheet.EXTENSIONS)
            BrowserActionId.NONE,
            null,
            -> Unit
        }
    }

    val density = androidx.compose.ui.platform.LocalDensity.current
    val reducedMotion = LocalReducedMotion.current
    val isImeOpen = WindowInsets.ime.getBottom(density) > 0
    val isFullscreenVideo = displayedLiveState.isFullscreen
    val hasMediaButtonOnBar = BrowserActionId.MEDIA_PLAYER.id in customLayout.bottomBarIds
    val mediaTabSnapshot by viewModel.mediaTabSnapshot.collectAsStateWithLifecycle()

    var mediaButtonBounds by remember { mutableStateOf(Rect.Zero) }
    var stripBounds by remember { mutableStateOf(Rect.Zero) }
    var tabMediaDragState by remember { mutableStateOf<TabMediaDragState?>(null) }
    var mediaCardFlightState by remember { mutableStateOf<MediaCardFlightState?>(null) }
    var dropShakeKey by remember { mutableIntStateOf(0) }
    var pendingExpandDeckForTabId by remember { mutableStateOf<Long?>(null) }

    val canShowMediaOverlay = mediaState.isActive &&
        (mediaState.showMiniControls || activeMediaTab != null) &&
        hasMediaButtonOnBar &&
        !isFullscreenVideo &&
        !isImeOpen &&
        !isShowingMediaTabInViewport &&
        floatingMedia.displayState != com.example.ui.components.FloatingMediaState.VIEW_TAB

    val sessionKey = com.example.ui.components.mediaSessionKeyFor(mediaState)
    LaunchedEffect(mediaState.isActive, sessionKey, state.mediaTabId, pendingExpandDeckForTabId) {
        var next = floatingMedia.onMediaChanged(
            isActive = mediaState.isActive,
            sessionKey = sessionKey,
            hasDedicatedMediaTab = activeMediaTab != null,
        )
        if (mediaState.isActive &&
            state.mediaTabId != null &&
            pendingExpandDeckForTabId == state.mediaTabId
        ) {
            next = next.copy(
                displayState = com.example.ui.components.FloatingMediaState.DECK,
                autoExpandedSessionKey = next.lastSessionKey,
            )
            pendingExpandDeckForTabId = null
        }
        floatingMedia = next
    }
    LaunchedEffect(isShowingMediaTabInViewport) {
        if (isShowingMediaTabInViewport) {
            if (floatingMedia.displayState != com.example.ui.components.FloatingMediaState.VIEW_TAB) {
                floatingMedia = floatingMedia.onOpenMediaTabView()
            }
        } else if (floatingMedia.displayState == com.example.ui.components.FloatingMediaState.VIEW_TAB) {
            // External exit (e.g. tapping a top tab or Home) leaves to Level 1 disc.
            floatingMedia = floatingMedia.onCloseMediaTabView(toLevel2 = false)
        }
    }
    val isFloatingDiscOrCapsuleVisible = canShowMediaOverlay && (
        floatingMedia.displayState == com.example.ui.components.FloatingMediaState.CIRCLE ||
            floatingMedia.displayState == com.example.ui.components.FloatingMediaState.CAPSULE
        )
    LaunchedEffect(activeMediaTab?.id) {
        // Clear any leftover drop flight if its target tab is already hosted in the player.
        val flight = mediaCardFlightState
        if (flight is MediaCardFlightState.DropIntoTarget && activeMediaTab?.id == flight.tab.id) {
            mediaCardFlightState = null
        }
    }
    LaunchedEffect(state.activeSheet) {
        // Never leave a stale drag ghost floating across sheet changes.
        if (state.activeSheet != BrowserSheet.NONE) {
            tabMediaDragState = null
        }
    }
    LaunchedEffect(floatingMedia.displayState, floatingMedia.lastSessionKey, canShowMediaOverlay, activeMediaTab) {
        // When a dedicated media tab is restored/active in CIRCLE, keep it calm as a circle
        // until the user taps it (drop flights explicitly expand to DECK).
        if (canShowMediaOverlay && activeMediaTab == null && floatingMedia.shouldAutoExpandToCapsule()) {
            kotlinx.coroutines.delay(com.example.ui.components.FLOATING_MEDIA_AUTO_EXPAND_MS)
            floatingMedia = floatingMedia.onAutoExpandCompleted()
        }
    }

    val startMoveTabToMediaPlayer: (Long) -> Unit = { targetTabId ->
        val tab = state.tabs.firstOrNull { it.id == targetTabId }
        if (tab != null && com.example.browser.MediaTabManager.isMovableWebUrl(tab.url)) {
            if (reducedMotion || mediaButtonBounds == Rect.Zero || stripBounds == Rect.Zero) {
                pendingExpandDeckForTabId = tab.id
                viewModel.moveTabToMediaPlayer(tab.id)
            } else {
                val targetRisePx = with(density) { (MEDIA_DROP_TARGET_SIZE_DP * 0.6f).dp.toPx() }
                val flight = MediaCardFlightState.DropIntoTarget(
                    tab = tab,
                    snapshot = null,
                    startCenter = stripBounds.center,
                    targetCenter = Offset(
                        x = mediaButtonBounds.center.x,
                        y = mediaButtonBounds.center.y - targetRisePx,
                    ),
                )
                mediaCardFlightState = flight
                viewModel.captureTabSnapshot(tab.id) { bmp ->
                    if (bmp != null) {
                        val cur = mediaCardFlightState
                        if (cur is MediaCardFlightState.DropIntoTarget && cur.tab.id == tab.id) {
                            mediaCardFlightState = cur.copy(snapshot = bmp)
                        }
                    }
                }
            }
        }
    }

    // Back collapses CAPSULE -> CIRCLE (DECK -> CAPSULE is handled in FloatingMediaDeckSection)
    BackHandler(
        enabled = canShowMediaOverlay &&
            floatingMedia.displayState == com.example.ui.components.FloatingMediaState.CAPSULE &&
            state.activeSheet == BrowserSheet.NONE &&
            !isEditingAddress,
    ) {
        floatingMedia = floatingMedia.onCollapse()
    }

    // One-time completion burst for the comet ring (800ms) + existing MiniProcessWidget banner (2800ms)
    var showCompletedFeedback by remember { mutableStateOf(false) }
    var showCompletedComet by remember { mutableStateOf(false) }
    val completedBannerName = processCenterState.lastCompletedBannerJobName
    LaunchedEffect(completedBannerName) {
        if (completedBannerName.isNotBlank()) {
            showCompletedFeedback = true
            showCompletedComet = true
            kotlinx.coroutines.delay(850L)
            showCompletedComet = false
            kotlinx.coroutines.delay(1950L)
            showCompletedFeedback = false
        } else {
            showCompletedFeedback = false
            showCompletedComet = false
        }
    }
    val miniProcessWidgetState = com.example.browser.computeMiniProcessWidgetState(
        state = processCenterState,
        showCompletedFeedback = showCompletedFeedback,
    )
    val processCometState = com.example.browser.computeProcessCometRingState(
        state = processCenterState,
        showCompletedFeedback = showCompletedComet,
    )

    val buttonBarHeightDp = barDesign.heightFor(BrowserBarBlock.BUTTON_BAR)
    val floatBottomBarAsOverlay = barDesign.bottomBars.lastOrNull() == BrowserBarBlock.BUTTON_BAR
    val mediaSlotIdx = customLayout.bottomBarIds.indexOf(BrowserActionId.MEDIA_PLAYER.id)
    val mediaSlotCount = customLayout.bottomBarIds.size.coerceAtLeast(1)
    val mediaSlotCenterFraction = if (mediaSlotIdx >= 0) {
        (mediaSlotIdx + 0.5f) / mediaSlotCount.toFloat()
    } else {
        0.75f
    }
    var measuredMediaSlotCenterFraction by remember { mutableStateOf<Float?>(null) }
    val mediaLongPressId = customLayout.longPressActionFor(BrowserActionId.MEDIA_PLAYER.id)
    val mediaHasLongPress = mediaLongPressId != BrowserActionId.NONE.id &&
        BrowserActionRegistry.find(mediaLongPressId) != null

    val renderFloatingButtonBar: @Composable (Boolean, Int, Int, Boolean) -> Unit =
        { isBottomZone, index, totalInZone, includeDeck ->
            val jobActive = mangaState.isJobActiveInBackground
            val progressText = if (jobActive && mangaState.pageTasks.isNotEmpty()) {
                val done = mangaState.pageTasks.count { it.status == PageTaskStatus.SUCCEEDED }
                androidx.compose.ui.res.stringResource(
                    R.string.manga_save_running_badge,
                    done,
                    mangaState.pageTasks.size,
                )
            } else {
                null
            }
            BrowserBottomBar(
                buttonIds = customLayout.bottomBarIds,
                shortPressActions = customLayout.shortPressActions,
                longPressActions = customLayout.longPressActions,
                hapticsEnabled = state.settings.smartNavHapticsEnabled,
                showHoldProgressIndicator = state.settings.smartNavShowHoldIndicator,
                processButtonIndicator = com.example.browser.computeProcessButtonIndicator(processCenterState),
                processWidgetState = miniProcessWidgetState,
                processCometState = processCometState,
                processWidgetDisplayMode = state.settings.processWidgetDisplayMode,
                processWidgetAnimationsEnabled = state.settings.processCenterAnimationsEnabled,
                displayModes = customLayout.displayModes,
                mediaState = mediaState,
                isMediaCircleHidden = floatingMedia.displayState == com.example.ui.components.FloatingMediaState.HIDDEN,
                hideMediaButtonGlyph = isFloatingDiscOrCapsuleVisible,
                onRestoreMediaCircle = { floatingMedia = floatingMedia.onRestoreFromHidden() },
                isHome = isHomePage,
                isLoading = displayedLiveState.isLoading,
                canGoBack = displayedLiveState.canGoBack && !isHomePage,
                canGoForward = displayedLiveState.canGoForward && !isHomePage,
                canSaveManga = UrlUtils.isHttpOrHttps(activeUrl),
                mangaJobActive = jobActive,
                mangaJobProgressText = progressText,
                isDesktopMode = activeTab?.isDesktopMode ?: false,
                isAdBlockActive = state.isAdBlockEnabledForCurrentSite,
                tabCount = state.tabs.size.coerceAtLeast(1),
                showBottomDivider = isBottomZone && index < totalInZone - 1,
                heightDp = buttonBarHeightDp,
                deckContent = if (includeDeck) {
                    {
                        com.example.ui.components.FloatingMediaDeckSection(
                            mediaState = mediaState,
                            visible = canShowMediaOverlay &&
                                floatingMedia.displayState == com.example.ui.components.FloatingMediaState.DECK,
                            onCollapseToCapsule = { floatingMedia = floatingMedia.onCollapse() },
                            onStopMedia = {
                                com.example.media.MediaEventLog.record(
                                    "TAP",
                                    "deck_close activeMediaTab=${activeMediaTab?.id}",
                                )
                                mediaCardFlightState = null
                                tabMediaDragState = null
                                if (activeMediaTab != null) {
                                    viewModel.returnMediaTabToStrip(pausePlayback = true, selectTab = false)
                                } else {
                                    viewModel.mediaController.stop(caller = "deck_close")
                                }
                            },
                            onOpenFullSheet = {
                                viewModel.probeActiveTabMedia()
                                viewModel.mediaController.openExpandedSheet()
                            },
                            onTogglePlayPause = {
                                com.example.media.MediaEventLog.record("TAP", "deck_play_pause")
                                viewModel.mediaController.togglePlayPause(caller = "deck")
                            },
                            onSkipPrevious = { viewModel.mediaController.skipPrevious() },
                            onSkipNext = { viewModel.mediaController.skipNext() },
                            onSeekTo = { pos -> viewModel.mediaController.seekTo(pos) },
                            hasMediaTab = activeMediaTab != null,
                            mediaTabHost = UrlUtils.displayHostOrUrl(activeMediaTab?.url),
                            thumbnailBitmap = if (activeMediaTab != null) {
                                mediaTabSnapshot ?: mediaState.artworkBitmap
                            } else {
                                mediaState.artworkBitmap
                            },
                            onBrowseMediaTab = {
                                com.example.media.MediaEventLog.record(
                                    "TAP",
                                    "deck_view_tab activeMediaTab=${activeMediaTab?.id}",
                                )
                                floatingMedia = floatingMedia.onOpenMediaTabView()
                                viewModel.openMediaTabView()
                            },
                            onReturnMediaTab = if (activeMediaTab != null) {
                                {
                                    com.example.media.MediaEventLog.record(
                                        "TAP",
                                        "deck_return activeMediaTab=${activeMediaTab.id}",
                                    )
                                    viewModel.returnMediaTabToStrip(pausePlayback = false, selectTab = false)
                                }
                            } else {
                                null
                            },
                            onSelectSoundSourceTab = { sourceTabId ->
                                if (sourceTabId == activeMediaTab?.id) {
                                    floatingMedia = floatingMedia.onOpenMediaTabView()
                                    viewModel.openMediaTabView()
                                } else {
                                    floatingMedia = floatingMedia.onCollapse()
                                    viewModel.switchTab(sourceTabId)
                                }
                            },
                            onToggleMuteSource = { sourceTabId ->
                                viewModel.mediaController.toggleMuteForTab(sourceTabId)
                            },
                            onStopSource = { sourceTabId ->
                                viewModel.mediaController.stopMediaForTab(sourceTabId)
                            },
                        )
                    }
                } else {
                    null
                },
                onMediaButtonBoundsChanged = { bounds -> mediaButtonBounds = bounds },
                onMediaSlotCenterXFractionChanged = { frac -> measuredMediaSlotCenterFraction = frac },
                onExecuteAction = executeBrowserAction,
            )
        }

    val renderBarBlock: @Composable (BrowserBarBlock, Boolean, Int, Int) -> Unit =
        { block, isBottomZone, index, totalInZone ->
            when (block) {
                BrowserBarBlock.TAB_STRIP -> {
                    val tabStripAlpha by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (!isBottomZone && isShowingMediaTabInViewport) 0.35f else 1f,
                        animationSpec = androidx.compose.animation.core.tween(
                            durationMillis = if (reducedMotion) 120 else 220,
                        ),
                        label = "top_tab_strip_dim_alpha",
                    )
                    TabStripBar(
                        entries = state.tabStripEntries,
                        allTabs = state.tabs,
                        activeTabId = state.activeTabId,
                        showTopDivider = isBottomZone && index == 0,
                        showBottomDivider = !isBottomZone && index == totalInZone - 1,
                        heightDp = barDesign.heightFor(BrowserBarBlock.TAB_STRIP),
                        modifier = Modifier.graphicsLayer { alpha = tabStripAlpha },
                        onSelectTab = { viewModel.switchTab(it) },
                        onCloseTab = { viewModel.closeTab(it) },
                        onNewTab = { viewModel.openNewTab() },
                        onToggleGroupExpanded = { viewModel.toggleTabGroupExpanded(it) },
                        onRenameGroup = { gid, title -> viewModel.renameTabGroup(gid, title) },
                        onUngroup = { viewModel.ungroupTabs(it) },
                        onCloseGroup = { viewModel.closeTabGroup(it) },
                        onApplyDrop = { draggedId, action ->
                            viewModel.applyTabStripDrop(draggedId, action)
                        },
                        onOpenGroupOrganizer = { viewModel.openGroupOrganizerSheet() },
                        onRestoreClosedTab = { viewModel.restoreMostRecentlyClosedTab() },
                        canDragToMediaPlayer = hasMediaButtonOnBar,
                        onMediaDragStart = { tab, pointer ->
                            com.example.media.MediaEventLog.record(
                                "DRAG",
                                "start tab=${tab.id} movable=${com.example.browser.MediaTabManager.isMovableWebUrl(tab.url)}",
                            )
                            tabMediaDragState = TabMediaDragState(
                                tab = tab,
                                pointerInWindow = pointer,
                            )
                            viewModel.captureTabSnapshot(tab.id) { bmp ->
                                if (bmp != null) {
                                    tabMediaDragState = tabMediaDragState?.let { cur ->
                                        if (cur.tab.id == tab.id) cur.copy(snapshot = bmp) else cur
                                    }
                                }
                            }
                        },
                        onMediaDragMove = { pointer, deltaX ->
                            tabMediaDragState = tabMediaDragState?.copy(
                                pointerInWindow = pointer,
                                lastDeltaX = deltaX,
                            )
                        },
                        onMediaDragEnd = { tab, pointer ->
                            val currentDrag = tabMediaDragState
                            tabMediaDragState = null
                            val magnetPx = with(density) { MEDIA_DROP_MAGNET_RADIUS_DP.dp.toPx() }
                            val hitTarget = isWithinMediaDropZone(
                                pointer = pointer,
                                targetBounds = mediaButtonBounds,
                                magnetRadiusPx = magnetPx,
                            )
                            val isMovable = com.example.browser.MediaTabManager.isMovableWebUrl(tab.url)
                            com.example.media.MediaEventLog.record(
                                "DRAG",
                                "end tab=${tab.id} hit=$hitTarget movable=$isMovable reduced=$reducedMotion",
                            )
                            if (hitTarget) {
                                if (isMovable) {
                                    if (reducedMotion) {
                                        pendingExpandDeckForTabId = tab.id
                                        viewModel.moveTabToMediaPlayer(tab.id, currentDrag?.snapshot)
                                    } else {
                                        val targetRisePx = with(density) { (MEDIA_DROP_TARGET_SIZE_DP * 0.6f).dp.toPx() }
                                        mediaCardFlightState = MediaCardFlightState.DropIntoTarget(
                                            tab = tab,
                                            snapshot = currentDrag?.snapshot,
                                            startCenter = pointer,
                                            targetCenter = Offset(
                                                x = mediaButtonBounds.center.x,
                                                y = mediaButtonBounds.center.y - targetRisePx,
                                            ),
                                        )
                                    }
                                } else {
                                    mediaCardFlightState = null
                                    dropShakeKey++
                                }
                            } else {
                                mediaCardFlightState = null
                            }
                        },
                        onMediaDragCancel = {
                            com.example.media.MediaEventLog.record("DRAG", "cancel")
                            tabMediaDragState = null
                            mediaCardFlightState = null
                        },
                        onPlayInMediaPlayer = startMoveTabToMediaPlayer,
                        onStripBoundsChanged = { bounds -> stripBounds = bounds },
                    )
                }

                BrowserBarBlock.ADDRESS_BAR -> {
                    BrowserTopBar(
                        currentUrl = activeUrl,
                        pageTitle = activeTab?.title.orEmpty(),
                        isLoading = displayedLiveState.isLoading,
                        progress = displayedLiveState.progress,
                        isBookmarked = displayedIsBookmarked,
                        isAdBlockActive = state.isAdBlockEnabledForCurrentSite,
                        isDesktopMode = activeTab?.isDesktopMode ?: false,
                        hasSslError = displayedLiveState.sslFailure != null,
                        isEditingAddress = isEditingAddress,
                        isInBottomZone = isBottomZone,
                        heightDp = barDesign.heightFor(BrowserBarBlock.ADDRESS_BAR),
                        onAddressFocusChange = { editing -> isEditingAddress = editing },
                        onSubmitAddress = { input -> viewModel.submitOmnibox(input) },
                        onShieldClick = { viewModel.openSheet(BrowserSheet.SHIELD) },
                        onBookmarkToggle = { viewModel.toggleBookmarkForCurrentPage() },
                        onReloadOrStop = { viewModel.reloadOrStop() },
                        onOpenMenu = null,
                    )
                }

                BrowserBarBlock.BUTTON_BAR -> {
                    if (floatBottomBarAsOverlay && isBottomZone && index == totalInZone - 1) {
                        // Reserve fixed resting bar height (bar + 12dp bottom gap) so GeckoView never resizes when overlays expand
                        Spacer(modifier = Modifier.height((buttonBarHeightDp + 12).dp))
                    } else {
                        renderFloatingButtonBar(isBottomZone, index, totalInZone, false)
                    }
                }
            }
        }

    val bottomZoneInsets = if (barDesign.hasBottomAddressBar) {
        WindowInsets.navigationBars.union(WindowInsets.ime)
    } else {
        WindowInsets.navigationBars
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Zone Bars (strictly above WebView)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding(),
            ) {
                barDesign.topBars.forEachIndexed { idx, block ->
                    renderBarBlock(block, false, idx, barDesign.topBars.size)
                }
            }

            PopupBlockedBanner(
                blockedEvent = displayedLiveState.lastBlockedEvent,
                onAllowOnce = { viewModel.allowBlockedOnce() },
                onDismiss = { viewModel.dismissBlockedBanner() },
            )

            val activeMediaHost = remember(activeMediaTab?.url) {
                UrlUtils.displayHostOrUrl(activeMediaTab?.url)
            }
            var lastMediaFrameHost by remember { mutableStateOf("") }
            if (isShowingMediaTabInViewport && activeMediaHost.isNotBlank()) {
                lastMediaFrameHost = activeMediaHost
            }

            // WebView Viewport occupies middle space strictly between Top and Bottom zones.
            // Keep WebContentViewport in the exact same slot with fixed padding while viewing
            // the media tab so SurfaceView-backed GeckoView is never recreated, scaled, or resized
            // per frame during the popup frame animation.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clipToBounds(),
            ) {
                WebContentViewport(
                    activeTab = displayedTab,
                    liveState = displayedLiveState,
                    bookmarks = state.bookmarks,
                    bookmarkFolders = state.bookmarkFolders,
                    isProtectionActive =
                        state.settings.globalAdBlockEnabled || state.settings.popupBlockerEnabled,
                    sessionProvider = { tab -> viewModel.getOrCreateSession(tab) },
                    onSubmitQuery = { query -> viewModel.submitOmnibox(query) },
                    onOpenUrl = { url ->
                        activeTab?.let { viewModel.navigateTab(it.id, url) }
                    },
                    onOpenUrlInNewTab = { url -> viewModel.openNewTab(url) },
                    onMoveBookmark = { bookmarkId, folderId ->
                        viewModel.moveBookmarkToFolder(bookmarkId, folderId)
                    },
                    onDeleteBookmark = { id -> viewModel.deleteBookmark(id) },
                    onCreateBookmarkFolder = { name, parentId ->
                        viewModel.createBookmarkFolder(name, parentId)
                    },
                    onRenameBookmarkFolder = { folderId, newName ->
                        viewModel.renameBookmarkFolder(folderId, newName)
                    },
                    onDeleteBookmarkFolder = { folderId ->
                        viewModel.deleteBookmarkFolder(folderId)
                    },
                    onOpenLibrary = { viewModel.openMangaLibrary() },
                    onImportZip = { viewModel.requestZipPicker() },
                    onQuickConverter = { viewModel.openQuickConverter() },
                    onRecoverFromSslError = { viewModel.recoverFromSslError() },
                    onRetryPage = { viewModel.reloadOrStop() },
                    modifier = if (isShowingMediaTabInViewport && !isFullscreenVideo) {
                        Modifier.padding(
                            start = MEDIA_VIEW_FRAME_SIDE_INSET_DP.dp,
                            end = MEDIA_VIEW_FRAME_SIDE_INSET_DP.dp,
                            top = MEDIA_VIEW_FRAME_TOP_INSET_DP.dp,
                            bottom = MEDIA_VIEW_FRAME_BOTTOM_INSET_DP.dp,
                        )
                    } else {
                        Modifier
                    },
                )

                MediaTabPopupFrameOverlay(
                    visible = isShowingMediaTabInViewport && !isFullscreenVideo,
                    host = if (isShowingMediaTabInViewport) activeMediaHost else lastMediaFrameHost,
                    onSwipeDownToPlayer = returnFromMediaTabToPlayer,
                )
            }

            // Return button lives strictly between the popup frame and the bottom navbar
            // (never overlapping the web page), hidden in fullscreen video and while IME is open.
            MediaTabReturnButton(
                visible = isShowingMediaTabInViewport && !isFullscreenVideo && !isImeOpen,
                isPlaying = mediaState.isPlaying,
                onReturnToMediaMode = returnFromMediaTabToPlayer,
            )

            // Bottom Zone Bars (strictly below WebView; moves above IME when address bar is bottom)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(bottomZoneInsets),
            ) {
                barDesign.bottomBars.forEachIndexed { idx, block ->
                    renderBarBlock(block, true, idx, barDesign.bottomBars.size)
                }
            }
        }

        // Overlay: floating bottom navbar + unified Deck + Circle/Capsule (never resizes GeckoView)
        // Compose the circle/capsule AFTER the bar so the circle is always visible above the navbar top edge.
        val buttonBarIndexInBottom = barDesign.bottomBars.indexOf(BrowserBarBlock.BUTTON_BAR)
        val circleBarTopOffsetDp = when {
            floatBottomBarAsOverlay -> buttonBarHeightDp + 12
            buttonBarIndexInBottom >= 0 -> barDesign.bottomBars
                .drop(buttonBarIndexInBottom)
                .sumOf { barDesign.heightFor(it) }
            else -> 0
        }
        val shouldRenderBottomOverlayBox = floatBottomBarAsOverlay ||
            (canShowMediaOverlay && buttonBarIndexInBottom >= 0)
        if (shouldRenderBottomOverlayBox) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(bottomZoneInsets),
                contentAlignment = Alignment.BottomCenter,
            ) {
                if (floatBottomBarAsOverlay) {
                    renderFloatingButtonBar(true, barDesign.bottomBars.lastIndex, barDesign.bottomBars.size, true)
                }
                if (canShowMediaOverlay && circleBarTopOffsetDp > 0) {
                    com.example.ui.components.FloatingMediaCircleAndCapsuleOverlay(
                        mediaState = mediaState,
                        displayState = floatingMedia.displayState,
                        barHeightDp = circleBarTopOffsetDp,
                        mediaSlotCenterXFraction = measuredMediaSlotCenterFraction ?: mediaSlotCenterFraction,
                        hapticsEnabled = state.settings.smartNavHapticsEnabled,
                        hasLongPressAction = mediaHasLongPress,
                        onTapCircle = { floatingMedia = floatingMedia.onTapCircle() },
                        onLongPressCircle = {
                            if (mediaHasLongPress) executeBrowserAction(mediaLongPressId)
                        },
                        onHideCircle = { floatingMedia = floatingMedia.onHideFromCircle() },
                        onExpandToDeck = { floatingMedia = floatingMedia.onExpandToDeck() },
                        onCollapseToCircle = { floatingMedia = floatingMedia.onCollapse() },
                        onTogglePlayPause = {
                            com.example.media.MediaEventLog.record("TAP", "capsule_play_pause")
                            viewModel.mediaController.togglePlayPause(caller = "capsule")
                        },
                        onSkipPrevious = { viewModel.mediaController.skipPrevious() },
                        onSkipNext = { viewModel.mediaController.skipNext() },
                        onStopMedia = {
                            com.example.media.MediaEventLog.record("TAP", "capsule_stop activeMediaTab=${activeMediaTab?.id}")
                            mediaCardFlightState = null
                            tabMediaDragState = null
                            if (activeMediaTab != null) {
                                viewModel.returnMediaTabToStrip(pausePlayback = true, selectTab = false)
                            } else {
                                viewModel.mediaController.stop(caller = "capsule")
                            }
                        },
                        thumbnailBitmap = if (activeMediaTab != null) {
                            mediaTabSnapshot ?: mediaState.artworkBitmap
                        } else {
                            null
                        },
                    )
                }
            }
        }

        // Top-level drag-to-player target, tilted snapshot card, and drop/return flight animations
        MediaTabDragOverlay(
            dragState = tabMediaDragState,
            flightState = mediaCardFlightState,
            mediaButtonBoundsInWindow = mediaButtonBounds,
            shakeTriggerKey = dropShakeKey,
            onFlightFinished = { finished ->
                mediaCardFlightState = null
                tabMediaDragState = null
                when (finished) {
                    is MediaCardFlightState.DropIntoTarget -> {
                        com.example.media.MediaEventLog.record("FLIGHT", "drop_finished tab=${finished.tab.id}")
                        pendingExpandDeckForTabId = finished.tab.id
                        viewModel.moveTabToMediaPlayer(finished.tab.id, finished.snapshot)
                    }
                    is MediaCardFlightState.ReturnToStrip -> {
                        com.example.media.MediaEventLog.record("FLIGHT", "return_finished")
                        viewModel.returnMediaTabToStrip(pausePlayback = false, selectTab = false)
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }

    when (state.activeSheet) {
        BrowserSheet.NONE -> Unit

        BrowserSheet.TABS -> TabsBottomSheet(
            tabs = state.tabs,
            tabGroups = state.tabGroups,
            tabSheetEntries = state.tabSheetEntries,
            activeTabId = state.activeTabId,
            initialOrganizeMode = openTabsSheetInGroupOrganizer,
            confirmBeforeExitingGroup = state.settings.confirmBeforeExitingGroup,
            onSelectTab = { viewModel.switchTab(it) },
            onCloseTab = { viewModel.closeTab(it) },
            onNewTab = { viewModel.openNewTab() },
            onToggleGroupExpanded = { viewModel.toggleTabGroupExpanded(it) },
            onRenameGroup = { gid, title -> viewModel.renameTabGroup(gid, title) },
            onUngroup = { viewModel.ungroupTabs(it) },
            onCloseGroup = { viewModel.closeTabGroup(it) },
            onSaveOrganizedWorkspace = { organized -> viewModel.saveOrganizedTabWorkspace(organized) },
            onConsumedInitialOrganizeMode = { viewModel.clearGroupOrganizerLaunchFlag() },
            canPlayInMediaPlayer = hasMediaButtonOnBar,
            onPlayInMediaPlayer = startMoveTabToMediaPlayer,
            onDismiss = { viewModel.closeSheet() },
        )

        BrowserSheet.MENU -> Unit

        BrowserSheet.SHIELD -> ShieldDetailsSheet(
            currentUrl = activeUrl,
            isGlobalAdBlockEnabled = state.settings.globalAdBlockEnabled,
            isSiteAdBlockEnabled = state.isAdBlockEnabledForCurrentSite,
            blockedAdsCount = state.activeLiveState.blockedAdCount,
            blockedPopupsCount = state.activeLiveState.blockedPopupCount,
            onToggleSiteAdBlock = { enabled -> viewModel.toggleSiteAdBlock(enabled) },
            onDismiss = { viewModel.closeSheet() },
        )

        BrowserSheet.BOOKMARKS -> BookmarksBottomSheet(
            bookmarks = state.bookmarks,
            bookmarkFolders = state.bookmarkFolders,
            onOpenInCurrentTab = { url ->
                activeTab?.let { viewModel.navigateTab(it.id, url) }
            },
            onOpenInNewTab = { url -> viewModel.openNewTab(url) },
            onDeleteBookmark = { id -> viewModel.deleteBookmark(id) },
            onMoveBookmark = { bookmarkId, folderId ->
                viewModel.moveBookmarkToFolder(bookmarkId, folderId)
            },
            onCreateFolder = { name, parentId ->
                viewModel.createBookmarkFolder(name, parentId)
            },
            onRenameFolder = { folderId, newName ->
                viewModel.renameBookmarkFolder(folderId, newName)
            },
            onDeleteFolder = { folderId ->
                viewModel.deleteBookmarkFolder(folderId)
            },
            onDismiss = { viewModel.closeSheet() },
        )

        BrowserSheet.HISTORY -> HistoryBottomSheet(
            history = state.history,
            onOpenUrl = { url ->
                activeTab?.let { viewModel.navigateTab(it.id, url) }
            },
            onDeleteEntry = { id -> viewModel.deleteHistoryEntry(id) },
            onClearAllHistory = { viewModel.clearHistory() },
            onDismiss = { viewModel.closeSheet() },
        )

        BrowserSheet.DOWNLOADS -> DownloadsBottomSheet(
            downloads = state.downloads,
            onOpenDownload = { item -> viewModel.openDownloadedFile(item) },
            onRemoveRecord = { id -> viewModel.removeDownloadRecord(id) },
            onDismiss = { viewModel.closeSheet() },
        )

        BrowserSheet.SETTINGS -> SettingsBottomSheet(
            settings = state.settings,
            adFilterState = adFilterState,
            customBlockRules = customBlockRules,
            onSaveHomepage = { url -> viewModel.saveHomepage(url) },
            onSelectSearchEngine = { engine -> viewModel.setSearchEngine(engine) },
            onToggleGlobalAdBlock = { enabled -> viewModel.setGlobalAdBlockEnabled(enabled) },
            onToggleFilterList = { id, enabled -> viewModel.setFilterListEnabled(id, enabled) },
            onUpdateAllFilters = { viewModel.updateAllFilterLists() },
            onDownloadFilterList = { id -> viewModel.downloadFilterList(id) },
            onAddFilterUrl = { url -> viewModel.addFilterListByUrl(url) },
            onRemoveFilterList = { id -> viewModel.removeFilterList(id) },
            onRemoveCustomBlockRule = { ruleId -> viewModel.removeCustomBlockRule(ruleId) },
            onTogglePopupBlocker = { enabled -> viewModel.setPopupBlockerEnabled(enabled) },
            onToggleDarkTheme = { enabled -> viewModel.setDarkThemeEnabled(enabled) },
            onSelectMenuStyle = { style -> viewModel.setMenuStyle(style) },
            onToggleMenuAnimation = { enabled -> viewModel.setMenuAnimationEnabled(enabled) },
            onSelectMenuAnimationSpeed = { speed -> viewModel.setMenuAnimationSpeed(speed) },
            onToggleConfirmBeforeExitingGroup = { enabled ->
                viewModel.setConfirmBeforeExitingGroup(enabled)
            },
            onOpenCustomLayout = { viewModel.openSheet(BrowserSheet.CUSTOM_LAYOUT) },
            onOpenCustomDesign = { viewModel.openSheet(BrowserSheet.CUSTOM_DESIGN) },
            directoryHealth = directoryHealth,
            onChooseMangaLibraryFolder = { viewModel.requestSafFolderPicker() },
            onChooseConverterOutputFolder = { viewModel.requestConverterOutputFolderPicker() },
            onResetConverterOutputFolder = { viewModel.resetConverterOutputFolder() },
            onChooseExcluderMangaFolder = { viewModel.requestExcluderMangaFolderPicker() },
            onOpenInitialSetup = { viewModel.openInitialSetup() },
            onChooseWorkspaceFolder = { viewModel.requestWorkspaceFolderPicker() },
            onClearHistory = { viewModel.clearHistory() },
            onClearCache = { viewModel.clearCache() },
            onClearCookies = { viewModel.clearCookies() },
            onClearAllData = { viewModel.clearAllBrowsingData() },
            onDismiss = { viewModel.closeSheet() },
            onOpenProcessCenter = { viewModel.openProcessCenter() },
            onToggleProcessCenterEnabled = { viewModel.setProcessCenterEnabled(it) },
            onToggleProcessCenterIdleCapsule = { viewModel.setProcessCenterShowCapsuleWhenIdle(it) },
            onToggleProcessCenterGlassStyle = { viewModel.setProcessCenterGlassStyle(it) },
            onToggleProcessCenterCompactRows = { viewModel.setProcessCenterCompactRows(it) },
            onToggleProcessCenterAutoCollapse = { viewModel.setProcessCenterAutoCollapseOnComplete(it) },
            onToggleProcessCenterCompletedCount = { viewModel.setProcessCenterShowCompletedInCapsule(it) },
            onToggleProcessCenterAnimations = { viewModel.setProcessCenterAnimationsEnabled(it) },
            onSetProcessCenterRetentionDays = { viewModel.setProcessCenterLogRetentionDays(it) },
            onOpenEnhancementCenter = { viewModel.openEnhancementCenter() },
            blockingLogEntries = blockingLogEntries,
            onSelectProtectionMode = { viewModel.setAdBlockProtectionMode(it) },
            onSelectFilterUpdateFrequency = { viewModel.setFilterUpdateFrequency(it) },
            onToggleCosmeticFiltering = { viewModel.setAdBlockCosmeticFiltering(it) },
            onToggleTrackingProtection = { viewModel.setAdBlockTrackingProtection(it) },
            onToggleRedirectBlocking = { viewModel.setAdBlockRedirectBlocking(it) },
            onToggleExternalAppBlocking = { viewModel.setAdBlockExternalAppBlocking(it) },
            onClearBlockingLog = { viewModel.clearBlockingLog() },
            onToggleMediaAutoDetect = { viewModel.setMediaAutoDetectEnabled(it) },
            onToggleMediaBackgroundPlay = { viewModel.setMediaBackgroundPlaybackEnabled(it) },
            onToggleMediaMiniControls = { viewModel.setMediaMiniControlsEnabled(it) },
            onSelectThemeMode = { viewModel.setThemeMode(it) },
            onSelectThemeAccentPreset = { viewModel.setThemeAccentPreset(it) },
            onToggleReducedMotion = { viewModel.setReducedMotionEnabled(it) },
        )

        BrowserSheet.CUSTOM_LAYOUT -> CustomLayoutScreen(
            config = state.settings.customLayoutConfig,
            activeProfileId = state.settings.activeNavProfileId,
            profilesConfig = state.settings.navProfilesConfig,
            hapticsEnabled = state.settings.smartNavHapticsEnabled,
            showHoldProgressIndicator = state.settings.smartNavShowHoldIndicator,
            processWidgetDisplayMode = state.settings.processWidgetDisplayMode,
            onSelectProfile = { profileId -> viewModel.selectNavProfile(profileId) },
            onRestoreProfileDefault = { profileId -> viewModel.restoreNavProfileDefault(profileId) },
            onToggleHaptics = { enabled -> viewModel.setSmartNavHapticsEnabled(enabled) },
            onToggleHoldIndicator = { enabled -> viewModel.setSmartNavShowHoldIndicator(enabled) },
            onSelectProcessWidgetMode = { mode -> viewModel.setProcessWidgetDisplayMode(mode) },
            onUpdateConfig = { next -> viewModel.saveCustomLayoutConfig(next) },
            onResetDefault = { viewModel.resetCustomLayoutConfig() },
            onBack = { viewModel.openSheet(BrowserSheet.SETTINGS) },
        )

        BrowserSheet.CUSTOM_DESIGN -> CustomDesignScreen(
            initialConfig = state.settings.barDesignConfig,
            onSave = { next ->
                viewModel.saveBarDesignConfig(next)
                viewModel.openSheet(BrowserSheet.SETTINGS)
            },
            onCancel = { viewModel.openSheet(BrowserSheet.SETTINGS) },
        )

        BrowserSheet.PROCESS_CENTER -> com.example.ui.components.ProcessCenterScreen(
            processCenter = viewModel.processCenter,
            state = processCenterState,
            settings = state.settings,
            onClose = { viewModel.closeSheet() },
            onClearFinishedHistory = { viewModel.clearFinishedProcessHistory() },
        )

        BrowserSheet.EXTENSIONS -> com.example.extensions.ExtensionManagerScreen(
            manager = viewModel.extensionManager,
            onBack = { viewModel.closeSheet() },
            onOpenUrlInBrowser = { url ->
                viewModel.closeSheet()
                viewModel.openNewTab(url)
            },
            showGlobalDialogs = false,
        )
    }

    snackbarFolderPicker?.let { (bookmarkId, currentFolderId, bookmarkTitle) ->
        com.example.ui.components.BookmarkFolderPickerDialog(
            folders = state.bookmarkFolders,
            currentFolderId = currentFolderId,
            bookmarkTitle = bookmarkTitle,
            onSelectFolder = { targetFolderId ->
                viewModel.moveBookmarkToFolder(bookmarkId, targetFolderId)
            },
            onCreateFolder = { name, parentId ->
                viewModel.createBookmarkFolder(name, parentId)
            },
            onDismiss = { snackbarFolderPicker = null },
        )
    }

    BrowserMenuSheet(
        visible = state.activeSheet == BrowserSheet.MENU,
        menuStyle = state.settings.menuStyle,
        menuAnimationEnabled = state.settings.menuAnimationEnabled,
        menuAnimationSpeed = state.settings.menuAnimationSpeed,
        menuActionIds = customLayout.menuIds,
        currentUrl = activeUrl,
        isBookmarked = state.isCurrentPageBookmarked,
        isDesktopMode = activeTab?.isDesktopMode ?: false,
        isGlobalAdBlockEnabled = state.settings.globalAdBlockEnabled,
        isSiteAdBlockEnabled = state.isAdBlockEnabledForCurrentSite,
        blockedAdsCount = state.activeLiveState.blockedAdCount,
        blockedPopupsCount = state.activeLiveState.blockedPopupCount,
        mangaJobActive = mangaState.isJobActiveInBackground,
        onExecuteAction = executeBrowserAction,
        onAddCurrentBookmark = { viewModel.addBookmarkForCurrentPage() },
        onToggleGlobalAdBlock = { enabled -> viewModel.setGlobalAdBlockEnabled(enabled) },
        onToggleSiteAdBlock = { enabled -> viewModel.toggleSiteAdBlock(enabled) },
        onOpenShieldDetails = { viewModel.openSheet(BrowserSheet.SHIELD) },
        onDismiss = { viewModel.closeSheet() },
    )

    if (libraryState.isLibraryOpen) {
        MangaLibraryScreen(
            state = libraryState,
            isGridView = state.settings.libraryGridView,
            onToggleViewMode = { grid -> viewModel.setLibraryGridView(grid) },
            quickConverterState = quickConverterState,
            seriesEditState = seriesEditState,
            cbzReformatState = cbzReformatState,
            reFixState = reFixState,
            directoryDialogState = directoryDialogState,
            isBackEnabled = !readerState.isOpen &&
                !excluderViewerState.isOpen &&
                !duplicateScannerState.isOpen &&
                !enhancerState.isCenterOpen,
            onClose = { viewModel.libraryCoordinator.closeLibrary() },
            onSearchQueryChange = { q -> viewModel.libraryCoordinator.updateSearchQuery(q) },
            onToggleSeriesExpanded = { folderKey ->
                viewModel.libraryCoordinator.toggleSeriesExpanded(folderKey)
            },
            onUpdateListScrollPosition = { index, offset ->
                viewModel.libraryCoordinator.updateListScrollPosition(index, offset)
            },
            onUpdateGridScrollPosition = { index, offset ->
                viewModel.libraryCoordinator.updateGridScrollPosition(index, offset)
            },
            onSelectGridSeries = { folderKey ->
                viewModel.libraryCoordinator.selectGridSeries(folderKey)
            },
            onSelectDirectory = { entryId ->
                val selectedEntry = libraryState.directories.firstOrNull { it.id == entryId }
                if (selectedEntry?.defaultKind == com.example.manga.DefaultDirectoryKind.EXCLUDER_MANGA) {
                    viewModel.openExcluderViewer()
                } else {
                    viewModel.libraryCoordinator.selectDirectory(entryId)
                }
            },
            onAddDirectoryClick = { viewModel.requestAddLibraryDirectory() },
            onEditDirectoryClick = { entry -> viewModel.openEditDirectoryDialog(entry) },
            onRemoveDirectoryClick = { entry -> viewModel.requestRemoveDirectory(entry) },
            onUpdateAddDirectoryName = { name -> viewModel.updateAddDirectoryName(name) },
            onConfirmAddDirectory = { viewModel.confirmAddLibraryDirectory() },
            onUpdateEditDirectoryName = { name -> viewModel.updateEditDirectoryName(name) },
            onToggleEditDirectoryLocked = { locked -> viewModel.toggleEditDirectoryLocked(locked) },
            onPickEditDirectoryFolder = { entryId -> viewModel.requestPickFolderForEditDirectory(entryId) },
            onSaveEditedDirectory = { viewModel.saveEditedDirectory() },
            onConfirmRemoveDirectory = { entryId -> viewModel.confirmRemoveDirectory(entryId) },
            onDismissDirectoryDialog = { viewModel.dismissDirectoryDialog() },
            onChooseFolder = { viewModel.requestFolderForSelectedDirectory() },
            onRefresh = { viewModel.libraryCoordinator.refreshLibrary() },
            onImportZipClick = { viewModel.requestZipPicker() },
            onQuickConverterClick = { viewModel.openQuickConverter() },
            onCbzReformatClick = { viewModel.openCbzReformat() },
            onReFixClick = { viewModel.openReFix() },
            onExcluderViewerClick = { viewModel.openExcluderViewer() },
            onCompareAndDeleteClick = { viewModel.openCompareAndDelete() },
            onDuplicateScannerClick = {
                viewModel.duplicateScannerCoordinator.open(
                    initialTab = com.example.manga.DuplicateManagerTab.DUPLICATES_IN_PATH,
                )
            },
            onQuickMoveFailedClick = { viewModel.openQuickMoveFailed() },
            onToggleSelectionMode = { viewModel.libraryCoordinator.toggleSelectionMode() },
            onExitSelectionMode = { viewModel.libraryCoordinator.exitSelectionMode() },
            onToggleChapterSelection = { ch -> viewModel.libraryCoordinator.toggleChapterSelection(ch) },
            onToggleSelectAllCbz = { viewModel.libraryCoordinator.toggleSelectAllCbzChapters() },
            onMoveSelectedClick = { viewModel.openMoveSelectedCbz() },
            onCasSelectedClick = { viewModel.openCasSelectedCbz() },
            onEnhanceSelectedClick = { viewModel.openEnhanceSelectedCbz() },
            compareAndDeleteActiveInBackground = duplicateScannerState.isJobActiveInBackground ||
                compareAndDeleteState.isJobActiveInBackground,
            onReopenCompareAndDelete = {
                if (compareAndDeleteState.isJobActiveInBackground && !duplicateScannerState.isJobActiveInBackground) {
                    viewModel.duplicateScannerCoordinator.reopen()
                    viewModel.duplicateScannerCoordinator.selectTab(
                        com.example.manga.DuplicateManagerTab.COMPARE_WITH_LIBRARY,
                    )
                } else {
                    viewModel.duplicateScannerCoordinator.reopen()
                }
            },
            quickMoveFailedActiveInBackground = quickMoveFailedState.isJobActiveInBackground,
            onReopenQuickMoveFailed = { viewModel.quickMoveFailedCoordinator.reopen() },
            enhancerActiveInBackground = enhancerState.isEnhancing,
            enhancerStatusText = enhancerState.activeStageText,
            enhancerAwaitingApprovalCount = enhancerState.awaitingApprovalCount,
            onOpenEnhancementCenter = { viewModel.openEnhancementCenter() },
            onReopenSeriesEdit = { viewModel.seriesEditCoordinator.reopenSheet() },
            onEditSeries = { group -> viewModel.openEditSeries(group) },
            onOpenChapter = { chapter, seriesChapters ->
                viewModel.libraryCoordinator.openChapterToRead(chapter, seriesChapters)
            },
            onEditChapterInfo = { chapter ->
                viewModel.openEditCbzInfo(chapter)
            },
        )
    }

    // Compare & Delete is now consolidated inside DuplicateScannerDialog (Duplicate Manager).

    pendingExtensionPrompt?.let { prompt ->
        com.example.extensions.ExtensionPermissionPromptDialog(
            prompt = prompt,
            onApprove = { viewModel.extensionManager.resolvePermissionPrompt(true) },
            onDeny = { viewModel.extensionManager.resolvePermissionPrompt(false) },
        )
    }

    activeExtensionPopup?.let { popup ->
        com.example.extensions.ExtensionPopupDialog(
            popup = popup,
            onDismiss = { viewModel.extensionManager.closePopup() },
        )
    }

    BrowserOverlayDialogs(
        viewModel = viewModel,
        snackbarHostState = snackbarHostState,
    )
}
@Composable
private fun BrowserOverlayDialogs(
    viewModel: BrowserViewModel,
    snackbarHostState: SnackbarHostState,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val mangaState by viewModel.mangaState.collectAsStateWithLifecycle()
    val readerState by viewModel.readerState.collectAsStateWithLifecycle()
    val seriesPresets by viewModel.seriesPresets.collectAsStateWithLifecycle()
    val mangaTags by viewModel.mangaTags.collectAsStateWithLifecycle()
    val quickConverterState by viewModel.quickConverterState.collectAsStateWithLifecycle()
    val seriesEditState by viewModel.seriesEditState.collectAsStateWithLifecycle()
    val cbzReformatState by viewModel.cbzReformatState.collectAsStateWithLifecycle()
    val reFixState by viewModel.reFixState.collectAsStateWithLifecycle()
    val excluderViewerState by viewModel.excluderViewerState.collectAsStateWithLifecycle()
    val compareAndDeleteState by viewModel.compareAndDeleteState.collectAsStateWithLifecycle()
    val quickMoveFailedState by viewModel.quickMoveFailedState.collectAsStateWithLifecycle()
    val seriesMoveCasState by viewModel.seriesMoveCasState.collectAsStateWithLifecycle()
    val enhancerState by viewModel.enhancerState.collectAsStateWithLifecycle()
    val mediaState by viewModel.mediaState.collectAsStateWithLifecycle()
    val duplicateScannerState by viewModel.duplicateScannerState.collectAsStateWithLifecycle()
    val longPressTarget by viewModel.longPressTarget.collectAsStateWithLifecycle()
    val directoryDialogState by viewModel.directoryDialogState.collectAsStateWithLifecycle()
    val directoryHealth by viewModel.directoryHealth.collectAsStateWithLifecycle()
    val showInitialSetup by viewModel.showInitialSetup.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val copiedLinkMsg = androidx.compose.ui.res.stringResource(R.string.long_press_copied_msg)

    QuickMoveFailedDialog(
        state = quickMoveFailedState,
        onConfirmMove = { viewModel.quickMoveFailedCoordinator.confirmMoveFailedFiles() },
        onDismiss = { viewModel.quickMoveFailedCoordinator.close() },
        onCancelActive = {
            if (quickMoveFailedState.isMoving) {
                viewModel.quickMoveFailedCoordinator.cancelActiveMove()
            } else {
                viewModel.quickMoveFailedCoordinator.cancelActiveScan()
            }
        },
    )

    if (enhancerState.isCenterOpen) {
        com.example.ui.components.EnhancementCenterScreen(
            state = enhancerState,
            onClose = { viewModel.mangaEnhancementManager.closeCenter() },
            onRefreshCapabilities = { viewModel.mangaEnhancementManager.refreshCapabilities() },
            onSelectPreset = { preset -> viewModel.mangaEnhancementManager.selectPreset(preset) },
            onSelectEngine = { engine -> viewModel.mangaEnhancementManager.selectEngine(engine) },
            onSelectModel = { modelId -> viewModel.mangaEnhancementManager.selectModel(modelId) },
            onUpdateConfig = { transform -> viewModel.mangaEnhancementManager.updateConfig(transform) },
            onDownloadModel = { modelId -> viewModel.mangaEnhancementManager.downloadModel(modelId) },
            onPauseModelDownload = { modelId -> viewModel.mangaEnhancementManager.pauseModelDownload(modelId) },
            onCancelModelDownload = { modelId -> viewModel.mangaEnhancementManager.cancelModelDownload(modelId) },
            onDeleteModel = { modelId -> viewModel.mangaEnhancementManager.deleteModel(modelId) },
            onStartEnhancement = { viewModel.mangaEnhancementManager.enqueueSelectedChapters() },
            onCancelCandidateJob = { id -> viewModel.mangaEnhancementManager.cancelJobForCandidate(id) },
            onOpenPreview = { cand -> viewModel.mangaEnhancementManager.openPreview(cand) },
            onDismissPreview = { viewModel.mangaEnhancementManager.dismissPreview() },
            onApproveReplace = { cand -> viewModel.mangaEnhancementManager.approveReplaceOriginal(cand) },
            onKeepOriginal = { cand -> viewModel.mangaEnhancementManager.keepOriginal(cand) },
            onDismissCandidate = { id -> viewModel.mangaEnhancementManager.dismissCandidate(id) },
            onOpenProcessCenter = {
                viewModel.mangaEnhancementManager.closeCenter()
                viewModel.openProcessCenter()
            },
            onDismissStatusMessage = { viewModel.mangaEnhancementManager.clearStatusMessage() },
        )
    }

    SeriesMoveCasDialogs(
        state = seriesMoveCasState,
        onConfirmMoveFolder = { folder ->
            viewModel.seriesMoveCasCoordinator.confirmMoveToExistingFolder(folder)
        },
        onSelectCasRoot = { uri -> viewModel.seriesMoveCasCoordinator.selectCasRoot(uri) },
        onUpdateCasSeriesName = { name -> viewModel.seriesMoveCasCoordinator.updateCasSeriesName(name) },
        onConfirmCas = { allowMerge -> viewModel.seriesMoveCasCoordinator.confirmCreateAsSeries(allowMerge) },
        onResolveConflict = { action, applyAll ->
            viewModel.seriesMoveCasCoordinator.resolveConflict(action, applyAll)
        },
        onDismiss = { viewModel.seriesMoveCasCoordinator.dismissDialogs() },
        onDismissSummary = { viewModel.seriesMoveCasCoordinator.dismissSummary() },
        onOpenSafFolderPicker = { viewModel.requestAddLibraryDirectory() },
        onConfirmCasWithDuplicates = {
            viewModel.seriesMoveCasCoordinator.confirmCreateAsSeries(
                allowMergeExisting = false,
                allowProceedWithDuplicates = true,
            )
        },
        onDismissCasDuplicateWarning = {
            viewModel.seriesMoveCasCoordinator.dismissCasDuplicateWarning()
        },
        onDismissPostCasPrompt = {
            viewModel.seriesMoveCasCoordinator.dismissPostCasPrompt()
        },
        onOpenDuplicateScanner = {
            viewModel.duplicateScannerCoordinator.open()
        },
        onDeleteSourceAfterCasChange = { enabled ->
            viewModel.seriesMoveCasCoordinator.setDeleteSourceAfterCas(enabled)
        },
    )

    if (duplicateScannerState.isOpen) {
        com.example.ui.components.DuplicateScannerDialog(
            state = duplicateScannerState,
            compareState = compareAndDeleteState,
            onDismiss = { viewModel.duplicateScannerCoordinator.dismiss() },
            onRescan = { viewModel.duplicateScannerCoordinator.openAndScan(forceRescan = true) },
            onCancelScan = { viewModel.duplicateScannerCoordinator.cancelActiveScan() },
            onSelectTab = { tab -> viewModel.duplicateScannerCoordinator.selectTab(tab) },
            onSelectCategoryFilter = { category ->
                viewModel.duplicateScannerCoordinator.setCategoryFilter(category)
            },
            onAutoSelect = { viewModel.duplicateScannerCoordinator.runAutoSelect() },
            onClearSelection = { viewModel.duplicateScannerCoordinator.clearSelection() },
            onKeepItem = { id, group ->
                viewModel.duplicateScannerCoordinator.keepOnlyInGroup(id, group)
            },
            onToggleDeleteSelection = { id, group ->
                viewModel.duplicateScannerCoordinator.toggleDeleteSelection(id, group)
            },
            onOpenPreview = { group -> viewModel.duplicateScannerCoordinator.openPreview(group) },
            onDismissPreview = { viewModel.duplicateScannerCoordinator.dismissPreview() },
            onConfirmDeleteSelected = {
                viewModel.duplicateScannerCoordinator.deleteSelectedDuplicates()
            },
            onDismissDeleteSummary = {
                viewModel.duplicateScannerCoordinator.clearDeleteSummary()
            },
            onCompareStartOrRescan = { viewModel.compareAndDeleteCoordinator.openAndStartScan(forceRescan = true) },
            onCompareSelectFilter = { filter -> viewModel.compareAndDeleteCoordinator.selectFilter(filter) },
            onCompareToggleSelect = { item -> viewModel.compareAndDeleteCoordinator.toggleSelectItem(item) },
            onCompareToggleSelectAllExact = { viewModel.compareAndDeleteCoordinator.toggleSelectAllExact() },
            onComparePreviewItem = { item -> viewModel.compareAndDeleteCoordinator.openPreview(item) },
            onCompareDismissPreview = { viewModel.compareAndDeleteCoordinator.dismissPreview() },
            onCompareRequestDelete = { viewModel.compareAndDeleteCoordinator.requestDeleteSelected() },
            onCompareConfirmDelete = { viewModel.compareAndDeleteCoordinator.confirmDeleteSelectedVerifiedSources() },
            onCompareDismissDeleteConfirm = { viewModel.compareAndDeleteCoordinator.dismissDeleteConfirm() },
            onCompareDismissDeleteSummary = { viewModel.compareAndDeleteCoordinator.dismissDeleteSummary() },
            onCompareCancelActive = {
                if (compareAndDeleteState.isDeleting) {
                    viewModel.compareAndDeleteCoordinator.cancelActiveDelete()
                } else {
                    viewModel.compareAndDeleteCoordinator.cancelActiveScan()
                }
            },
        )
    }

    if (mediaState.isExpandedSheetOpen) {
        com.example.ui.components.BrowserMediaPlayerSheet(
            state = mediaState,
            onDismiss = { viewModel.mediaController.closeExpandedSheet() },
            onTogglePlayPause = { viewModel.mediaController.togglePlayPause() },
            onSeekTo = { pos -> viewModel.mediaController.seekTo(pos) },
            onSkipPrevious = { viewModel.mediaController.skipPrevious() },
            onSkipNext = { viewModel.mediaController.skipNext() },
            onSetSpeed = { speed -> viewModel.mediaController.setSpeed(speed) },
            onStop = { viewModel.mediaController.stop() },
            onOpenSourceTab = { tabId ->
                viewModel.mediaController.closeExpandedSheet()
                viewModel.switchTab(tabId)
            },
            onPlayQueueItem = { idx -> viewModel.mediaController.playQueueItemAt(idx) },
        )
    }

    if (excluderViewerState.isOpen) {
        ExcluderMangaViewerScreen(
            state = excluderViewerState,
            isBackEnabled = !readerState.isOpen && !reFixState.isSheetOpen,
            onCloseOrBack = { viewModel.excluderViewerCoordinator.navigateBackOrClose() },
            onRefresh = { viewModel.excluderViewerCoordinator.refreshCurrentFolder() },
            onNavigateBreadcrumb = { idx ->
                viewModel.excluderViewerCoordinator.navigateToBreadcrumb(idx)
            },
            onOpenSubfolder = { item ->
                viewModel.excluderViewerCoordinator.openSubfolder(item)
            },
            onSelectFilter = { filter ->
                viewModel.excluderViewerCoordinator.setFilter(filter)
            },
            onShowDetails = { item ->
                viewModel.excluderViewerCoordinator.showItemDetails(item)
            },
            onDismissDetails = { viewModel.excluderViewerCoordinator.dismissItemDetails() },
            onPreviewImage = { item ->
                viewModel.excluderViewerCoordinator.previewImageFile(item)
            },
            onDismissImagePreview = {
                viewModel.excluderViewerCoordinator.dismissImagePreview()
            },
            onOpenReadableFile = { item ->
                viewModel.excluderViewerCoordinator.buildChapterItemForReader(item)?.let { ch ->
                    viewModel.libraryCoordinator.openChapterToRead(ch, listOf(ch))
                }
            },
            onRunReFix = { viewModel.openReFix() },
            onRequestDelete = { item ->
                viewModel.excluderViewerCoordinator.requestDeleteItem(item)
            },
            onConfirmDelete = {
                viewModel.excluderViewerCoordinator.confirmDeletePendingItem()
            },
            onDismissDelete = { viewModel.excluderViewerCoordinator.dismissDeleteConfirm() },
        )
    }

    if (readerState.isOpen) {
        MangaReaderScreen(
            state = readerState,
            onClose = { viewModel.libraryCoordinator.closeReader() },
            onPageChanged = { pageIdx -> viewModel.libraryCoordinator.onPageChanged(pageIdx) },
            onSetReaderMode = { mode -> viewModel.libraryCoordinator.setReaderMode(mode) },
            onToggleRightToLeft = { viewModel.libraryCoordinator.toggleRightToLeft() },
            onToggleFullscreen = { fs -> viewModel.libraryCoordinator.setFullscreen(fs) },
            onOpenNextChapter = { viewModel.libraryCoordinator.openNextChapter() },
            onEditChapterInfo = { chapter -> viewModel.openEditCbzInfo(chapter) },
        )
    }

    if (mangaState.isSheetOpen) {
        MangaCaptureDialog(
            state = mangaState,
            seriesPresets = seriesPresets,
            suggestedTags = mangaTags,
            libraryUriString = state.settings.mangaLibraryUri,
            onDismiss = { viewModel.mangaCoordinator.closeOrMinimizeSheet() },
            onQuickScan = { viewModel.refreshQuickMangaScan() },
            onWholePageScan = { viewModel.startWholePageMangaScan() },
            onStopWholePageScan = { viewModel.stopWholePageMangaScan() },
            onToggleTypeFilter = { viewModel.mangaCoordinator.toggleTypeFilter(it) },
            onToggleOnlyNoExtension = { viewModel.mangaCoordinator.toggleOnlyNoExtension() },
            onToggleShowNarrow = { viewModel.mangaCoordinator.toggleShowNarrowImages() },
            onToggleItemSelected = { viewModel.mangaCoordinator.toggleItemSelected(it) },
            onSelectAllVisible = { viewModel.mangaCoordinator.setVisibleSelection(it) },
            onMoveItem = { fromId, toId -> viewModel.mangaCoordinator.moveGridItem(fromId, toId) },
            onRemoveDuplicates = { viewModel.mangaCoordinator.removeDuplicatesBySha256() },
            onProceedToForm = { viewModel.mangaCoordinator.proceedToForm() },
            onBackToScanGrid = { viewModel.mangaCoordinator.backToScanGrid() },
            onUpdateForm = { transform -> viewModel.mangaCoordinator.updateForm(transform) },
            onApplySeriesPreset = { preset -> viewModel.mangaCoordinator.applySeriesPreset(preset) },
            onToggleSuggestedTag = { tag -> viewModel.mangaCoordinator.toggleSuggestedTag(tag) },
            onChooseLibraryFolder = { viewModel.requestSafFolderPicker() },
            onStartDownloadAndSave = { viewModel.mangaCoordinator.startDownloadAndBuildCbz() },
            onRetryFailed = { viewModel.mangaCoordinator.retryFailedTasks() },
            onRetrySingle = { id -> viewModel.mangaCoordinator.retrySingleTask(id) },
            onResolveConflict = { res -> viewModel.mangaCoordinator.resolveConflict(res) },
            onBackToForm = { viewModel.mangaCoordinator.backToFormFromProgress() },
            onFinishAndClose = { viewModel.mangaCoordinator.finishAndResetJob() },
        )
    }

    if (quickConverterState.isSheetOpen) {
        QuickConverterDialog(
            state = quickConverterState,
            onDismiss = { viewModel.quickConverterCoordinator.closeOrMinimizeSheet() },
            onAddSourceFolder = { viewModel.requestAddLibraryDirectory() },
            onEditSourceFolder = { entry -> viewModel.openEditDirectoryDialog(entry) },
            onRemoveSourceFolder = { entry -> viewModel.requestRemoveDirectory(entry) },
            onToggleSourceFolderSelect = { id ->
                viewModel.quickConverterCoordinator.toggleSourceFolderSelection(id)
            },
            onAddFolderToQueue = { id ->
                viewModel.quickConverterCoordinator.addFolderToQueue(id)
            },
            onAddSelectedFoldersToQueue = {
                viewModel.quickConverterCoordinator.addSelectedFoldersToQueue()
            },
            onRemoveFolderFromQueue = { id ->
                viewModel.quickConverterCoordinator.removeFolderFromQueue(id)
            },
            onMoveQueuedFolder = { id, delta ->
                viewModel.quickConverterCoordinator.moveQueuedFolder(id, delta)
            },
            onScanQueue = { viewModel.quickConverterCoordinator.startScanningQueue() },
            onCancelScan = { viewModel.quickConverterCoordinator.cancelScan() },
            onBackToQueue = { viewModel.quickConverterCoordinator.backToQueueSetup() },
            onToggleItem = { id -> viewModel.quickConverterCoordinator.toggleItemSelected(id) },
            onSelectAll = { all -> viewModel.quickConverterCoordinator.setAllSelected(all) },
            onToggleDeleteAfterConverted = { checked ->
                viewModel.quickConverterCoordinator.setDeleteAfterConvertedChecked(checked)
            },
            onRequestApproveDelete = {
                viewModel.quickConverterCoordinator.requestApproveDeleteAfterConverted()
            },
            onAdvanceDeleteConfirm = {
                viewModel.quickConverterCoordinator.advanceDeleteConfirmation()
            },
            onCancelDeleteConfirm = {
                viewModel.quickConverterCoordinator.cancelDeleteConfirmation()
            },
            onStartConvert = { viewModel.quickConverterCoordinator.startConversion() },
            onCancelConvert = { viewModel.quickConverterCoordinator.cancelConversion() },
        )
    }

    if (seriesEditState.isSheetOpen) {
        SeriesEditDialog(
            state = seriesEditState,
            suggestedTags = mangaTags,
            onDismiss = { viewModel.seriesEditCoordinator.closeOrMinimizeSheet() },
            onUpdateField = { field, value ->
                viewModel.seriesEditCoordinator.updateTextField(field, value)
            },
            onResetField = { field ->
                viewModel.seriesEditCoordinator.resetField(field)
            },
            onToggleSuggestedTag = { tag ->
                viewModel.seriesEditCoordinator.toggleSuggestedTag(tag)
            },
            onSelectRtl = { rtl ->
                viewModel.seriesEditCoordinator.setRtlSelection(rtl)
            },
            onRequestApply = { viewModel.seriesEditCoordinator.requestConfirmApply() },
            onConfirmApply = { viewModel.seriesEditCoordinator.confirmAndApply() },
            onDismissConfirm = { viewModel.seriesEditCoordinator.dismissConfirmDialog() },
        )
    }

    if (cbzReformatState.isSheetOpen) {
        CbzReformatDialog(
            state = cbzReformatState,
            onDismiss = { viewModel.cbzReformatCoordinator.closeOrMinimizeSheet() },
            onToggleItem = { id -> viewModel.cbzReformatCoordinator.toggleItemSelected(id) },
            onSelectAll = { all -> viewModel.cbzReformatCoordinator.setAllSelected(all) },
            onChangeFolder = { viewModel.requestCbzReformatOutputFolderPicker() },
            onRequestSecondConfirm = { viewModel.cbzReformatCoordinator.requestSecondConfirmation() },
            onConfirmStart = { viewModel.cbzReformatCoordinator.confirmAndStartReformat() },
            onDismissSecondConfirm = { viewModel.cbzReformatCoordinator.dismissSecondConfirmation() },
            onStopAfterCurrent = { viewModel.cbzReformatCoordinator.requestStopAfterCurrentFile() },
        )
    }

    if (reFixState.isSheetOpen) {
        ReFixDialog(
            state = reFixState,
            onDismiss = { viewModel.reFixCoordinator.closeOrMinimizeSheet() },
            onToggleDeleteSucceededSources = { checked ->
                viewModel.reFixCoordinator.setDeleteSucceededSourcesChecked(checked)
            },
            onStartReFix = { viewModel.reFixCoordinator.startBatchReFix() },
            onCancelProcessing = { viewModel.reFixCoordinator.cancelProcessing() },
            onDeleteSucceededNow = { viewModel.reFixCoordinator.deleteSucceededSourceFoldersNow() },
            onArchiveSizeLimitSelected = { limits -> viewModel.reFixCoordinator.updateScanLimits(limits) },
        )
    }

    longPressTarget?.let { target ->
        WebLongPressSheet(
            target = target,
            onDismiss = { viewModel.dismissLongPressMenu() },
            onOpenInNewTab = { url -> viewModel.openUrlInForegroundNewTab(url) },
            onOpenInBackgroundTab = { url -> viewModel.openUrlInBackgroundNewTab(url) },
            onCopyUrl = { url ->
                val cm = context.getSystemService(ClipboardManager::class.java)
                cm?.setPrimaryClip(ClipData.newPlainText("url", url))
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(
                        message = copiedLinkMsg,
                        duration = SnackbarDuration.Short,
                    )
                }
            },
            onShareUrl = { url ->
                try {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, url)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, null))
                } catch (_: Exception) {
                }
            },
            onBookmarkUrl = { url, title -> viewModel.bookmarkLongPressedLink(url, title) },
            onDownloadImage = { imgUrl, pageUrl ->
                viewModel.downloadLongPressedImage(imgUrl, pageUrl)
            },
            onCaptureManga = { viewModel.openMangaCaptureFromLongPress() },
            onBlockImage = { imgUrl, pageUrl, blockHost ->
                viewModel.blockLongPressedImage(imgUrl, pageUrl, blockHost)
            },
        )
    }

    LibraryDirectoryDialogs(
        directoryDialogState = directoryDialogState,
        onUpdateAddDirectoryName = { name -> viewModel.updateAddDirectoryName(name) },
        onConfirmAddDirectory = { viewModel.confirmAddLibraryDirectory() },
        onUpdateEditDirectoryName = { name -> viewModel.updateEditDirectoryName(name) },
        onToggleEditDirectoryLocked = { locked -> viewModel.toggleEditDirectoryLocked(locked) },
        onPickEditDirectoryFolder = { entryId -> viewModel.requestPickFolderForEditDirectory(entryId) },
        onSaveEditedDirectory = { viewModel.saveEditedDirectory() },
        onConfirmRemoveDirectory = { entryId -> viewModel.confirmRemoveDirectory(entryId) },
        onDismissDirectoryDialog = { viewModel.dismissDirectoryDialog() },
    )

    if (showInitialSetup) {
        InitialSetupScreen(
            health = directoryHealth,
            canDismissBack = state.settings.initialSetupCompleted && directoryHealth.coreLibraryReady,
            onChooseRootFolder = { viewModel.requestInitialRootFolderPicker() },
            onChooseMangaFolder = { viewModel.requestSafFolderPicker() },
            onChooseConverterPath = { viewModel.requestConverterOutputFolderPicker() },
            onChooseExcluderManga = { viewModel.requestExcluderMangaFolderPicker() },
            onNotificationPermissionResult = { viewModel.refreshDirectoryHealth() },
            onContinueAllReady = { viewModel.completeInitialSetup() },
            onContinueLimited = { viewModel.dismissInitialSetupAllowLimited() },
        )
    }

    // Keep transient feedback above all full-screen sheets and dialogs.
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 64.dp),
        )
    }
}
