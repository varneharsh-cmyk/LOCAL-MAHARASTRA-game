package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.AdminAuthStore
import com.example.data.CasinoFirestoreRepository
import com.example.data.PlayerSession
import com.example.data.PlayerSessionStore
import com.example.model.RouletteRules
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.ui.components.AnnouncementColourBadges
import com.example.ui.components.AnnouncementTickerBanner
import com.example.ui.components.ChipSelectorSection
import com.example.ui.components.CompactBettingPanel
import com.example.ui.components.CompactLiveResultAndTimerCard
import com.example.ui.components.CompactPlayerTopBar
import com.example.ui.components.ConfettiOverlay
import com.example.ui.components.ExpandedSpinWheelOverlay
import com.example.ui.components.InviteFriendsCard
import com.example.ui.components.InviteShareDispatcher
import com.example.ui.components.LiveRoundCountdownBanner
import com.example.ui.components.MaintenanceModeOverlay
import com.example.ui.components.MyHistoryTransactionsDialog
import com.example.ui.components.NumberBettingBoard
import com.example.ui.components.PayoutCalculatorAndSpinFooter
import com.example.ui.components.PlayerLedgerSheet
import com.example.ui.components.PlayerSettingsModalDialog
import com.example.ui.components.ReconnectStatusBanner
import com.example.ui.components.RouletteWheelSection
import com.example.ui.components.TopLast10ResultsStrip
import com.example.ui.components.WalletAndHistorySection
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.GoldBright
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.CreamText
import com.example.ui.theme.EmeraldFeltDark
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalVelvetBlack
import com.example.ui.theme.VelvetCard
import com.example.util.CasinoHaptics
import com.example.util.NetworkConnectivityMonitor
import com.example.viewmodel.RouletteViewModel
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun LocalMaharashtraScreen(
  playerSession: PlayerSession,
  sessionStore: PlayerSessionStore,
  onSessionInvalidated: (String?) -> Unit,
) {
  val context = LocalContext.current

  val viewModel: RouletteViewModel =
    viewModel(
      key = "${playerSession.playerId}_${playerSession.sessionId}",
      factory =
        viewModelFactory {
          initializer {
            val app =
              checkNotNull(this[APPLICATION_KEY]) {
                "APPLICATION_KEY missing from CreationExtras"
              }
            val databaseId = app.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(databaseId)
            RouletteViewModel(
              repository = CasinoFirestoreRepository(db),
              currentUserId = playerSession.playerId,
              adminAuthRepository = AdminAuthStore(app.applicationContext),
              playerSessionStore = sessionStore,
              initialPlayerName = playerSession.username,
              initialSessionId = playerSession.sessionId,
              initialLoginTimestampMs = playerSession.loginTimestampMs,
              initialLiveBalance = playerSession.initialBalance,
              initialWinningCoins = playerSession.initialWinningCoins,
              initialTotalAdded = playerSession.initialAdded,
              initialTotalWithdrawn = playerSession.initialWithdrawn,
              initialReferralCode = playerSession.referralCode,
              onSessionInvalidated = onSessionInvalidated,
            )
          }
        },
    )

  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  var showMyHistoryDialog by remember { mutableStateOf(false) }
  var showSettingsDialog by remember { mutableStateOf(false) }
  var showAdminPanelSheet by remember { mutableStateOf(false) }
  var holdExpandedRevealOverlay by remember { mutableStateOf(false) }
  var wasSpinningLastFrame by remember { mutableStateOf(false) }

  LaunchedEffect(state.isSpinning, state.lastOutcome?.spinId) {
    if (state.isSpinning) {
      wasSpinningLastFrame = true
      holdExpandedRevealOverlay = true
    } else if (wasSpinningLastFrame) {
      wasSpinningLastFrame = false
      if (state.lastOutcome != null) {
        holdExpandedRevealOverlay = true
        kotlinx.coroutines.delay(2750L)
      }
      holdExpandedRevealOverlay = false
    } else if (!state.isSpinning && state.resultHoldSecondsRemaining <= 0) {
      holdExpandedRevealOverlay = false
    }
  }
  val showExpandedWheelOverlay = state.isSpinning || holdExpandedRevealOverlay

  val connectivityMonitor = remember(context) { NetworkConnectivityMonitor(context) }
  val isOnline by connectivityMonitor.isOnline.collectAsStateWithLifecycle()

  DisposableEffect(connectivityMonitor) {
    connectivityMonitor.start()
    onDispose { connectivityMonitor.stop() }
  }

  LaunchedEffect(isOnline) {
    viewModel.onConnectivityChanged(isOnline)
  }

  LaunchedEffect(state.hapticTickToken) {
    if (state.hapticTickToken > 0L && !state.isMuted) {
      CasinoHaptics.triggerTimerTick(context)
    }
  }

  LaunchedEffect(state.hapticWinToken) {
    if (state.hapticWinToken > 0L && !state.isMuted) {
      CasinoHaptics.triggerWinCelebration(context)
    }
  }

  LaunchedEffect(state.hapticChipToken) {
    if (state.hapticChipToken > 0L && !state.isMuted) {
      CasinoHaptics.triggerChipPulse(context)
    }
  }

  LaunchedEffect(state.toastId, state.toastMessage) {
    val msg = state.toastMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
      viewModel.dismissToast()
    }
  }

  val roundDurationSeconds =
    (state.liveRoundSettings?.roundDurationSeconds ?: RouletteRules.DEFAULT_ROUND_DURATION_SECONDS)
      .coerceIn(10, 300)

  val winningHighlight = if (!state.isSpinning) state.lastOutcome?.winningNumber else null
  val handleSignOut: () -> Unit = {
    viewModel.logoutActivePlayerSession()
    onSessionInvalidated(null)
  }

  BoxWithConstraints(
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(RoyalVelvetBlack, EmeraldFeltDark.copy(alpha = 0.72f), RoyalVelvetBlack)
          )
        )
  ) {
    val isWideScreen = maxWidth >= 760.dp

    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
      snackbarHost = {
        SnackbarHost(hostState = snackbarHostState) { data ->
          Snackbar(
            snackbarData = data,
            containerColor = VelvetCard,
            contentColor = CreamText,
            actionColor = RoyalGold,
          )
        }
      },
      bottomBar = {
        PayoutCalculatorAndSpinFooter(
          totalBet = state.totalBet,
          potentialMaxWin = state.potentialMaxWin,
          roundSecondsRemaining = state.roundSecondsRemaining,
          resultHoldSecondsRemaining = state.resultHoldSecondsRemaining,
          lastWinningNumber = state.lastOutcome?.winningNumber,
          isSpinning = state.isSpinning,
          isLast5SecondsLocked = state.isLast5SecondsLocked,
          isInsufficientBalance = state.isInsufficientBalance,
          insufficientBalanceMessage = state.insufficientBalanceMessage,
          strings = state.strings,
          isConfirmed = state.isCurrentRoundBetConfirmed,
          compactMode = !isWideScreen,
          onConfirmBet = viewModel::confirmCurrentBets,
        )
      },
    ) { innerPadding ->
      if (isWideScreen) {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .padding(innerPadding)
              .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
          contentAlignment = Alignment.TopCenter,
        ) {
          Row(
            modifier =
              Modifier.fillMaxSize()
                .widthIn(max = 1140.dp)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
          ) {
            Column(
              modifier =
                Modifier.weight(0.45f)
                  .fillMaxHeight()
                  .verticalScroll(rememberScrollState()),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              CompactPlayerTopBar(
                walletBalance = state.walletBalance,
                liveBalance = state.cloudWalletBalance,
                winningCoins = state.winningCoins,
                isMuted = state.isMuted,
                strings = state.strings,
                onToggleMute = viewModel::toggleMute,
                onOpenAdminPanel = { showAdminPanelSheet = true },
                onOpenSettings = { showSettingsDialog = true },
                onLogout = handleSignOut,
              )
              ReconnectStatusBanner(
                isOffline = state.isOffline,
                strings = state.strings,
                onRetrySync = { viewModel.refreshLiveSyncNow(showRestoredToast = true) },
              )
              AnnouncementTickerBanner(
                announcementText = state.announcementText,
                strings = state.strings,
              )
              state.latestDeclaredResult?.let { official ->
                OfficialWinningResultStrip(official = official)
              }
              TopLast10ResultsStrip(
                history = state.history,
                strings = state.strings,
              )
              LiveRoundCountdownBanner(
                currentRoundNumber = state.currentRoundNumber,
                roundSecondsRemaining = state.roundSecondsRemaining,
                roundDurationSeconds = roundDurationSeconds,
                resultHoldSecondsRemaining = state.resultHoldSecondsRemaining,
                isSpinning = state.isSpinning,
                isLast5SecondsLocked = state.isLast5SecondsLocked,
                isLockedOverride = state.isLockedOverrideActive,
                forcedWinningNumber = state.liveRoundSettings?.forcedWinningNumber,
                lastWinningNumber = state.lastOutcome?.winningNumber ?: state.globalLiveResult ?: state.history.firstOrNull(),
                strings = state.strings,
                lockedNumbers = state.lockedNumbers,
              )
              WalletAndHistorySection(
                walletBalance = state.walletBalance,
                liveBalance = state.cloudWalletBalance,
                winningCoins = state.winningCoins,
                totalAddedBalance = state.totalAddedWalletBalance,
                totalWithdrawn = state.totalWithdrawnWalletBalance,
                activePlayerName = state.effectivePlayerName,
                history = state.history,
                pastResultsStats = state.pastResultsStats,
                currentRoundNumber = state.currentRoundNumber,
                roundSecondsRemaining = state.roundSecondsRemaining,
                isLockedOverride = state.isLockedOverrideActive,
                forcedWinningNumber = state.liveRoundSettings?.forcedWinningNumber,
                strings = state.strings,
                onOpenHistory = { showMyHistoryDialog = true },
              )
              RouletteWheelSection(
                pendingWinningNumber = state.pendingWinningNumber,
                isSpinning = state.isSpinning,
                lastOutcome = state.lastOutcome,
                strings = state.strings,
                driveSpinAnimation = !showExpandedWheelOverlay,
                onPocketTick = viewModel::onWheelPocketTick,
                onSpinFinished = viewModel::completeSpin,
              )
              InviteFriendsCard(
                payload = state.inviteSharePayload,
                strings = state.strings,
                isRefreshing = state.isInviteRefreshing,
                onRefreshClick = { viewModel.refreshInviteDetails(silent = false) },
                onShareWhatsApp = {
                  InviteShareDispatcher.shareOnWhatsApp(
                    context = context,
                    payload = state.inviteSharePayload,
                    chooserTitle = state.strings.shareChooserTitle,
                    onFeedback = viewModel::notifyApkStatus,
                  )
                },
                onShareTelegram = {
                  InviteShareDispatcher.shareOnTelegram(
                    context = context,
                    payload = state.inviteSharePayload,
                    chooserTitle = state.strings.shareChooserTitle,
                    onFeedback = viewModel::notifyApkStatus,
                  )
                },
                onShareFacebook = {
                  InviteShareDispatcher.shareOnFacebook(
                    context = context,
                    payload = state.inviteSharePayload,
                    chooserTitle = state.strings.shareChooserTitle,
                    onFeedback = viewModel::notifyApkStatus,
                  )
                },
                onShareInstagram = {
                  InviteShareDispatcher.shareOnInstagram(
                    context = context,
                    payload = state.inviteSharePayload,
                    instagramToastMessage = state.strings.instagramCopiedToast,
                    chooserTitle = state.strings.shareChooserTitle,
                    onFeedback = viewModel::notifyApkStatus,
                  )
                },
                onCopyLink = {
                  InviteShareDispatcher.copyInviteLinkAndMessage(
                    context = context,
                    payload = state.inviteSharePayload,
                    copiedMessage = state.strings.inviteCopiedToast,
                    onFeedback = viewModel::notifyApkStatus,
                  )
                },
                onSystemShare = {
                  InviteShareDispatcher.openSystemShareChooser(
                    context = context,
                    message = state.inviteSharePayload.message,
                    chooserTitle = state.strings.shareChooserTitle,
                    onFeedback = viewModel::notifyApkStatus,
                  )
                },
              )
            }

            Column(
              modifier =
                Modifier.weight(0.55f)
                  .fillMaxHeight()
                  .verticalScroll(rememberScrollState()),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              ChipSelectorSection(
                selectedChip = state.selectedChip,
                customChipInput = state.customChipInput,
                isBettingLocked = state.isBettingLocked,
                strings = state.strings,
                onSelectChip = viewModel::selectChip,
                onCustomInputChanged = viewModel::onCustomChipInputChanged,
                onApplyCustomChip = viewModel::applyCustomChip,
              )
              NumberBettingBoard(
                numberBets = state.numberBets,
                evenBet = state.evenBet,
                oddBet = state.oddBet,
                redBet = state.redBet,
                blackBet = state.blackBet,
                rangeBets = state.rangeBets,
                winningNumberHighlight = winningHighlight,
                canUndo = state.betStack.isNotEmpty(),
                hasAnyBet = state.totalBet > 0L,
                canRepeatLastBet = state.lastCompletedBetSnapshot?.isNotEmpty == true,
                isBettingLocked = state.isBettingLocked,
                strings = state.strings,
                onPlaceNumberBet = viewModel::placeNumberBet,
                onPlaceEvenBet = viewModel::placeEvenBet,
                onPlaceOddBet = viewModel::placeOddBet,
                onPlaceRedBet = viewModel::placeRedBet,
                onPlaceBlackBet = viewModel::placeBlackBet,
                onPlaceRangeBet = viewModel::placeRangeBet,
                onUndo = viewModel::undoLastBet,
                onClearBets = viewModel::clearAllBets,
                onRepeatLastBet = viewModel::repeatLastBet,
              )
              Spacer(modifier = Modifier.height(8.dp))
            }
          }
        }
      } else {
        // Single-Viewport Portrait Mobile Layout (100vh / Zero Vertical Scroll Required)
        Column(
          modifier =
            Modifier.fillMaxSize()
              .padding(innerPadding)
              .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
              .padding(horizontal = 8.dp, vertical = 4.dp),
          verticalArrangement = Arrangement.spacedBy(5.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          ReconnectStatusBanner(
            isOffline = state.isOffline,
            strings = state.strings,
            onRetrySync = { viewModel.refreshLiveSyncNow(showRestoredToast = true) },
          )

          AnnouncementTickerBanner(
            announcementText = state.announcementText,
            strings = state.strings,
          )

          state.latestDeclaredResult?.let { official ->
            OfficialWinningResultStrip(
              official = official,
              modifier = Modifier.widthIn(max = 540.dp),
            )
          }

          // 1. Slim Top Bar (Wallet Balance Left + Mute + Admin + Settings ⚙️ Right)
          CompactPlayerTopBar(
            walletBalance = state.walletBalance,
            liveBalance = state.cloudWalletBalance,
            winningCoins = state.winningCoins,
            isMuted = state.isMuted,
            strings = state.strings,
            onToggleMute = viewModel::toggleMute,
            onOpenAdminPanel = { showAdminPanelSheet = true },
            onOpenSettings = { showSettingsDialog = true },
            onLogout = handleSignOut,
            modifier = Modifier.widthIn(max = 540.dp),
          )

          // 3. Upper-Middle Section: Live Wheel / Result & 30s Countdown Timer
          CompactLiveResultAndTimerCard(
            currentRoundNumber = state.currentRoundNumber,
            roundSecondsRemaining = state.roundSecondsRemaining,
            roundDurationSeconds = roundDurationSeconds,
            resultHoldSecondsRemaining = state.resultHoldSecondsRemaining,
            pendingWinningNumber = state.pendingWinningNumber,
            isSpinning = state.isSpinning,
            isLast5SecondsLocked = state.isLast5SecondsLocked,
            lastOutcome = state.lastOutcome,
            history = state.history,
            lockedNumbers = state.lockedNumbers,
            globalLiveResult = state.globalLiveResult,
            strings = state.strings,
            driveSpinAnimation = !showExpandedWheelOverlay,
            onPocketTick = viewModel::onWheelPocketTick,
            onSpinFinished = viewModel::completeSpin,
            modifier = Modifier.widthIn(max = 540.dp),
          )

          // 4. Lower-Middle Section: Compact Betting Panel (Chips + 0 + 6x6 Grid + Outside Bets)
          CompactBettingPanel(
            selectedChip = state.selectedChip,
            customChipInput = state.customChipInput,
            numberBets = state.numberBets,
            evenBet = state.evenBet,
            oddBet = state.oddBet,
            redBet = state.redBet,
            blackBet = state.blackBet,
            rangeBets = state.rangeBets,
            winningNumberHighlight = winningHighlight,
            canUndo = state.betStack.isNotEmpty(),
            hasAnyBet = state.totalBet > 0L,
            canRepeatLastBet = state.lastCompletedBetSnapshot?.isNotEmpty == true,
            isBettingLocked = state.isBettingLocked,
            strings = state.strings,
            onSelectChip = viewModel::selectChip,
            onCustomInputChanged = viewModel::onCustomChipInputChanged,
            onApplyCustomChip = viewModel::applyCustomChip,
            onPlaceNumberBet = viewModel::placeNumberBet,
            onPlaceEvenBet = viewModel::placeEvenBet,
            onPlaceOddBet = viewModel::placeOddBet,
            onPlaceRedBet = viewModel::placeRedBet,
            onPlaceBlackBet = viewModel::placeBlackBet,
            onPlaceRangeBet = viewModel::placeRangeBet,
            onUndo = viewModel::undoLastBet,
            onClearBets = viewModel::clearAllBets,
            onRepeatLastBet = viewModel::repeatLastBet,
            modifier = Modifier.weight(1f).widthIn(max = 540.dp),
          )
        }
      }
    }

    ExpandedSpinWheelOverlay(
      visible = showExpandedWheelOverlay,
      roundNumber = state.currentRoundNumber,
      isSpinning = state.isSpinning,
      pendingWinningNumber = state.pendingWinningNumber,
      outcome = state.lastOutcome,
      isMuted = state.isMuted,
      strings = state.strings,
      onToggleMute = viewModel::toggleMute,
      onPocketTick = viewModel::onWheelPocketTick,
      onSpinFinished = viewModel::completeSpin,
    )

    ConfettiOverlay(burstId = state.confettiBurstId)

    if (state.isMaintenanceActive) {
      MaintenanceModeOverlay(
        customMessage = state.liveRoundSettings?.maintenanceMessage.orEmpty(),
        strings = state.strings,
      )
    }

    if (showSettingsDialog) {
      PlayerSettingsModalDialog(
        playerName = state.effectivePlayerName,
        liveBalance = state.cloudWalletBalance,
        winningCoins = state.winningCoins,
        totalAddedBalance = state.totalAddedWalletBalance,
        totalWithdrawn = state.totalWithdrawnWalletBalance,
        language = state.language,
        isMuted = state.isMuted,
        invitePayload = state.inviteSharePayload,
        strings = state.strings,
        onSelectLanguage = viewModel::setLanguage,
        onToggleMute = viewModel::toggleMute,
        onOpenHistory = { showMyHistoryDialog = true },
        onOpenAdminPanel = { showAdminPanelSheet = true },
        onCopyReferralLink = {
          InviteShareDispatcher.copyInviteLinkAndMessage(
            context = context,
            payload = state.inviteSharePayload,
            copiedMessage = state.strings.inviteCopiedToast,
            onFeedback = viewModel::notifyApkStatus,
          )
        },
        onShareReferral = {
          InviteShareDispatcher.openSystemShareChooser(
            context = context,
            message = state.inviteSharePayload.message,
            chooserTitle = state.strings.shareChooserTitle,
            onFeedback = viewModel::notifyApkStatus,
          )
        },
        onLogout = handleSignOut,
        onDismiss = { showSettingsDialog = false },
      )
    }

    if (showMyHistoryDialog) {
      MyHistoryTransactionsDialog(
        sessionBets = state.sessionBets,
        recentSpins = state.recentSpins,
        transactions = state.myTransactions,
        strings = state.strings,
        onDismiss = { showMyHistoryDialog = false },
      )
    }

    if (showAdminPanelSheet) {
      BackHandler { showAdminPanelSheet = false }
      PlayerLedgerSheet(
        players = state.lmPlayers,
        activePlayerId = state.activePlayerId,
        isBusy = state.isLedgerBusy,
        ledgerNotice = state.ledgerNotice,
        roundAnalytics = state.roundAnalytics,
        liveRoundSettings = state.liveRoundSettings,
        recentSpins = state.recentSpins,
        roundSecondsRemaining = state.roundSecondsRemaining,
        isSpinning = state.isSpinning,
        isMonitorBusy = state.isMonitorBusy,
        monitorNotice = state.adminMonitorNotice,
        isAdminUnlocked = state.isAdminUnlocked,
        currentAdminId = state.adminId,
        isUsingDefaultAdminCreds = state.isUsingDefaultAdminCreds,
        isAdminAuthBusy = state.isAdminAuthBusy,
        adminAuthNotice = state.adminAuthNotice,
        isAdminAuthError = state.isAdminAuthError,
        adminAuthErrorToken = state.adminAuthErrorToken,
        userStatusCounts = state.userStatusCounts,
        statusEvaluationEpochMs = state.statusEvaluationEpochMs,
        playerStatusFilter = state.playerStatusFilter,
        appRelease = state.appRelease,
        isApkSettingsBusy = state.isApkSettingsBusy,
        apkSettingsNotice = state.apkSettingsNotice,
        isApkSettingsError = state.isApkSettingsError,
        isGameSettingsBusy = state.isGameSettingsBusy,
        gameSettingsNotice = state.gameSettingsNotice,
        isGameSettingsError = state.isGameSettingsError,
        activePlayerName = state.effectivePlayerName,
        currentSessionId = state.currentSessionId,
        sessionBets = state.sessionBets,
        sessionBetTotals = state.sessionBetTotals,
        latestDeclaredResult = state.latestDeclaredResult,
        onDeclareLatestResult = viewModel::declareLatestColorResult,
        onLogoutPlayerSession = handleSignOut,
        strings = state.strings,
        onCreatePlayer = viewModel::createPlayerInLedger,
        onSelectActivePlayer = viewModel::selectActivePlayer,
        onDeposit = viewModel::depositToPlayer,
        onWithdraw = viewModel::withdrawFromPlayer,
        onSettleToZero = viewModel::settlePlayerToZero,
        onDismissNotice = viewModel::clearLedgerNotice,
        onLockWinningNumber = viewModel::lockWinningNumber,
        onResetToAutoMode = viewModel::resetToAutoMode,
        onDismissMonitorNotice = viewModel::clearAdminMonitorNotice,
        onUnlockAdminPanel = viewModel::unlockAdminPanel,
        onLockAdminPanel = viewModel::lockAdminPanel,
        onUpdateAdminCredentials = viewModel::updateAdminCredentials,
        onDismissAdminAuthNotice = viewModel::clearAdminAuthNotice,
        onSelectPlayerStatusFilter = viewModel::setPlayerStatusFilter,
        onSaveApkRelease = viewModel::saveApkReleaseSettings,
        onDismissApkNotice = viewModel::clearApkSettingsNotice,
        onSaveGameSettings = viewModel::saveGameControlSettings,
        onDismissGameSettingsNotice = viewModel::clearGameSettingsNotice,
        onDismiss = { showAdminPanelSheet = false },
      )
    }
  }
}

@Composable
private fun OfficialWinningResultStrip(
  official: com.example.model.OfficialWinningResult,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = VelvetCard,
    modifier =
      modifier
        .fillMaxWidth()
        .border(1.dp, GoldBright.copy(alpha = 0.65f), RoundedCornerShape(10.dp)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "📢 ${official.announcementTitle} • Period #${official.periodId}",
          style = androidx.compose.material3.MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = GoldBright,
        )
        Text(
          text = "Winning Number: ${official.winningNumber}",
          style =
            androidx.compose.material3.MaterialTheme.typography.labelMedium.copy(
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 12.sp,
            ),
          color = CreamText,
        )
      }
      AnnouncementColourBadges(winningColour = official.winningColour)
    }
  }
}
