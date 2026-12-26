// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.ui.home

import com.sbro.emucorea.tv.LocalTvFilePicker
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.withFrameNanos
import androidx.core.content.pm.ShortcutManagerCompat
import com.sbro.emucorea.tv.tvBackToTop
import androidx.compose.animation.AnimatedContent
import com.sbro.emucorea.core.GamepadManager
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import com.sbro.emucorea.ui.common.FadingLazyRow
import com.sbro.emucorea.ui.common.cardOutline
import com.sbro.emucorea.ui.common.focusFrame
import com.sbro.emucorea.ui.common.focusSilhouette
import com.sbro.emucorea.ui.theme.style.DropdownMenuItem
import com.sbro.emucorea.ui.theme.style.HeaderSurface
import com.sbro.emucorea.ui.theme.LiveThemeBackground
import com.sbro.emucorea.ui.theme.LocalThemeExtras
import com.sbro.emucorea.ui.xmb.XmbScreen
import android.annotation.SuppressLint
import android.app.Activity
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.ViewModule
import com.sbro.emucorea.ui.common.AppAlertDialog as AlertDialog
import com.sbro.emucorea.ui.theme.style.Button
import androidx.compose.material3.CircularProgressIndicator
import com.sbro.emucorea.ui.theme.style.DropdownMenu
import com.sbro.emucorea.ui.theme.style.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.sbro.emucorea.ui.theme.style.IconButton
import com.sbro.emucorea.ui.theme.style.Surface
import androidx.compose.material3.Text
import com.sbro.emucorea.ui.theme.style.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import com.sbro.emucorea.ui.common.isGenerated3dCover
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sbro.emucorea.R
import com.sbro.emucorea.core.LocalTvUiEnvironment
import com.sbro.emucorea.core.TvUiMetrics
import com.sbro.emucorea.core.availableProSupportOffers
import com.sbro.emucorea.data.CustomGameCoverRepository
import com.sbro.emucorea.data.ps1.isPs1Game
import com.sbro.emucorea.data.GameItem
import com.sbro.emucorea.data.HomeBackgroundRepository
import com.sbro.emucorea.data.HomeBackgroundType
import com.sbro.emucorea.ui.common.GameCoverArt
import com.sbro.emucorea.ui.common.GameCoverAspectRatio
import com.sbro.emucorea.ui.common.EmuCoreALoadingAnimation
import com.sbro.emucorea.ui.common.ProPromoCard
import com.sbro.emucorea.ui.common.ProPromoVariant
import com.sbro.emucorea.ui.common.ProSupportOptionsDialog
import com.sbro.emucorea.ui.common.TvStoragePickerHost
import com.sbro.emucorea.ui.common.TvStorageRequest
import com.sbro.emucorea.ui.common.navigationBarsHorizontalPaddingValues
import com.sbro.emucorea.ui.common.rememberDebouncedClick
import com.sbro.emucorea.ui.common.skipGamepadTextFieldFocus
import com.sbro.emucorea.ui.common.appScreenTopPadding
import com.sbro.emucorea.ui.common.safeLaunch
import com.sbro.emucorea.ui.common.showNoDocumentPickerMessage
import com.sbro.emucorea.ui.customization.HomeBackgroundMedia
import com.sbro.emucorea.ui.theme.ScreenHorizontalPadding
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.foundation.lazy.itemsIndexed as rowItemsIndexed
import com.sbro.emucorea.ui.theme.neon.LocalNeonTheme
import com.sbro.emucorea.ui.theme.neon.neonButtonShape
import com.sbro.emucorea.ui.theme.neon.neonShape
import com.sbro.emucorea.ui.common.FadingLazyVerticalGrid
import com.sbro.emucorea.ui.common.fadingVerticalScroll

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("ConfigurationScreenWidthHeight", "FrequentlyChangingValue")
@Composable
fun HomeScreen(
    onGameClick: (GameItem) -> Unit,
    onContinueGame: (GameItem) -> Unit,
    onLoadSaveClick: (GameItem) -> Unit,
    onManageGameClick: (GameItem) -> Unit,
    onCreateShortcutClick: (GameItem) -> Unit,
    onOpenPlayTimeClick: ((GameItem) -> Unit)? = null,
    onLaunchFromXmb: (gamePath: String, saveSlot: Int?) -> Unit,
    onMenuClick: (() -> Unit)? = null,
    onShelfModeChanged: (Boolean) -> Unit = {},
    onOpenProSettings: () -> Unit = {},
    viewModel: HomeViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    // Games sent to the TV from its menu show up without asking for a refresh.
    val filesManaged = LocalTvFilePicker.current?.managed ?: 0
    var filesShown by rememberSaveable { mutableIntStateOf(filesManaged) }
    LaunchedEffect(filesManaged) {
        if (filesShown != filesManaged) viewModel.refreshGames()
        filesShown = filesManaged
    }
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val windowSize = LocalWindowInfo.current.containerSize
    val windowMetrics = resolveHomeWindowMetrics(
        configurationWidthDp = configuration.screenWidthDp,
        configurationHeightDp = configuration.screenHeightDp,
        measuredWidthDp = with(density) { windowSize.width.toDp().value.roundToInt() },
        measuredHeightDp = with(density) { windowSize.height.toDp().value.roundToInt() }
    )
    val context = LocalContext.current
    var showWelcomeSupportOptions by remember { mutableStateOf(false) }
    val supportOffers = if (uiState.isProUnlocked && !uiState.isProPurchaseStatusVerified) {
        emptyList()
    } else {
        availableProSupportOffers(
            offers = uiState.proProducts,
            ownedProductIds = uiState.ownedProProductIds
        )
    }
    LaunchedEffect(showWelcomeSupportOptions, supportOffers) {
        if (showWelcomeSupportOptions && supportOffers.isEmpty()) {
            showWelcomeSupportOptions = false
        }
    }
    val tvUiEnabled = LocalTvUiEnvironment.current.enabled
    val lifecycleOwner = LocalLifecycleOwner.current
    val customCoverRepository = remember(context) { CustomGameCoverRepository(context) }
    val homeBackgroundRepository = remember(context) { HomeBackgroundRepository(context) }
    // Real size of the library area; window/configuration values can be transiently stale during rotation.
    var libraryAreaSizePx by remember { mutableStateOf(IntSize.Zero) }
    val libraryAreaWidthDp = with(density) { libraryAreaSizePx.width.toDp().value.roundToInt() }
    val libraryAreaHeightDp = with(density) { libraryAreaSizePx.height.toDp().value.roundToInt() }
    val hasMeasuredLibraryArea = libraryAreaWidthDp > 0 && libraryAreaHeightDp > 0
    val isLandscape = if (hasMeasuredLibraryArea) {
        libraryAreaWidthDp > libraryAreaHeightDp
    } else {
        windowMetrics.widthDp > windowMetrics.heightDp
    }
    val isTabletClass = configuration.smallestScreenWidthDp >= 600
    val isWide = isTabletClass && windowMetrics.widthDp >= 900
    val isShelfView = uiState.libraryViewMode == HomeLibraryViewMode.SHELF
    val topInset = if (isShelfView) 0.dp else appScreenTopPadding()
    val bottomInset = if (isShelfView) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val horizontalSystemBarPadding = if (isShelfView) PaddingValues(0.dp) else navigationBarsHorizontalPaddingValues()
    val horizontalInset = ScreenHorizontalPadding
    val sectionTopSpacing = 2.dp
    val sectionInnerSpacing = 4.dp
    val baseCellSize = if (isLandscape) 94.dp else 102.dp
    val minCellSize = baseCellSize * uiState.homeGridScale
    val tvReservedContentWidthDp = if (tvUiEnabled) {
        TvUiMetrics.contentReservedWidthDp(windowMetrics.widthDp)
    } else {
        null
    }
    val columnsCount = if (hasMeasuredLibraryArea) {
        // The measured area already excludes any reserved side panel, so add it back for the shared formula.
        val reservedWidthDp = tvReservedContentWidthDp ?: if (isWide) 332 else 0
        calculateHomeGridColumnCount(
            screenWidthDp = libraryAreaWidthDp + reservedWidthDp,
            screenHeightDp = libraryAreaHeightDp,
            smallestScreenWidthDp = configuration.smallestScreenWidthDp,
            gridScale = uiState.homeGridScale,
            contentReservedWidthDp = reservedWidthDp
        )
    } else {
        calculateHomeGridColumnCount(
            screenWidthDp = windowMetrics.widthDp,
            screenHeightDp = windowMetrics.heightDp,
            smallestScreenWidthDp = configuration.smallestScreenWidthDp,
            gridScale = uiState.homeGridScale,
            contentReservedWidthDp = tvReservedContentWidthDp
        )
    }
    val isListView = uiState.libraryViewMode == HomeLibraryViewMode.LIST
    val standardViewMode = if (isShelfView) uiState.lastStandardLibraryViewMode else uiState.libraryViewMode
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val showScrollToTop by remember(gridState) {
        derivedStateOf { gridState.firstVisibleItemIndex > 2 || gridState.firstVisibleItemScrollOffset > 900 }
    }
    val libraryFocusRegistry = remember { HomeLibraryFocusRegistry() }
    val shouldRequestGamepadFocus = tvUiEnabled || remember { GamepadManager.isGamepadConnected() }

    fun applyShelfSystemBarsHidden() {
        val activity = context as? Activity ?: return
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    fun applyStandardSystemBars() {
        val activity = context as? Activity ?: return
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.statusBars())
        controller.show(WindowInsetsCompat.Type.navigationBars())
        controller.hide(WindowInsetsCompat.Type.statusBars())
        window.decorView.post {
            WindowCompat.getInsetsController(window, window.decorView)
                .hide(WindowInsetsCompat.Type.statusBars())
        }
    }

    DisposableEffect(context, isShelfView) {
        if (isShelfView) {
            applyShelfSystemBarsHidden()
        } else {
            applyStandardSystemBars()
        }

        onDispose {
        }
    }
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.rescanEmptyLibrary()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(lifecycleOwner, isShelfView) {
        if (!isShelfView) return@DisposableEffect onDispose {}

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START || event == Lifecycle.Event.ON_RESUME) {
                applyShelfSystemBarsHidden()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    LaunchedEffect(isShelfView, context) {
        if (isShelfView) {
            applyShelfSystemBarsHidden()
        } else {
            applyStandardSystemBars()
        }
        delay(150.milliseconds)
        if (isShelfView) {
            applyShelfSystemBarsHidden()
        } else {
            applyStandardSystemBars()
        }
    }
    LaunchedEffect(isShelfView) {
        onShelfModeChanged(isShelfView)
    }
    val proPurchaseMessage = uiState.proPurchaseMessageResId?.let { stringResource(it) }
    LaunchedEffect(proPurchaseMessage) {
        val message = proPurchaseMessage ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        viewModel.clearProPurchaseMessage()
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        uri?.let { viewModel.onFolderSelected(it) }
    }
    var tvStorageRequest by remember { mutableStateOf<TvStorageRequest?>(null) }
    TvStoragePickerHost(
        request = tvStorageRequest,
        onDismiss = { tvStorageRequest = null },
        onGameFolderSelected = viewModel::onFolderSelected
    )
    var pendingCustomCoverGame by remember { mutableStateOf<GameItem?>(null) }
    var gameAwaitingPickerLaunch by remember { mutableStateOf<GameItem?>(null) }
    val customCoverAppliedMessage = stringResource(R.string.home_game_menu_custom_cover_applied)
    val customCoverFailedMessage = stringResource(R.string.home_game_menu_custom_cover_failed)
    val defaultCoverRestoredMessage = stringResource(R.string.home_game_menu_restore_cover_success)
    val defaultCoverFailedMessage = stringResource(R.string.home_game_menu_restore_cover_failed)
    val restoreCustomCover: (GameItem) -> Unit = { game ->
        scope.launch {
            val success = viewModel.resetCustomCover(game)
            Toast.makeText(context, if (success) defaultCoverRestoredMessage else defaultCoverFailedMessage,
                Toast.LENGTH_SHORT).show()
        }
    }
    val customCoverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val targetGame = pendingCustomCoverGame
        pendingCustomCoverGame = null
        if (uri != null && targetGame != null) {
            scope.launch {
                val success = viewModel.setCustomCover(targetGame, uri)
                Toast.makeText(
                    context,
                    if (success) customCoverAppliedMessage else customCoverFailedMessage,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
    LaunchedEffect(gameAwaitingPickerLaunch) {
        val game = gameAwaitingPickerLaunch ?: return@LaunchedEffect
        pendingCustomCoverGame = game
        gameAwaitingPickerLaunch = null
        customCoverPicker.launch("image/*")
    }

    HomeLibraryFocusOnEntryAndResume(
        registry = libraryFocusRegistry,
        gridState = gridState,
        enabled = shouldRequestGamepadFocus && !isShelfView && !uiState.isLoading &&
            (uiState.games.isNotEmpty() || uiState.dlcGames.isNotEmpty()),
        loading = uiState.isLoading,
        entryKey = standardViewMode
    )

    val coverPrefetchWindow = remember(
        uiState.games, uiState.dlcGames, columnsCount, isListView, uiState.isCoverArtDisabled,
        customCoverRepository
    ) {
        val rowSize = if (isListView) 1 else columnsCount.coerceAtLeast(1)
        val sections = listOf("games" to uiState.games, "dlc" to uiState.dlcGames)
        HomeCoverPrefetchWindow(sections.flatMap { (prefix, games) ->
            games.chunked(rowSize).map { row ->
                HomeCoverPrefetchRow("${prefix}_${row.first().path}", row.map { game ->
                    game.coverArtPath.takeUnless {
                        uiState.isCoverArtDisabled && !customCoverRepository.isCustomCoverPath(it)
                    }
                })
            }
        })
    }
    HomeCoverPrefetch(
        gridState = gridState,
        window = coverPrefetchWindow,
        enabled = !isShelfView && !uiState.isLoading && !uiState.isBootstrapping
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontalSystemBarPadding)
    ) {
        // A theme package may ship a background; it shows only when the user picked none.
        val themeExtras = LocalThemeExtras.current
        val themeBackground = themeExtras.backgroundFile?.takeIf {
            uiState.homeBackgroundType == HomeBackgroundType.NONE
        }
        AnimatedVisibility(
            visible = !isShelfView &&
                (uiState.homeBackgroundType != HomeBackgroundType.NONE || themeBackground != null),
            enter = fadeIn(animationSpec = tween(380, easing = EaseOut)),
            exit = fadeOut(animationSpec = tween(280, easing = EaseIn))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                HomeBackgroundMedia(
                    type = if (themeBackground != null) HomeBackgroundType.IMAGE else uiState.homeBackgroundType,
                    file = themeBackground ?: homeBackgroundRepository.existingFile(uiState.homeBackgroundType),
                    preset = uiState.homeBackgroundPreset,
                    revision = uiState.homeBackgroundRevision,
                    modifier = Modifier.fillMaxSize(),
                    stretch = themeBackground != null && themeExtras.backgroundStretch
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            MaterialTheme.colorScheme.background.copy(
                                alpha = if (themeBackground != null) {
                                    themeExtras.backgroundDim
                                } else {
                                    uiState.homeBackgroundDim / 100f
                                }
                            )
                        )
                )
            }
        }
        // A theme's animated background, when the user has not picked a background of their own.
        val liveBackground = themeExtras.liveBackground?.takeIf {
            uiState.homeBackgroundType == HomeBackgroundType.NONE && !isShelfView
        }
        val liveBackgroundsOn by remember(context) { com.sbro.emucorea.data.AppPreferences(context).liveThemeBackgrounds }.collectAsState(initial = true)
        // A theme's AGSL background (Android 13+) replaces its code-drawn motion; a shader that fails
        // falls back to the motion. With live backgrounds off it shows a still frame.
        val liveShader = themeExtras.liveShader?.takeIf {
            uiState.homeBackgroundType == HomeBackgroundType.NONE && !isShelfView &&
                com.sbro.emucorea.ui.theme.themeShadersSupported()
        }
        var liveShaderFailed by remember(liveShader) { mutableStateOf(false) }
        if (liveShader != null && !liveShaderFailed &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
        ) {
            com.sbro.emucorea.ui.theme.ShaderThemeBackground(
                shader = liveShader,
                image = themeBackground,
                stretchImage = themeExtras.backgroundStretch,
                primary = MaterialTheme.colorScheme.primary,
                secondary = MaterialTheme.colorScheme.secondary,
                tertiary = MaterialTheme.colorScheme.tertiary,
                ink = MaterialTheme.colorScheme.onBackground,
                background = MaterialTheme.colorScheme.background,
                animate = liveBackgroundsOn,
                onFailure = { liveShaderFailed = true },
                dim = themeExtras.backgroundDim,
                modifier = Modifier.fillMaxSize()
            )
        } else if (liveBackground != null && liveBackgroundsOn) {
            LiveThemeBackground(
                background = liveBackground,
                primary = MaterialTheme.colorScheme.primary,
                secondary = MaterialTheme.colorScheme.secondary,
                tertiary = MaterialTheme.colorScheme.tertiary,
                ink = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.fillMaxSize()
            )
        }
        val chooseGameFolder = {
            if (tvUiEnabled) tvStorageRequest = TvStorageRequest.GAME_FOLDER
            else folderPicker.safeLaunch(null) { context.showNoDocumentPickerMessage() }
        }
        if (uiState.isBootstrapping || uiState.isLoading) {
            LoadingState()
        } else if (!uiState.gameFolderSet) {
            EmptyState(
                gamesReady = uiState.gameFolderSet,
                onFolderClick = chooseGameFolder,
                topInset = topInset
            )
        } else {
            AnimatedContent(
                targetState = isShelfView,
                transitionSpec = {
                    if (targetState) {
                        (
                            slideInHorizontally(
                                initialOffsetX = { it / 5 },
                                animationSpec = tween(440, easing = EaseOut)
                            ) +
                                fadeIn(animationSpec = tween(360, easing = EaseOut)) +
                                scaleIn(
                                    initialScale = 0.97f,
                                    animationSpec = tween(440, easing = EaseOut)
                                )
                            ) togetherWith
                            (
                                slideOutHorizontally(
                                    targetOffsetX = { -it / 8 },
                                    animationSpec = tween(300, easing = EaseIn)
                                ) +
                                    fadeOut(animationSpec = tween(260, easing = EaseIn)) +
                                    scaleOut(
                                        targetScale = 0.985f,
                                        animationSpec = tween(300, easing = EaseIn)
                                    )
                                )
                    } else {
                        (
                            slideInHorizontally(
                                initialOffsetX = { -it / 5 },
                                animationSpec = tween(420, easing = EaseOut)
                            ) +
                                fadeIn(animationSpec = tween(350, easing = EaseOut)) +
                                scaleIn(
                                    initialScale = 0.985f,
                                    animationSpec = tween(420, easing = EaseOut)
                                )
                            ) togetherWith
                            (
                                slideOutHorizontally(
                                    targetOffsetX = { it / 5 },
                                    animationSpec = tween(340, easing = EaseIn)
                                ) +
                                    fadeOut(animationSpec = tween(290, easing = EaseIn)) +
                                    scaleOut(
                                        targetScale = 0.97f,
                                        animationSpec = tween(340, easing = EaseIn)
                                    )
                                )
                    }
                },
                label = "home-library-mode"
            ) { shelfMode ->
                if (shelfMode) {
                    // On wide screens the side panel leaves one frame after the switch. A surface created
                    // beside it kept that narrower clip for good (the right side of the menu stayed
                    // black), so it is created once the screen has its final size.
                    var layoutSettled by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) {
                        repeat(3) { withFrameNanos { } }
                        layoutSettled = true
                    }
                    if (!layoutSettled) {
                        Box(modifier = Modifier.fillMaxSize().background(Color.Black))
                    } else {
                        XmbScreen(
                            games = uiState.games,
                            isLoadingGames = uiState.isLoading || uiState.isBootstrapping,
                            onGameSelected = { index ->
                                val game = uiState.games.getOrNull(index)
                                if (game != null) {
                                    onLaunchFromXmb(game.path, null)
                                }
                            },
                            onSaveSelected = onLaunchFromXmb,
                            onDeleteGame = { game ->
                                val _ = runCatching {
                                    com.sbro.emucorea.core.DocumentPathResolver.resolveFilePath(context, game.path)?.let {
                                        java.io.File(it).delete()
                                    }
                                }
                                viewModel.refreshGames()
                            },
                            onExitXmb = viewModel::toggleShelfMode,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    val columns = if (isListView) GridCells.Fixed(1) else GridCells.Adaptive(minSize = minCellSize)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { libraryAreaSizePx = it }
                    ) {
                        FadingLazyVerticalGrid(
                            columns = columns,
                            state = gridState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                top = topInset,
                                bottom = 76.dp + bottomInset
                            ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                                HomeHeader(
                                    gamesCount = uiState.games.size,
                                    isWide = isWide,
                                    isLandscape = isLandscape,
                                    horizontalInset = horizontalInset,
                                    sectionTopSpacing = sectionTopSpacing,
                                    isRefreshing = uiState.isRefreshing,
                                    refreshEnabled = !uiState.isRefreshing,
                                    standardViewMode = standardViewMode,
                                    sortOption = uiState.sortOption,
                                    showDlc = uiState.showDlc,
                                    onToggleDlcVisibility = viewModel::toggleDlcVisibility,
                                    onSortSelected = viewModel::updateSortOption,
                                    onRefresh = viewModel::refreshGames,
                                    onToggleShelfMode = viewModel::toggleShelfMode,
                                    onToggleLibraryViewMode = viewModel::toggleLibraryViewMode,
                                    onMenuClick = onMenuClick
                                )
                            }

                            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                                ProPromoCard(
                                    variant = ProPromoVariant.LIBRARY,
                                    modifier = Modifier.padding(horizontal = horizontalInset),
                                    onLearnMore = onOpenProSettings
                                )
                            }

                            if (uiState.showHomeSearch) {
                                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                                    HomeSearchField(
                                        searchQuery = uiState.searchQuery,
                                        horizontalInset = horizontalInset,
                                        sectionBottomSpacing = sectionTopSpacing,
                                        onSearchQueryChange = viewModel::updateSearchQuery
                                    )
                                }
                            }

                            if (uiState.games.isEmpty() && uiState.dlcGames.isEmpty()) {
                                item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                                    NoGamesState(
                                        searching = uiState.searchQuery.isNotBlank(),
                                        onFolderClick = chooseGameFolder
                                    )
                                }
                            } else {
                                if (uiState.recentGames.isNotEmpty()) {
                                    item(key = "recent", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                                        val recentFocusRequester = libraryFocusRegistry.rememberRowRequester("recent")
                                        val recentRowState = rememberLazyListState()
                                        val recentFocusIndex by remember(recentRowState) {
                                            derivedStateOf { recentRowState.firstVisibleItemIndex }
                                        }
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = sectionTopSpacing)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = horizontalInset)
                                                    .padding(vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.home_recent_title),
                                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                HomeSectionDivider(modifier = Modifier.weight(1f))
                                            }
                                            Spacer(modifier = Modifier.height(sectionInnerSpacing))
                                            FadingLazyRow(
                                                state = recentRowState,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 4.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                rowItemsIndexed(
                                                    items = uiState.recentGames,
                                                    key = { _, game -> "recent_${game.path}" }
                                                ) { index, game ->
                                                    val showCoverPlaceholder = uiState.isCoverArtDisabled &&
                                                        !customCoverRepository.isCustomCoverPath(game.coverArtPath)
                                                    RecentGameCard(
                                                        modifier = Modifier
                                                            .padding(
                                                                start = if (index == 0) horizontalInset else 0.dp,
                                                                end = if (index == uiState.recentGames.lastIndex) horizontalInset else 0.dp
                                                            ),
                                                        focusModifier = if (index == recentFocusIndex) Modifier.focusRequester(recentFocusRequester) else Modifier,
                                                        game = game,
                                                        showCenteredTitlePlaceholder = showCoverPlaceholder,
                                                        onClick = { onGameClick(game) },
                                                        onLongClickStart = { onGameClick(game) },
                                                        onLongClickContinue = { onContinueGame(game) },
                                                        onLongClickLoadSave = { onLoadSaveClick(game) },
                                                        onLongClickManage = { onManageGameClick(game) },
                                                        onLongClickPlayTime = onOpenPlayTimeClick?.let { action -> { action(game) } },
                                                        onLongClickCreateShortcut = { onCreateShortcutClick(game) },
                                                        onLongClickCustomCover = {
                                                            gameAwaitingPickerLaunch = game
                                                        },
                                                        onLongClickRestoreCover = { restoreCustomCover(game) },
                                                        compact = isLandscape,
                                                        coverScale = uiState.homeGridScale
                                                    )
                                                }
                                            }
                                            HomeSectionDivider(
                                                modifier = Modifier
                                                    .padding(horizontal = horizontalInset)
                                                    .padding(top = 10.dp, bottom = 2.dp)
                                            )
                                        }
                                    }
                                }

                                // Sorted by console: one titled section per console, like the DLC one.
                                val gameSections = uiState.platformSections.ifEmpty { null }
                                    ?.map { section -> section.platform to section.games }
                                    ?: listOf(null to uiState.games)
                                gameSections.forEach { (platform, sectionGames) ->
                                if (platform != null) {
                                    item(key = "platform_header_${platform.name}", contentType = "header",
                                        span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = horizontalInset)
                                                .padding(top = sectionTopSpacing, bottom = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    when (platform) {
                                                        LibraryPlatform.PSP -> R.string.home_platform_psp
                                                        LibraryPlatform.PS1 -> R.string.home_platform_ps1
                                                    }
                                                ) + "  ·  " + sectionGames.size,
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            HomeSectionDivider(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                                homeLibraryItems(sectionGames, columnsCount, isListView, platform?.let { "games_${it.name}" } ?: "games") { rowGames, _ ->
                                    val rowFocusRequester = libraryFocusRegistry.rememberRowRequester("games_" + (if (tvUiEnabled && platform != null) "${platform.name}_" else "") + rowGames.first().path)
                                    HomeGameGridRow(
                                        games = rowGames,
                                        horizontalInset = horizontalInset,
                                        columnsCount = columnsCount,
                                        isListView = isListView,
                                        isCoverArtDisabled = uiState.isCoverArtDisabled,
                                        customCoverRepository = customCoverRepository,
                                        rowFocusRequester = rowFocusRequester,
                                        onGameClick = onGameClick,
                                        onContinueGame = onContinueGame,
                                        onLoadSaveClick = onLoadSaveClick,
                                        onManageGameClick = onManageGameClick,
                                        onCreateShortcutClick = onCreateShortcutClick,
                                        onOpenPlayTimeClick = onOpenPlayTimeClick,
                                        onLongClickCustomCover = { game -> gameAwaitingPickerLaunch = game },
                                        onLongClickRestoreCover = { game -> restoreCustomCover(game) }
                                    )
                                }
                                }
                                if (uiState.dlcGames.isNotEmpty()) {
                                    item(key = "dlc_header", contentType = "header",
                                        span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = horizontalInset)
                                                .padding(top = sectionTopSpacing, bottom = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.home_dlc_title),
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            HomeSectionDivider(modifier = Modifier.weight(1f))
                                        }
                                    }
                                    homeLibraryItems(uiState.dlcGames, columnsCount, isListView, "dlc") { rowGames, _ ->
                                        val rowFocusRequester = libraryFocusRegistry.rememberRowRequester("dlc_${rowGames.first().path}")
                                        HomeGameGridRow(
                                            games = rowGames,
                                            horizontalInset = horizontalInset,
                                            columnsCount = columnsCount,
                                            isListView = isListView,
                                            isCoverArtDisabled = uiState.isCoverArtDisabled,
                                            customCoverRepository = customCoverRepository,
                                            rowFocusRequester = rowFocusRequester,
                                            onGameClick = onGameClick,
                                            onContinueGame = onContinueGame,
                                            onLoadSaveClick = onLoadSaveClick,
                                            onManageGameClick = onManageGameClick,
                                            onCreateShortcutClick = onCreateShortcutClick,
                                            onOpenPlayTimeClick = onOpenPlayTimeClick,
                                            onLongClickCustomCover = { game -> gameAwaitingPickerLaunch = game },
                                            onLongClickRestoreCover = { game -> restoreCustomCover(game) }
                                        )
                                    }
                                }
                            }
                        }

                        ScrollToTopButton(
                            visible = showScrollToTop,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 16.dp, bottom = 16.dp + bottomInset),
                            onClick = {
                                scope.launch {
                                    gridState.animateScrollToItem(0)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
    val canShowWelcomeDialog = !uiState.isBootstrapping &&
        !uiState.isLoading &&
        !uiState.isRefreshing
    if (showWelcomeSupportOptions && supportOffers.isNotEmpty()) {
        ProSupportOptionsDialog(
            offers = supportOffers,
            purchaseInProgress = uiState.isProPurchaseInProgress,
            onPurchase = { tier ->
                showWelcomeSupportOptions = false
                viewModel.dismissWelcomeDialog()
                (context as? Activity)?.let { activity ->
                    viewModel.purchasePro(activity, tier, "welcome")
                }
            },
            onDismiss = { showWelcomeSupportOptions = false }
        )
    }
    if (
        uiState.showWelcomeDialog &&
        canShowWelcomeDialog &&
        !isShelfView &&
        !showWelcomeSupportOptions
    ) {
        WelcomeProDialog(
            isProUnlocked = uiState.isProUnlocked,
            proPrice = uiState.proPrice,
            isProductLoading = uiState.isProProductLoading,
            isPurchaseInProgress = uiState.isProPurchaseInProgress,
            onDismiss = viewModel::dismissWelcomeDialog,
            onPurchase = {
                viewModel.dismissWelcomeDialog()
                (context as? Activity)?.let { viewModel.purchasePro(it, source = "welcome") }
            },
            onShowSupportOptions = if (supportOffers.isNotEmpty()) {
                { showWelcomeSupportOptions = true }
            } else {
                null
            }
        )
    }
}

@Composable
private fun WelcomeProDialog(
    isProUnlocked: Boolean,
    proPrice: String?,
    isProductLoading: Boolean,
    isPurchaseInProgress: Boolean,
    onDismiss: () -> Unit,
    onPurchase: () -> Unit,
    onShowSupportOptions: (() -> Unit)?
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        showEyebrow = false,
        showIconContainer = false,
        icon = {
            Image(
                painter = painterResource(
                    if (isProUnlocked) R.drawable.ic_drawer_app_pro else R.drawable.ic_drawer_app
                ),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        },
        title = { Text(text = stringResource(R.string.welcome_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.welcome_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = when {
                        isProUnlocked -> stringResource(R.string.pro_status_active)
                        proPrice != null -> proPrice
                        isProductLoading -> stringResource(R.string.pro_price_loading)
                        else -> stringResource(R.string.pro_price_unavailable)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (onShowSupportOptions != null) {
                    TextButton(
                        onClick = onShowSupportOptions,
                        enabled = !isPurchaseInProgress && !isProductLoading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(R.string.settings_pro_support_more))
                    }
                }
            }
        },
        confirmButton = {
            if (isProUnlocked) {
                Button(
                    shape = neonButtonShape(),
                    onClick = onDismiss
                ) {
                    Text(text = stringResource(R.string.welcome_secondary))
                }
            } else {
                Button(
                    shape = neonButtonShape(),
                    onClick = onPurchase,
                    enabled = !isPurchaseInProgress && !isProductLoading
                ) {
                    Text(
                        text = if (isPurchaseInProgress) {
                            stringResource(R.string.pro_purchase_busy)
                        } else {
                            stringResource(R.string.welcome_primary)
                        }
                    )
                }
            }
        },
        dismissButton = {
            if (!isProUnlocked) {
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.welcome_secondary))
                }
            }
        }
    )
}

