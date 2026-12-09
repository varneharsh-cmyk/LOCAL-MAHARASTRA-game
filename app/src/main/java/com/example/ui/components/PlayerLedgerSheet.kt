package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.LiveRoundSettings
import com.example.data.LmPlayer
import com.example.data.SpinRecord
import com.example.model.AppReleaseInfo
import com.example.model.LiveRoundAnalytics
import com.example.model.LocalizedStrings
import com.example.model.OfficialWinningResult
import com.example.model.RouletteRules
import com.example.model.SessionBetRecord
import com.example.model.SessionBetTotals
import com.example.model.UserStatusCounts
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.CreamText
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldFelt
import com.example.ui.theme.EmeraldFeltDark
import com.example.ui.theme.GoldBright
import com.example.ui.theme.MutedGoldText
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalVelvetBlack
import com.example.ui.theme.VelvetCard
import com.example.ui.theme.VelvetElevated
import com.example.viewmodel.PlayerStatusFilter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerLedgerSheet(
  players: List<LmPlayer>,
  activePlayerId: String?,
  isBusy: Boolean,
  ledgerNotice: String?,
  roundAnalytics: LiveRoundAnalytics,
  liveRoundSettings: LiveRoundSettings?,
  recentSpins: List<SpinRecord>,
  roundSecondsRemaining: Int,
  isSpinning: Boolean,
  isMonitorBusy: Boolean,
  monitorNotice: String?,
  isAdminUnlocked: Boolean,
  currentAdminId: String,
  isUsingDefaultAdminCreds: Boolean,
  isAdminAuthBusy: Boolean,
  adminAuthNotice: String?,
  isAdminAuthError: Boolean,
  adminAuthErrorToken: Long = 0L,
  userStatusCounts: UserStatusCounts,
  statusEvaluationEpochMs: Long,
  playerStatusFilter: PlayerStatusFilter,
  appRelease: AppReleaseInfo,
  isApkSettingsBusy: Boolean,
  apkSettingsNotice: String?,
  isApkSettingsError: Boolean,
  isGameSettingsBusy: Boolean,
  gameSettingsNotice: String?,
  isGameSettingsError: Boolean,
  activePlayerName: String? = null,
  currentSessionId: String = "",
  sessionBets: List<SessionBetRecord> = emptyList(),
  sessionBetTotals: SessionBetTotals = SessionBetTotals(),
  onLogoutPlayerSession: () -> Unit = {},
  strings: LocalizedStrings,
  onCreatePlayer: (String, String) -> Unit,
  onSelectActivePlayer: (String) -> Unit,
  onDeposit: (playerId: String, rawAmount: String) -> Unit,
  onWithdraw: (playerId: String, rawAmount: String) -> Unit,
  onSettleToZero: (playerId: String) -> Unit,
  onDismissNotice: () -> Unit,
  onLockWinningNumber: (String) -> Unit,
  onResetToAutoMode: () -> Unit,
  onDismissMonitorNotice: () -> Unit,
  onUnlockAdminPanel: (adminId: String, password: String) -> Unit,
  onLockAdminPanel: () -> Unit,
  onUpdateAdminCredentials: (newAdminId: String, newPassword: String) -> Unit,
  onDismissAdminAuthNotice: () -> Unit,
  latestDeclaredResult: OfficialWinningResult? = null,
  onDeclareLatestResult: (Int) -> Unit = {},
  onSelectPlayerStatusFilter: (PlayerStatusFilter) -> Unit,
  onSaveApkRelease: (apkUrl: String, appVersion: String) -> Unit,
  onDismissApkNotice: () -> Unit,
  onSaveGameSettings: (maintenanceMode: Boolean, maintenanceMessage: String, roundDurationSeconds: Int) -> Unit,
  onDismissGameSettingsNotice: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var selectedTab by remember { mutableIntStateOf(0) }
  var newUsername by remember { mutableStateOf("") }
  var newInitialCoins by remember { mutableStateOf("0") }
  val amountInputs = remember { mutableStateMapOf<String, String>() }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = RoyalVelvetBlack,
    contentColor = CreamText,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 16.dp)
          .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Filled.AccountBalance,
            contentDescription = null,
            tint = GoldBright,
            modifier = Modifier.size(26.dp),
          )
          Spacer(modifier = Modifier.width(10.dp))
          Column {
            Text(
              text = strings.ledgerTitle,
              style =
                MaterialTheme.typography.titleMedium.copy(
                  fontFamily = CinzelFontFamily,
                  fontWeight = FontWeight.Bold,
                ),
              color = GoldBright,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = strings.ledgerSubtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MutedGoldText,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          if (isAdminUnlocked) {
            OutlinedButton(
              onClick = {
                selectedTab = 0
                onLockAdminPanel()
              },
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_lock_logout_button"),
            ) {
              Text(
                text = strings.lockLogoutButton,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = GoldBright,
              )
            }
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("close_ledger_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = stringResource(R.string.cd_open_ledger),
              tint = MutedGoldText,
            )
          }
        }
      }

      if (!isAdminUnlocked) {
        AdminLoginGateCard(
          isBusy = isAdminAuthBusy,
          authNotice = adminAuthNotice,
          isAuthError = isAdminAuthError,
          authErrorToken = adminAuthErrorToken,
          strings = strings,
          onUnlock = onUnlockAdminPanel,
          onDismissNotice = onDismissAdminAuthNotice,
        )
      } else {
        // Real-Time 3 KPI User Counter Cards at the top of Admin Dashboard
        AdminUserStatusCounterBar(
          counts = userStatusCounts,
          strings = strings,
        )

        // 3-Tab Super Admin Switcher (Live Monitor / Player Ledger / Settings)
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(VelvetElevated)
              .border(1.dp, RoyalGold.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
              .padding(4.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          AdminTabButton(
            label = strings.adminMonitorTab,
            icon = Icons.Filled.Analytics,
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            modifier = Modifier.weight(1f).testTag("admin_tab_monitor"),
          )
          AdminTabButton(
            label = strings.adminLedgerTab,
            icon = Icons.Filled.AccountBalance,
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            modifier = Modifier.weight(1f).testTag("admin_tab_ledger"),
          )
          AdminTabButton(
            label = strings.adminSettingsTab,
            icon = Icons.Filled.Settings,
            selected = selectedTab == 2,
            onClick = { selectedTab = 2 },
            modifier = Modifier.weight(0.85f).testTag("admin_tab_settings"),
          )
        }

        if (selectedTab == 0) {
          AdminMonitorContent(
            roundAnalytics = roundAnalytics,
            liveRoundSettings = liveRoundSettings,
            recentSpins = recentSpins,
            roundSecondsRemaining = roundSecondsRemaining,
            isSpinning = isSpinning,
            isMonitorBusy = isMonitorBusy,
            monitorNotice = monitorNotice,
            strings = strings,
            activePlayerName = activePlayerName,
            currentSessionId = currentSessionId,
            sessionBets = sessionBets,
            sessionBetTotals = sessionBetTotals,
            latestDeclaredResult = latestDeclaredResult,
            onDeclareLatestResult = onDeclareLatestResult,
            onLogoutPlayerSession = onLogoutPlayerSession,
            onLockWinningNumber = onLockWinningNumber,
            onResetToAutoMode = onResetToAutoMode,
            onDismissNotice = onDismissMonitorNotice,
          )
        } else if (selectedTab == 2) {
          Column(
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            AdminGameSettingsCard(
              liveRoundSettings = liveRoundSettings,
              isBusy = isGameSettingsBusy,
              notice = gameSettingsNotice,
              isError = isGameSettingsError,
              strings = strings,
              onSaveGameSettings = onSaveGameSettings,
              onDismissNotice = onDismissGameSettingsNotice,
            )
            AdminApkReleaseSettingsCard(
              appRelease = appRelease,
              isBusy = isApkSettingsBusy,
              notice = apkSettingsNotice,
              isError = isApkSettingsError,
              strings = strings,
              onSaveApkRelease = onSaveApkRelease,
              onDismissNotice = onDismissApkNotice,
            )
            AdminCredentialsSettingsContent(
              currentAdminId = currentAdminId,
              isUsingDefaultCreds = isUsingDefaultAdminCreds,
              isBusy = isAdminAuthBusy,
              authNotice = adminAuthNotice,
              isAuthError = isAdminAuthError,
              strings = strings,
              onSaveCredentials = onUpdateAdminCredentials,
              onLockAdminPanel = onLockAdminPanel,
              onDismissNotice = onDismissAdminAuthNotice,
            )
          }
        } else {
        // Security & Admin-Controlled Balance Badge
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(EmeraldFeltDark.copy(alpha = 0.7f))
              .border(1.dp, EmeraldBright.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
              .padding(horizontal = 10.dp, vertical = 7.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Filled.VerifiedUser,
            contentDescription = null,
            tint = EmeraldBright,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = strings.ledgerSecurityNote,
            style = MaterialTheme.typography.labelMedium,
            color = CreamText,
          )
        }

        if (!ledgerNotice.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = EmeraldFelt,
            modifier =
              Modifier.fillMaxWidth()
                .border(1.dp, GoldBright.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                .testTag("ledger_notice_banner"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = ledgerNotice,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = GoldBright,
                modifier = Modifier.weight(1f),
              )
              IconButton(
                onClick = onDismissNotice,
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(
                  imageVector = Icons.Filled.Close,
                  contentDescription = null,
                  tint = MutedGoldText,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }

        // Create New Player ID Box
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = VelvetCard,
          modifier =
            Modifier.fillMaxWidth()
              .border(1.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = newUsername,
              onValueChange = { if (it.length <= 32) newUsername = it },
              singleLine = true,
              enabled = !isBusy,
              placeholder = {
                Text(
                  text = strings.playerUsernameHint,
                  color = MutedGoldText.copy(alpha = 0.7f),
                  style = MaterialTheme.typography.bodyMedium,
                )
              },
              colors =
                OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = GoldBright,
                  unfocusedBorderColor = RoyalGold.copy(alpha = 0.4f),
                  focusedTextColor = CreamText,
                  unfocusedTextColor = CreamText,
                  cursorColor = GoldBright,
                  focusedContainerColor = VelvetElevated,
                  unfocusedContainerColor = VelvetElevated,
                ),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().testTag("ledger_username_input"),
            )

            OutlinedTextField(
              value = newInitialCoins,
              onValueChange = { raw -> newInitialCoins = raw.filter { it.isDigit() }.take(8) },
              singleLine = true,
              enabled = !isBusy,
              label = { Text("Initial Coins Balance (Default 0)", color = MutedGoldText) },
              colors =
                OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = GoldBright,
                  unfocusedBorderColor = RoyalGold.copy(alpha = 0.4f),
                  focusedTextColor = CreamText,
                  unfocusedTextColor = CreamText,
                  cursorColor = GoldBright,
                  focusedContainerColor = VelvetElevated,
                  unfocusedContainerColor = VelvetElevated,
                ),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().testTag("ledger_initial_coins_input"),
            )

            Button(
              onClick = {
                val submitted = newUsername
                val coinsSubmitted = newInitialCoins.ifBlank { "0" }
                onCreatePlayer(submitted, coinsSubmitted)
                if (submitted.trim().length in 2..32) {
                  newUsername = ""
                  newInitialCoins = "0"
                }
              },
              enabled = !isBusy,
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = RoyalGold,
                  contentColor = RoyalVelvetBlack,
                ),
              shape = RoundedCornerShape(12.dp),
              modifier =
                Modifier.fillMaxWidth()
                  .height(48.dp)
                  .testTag("ledger_create_player_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.PersonAdd,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = strings.createPlayerButton,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
              )
            }
          }
        }

        // Status Filter Row (All / Live Only / Offline Only)
        PlayerStatusFilterRow(
          selectedFilter = playerStatusFilter,
          counts = userStatusCounts,
          strings = strings,
          onSelectFilter = onSelectPlayerStatusFilter,
        )

        val filteredPlayers =
          remember(players, playerStatusFilter, statusEvaluationEpochMs) {
            when (playerStatusFilter) {
              PlayerStatusFilter.ALL -> players
              PlayerStatusFilter.LIVE_ONLY ->
                players.filter {
                  RouletteRules.isPlayerLive(it.lastActive?.toDate()?.time, statusEvaluationEpochMs)
                }
              PlayerStatusFilter.OFFLINE_ONLY ->
                players.filter {
                  !RouletteRules.isPlayerLive(it.lastActive?.toDate()?.time, statusEvaluationEpochMs)
                }
            }
          }

        // Player Accounts List
        if (filteredPlayers.isEmpty()) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(VelvetElevated)
                .border(1.dp, RoyalGold.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
                .padding(20.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text =
                if (players.isEmpty()) strings.ledgerEmptyHint
                else strings.noFilteredPlayersHint,
              style = MaterialTheme.typography.bodyMedium,
              color = MutedGoldText,
            )
          }
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 8.dp),
          ) {
            items(filteredPlayers, key = { it.id }) { player ->
              val currentInput = amountInputs[player.id] ?: ""
              val lastActiveMs = player.lastActive?.toDate()?.time
              val isLive = RouletteRules.isPlayerLive(lastActiveMs, statusEvaluationEpochMs)
              val lastSeenLabel =
                RouletteRules.formatLastSeenRelative(lastActiveMs, statusEvaluationEpochMs)
                  .ifEmpty { strings.lastSeenNever }
              PlayerLedgerCard(
                player = player,
                isActive = player.id == activePlayerId,
                isLive = isLive,
                lastSeenLabel = lastSeenLabel,
                amountInput = currentInput,
                isBusy = isBusy,
                strings = strings,
                onAmountChanged = { raw ->
                  amountInputs[player.id] = raw.filter { it.isDigit() }.take(8)
                },
                onSelectActive = { onSelectActivePlayer(player.id) },
                onDeposit = {
                  onDeposit(player.id, currentInput)
                  if ((currentInput.toLongOrNull() ?: 0L) > 0L) {
                    amountInputs[player.id] = ""
                  }
                },
                onWithdraw = {
                  onWithdraw(player.id, currentInput)
                  if ((currentInput.toLongOrNull() ?: 0L) in 1L..player.balance) {
                    amountInputs[player.id] = ""
                  }
                },
                onSettleToZero = { onSettleToZero(player.id) },
              )
            }
          }
        }
      }
      }
    }
  }
}

@Composable
private fun AdminTabButton(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .height(48.dp)
        .clip(RoundedCornerShape(9.dp))
        .background(
          if (selected) Brush.horizontalGradient(listOf(RoyalGold, GoldBright))
          else Brush.horizontalGradient(listOf(VelvetElevated, VelvetElevated))
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (selected) RoyalVelvetBlack else MutedGoldText,
      modifier = Modifier.size(17.dp),
    )
    Spacer(modifier = Modifier.width(6.dp))
    Text(
      text = label,
      style =
        MaterialTheme.typography.labelLarge.copy(
          fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
          fontSize = 13.sp,
        ),
      color = if (selected) RoyalVelvetBlack else MutedGoldText,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
