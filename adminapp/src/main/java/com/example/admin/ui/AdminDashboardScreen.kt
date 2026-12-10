package com.example.admin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.admin.R
import com.example.admin.data.AdminDomainRules
import com.example.admin.ui.components.AdminMonitorTab
import com.example.admin.ui.components.AdminPlayersTab
import com.example.admin.ui.components.AdminSettingsTab
import com.example.admin.ui.theme.CinzelFontFamily
import com.example.admin.ui.theme.CreamText
import com.example.admin.ui.theme.CrimsonBright
import com.example.admin.ui.theme.CrimsonTileDark
import com.example.admin.ui.theme.EmeraldBright
import com.example.admin.ui.theme.EmeraldFelt
import com.example.admin.ui.theme.EmeraldFeltDark
import com.example.admin.ui.theme.GoldBright
import com.example.admin.ui.theme.JetBrainsMonoFontFamily
import com.example.admin.ui.theme.MutedGoldText
import com.example.admin.ui.theme.RoyalGold
import com.example.admin.ui.theme.RoyalVelvetBlack
import com.example.admin.ui.theme.SlateBorder
import com.example.admin.ui.theme.VelvetCard
import com.example.admin.ui.theme.VelvetElevated
import com.example.admin.viewmodel.AdminUiState
import com.example.admin.viewmodel.AdminViewModel