@Composable
private fun HomeSectionDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
    )

}

@Composable
private fun HomeHeader(
    gamesCount: Int,
    isWide: Boolean,
    isLandscape: Boolean,
    horizontalInset: androidx.compose.ui.unit.Dp,
    sectionTopSpacing: androidx.compose.ui.unit.Dp,
    isRefreshing: Boolean,
    refreshEnabled: Boolean,
    standardViewMode: HomeLibraryViewMode,
    sortOption: HomeSortOption,
    showDlc: Boolean,
    onToggleDlcVisibility: () -> Unit,
    onSortSelected: (HomeSortOption) -> Unit,
    onRefresh: () -> Unit,
    onToggleShelfMode: () -> Unit,
    onToggleLibraryViewMode: () -> Unit,
    onMenuClick: (() -> Unit)? = null
) {
    var showLibraryOptions by remember { mutableStateOf(false) }
    val screenDensity = LocalDensity.current
    val libraryMenuMaxHeight = with(screenDensity) {
        (LocalWindowInfo.current.containerSize.height.toDp() - 24.dp).coerceAtLeast(240.dp)
    }
    val libraryOptionsDescription = stringResource(R.string.home_library_options)
    val standardToggleIcon = when {
        standardViewMode == HomeLibraryViewMode.LIST -> Icons.Rounded.ViewModule
        else -> Icons.Rounded.ViewAgenda
    }
    val standardToggleDescription = when {
        standardViewMode == HomeLibraryViewMode.LIST -> stringResource(R.string.home_view_grid)
        else -> stringResource(R.string.home_view_list)
    }

    HeaderSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = horizontalInset,
                end = horizontalInset,
                top = if (isLandscape) sectionTopSpacing else 2.dp,
                bottom = sectionTopSpacing
            ),
        shape = neonShape(24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.62f)
        ),
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 10.dp + if (LocalNeonTheme.current) 8.dp else 0.dp,
                    end = 10.dp,
                    top = 8.dp,
                    bottom = 8.dp
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isWide && onMenuClick != null) {
                    val drawerInteractionSource = remember { MutableInteractionSource() }
                    Surface(
                        modifier = Modifier
                            .size(44.dp)
                            .focusFrame(neonShape(14.dp))
                            .clickable(
                                interactionSource = drawerInteractionSource,
                                indication = null,
                                onClick = rememberDebouncedClick(onClick = onMenuClick)
                            ),
                        shape = neonShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.54f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.50f)
                        )
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.shell_library),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val count = stringResource(R.string.home_game_count, gamesCount)
                    val menuHint = stringResource(R.string.tv_hold_ok_options)
                    Text(
                        text = if (LocalTvUiEnvironment.current.enabled && gamesCount > 0) "$count  ·  $menuHint" else count,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                shape = neonShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.50f)
                )
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        IconButton(
                            modifier = Modifier.size(42.dp).semantics { contentDescription = libraryOptionsDescription },
                            onClick = { showLibraryOptions = true }
                        ) {
                            if (isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(19.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showLibraryOptions,
                            onDismissRequest = { showLibraryOptions = false },
                            modifier = Modifier
                                .widthIn(min = 248.dp, max = 310.dp)
                                .heightIn(max = libraryMenuMaxHeight)
                                .compensateDropdownMenuPadding(),
                            shape = neonShape(20.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            shadowElevation = 12.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                        ) {
                            Spacer(modifier = Modifier.height(8.dp))
                            GameContextMenuItem(
                                text = stringResource(R.string.home_refresh),
                                icon = Icons.Rounded.Refresh,
                                emphasized = true,
                                enabled = refreshEnabled,
                                onClick = { showLibraryOptions = false; onRefresh() }
                            )
                            GameContextMenuDivider()
                            GameContextMenuItem(
                                text = stringResource(R.string.home_show_dlc),
                                icon = Icons.Rounded.Extension,
                                selected = showDlc,
                                onClick = { onToggleDlcVisibility(); showLibraryOptions = false }
                            )
                            GameContextMenuDivider()
                            HomeSortOption.entries.forEach { option ->
                                val label = when (option) {
                                    HomeSortOption.TITLE_ASC -> R.string.home_sort_title_asc
                                    HomeSortOption.TITLE_DESC -> R.string.home_sort_title_desc
                                    HomeSortOption.RECENT_DESC -> R.string.home_sort_recent_desc
                                    HomeSortOption.RECENT_ASC -> R.string.home_sort_recent_asc
                                    HomeSortOption.SIZE_DESC -> R.string.home_sort_size_desc
                                    HomeSortOption.SIZE_ASC -> R.string.home_sort_size_asc
                                    HomeSortOption.PLATFORM -> R.string.home_sort_platform
                                }
                                GameContextMenuItem(
                                    text = stringResource(label),
                                    icon = when (option) {
                                        HomeSortOption.TITLE_ASC,
                                        HomeSortOption.TITLE_DESC -> Icons.Rounded.SortByAlpha
                                        HomeSortOption.RECENT_DESC,
                                        HomeSortOption.RECENT_ASC -> Icons.Rounded.History
                                        HomeSortOption.SIZE_DESC,
                                        HomeSortOption.SIZE_ASC -> Icons.Rounded.Storage
                                        HomeSortOption.PLATFORM -> Icons.Rounded.Devices
                                    },
                                    selected = sortOption == option,
                                    onClick = { onSortSelected(option); showLibraryOptions = false }
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                    HomeHeaderActionDivider()
                    IconButton(
                        modifier = Modifier.size(42.dp),
                        onClick = onToggleShelfMode
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ViewCarousel,
                            contentDescription = stringResource(R.string.home_view_shelf),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    HomeHeaderActionDivider()
                    IconButton(
                        modifier = Modifier.size(42.dp),
                        onClick = onToggleLibraryViewMode
                    ) {
                        Icon(
                            imageVector = standardToggleIcon,
                            contentDescription = standardToggleDescription,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private val DropdownMenuVerticalPaddingCompensation = 8.dp

/**
 * Material's DropdownMenu applies its 8dp vertical padding outside the scroll viewport,
 * which leaves fixed empty strips at the top and bottom and clips the content early.
 * Expanding the measured height by that padding lets the internal scroll use the full
 * menu surface, so every item scrolls through completely without visible bands.
 */
private fun Modifier.compensateDropdownMenuPadding(): Modifier = layout { measurable, constraints ->
    val padding = DropdownMenuVerticalPaddingCompensation.roundToPx()
    val childMaxHeight = if (constraints.hasBoundedHeight) {
        constraints.maxHeight + padding * 2
    } else {
        Constraints.Infinity
    }
    val placeable = measurable.measure(
        constraints.copy(minHeight = 0, maxHeight = childMaxHeight)
    )
    val height = (placeable.height - padding * 2).coerceAtLeast(0)
    layout(placeable.width, height) {
        placeable.place(0, -padding)
    }
}

@Composable
private fun HomeHeaderActionDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(20.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    )
}

@Composable
private fun HomeSearchField(
    searchQuery: String,
    horizontalInset: androidx.compose.ui.unit.Dp,
    sectionBottomSpacing: androidx.compose.ui.unit.Dp,
    onSearchQueryChange: (String) -> Unit
) {
    OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalInset)
            .padding(top = 0.dp, bottom = sectionBottomSpacing)
            .skipGamepadTextFieldFocus(),
        placeholder = {
            Text(
                stringResource(R.string.home_search),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
        },
        trailingIcon = {
            if (searchQuery.isNotBlank()) {
                IconButton(onClick = { onSearchQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.home_search_clear),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        singleLine = true,
        shape = neonShape(20.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface
        )
    )
}

@Composable
private fun ScrollToTopButton(
    visible: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    if (tvBackToTop(visible, onClick)) return
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + scaleIn(tween(180)),
        exit = fadeOut(tween(140)) + scaleOut(tween(140)),
        modifier = modifier
    ) {
        val shape = neonShape(18.dp)
        val interactionSource = remember { MutableInteractionSource() }

        Box(
            modifier = Modifier
                .focusFrame(shape)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.78f))
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                )
                .padding(horizontal = 14.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = stringResource(R.string.back),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun LoadingState() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            EmuCoreALoadingAnimation(size = 80.dp)

        }
    }
}

@Composable
private fun EmptyState(
    gamesReady: Boolean,
    onFolderClick: () -> Unit,
    topInset: androidx.compose.ui.unit.Dp
) {
    val scrollState = rememberScrollState()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .fadingVerticalScroll(scrollState)
            .padding(
                top = topInset,
                start = ScreenHorizontalPadding,
                end = ScreenHorizontalPadding,
                bottom = 24.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(100.dp)
                    .clip(neonShape(28.dp))
                    // The theme's own accent, not a fixed blue-to-violet blend.
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SportsEsports,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_empty_title),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.home_empty_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Tonal buttons follow the theme's main accent; its secondary colour is often unrelated.
                val setupButtonColors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
                FilledTonalButton(
                    shape = neonButtonShape(),
                    colors = setupButtonColors,
                    onClick = onFolderClick,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_game_path))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            StatusCard(
                icon = Icons.Rounded.FolderOpen,
                title = stringResource(R.string.settings_game_path),
                isReady = gamesReady,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun StatusCard(
    icon: ImageVector,
    title: String,
    isReady: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = neonShape(18.dp),
        color = if (isReady) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
        } else {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
        },
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(neonShape(10.dp))
                    .background(
                        if (isReady) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                        else MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isReady) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isReady) stringResource(R.string.home_status_ready)
                    else stringResource(R.string.home_status_missing),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isReady) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
internal fun NoGamesState(searching: Boolean, onFolderClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(400.dp)
            .padding(ScreenHorizontalPadding),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = if (searching) Icons.Rounded.Search else Icons.Rounded.SportsEsports,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
            )
            Text(
                text = stringResource(if (searching) R.string.home_empty_search_title else R.string.home_empty_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(
                    if (searching) R.string.home_empty_search_subtitle else R.string.home_no_games_body
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            // The chosen folders have no games: another one can be added right here.
            if (!searching) {
                FilledTonalButton(
                    shape = neonButtonShape(),
                    colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    onClick = onFolderClick
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.home_no_games_choose))
                }
            }
        }
    }
}

@Composable
private fun RecentGameCard(
    modifier: Modifier = Modifier,
    focusModifier: Modifier = Modifier,
    game: GameItem,
    showCenteredTitlePlaceholder: Boolean,
    onClick: () -> Unit,
    onLongClickStart: () -> Unit,
    onLongClickContinue: () -> Unit,
    onLongClickLoadSave: () -> Unit,
    onLongClickManage: () -> Unit,
    onLongClickPlayTime: (() -> Unit)? = null,
    onLongClickCreateShortcut: () -> Unit,
    onLongClickCustomCover: () -> Unit,
    onLongClickRestoreCover: () -> Unit,
    compact: Boolean,
    coverScale: Float
) {
    val debouncedClick = rememberDebouncedClick(onClick = onClick)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) 0.95f else 1f, tween(100))
    var showMenu by remember { mutableStateOf(false) }
    // A PS1 case is wider than a PSP one: it keeps the PSP card size and sits centred in it.
    val is3dCover = isGenerated3dCover(game.coverArtPath) || game.isPs1Game()
    var coverAspectRatio by remember(game.coverArtPath) { mutableStateOf<Float?>(null) }
    val coverShape = if (is3dCover || !showCenteredTitlePlaceholder) {
        RectangleShape
    } else {
        neonShape(16.dp)
    }
    val resolvedCoverAspectRatio = if (is3dCover || showCenteredTitlePlaceholder) {
        GameCoverAspectRatio
    } else {
        (coverAspectRatio ?: GameCoverAspectRatio).coerceIn(0.62f, 1.0f)
    }

    Box(
        modifier = modifier
            .width((if (compact) 98.dp else 108.dp) * coverScale)
    ) {
        Surface(
            modifier = focusModifier
                .fillMaxWidth()
                .graphicsLayer(scaleX = scale, scaleY = scale)
                .then(if (is3dCover) Modifier.focusSilhouette() else Modifier.focusFrame(coverShape))
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = debouncedClick,
                    onLongClick = { showMenu = true }
                ),
            shape = coverShape,
            border = if (is3dCover) null else cardOutline(),
            color = if (is3dCover) Color.Transparent else MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Box(
                modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(resolvedCoverAspectRatio)
                        .background(if (is3dCover) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                ) {
                    if (showCenteredTitlePlaceholder) {
                        GridCoverPlaceholder(
                            modifier = Modifier.fillMaxSize(),
                            title = game.title,
                            titleMaxLines = if (compact) 3 else 4,
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        GameCoverArt(
                            coverPath = game.coverArtPath,
                            fallbackTitle = game.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit,
                            onAspectRatioResolved = { ratio ->
                                if (ratio.isFinite() && ratio > 0f) coverAspectRatio = ratio
                            }
                        )
                    }
                }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 8.dp, bottom = 8.dp)
        ) {
            GameCardContextMenu(
                game = game,
                expanded = showMenu,
                offset = DpOffset(x = 0.dp, y = 10.dp),
                onDismiss = { showMenu = false },
                onStart = {
                    showMenu = false
                    onLongClickStart()
                },
                onContinue = {
                    showMenu = false
                    onLongClickContinue()
                },
                onLoadSave = {
                    showMenu = false
                    onLongClickLoadSave()
                },
                onManage = {
                    showMenu = false
                    onLongClickManage()
                },
                onOpenPlayTime = onLongClickPlayTime?.let { action ->
                    { showMenu = false; action() }
                },
                onCreateShortcut = {
                    showMenu = false
                    onLongClickCreateShortcut()
                },
                onCustomCover = {
                    showMenu = false
                    onLongClickCustomCover()
                },
                onRestoreCover = {
                    showMenu = false
                    onLongClickRestoreCover()
                }
            )
        }
    }
}

@Composable
private fun GameCard(
    modifier: Modifier = Modifier,
    focusModifier: Modifier = Modifier,
    game: GameItem,
    showCenteredTitlePlaceholder: Boolean,
    onClick: () -> Unit,
    onLongClickStart: () -> Unit,
    onLongClickContinue: () -> Unit,
    onLongClickLoadSave: () -> Unit,
    onLongClickManage: () -> Unit,
    onLongClickPlayTime: (() -> Unit)? = null,
    onLongClickCreateShortcut: () -> Unit,
    onLongClickCustomCover: () -> Unit,
    onLongClickRestoreCover: () -> Unit
) {
    val debouncedClick = rememberDebouncedClick(onClick = onClick)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) 0.96f else 1f, tween(100))
    var showMenu by remember { mutableStateOf(false) }
    // A PS1 case is wider than a PSP one: it keeps the PSP card size and sits centred in it.
    val is3dCover = isGenerated3dCover(game.coverArtPath) || game.isPs1Game()
    var coverAspectRatio by remember(game.coverArtPath) { mutableStateOf<Float?>(null) }
    // Real covers keep their own proportions inside a plain rectangle, so nothing is
    // cropped by rounded corners and no empty bars appear inside the frame.
    val coverShape = if (is3dCover || !showCenteredTitlePlaceholder) {
        RectangleShape
    } else {
        neonShape(16.dp)
    }
    val resolvedCoverAspectRatio = if (is3dCover || showCenteredTitlePlaceholder) {
        GameCoverAspectRatio
    } else {
        (coverAspectRatio ?: GameCoverAspectRatio).coerceIn(0.62f, 1.0f)
    }
    val isLightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val gridCardBorder = if (isLightTheme) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.34f))
    } else {
        null
    }

    Box(modifier = modifier.fillMaxWidth()) {
        Surface(
        modifier = focusModifier
            .fillMaxWidth()
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .animateContentSize()
            .then(if (is3dCover) Modifier.focusSilhouette() else Modifier.focusFrame(coverShape))
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = debouncedClick,
                onLongClick = { showMenu = true }
            ),
        shape = coverShape,
        color = if (is3dCover) Color.Transparent else MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = if (is3dCover) null else gridCardBorder
    ) {
        Box(
            modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(resolvedCoverAspectRatio)
                    .background(if (is3dCover) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            ) {
                if (showCenteredTitlePlaceholder) {
                    GridCoverPlaceholder(
                        modifier = Modifier.fillMaxSize(),
                        title = game.title,
                        titleMaxLines = 4,
                        contentScale = ContentScale.Fit
                    )
                } else {
                    GameCoverArt(
                        coverPath = game.coverArtPath,
                        fallbackTitle = game.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                        onAspectRatioResolved = { ratio ->
                            if (ratio.isFinite() && ratio > 0f) coverAspectRatio = ratio
                        }
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 8.dp, bottom = 8.dp)
        ) {
            GameCardContextMenu(
                game = game,
                expanded = showMenu,
                offset = DpOffset(x = 0.dp, y = 10.dp),
                onDismiss = { showMenu = false },
                onStart = {
                    showMenu = false
                    onLongClickStart()
                },
                onContinue = {
                    showMenu = false
                    onLongClickContinue()
                },
                onLoadSave = {
                    showMenu = false
                    onLongClickLoadSave()
                },
                onManage = {
                    showMenu = false
                    onLongClickManage()
                },
                onOpenPlayTime = onLongClickPlayTime?.let { action ->
                    { showMenu = false; action() }
                },
                onCreateShortcut = {
                    showMenu = false
                    onLongClickCreateShortcut()
                },
                onCustomCover = {
                    showMenu = false
                    onLongClickCustomCover()
                },
                onRestoreCover = {
                    showMenu = false
                    onLongClickRestoreCover()
                }
            )
        }
    }
}

@Composable
private fun GameListCard(
    modifier: Modifier = Modifier,
    focusModifier: Modifier = Modifier,
    game: GameItem,
    showCoverArt: Boolean,
    onClick: () -> Unit,
    onLongClickStart: () -> Unit,
    onLongClickContinue: () -> Unit,
    onLongClickLoadSave: () -> Unit,
    onLongClickManage: () -> Unit,
    onLongClickPlayTime: (() -> Unit)? = null,
    onLongClickCreateShortcut: () -> Unit,
    onLongClickCustomCover: () -> Unit,
    onLongClickRestoreCover: () -> Unit
) {
    val debouncedClick = rememberDebouncedClick(onClick = onClick)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) 0.985f else 1f, tween(100))
    var showMenu by remember { mutableStateOf(false) }
    val is3dCover = isGenerated3dCover(game.coverArtPath) || game.isPs1Game()

    Box(modifier = modifier.fillMaxWidth()) {
        Surface(
        modifier = focusModifier
            .fillMaxWidth()
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .animateContentSize()
            .focusFrame(neonShape(16.dp))
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = debouncedClick,
                onLongClick = { showMenu = true }
            ),
        shape = neonShape(16.dp),
        border = cardOutline(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            if (showCoverArt) {
                val listCoverShape = if (is3dCover || !game.coverArtPath.isNullOrBlank()) {
                    RectangleShape
                } else {
                    neonShape(10.dp)
                }
                Box(
                    modifier = Modifier
                        .width(52.dp)
                        .aspectRatio(GameCoverAspectRatio)
                        .clip(listCoverShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                ) {
                    GameCoverArt(
                        coverPath = game.coverArtPath,
                        fallbackTitle = game.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 78.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = game.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 2
                )
                SerialLabel(game = game)
                Text(
                    text = game.fileName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = formatCompactFileSize(game.fileSize),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 8.dp, bottom = 8.dp)
        ) {
            GameCardContextMenu(
                game = game,
                expanded = showMenu,
                offset = DpOffset.Zero,
                onDismiss = { showMenu = false },
                onStart = {
                    showMenu = false
                    onLongClickStart()
                },
                onContinue = {
                    showMenu = false
                    onLongClickContinue()
                },
                onLoadSave = {
                    showMenu = false
                    onLongClickLoadSave()
                },
                onManage = {
                    showMenu = false
                    onLongClickManage()
                },
                onOpenPlayTime = onLongClickPlayTime?.let { action ->
                    { showMenu = false; action() }
                },
                onCreateShortcut = {
                    showMenu = false
                    onLongClickCreateShortcut()
                },
                onCustomCover = {
                    showMenu = false
                    onLongClickCustomCover()
                },
                onRestoreCover = {
                    showMenu = false
                    onLongClickRestoreCover()
                }
            )
        }
    }
}

@Composable
internal fun GridCoverPlaceholder(
    modifier: Modifier = Modifier,
    title: String? = null,
    titleMaxLines: Int = 3,
    contentScale: ContentScale = ContentScale.Crop
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        CoverPlaceholderArt(
            modifier = Modifier.fillMaxSize(),
            contentScale = contentScale
        )

        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = titleMaxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
            )
        }
    }
}

