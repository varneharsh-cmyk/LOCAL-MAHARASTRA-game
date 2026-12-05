package com.example.ui

import androidx.compose.foundation.background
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.AdminAuthStore
import com.example.data.CasinoFirestoreRepository
import com.example.model.RouletteRules
import com.example.ui.components.AnnouncementTickerBanner
import com.example.ui.components.CasinoTopHeader
import com.example.ui.components.ChipSelectorSection
import com.example.ui.components.ConfettiOverlay
import com.example.ui.components.InviteFriendsCard
import com.example.ui.components.InviteShareDispatcher
import com.example.ui.components.LiveRoundCountdownBanner
import com.example.ui.components.MaintenanceModeOverlay
import com.example.ui.components.MyHistoryTransactionsDialog
import com.example.ui.components.NumberBettingBoard
import com.example.ui.components.PayoutCalculatorAndSpinFooter
import com.example.ui.components.PlayerLedgerSheet
import com.example.ui.components.ReconnectStatusBanner
import com.example.ui.components.RouletteWheelSection
import com.example.ui.components.StickyApkDownloadBanner
import com.example.ui.components.TopLast10ResultsStrip
import com.example.ui.components.WalletAndHistorySection
import com.example.ui.components.triggerAntiCacheApkDownload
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
  currentUserId: String,
  openAdminToken: Long = 0L,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  val viewModel: RouletteViewModel =
    viewModel(
      key = currentUserId,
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
              currentUserId = currentUserId,
              adminAuthRepository = AdminAuthStore(app.applicationContext),
            )
          }
        },
    )

  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  var showLedgerSheet by remember { mutableStateOf(false) }
  var showMyHistoryDialog by remember { mutableStateOf(false) }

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

  LaunchedEffect(openAdminToken) {
    if (openAdminToken > 0L) {
      showLedgerSheet = true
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
    signOutUser(credentialManager = credentialManager, scope = scope)
  }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(RoyalVelvetBlack, EmeraldFeltDark.copy(alpha = 0.72f), RoyalVelvetBlack)
          )
        )
  ) {
    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
      topBar = {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
              )
              .padding(horizontal = 12.dp, vertical = 6.dp),
          contentAlignment = Alignment.Center,
        ) {
          StickyApkDownloadBanner(
            appRelease = state.appRelease,
            strings = state.strings,
            onDownloadClick = {
              triggerAntiCacheApkDownload(
                context = context,
                appRelease = state.appRelease,
                strings = state.strings,
                onFeedback = viewModel::notifyApkStatus,
              )
            },
            modifier = Modifier.widthIn(max = 1140.dp),
          )
        }
      },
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
          onOpenHiddenAdmin = { showLedgerSheet = true },
        )
      },
    ) { innerPadding ->
      BoxWithConstraints(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        val isWideScreen = maxWidth >= 760.dp

        if (isWideScreen) {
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
              CasinoTopHeader(
                language = state.language,
                isMuted = state.isMuted,
                strings = state.strings,
                onSelectLanguage = viewModel::setLanguage,
                onToggleMute = viewModel::toggleMute,
                onSignOut = handleSignOut,
                onHiddenAdminTrigger = { showLedgerSheet = true },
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
                lastWinningNumber = state.lastOutcome?.winningNumber,
                strings = state.strings,
              )
              WalletAndHistorySection(
                walletBalance = state.walletBalance,
                activePlayerName = state.activePlayer?.username,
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
        } else {
          Column(
            modifier =
              Modifier.fillMaxWidth()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            CasinoTopHeader(
              language = state.language,
              isMuted = state.isMuted,
              strings = state.strings,
              onSelectLanguage = viewModel::setLanguage,
              onToggleMute = viewModel::toggleMute,
              onSignOut = handleSignOut,
              onHiddenAdminTrigger = { showLedgerSheet = true },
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
              lastWinningNumber = state.lastOutcome?.winningNumber,
              strings = state.strings,
            )

            WalletAndHistorySection(
              walletBalance = state.walletBalance,
              activePlayerName = state.activePlayer?.username,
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
              onPocketTick = viewModel::onWheelPocketTick,
              onSpinFinished = viewModel::completeSpin,
            )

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

            Spacer(modifier = Modifier.height(8.dp))
          }
        }
      }
    }

    ConfettiOverlay(burstId = state.confettiBurstId)

    if (state.isMaintenanceActive && !showLedgerSheet) {
      MaintenanceModeOverlay(
        customMessage = state.liveRoundSettings?.maintenanceMessage.orEmpty(),
        strings = state.strings,
        onOpenHiddenAdmin = { showLedgerSheet = true },
      )
    }

    if (showLedgerSheet) {
      PlayerLedgerSheet(
        players = state.lmPlayers,
        activePlayerId = state.activePlayer?.id,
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
        activePlayerName = state.activePlayer?.username,
        currentSessionId = state.currentSessionId,
        sessionBets = state.sessionBets,
        sessionBetTotals = state.sessionBetTotals,
        onLogoutPlayerSession = viewModel::logoutActivePlayerSession,
        strings = state.strings,
        onCreatePlayer = { username, initialCoins -> viewModel.createPlayer(username, initialCoins) },
        onSelectActivePlayer = viewModel::selectActivePlayer,
        onDeposit = { id, rawAmount ->
          viewModel.adjustPlayerBalance(playerId = id, rawAmount = rawAmount, isDeposit = true)
        },
        onWithdraw = { id, rawAmount ->
          viewModel.adjustPlayerBalance(playerId = id, rawAmount = rawAmount, isDeposit = false)
        },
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
        onDismiss = { showLedgerSheet = false },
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
  }
}