@Composable
fun AdminDashboardScreen(
  state: AdminUiState,
  viewModel: AdminViewModel,
) {
  var selectedTab by rememberSaveable { mutableIntStateOf(0) }
  val context = LocalContext.current

  LaunchedEffect(state.dashboardNotice) {
    val msg = state.dashboardNotice
    if (!msg.isNullOrBlank()) {
      Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }
  }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(listOf(RoyalVelvetBlack, EmeraldFeltDark.copy(alpha = 0.72f), RoyalVelvetBlack))
        )
  ) {
    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.TopCenter,
      ) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .widthIn(max = 880.dp)
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 14.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          // Header Card
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = VelvetCard,
            modifier =
              Modifier.fillMaxWidth()
                .border(1.dp, RoyalGold.copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                  imageVector = Icons.Filled.AdminPanelSettings,
                  contentDescription = null,
                  tint = GoldBright,
                  modifier = Modifier.size(28.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                  Text(
                    text = "LOCAL MAHARASHTRA",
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
                    text =
                      if (state.isCloudConnected) "● Firebase RTDB Live Sync"
                      else if (state.firebaseDbUrl.isNotBlank()) "⚠ Sync Issue (Tap Refresh)"
                      else "○ Local Mode (Add RTDB URL in Settings)",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.isCloudConnected) EmeraldBright else MutedGoldText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }

              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                  onClick = { viewModel.syncFromRemote(silent = false) },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_sync_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Sync,
                    contentDescription = stringResource(R.string.cd_sync_now),
                    tint = GoldBright,
                  )
                }
                IconButton(
                  onClick = { selectedTab = 2 },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_header_settings_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.cd_open_settings),
                    tint = if (selectedTab == 2) EmeraldBright else GoldBright,
                  )
                }
                OutlinedButton(
                  onClick = viewModel::logout,
                  shape = RoundedCornerShape(10.dp),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_logout_button"),
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = "Logout Admin",
                    tint = CrimsonBright,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Logout", color = CrimsonBright, fontWeight = FontWeight.Bold)
                }
              }
            }
          }

          // Notice Banner
          if (!state.dashboardNotice.isNullOrBlank()) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (state.isDashboardError) CrimsonTileDark else EmeraldFelt,
              modifier =
                Modifier.fillMaxWidth()
                  .border(
                    1.dp,
                    if (state.isDashboardError) CrimsonBright else EmeraldBright,
                    RoundedCornerShape(12.dp),
                  ),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = state.dashboardNotice,
                  style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                  color = CreamText,
                  modifier = Modifier.weight(1f),
                )
                IconButton(
                  onClick = viewModel::clearDashboardNotice,
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_dismiss_notice),
                    tint = MutedGoldText,
                  )
                }
              }
            }
          }

          // Live Dashboard & Analytics KPI Cards
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            KpiCounterCard(
              label = "🟢 Online Users",
              value = "${state.analyticsSummary.onlineUsersCount} / ${state.userStatusCounts.totalIds}",
              valueColor = EmeraldBright,
              borderColor = EmeraldBright.copy(alpha = 0.55f),
              modifier = Modifier.weight(1f).testTag("kpi_online_users"),
            )
            KpiCounterCard(
              label = "🪙 Total Coins Bet (Current Round)",
              value = AdminDomainRules.formatPts(state.analyticsSummary.currentRoundCollectedCoins),
              valueColor = GoldBright,
              borderColor = RoyalGold.copy(alpha = 0.55f),
              modifier = Modifier.weight(1f).testTag("kpi_round_collected"),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            KpiCounterCard(
              label = "📊 Total Coins Bet (All-Time)",
              value = AdminDomainRules.formatPts(state.analyticsSummary.allTimeTotalCoinsBet),
              valueColor = GoldBright,
              borderColor = RoyalGold.copy(alpha = 0.45f),
              modifier = Modifier.weight(1f).testTag("kpi_all_time_bet"),
            )
            KpiCounterCard(
              label = "Paid Out Today",
              value = AdminDomainRules.formatRupees(state.analyticsSummary.totalPaidOutTodayCoins),
              valueColor = CrimsonBright,
              borderColor = CrimsonBright.copy(alpha = 0.45f),
              modifier = Modifier.weight(1f).testTag("kpi_paid_out_today"),
            )
          }
          val netToday = state.analyticsSummary.netProfitLossTodayCoins
          KpiCounterCard(
            label = "Net Admin P/L Today",
            value = AdminDomainRules.formatRupees(netToday),
            valueColor = if (netToday >= 0L) EmeraldBright else CrimsonBright,
            borderColor = (if (netToday >= 0L) EmeraldBright else CrimsonBright).copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth().testTag("kpi_net_pl_today"),
          )

          // 3-Tab Switcher
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(VelvetElevated)
                .border(1.dp, RoyalGold.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            DashboardTabButton(
              label = "Monitor",
              icon = Icons.Filled.Analytics,
              selected = selectedTab == 0,
              onClick = { selectedTab = 0 },
              modifier = Modifier.weight(1f).testTag("admin_tab_monitor"),
            )
            DashboardTabButton(
              label = "Players",
              icon = Icons.Filled.AccountBalance,
              selected = selectedTab == 1,
              onClick = { selectedTab = 1 },
              modifier = Modifier.weight(1f).testTag("admin_tab_players"),
            )
            DashboardTabButton(
              label = "Settings",
              icon = Icons.Filled.Settings,
              selected = selectedTab == 2,
              onClick = { selectedTab = 2 },
              modifier = Modifier.weight(1f).testTag("admin_tab_settings"),
            )
          }

          when (selectedTab) {
            0 ->
              AdminMonitorTab(
                settings = state.settings,
                roundSecondsRemaining = state.roundSecondsRemaining,
                spinSecondsRemaining = state.spinSecondsRemaining,
                displayedRoundNumber = state.displayedRoundNumber,
                isPhase2SpinningOrResult = state.isPhase2SpinningOrResult,
                roundPhase = state.roundPhase,
                topBetNumbers = state.topBetNumbers,
                excludedBetNumbers = state.excludedBetNumbers,
                activeSessionHistories = state.activeSessionHistories,
                selectedSessionPlayerId = state.selectedSessionPlayerId,
                onSelectSessionPlayerFilter = viewModel::selectSessionPlayerFilter,
                recentSpins = state.recentSpins,
                latestResult = state.latestResult,
                onDeclareLatestResult = viewModel::declareLatestColorResult,
                onLockWinningNumber = viewModel::lockWinningNumber,
                onResetToAutoMode = viewModel::resetToAutoMode,
                onRemoveLockedNumber = viewModel::removeLockedNumber,
              )
            1 ->
              AdminPlayersTab(
                players = state.players,
                counts = state.userStatusCounts,
                filter = state.playerFilter,
                searchQuery = state.playerSearchQuery,
                evaluationEpochMs = state.evaluationEpochMs,
                isCreateUserDialogOpen = state.isCreateUserDialogOpen,
                isCreatingUser = state.isCreatingUser,
                createUserDialogError = state.createUserDialogError,
                createUserSuccessMessage = state.createUserSuccessMessage,
                passwordResetPlayer = state.passwordResetPlayer,
                isResettingPassword = state.isResettingPassword,
                passwordResetError = state.passwordResetError,
                deleteConfirmPlayer = state.deleteConfirmPlayer,
                isDeletingUser = state.isDeletingUser,
                deleteUserError = state.deleteUserError,
                onSelectFilter = viewModel::setPlayerFilter,
                onSearchQueryChange = viewModel::setPlayerSearchQuery,
                onOpenCreateUserDialog = viewModel::openCreateUserDialog,
                onDismissCreateUserDialog = viewModel::dismissCreateUserDialog,
                onCreatePlayer = viewModel::createPlayer,
                onTogglePlayerStatus = viewModel::togglePlayerStatus,
                onOpenResetPassword = viewModel::openResetPasswordDialog,
                onDismissResetPassword = viewModel::dismissResetPasswordDialog,
                onConfirmResetPassword = viewModel::confirmResetUserPassword,
                onForceLogoutUser = viewModel::forceLogoutUser,
                onRequestDeletePlayer = viewModel::requestDeletePlayer,
                onDismissDeletePlayer = viewModel::dismissDeletePlayerDialog,
                onConfirmDeletePlayer = viewModel::confirmDeletePlayer,
                onDeposit = { id, amt -> viewModel.adjustBalance(id, amt, isDeposit = true) },
                onWithdraw = { id, amt -> viewModel.adjustBalance(id, amt, isDeposit = false) },
                onSettleToZero = viewModel::settleToZero,
              )
            else ->
              AdminSettingsTab(
                firebaseDbUrl = state.firebaseDbUrl,
                firebaseAuthToken = state.firebaseAuthToken,
                isCloudConnected = state.isCloudConnected,
                settings = state.settings,
                appRelease = state.appRelease,
                paymentInfo = state.paymentInfo,
                currentAdminId = state.adminId,
                onSaveFirebaseConfig = viewModel::saveFirebaseConfig,
                onSaveGameSettings = viewModel::saveGameControlSettings,
                onPublishAnnouncement = viewModel::publishAnnouncement,
                onClearAnnouncement = viewModel::clearAnnouncement,
                onSavePaymentAndAppInfo = viewModel::savePaymentAndAppInfo,
                onUpdateAdminCreds = viewModel::updateAdminCredentials,
              )
          }

          Spacer(modifier = Modifier.height(12.dp))
        }
      }
    }
  }
}

@Composable
private fun KpiCounterCard(
  label: String,
  value: String,
  valueColor: Color,
  borderColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = VelvetCard,
    modifier = modifier.border(1.dp, borderColor, RoundedCornerShape(12.dp)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MutedGoldText,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = value,
        style =
          MaterialTheme.typography.titleLarge.copy(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 22.sp,
          ),
        color = valueColor,
      )
    }
  }
}

@Composable
private fun DashboardTabButton(
  label: String,
  icon: ImageVector,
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
        .padding(horizontal = 8.dp),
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
        MaterialTheme.typography.labelMedium.copy(
          fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
        ),
      color = if (selected) RoyalVelvetBlack else MutedGoldText,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