@Composable
internal fun CoverPlaceholderArt(
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    Image(
        painter = painterResource(R.drawable.game_cover_placeholder_bg),
        contentDescription = null,
        modifier = modifier,
        contentScale = contentScale,
        alpha = 0.98f
    )
}

@Composable
internal fun GameCardContextMenu(
    game: GameItem,
    expanded: Boolean,
    offset: DpOffset,
    onDismiss: () -> Unit,
    onStart: () -> Unit,
    onContinue: () -> Unit,
    onLoadSave: () -> Unit,
    onManage: () -> Unit,
    onCreateShortcut: () -> Unit,
    onCustomCover: () -> Unit,
    onRestoreCover: () -> Unit,
    onOpenPlayTime: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val customCovers = remember(context) { CustomGameCoverRepository(context) }
    val hasCustomCover = remember(game.coverArtPath, customCovers) {
        customCovers.isCustomCoverPath(game.coverArtPath)
    }
    val screenDensity = LocalDensity.current
    val contextMenuMaxHeight = with(screenDensity) {
        (LocalWindowInfo.current.containerSize.height.toDp() - 24.dp).coerceAtLeast(240.dp)
    }
    DropdownMenu(
        expanded = expanded,
        offset = offset,
        onDismissRequest = onDismiss,
        modifier = Modifier
            .widthIn(min = 248.dp, max = 310.dp)
            .heightIn(max = contextMenuMaxHeight)
            .compensateDropdownMenuPadding(),
        shape = neonShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        GameContextMenuItem(
            text = stringResource(R.string.home_game_menu_start),
            icon = Icons.Rounded.PlayArrow,
            emphasized = true,
            onClick = onStart
        )
        GameContextMenuItem(
            text = stringResource(R.string.home_game_menu_continue),
            icon = Icons.Rounded.Restore,
            onClick = onContinue
        )
        GameContextMenuItem(
            text = stringResource(R.string.home_game_menu_load_save),
            icon = Icons.Rounded.Save,
            onClick = onLoadSave
        )
        GameContextMenuDivider()
        GameContextMenuItem(
            text = stringResource(R.string.home_game_menu_manager),
            icon = Icons.Rounded.Tune,
            onClick = onManage
        )
        if (onOpenPlayTime != null) GameContextMenuItem(
            text = stringResource(R.string.play_time_open_for_game),
            icon = Icons.Rounded.Timer,
            onClick = onOpenPlayTime
        )
        GameContextMenuDivider()
        // The home screen of a TV may have no place for shortcuts.
        val shortcuts = !LocalTvUiEnvironment.current.enabled ||
            remember(context) { ShortcutManagerCompat.isRequestPinShortcutSupported(context) }
        if (shortcuts) GameContextMenuItem(
            text = stringResource(R.string.home_game_menu_shortcut),
            icon = Icons.Rounded.Link,
            onClick = onCreateShortcut
        )
        GameContextMenuItem(
            text = stringResource(R.string.home_game_menu_custom_cover),
            icon = Icons.Rounded.Image,
            onClick = onCustomCover
        )
        if (hasCustomCover) GameContextMenuItem(
            text = stringResource(R.string.home_game_menu_restore_cover),
            icon = Icons.Rounded.Restore,
            onClick = onRestoreCover
        )
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun GameContextMenuItem(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    emphasized: Boolean = false,
    enabled: Boolean = true,
    selected: Boolean = false
) {
    val contentAlpha = if (enabled) 1f else 0.38f
    DropdownMenuItem(
        text = {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = (
                    if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                ).copy(alpha = contentAlpha),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        onClick = onClick,
        enabled = enabled,
        leadingIcon = {
            val iconBoxColor = if (emphasized) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.68f)
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(neonShape(11.dp))
                    .background(iconBoxColor.copy(alpha = iconBoxColor.alpha * contentAlpha)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                    tint = (
                        if (emphasized) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    ).copy(alpha = contentAlpha)
                )
            }
        },
        trailingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            null
        },
        contentPadding = PaddingValues(horizontal = 12.dp)
    )
}

@Composable
private fun GameContextMenuDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.62f)
    )
}

@Composable
private fun SerialLabel(
    game: GameItem,
    modifier: Modifier = Modifier
) {
    val serial = game.serial?.takeIf { it.isNotBlank() } ?: return
    Text(
        modifier = modifier,
        text = serial,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}
internal fun formatCompactFileSize(bytes: Long): String {
    return when {
        bytes >= 1_073_741_824L -> String.format(Locale.US, "%.2f GB", bytes / 1_073_741_824.0)
        bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
        bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}

@Composable
private fun HomeGameGridRow(
    games: List<GameItem>,
    horizontalInset: androidx.compose.ui.unit.Dp,
    columnsCount: Int,
    isListView: Boolean,
    isCoverArtDisabled: Boolean,
    customCoverRepository: CustomGameCoverRepository,
    rowFocusRequester: FocusRequester,
    onGameClick: (GameItem) -> Unit,
    onContinueGame: (GameItem) -> Unit,
    onLoadSaveClick: (GameItem) -> Unit,
    onManageGameClick: (GameItem) -> Unit,
    onCreateShortcutClick: (GameItem) -> Unit,
    onOpenPlayTimeClick: ((GameItem) -> Unit)? = null,
    onLongClickCustomCover: (GameItem) -> Unit,
    onLongClickRestoreCover: (GameItem) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalInset),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        games.forEach { game ->
            val showCoverPlaceholder = isCoverArtDisabled &&
                !customCoverRepository.isCustomCoverPath(game.coverArtPath)
            Box(modifier = Modifier.weight(1f)) {
                val itemFocusModifier = if (game == games.first()) {
                    Modifier.focusRequester(rowFocusRequester)
                } else {
                    Modifier
                }
                if (isListView) {
                    GameListCard(
                        focusModifier = itemFocusModifier,
                        game = game,
                        showCoverArt = !showCoverPlaceholder,
                        onClick = { onGameClick(game) },
                        onLongClickStart = { onGameClick(game) },
                        onLongClickContinue = { onContinueGame(game) },
                        onLongClickLoadSave = { onLoadSaveClick(game) },
                        onLongClickManage = { onManageGameClick(game) },
                        onLongClickPlayTime = onOpenPlayTimeClick?.let { action -> { action(game) } },
                        onLongClickCreateShortcut = { onCreateShortcutClick(game) },
                        onLongClickCustomCover = { onLongClickCustomCover(game) },
                        onLongClickRestoreCover = { onLongClickRestoreCover(game) }
                    )
                } else {
                    GameCard(
                        focusModifier = itemFocusModifier,
                        game = game,
                        showCenteredTitlePlaceholder = showCoverPlaceholder,
                        onClick = { onGameClick(game) },
                        onLongClickStart = { onGameClick(game) },
                        onLongClickContinue = { onContinueGame(game) },
                        onLongClickLoadSave = { onLoadSaveClick(game) },
                        onLongClickManage = { onManageGameClick(game) },
                        onLongClickPlayTime = onOpenPlayTimeClick?.let { action -> { action(game) } },
                        onLongClickCreateShortcut = { onCreateShortcutClick(game) },
                        onLongClickCustomCover = { onLongClickCustomCover(game) },
                        onLongClickRestoreCover = { onLongClickRestoreCover(game) }
                    )
                }
            }
        }
        repeat((if (isListView) 1 else columnsCount) - games.size) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}
