package com.example.admin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.admin.data.ActiveSessionSummary
import com.example.admin.data.AdminDomainRules
import com.example.admin.data.AdminGameSettings
import com.example.admin.data.AdminSessionBet
import com.example.admin.data.AdminSpinRecord
import com.example.admin.data.LatestColorResult
import com.example.admin.data.NumberBetSummary
import com.example.admin.data.NumberColor
import com.example.admin.ui.adminFieldColors
import com.example.admin.ui.theme.AnnouncementGreen
import com.example.admin.ui.theme.AnnouncementRed
import com.example.admin.ui.theme.AnnouncementViolet
import com.example.admin.ui.theme.CreamText
import com.example.admin.ui.theme.CrimsonBright
import com.example.admin.ui.theme.CrimsonTile
import com.example.admin.ui.theme.CrimsonTileDark
import com.example.admin.ui.theme.EmeraldBright
import com.example.admin.ui.theme.EmeraldFelt
import com.example.admin.ui.theme.EmeraldFeltDark
import com.example.admin.ui.theme.GoldBright
import com.example.admin.ui.theme.GoldDeep
import com.example.admin.ui.theme.JetBrainsMonoFontFamily
import com.example.admin.ui.theme.MutedGoldText
import com.example.admin.ui.theme.RoyalGold
import com.example.admin.ui.theme.RoyalVelvetBlack
import com.example.admin.ui.theme.SlateTile
import com.example.admin.ui.theme.VelvetCard
import com.example.admin.ui.theme.VelvetElevated
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminMonitorTab(
  settings: AdminGameSettings,
  roundSecondsRemaining: Int,
  displayedRoundNumber: Long = settings.roundNumber,
  isPhase2SpinningOrResult: Boolean = false,
  topBetNumbers: List<NumberBetSummary>,
  excludedBetNumbers: List<Int> = emptyList(),
  activeSessionHistories: List<ActiveSessionSummary> = emptyList(),
  selectedSessionPlayerId: String? = null,
  onSelectSessionPlayerFilter: (String?) -> Unit = {},
  recentSpins: List<AdminSpinRecord>,
  latestResult: LatestColorResult? = null,
  onDeclareLatestResult: (Int) -> Unit = {},
  onLockWinningNumber: (String) -> Unit,
  onResetToAutoMode: () -> Unit,
  onRemoveLockedNumber: (Int) -> Unit = {},
) {
  var forcedNumberInput by remember(settings.forcedWinningNumber) {
    mutableStateOf(settings.forcedWinningNumber?.toString().orEmpty())
  }
  val activeLockedList =
    settings.lockedNumbers.ifEmpty {
      listOfNotNull(settings.forcedWinningNumber?.takeIf { it in 0..36 })
    }
  val isLockedMode =
    activeLockedList.isNotEmpty() || (settings.mode == "LOCKED" && settings.forcedWinningNumber != null)

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    AdminWinningAnnouncementCard(
      currentPeriodId = displayedRoundNumber,
      latestResult = latestResult,
      onDeclareLatestResult = onDeclareLatestResult,
    )

    // Live Round Status Card
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(1.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Round #$displayedRoundNumber • 24/7 AUTO",
              style = MaterialTheme.typography.titleMedium,
              color = GoldBright,
            )
            Text(
              text =
                if (!settings.gameEnabled || settings.maintenanceMode) "Game Paused / Maintenance"
                else if (isPhase2SpinningOrResult) "🎰 Spinning & Live Result Phase"
                else if (roundSecondsRemaining <= 5) "⏳ Final 5 Seconds — Hurry!"
                else "🟢 Accepting Live Player Bets",
              style = MaterialTheme.typography.bodySmall,
              color = MutedGoldText,
            )
          }
          val isUrgentOrSpin = isPhase2SpinningOrResult || roundSecondsRemaining <= 5
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (isUrgentOrSpin) CrimsonTileDark else EmeraldFelt,
            modifier =
              Modifier.border(
                1.dp,
                if (isUrgentOrSpin) CrimsonBright else EmeraldBright,
                RoundedCornerShape(10.dp),
              ),
          ) {
            Text(
              text = if (isPhase2SpinningOrResult) "SPIN" else "${roundSecondsRemaining}s",
              style =
                MaterialTheme.typography.titleLarge.copy(
                  fontFamily = JetBrainsMonoFontFamily,
                  fontWeight = FontWeight.ExtraBold,
                ),
              color = CreamText,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
          }
        }

        if (recentSpins.isNotEmpty()) {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "LAST 10:",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = GoldBright,
            )
            recentSpins.take(10).forEach { sp ->
              NumberBadgeCircle(number = sp.winningNumber, sizeDp = 28)
            }
          }
        }

        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (isLockedMode) CrimsonTileDark.copy(alpha = 0.7f) else VelvetElevated,
          modifier =
            Modifier.fillMaxWidth()
              .border(
                1.dp,
                if (isLockedMode) CrimsonBright else EmeraldBright.copy(alpha = 0.5f),
                RoundedCornerShape(10.dp),
              ),
        ) {
          Text(
            text =
              if (isLockedMode) "🔒 LOCKED MODE — Global Locked: ${activeLockedList.joinToString(", ") { "#$it" }}"
              else "🎲 24/7 AUTO RANDOM MODE (0–36)",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (isLockedMode) CreamText else EmeraldBright,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }
    }

    // Top 5 Most Bet Numbers (Pending in Current Round)
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(1.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "🔥 Live Top 5 Highest Bet Numbers (Current Round)",
          style = MaterialTheme.typography.titleSmall,
          color = GoldBright,
        )
        if (topBetNumbers.isEmpty()) {
          Text(
            text = "No pending number bets recorded for Round #$displayedRoundNumber yet.",
            style = MaterialTheme.typography.bodySmall,
            color = MutedGoldText,
          )
        } else {
          topBetNumbers.forEachIndexed { idx, item ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .background(VelvetElevated)
                  .padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                NumberBadgeCircle(number = item.number, sizeDp = 32)
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                  Text(
                    text = "#${idx + 1} Pick — Number ${item.number}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = CreamText,
                  )
                  Text(
                    text = "${item.bettorCount} distinct user(s)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedGoldText,
                  )
                }
              }
              Text(
                text = AdminDomainRules.formatPts(item.totalAmount),
                style =
                  MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                  ),
                color = GoldBright,
              )
            }
          }
        }
      }
    }

    // Forced Result Controller
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(1.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "Result Override Controller (0–36)",
          style = MaterialTheme.typography.titleSmall,
          color = GoldBright,
        )
        OutlinedTextField(
          value = forcedNumberInput,
          onValueChange = { raw ->
            forcedNumberInput = raw.filter { it.isDigit() }.take(2)
          },
          label = { Text("Force Winning Number (0–36)") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_force_number_input"),
        )
        Text(
          text =
            if (isLockedMode) {
              "⚡ Global Locked (${activeLockedList.joinToString(", ") { "#$it" }}) synced live to all active players until round finishes or cleared."
            } else if (excludedBetNumbers.isNotEmpty()) {
              "🛡️ Auto-Excluded from RNG (${excludedBetNumbers.size} user-bet): ${excludedBetNumbers.joinToString(", ")}"
            } else {
              "🎲 Regular Auto Mode: No pending single-number bets — all 0–36 eligible."
            },
          style = MaterialTheme.typography.bodySmall,
          color = if (isLockedMode) GoldBright else MutedGoldText,
          modifier = Modifier.testTag("admin_exclusion_status_text"),
        )
        if (activeLockedList.isNotEmpty()) {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("admin_global_locked_chips_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "🔒 Global Locked:",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = GoldBright,
            )
            activeLockedList.forEach { num ->
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = CrimsonTileDark,
                modifier =
                  Modifier
                    .border(1.dp, GoldBright.copy(alpha = 0.75f), RoundedCornerShape(999.dp))
                    .clickable { onRemoveLockedNumber(num) },
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    text = "#$num",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold),
                    color = CreamText,
                  )
                  Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Unlock number $num",
                    tint = GoldBright,
                    modifier = Modifier.size(14.dp),
                  )
                }
              }
            }
          }
        }
        Button(
          onClick = { onLockWinningNumber(forcedNumberInput) },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = CrimsonTile,
              contentColor = CreamText,
            ),
          shape = RoundedCornerShape(12.dp),
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .height(48.dp)
              .testTag("admin_lock_number_button"),
        ) {
          Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Lock Winning Number", fontWeight = FontWeight.Bold)
        }
        OutlinedButton(
          onClick = {
            forcedNumberInput = ""
            onResetToAutoMode()
          },
          shape = RoundedCornerShape(12.dp),
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .height(48.dp)
              .testTag("admin_auto_mode_button"),
        ) {
          Icon(
            Icons.Filled.Refresh,
            contentDescription = null,
            tint = EmeraldBright,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("🔄 Restart / Regular Mode", color = EmeraldBright, fontWeight = FontWeight.Bold)
        }
      }
    }

    // Live Active Session Bet History (Login -> Logout)
    LiveActiveSessionHistoryCard(
      histories = activeSessionHistories,
      selectedPlayerId = selectedSessionPlayerId,
      onSelectPlayerFilter = onSelectSessionPlayerFilter,
    )

    // Recent Spins History
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(1.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Filled.Casino,
            contentDescription = null,
            tint = GoldBright,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "Recent Spins Log",
            style = MaterialTheme.typography.titleSmall,
            color = GoldBright,
          )
        }
        if (recentSpins.isEmpty()) {
          Text(
            text = "No spin history synced yet.",
            style = MaterialTheme.typography.bodySmall,
            color = MutedGoldText,
          )
        } else {
          recentSpins.take(10).forEach { spin ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .background(VelvetElevated)
                  .padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                NumberBadgeCircle(number = spin.winningNumber, sizeDp = 28)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                  Text(
                    text = "Round #${spin.roundNumber} • ${spin.playerName}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = CreamText,
                  )
                  Text(
                    text = "Bet ${AdminDomainRules.formatRupees(spin.totalBet)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedGoldText,
                  )
                }
              }
              Text(
                text = "Won ${AdminDomainRules.formatRupees(spin.payoutWon)}",
                style =
                  MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                  ),
                color = if (spin.payoutWon > 0L) EmeraldBright else MutedGoldText,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LiveActiveSessionHistoryCard(
  histories: List<ActiveSessionSummary>,
  selectedPlayerId: String?,
  onSelectPlayerFilter: (String?) -> Unit,
) {
  val visibleHistories =
    if (selectedPlayerId == null) histories
    else histories.filter { it.playerId == selectedPlayerId }
  val summaryTotalBet = visibleHistories.sumOf { it.totalBet }
  val summaryTotalWon = visibleHistories.sumOf { it.totalWon }
  val summaryPending = visibleHistories.sumOf { it.pendingCount }
  val summaryNet = summaryTotalWon - summaryTotalBet
  val sessionLookup = histories.associateBy { it.playerId }
  val visibleBets =
    visibleHistories
      .flatMap { it.bets }
      .sortedWith(
        compareByDescending<AdminSessionBet> { it.status.contains("PENDING", ignoreCase = true) }
          .thenByDescending { it.roundNumber }
          .thenByDescending { it.placedAtMs }
      )

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = VelvetCard,
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, RoyalGold.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
        .testTag("admin_active_session_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Icon(
            imageVector = Icons.Filled.Person,
            contentDescription = null,
            tint = EmeraldBright,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "🟢 Live Active Session Bet History",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = GoldBright,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = EmeraldFeltDark,
          modifier = Modifier.border(1.dp, EmeraldBright.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
        ) {
          Text(
            text = "${histories.size} Active",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = EmeraldBright,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      Text(
        text = "Tracks logged-in players from login to logout across LIVE & past session rounds.",
        style = MaterialTheme.typography.bodySmall,
        color = MutedGoldText,
      )

      if (histories.isEmpty()) {
        Text(
          text = "No players are currently logged in. Bets appear here live from login until logout.",
          style = MaterialTheme.typography.bodySmall,
          color = MutedGoldText,
        )
      } else {
        // Active logged-in user filter chips
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = selectedPlayerId == null,
            onClick = { onSelectPlayerFilter(null) },
            label = { Text("All (${histories.size})") },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = RoyalGold,
                selectedLabelColor = RoyalVelvetBlack,
                containerColor = VelvetElevated,
                labelColor = CreamText,
              ),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("session_filter_all"),
          )
          histories.forEach { sess ->
            val dot = if (sess.isLive) "🟢" else "🟡"
            FilterChip(
              selected = selectedPlayerId == sess.playerId,
              onClick = { onSelectPlayerFilter(sess.playerId) },
              label = { Text("$dot ${sess.playerName} (${sess.bets.size})") },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = RoyalGold,
                  selectedLabelColor = RoyalVelvetBlack,
                  containerColor = VelvetElevated,
                  labelColor = CreamText,
                ),
              modifier =
                Modifier.minimumInteractiveComponentSize()
                  .testTag("session_filter_${sess.playerId}"),
            )
          }
        }

        // Session Summary Metrics (Bet vs Won, Pending, Net P/L)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          SessionSummaryMetricBox(
            label = "Total Bet",
            value = AdminDomainRules.formatRupees(summaryTotalBet),
            valueColor = GoldBright,
            modifier = Modifier.weight(1f),
          )
          SessionSummaryMetricBox(
            label = "Total Won",
            value = AdminDomainRules.formatRupees(summaryTotalWon),
            valueColor = EmeraldBright,
            modifier = Modifier.weight(1f),
          )
          SessionSummaryMetricBox(
            label = "Live Pending",
            value = summaryPending.toString(),
            valueColor = CreamText,
            modifier = Modifier.weight(0.8f),
          )
          SessionSummaryMetricBox(
            label = "Session P/L",
            value = AdminDomainRules.formatRupees(summaryNet),
            valueColor =
              when {
                summaryNet > 0L -> EmeraldBright
                summaryNet < 0L -> CrimsonBright
                else -> MutedGoldText
              },
            modifier = Modifier.weight(1f),
          )
        }

        if (visibleBets.isEmpty()) {
          Text(
            text = "Logged-in user(s) have not placed bets yet in this session.",
            style = MaterialTheme.typography.bodySmall,
            color = MutedGoldText,
          )
        } else {
          visibleBets.take(40).forEachIndexed { idx, bet ->
            val owner = sessionLookup[bet.playerId]
            val isPending = bet.status.contains("PENDING", ignoreCase = true)
            val isWon = !isPending && (bet.status.contains("WON", ignoreCase = true) || bet.winAmount > 0L)
            val statusLabel =
              when {
                isPending -> "LIVE / PENDING"
                isWon -> "+${AdminDomainRules.formatPts(bet.winAmount)} • WON"
                else -> "0 Pts • LOST"
              }
            val statusBg =
              when {
                isPending -> GoldDeep.copy(alpha = 0.28f)
                isWon -> EmeraldFelt
                else -> CrimsonTileDark.copy(alpha = 0.75f)
              }
            val statusBorder =
              when {
                isPending -> GoldBright
                isWon -> EmeraldBright
                else -> CrimsonBright
              }
            val statusTextColor =
              when {
                isPending -> GoldBright
                isWon -> EmeraldBright
                else -> CrimsonBright
              }
            val timeStr =
              if (bet.placedAtMs > 0L) {
                SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(bet.placedAtMs))
              } else {
                "--:--"
              }

            Column(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .background(VelvetElevated)
                  .border(1.dp, RoyalGold.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                  .padding(horizontal = 10.dp, vertical = 8.dp)
                  .testTag("session_bet_row_$idx"),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.weight(1f),
                ) {
                  val onlineDot = if (owner?.isLive == true) "🟢 LIVE" else "🟡 IDLE"
                  Text(
                    text = "${bet.playerName} • $onlineDot",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = CreamText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Text(
                  text = "R#${bet.roundNumber} • $timeStr",
                  style =
                    MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                  color = MutedGoldText,
                )
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  if (bet.selectedNumber != null) {
                    NumberBadgeCircle(number = bet.selectedNumber, sizeDp = 28)
                  }
                  Column {
                    Text(
                      text =
                        if (bet.selectedNumber != null) "अंक #${bet.selectedNumber}"
                        else bet.selectedLabel,
                      style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                      color = CreamText,
                    )
                    Text(
                      text = "Bet: ${AdminDomainRules.formatRupees(bet.betAmount)}",
                      style =
                        MaterialTheme.typography.labelSmall.copy(
                          fontFamily = JetBrainsMonoFontFamily,
                          fontWeight = FontWeight.Bold,
                        ),
                      color = GoldBright,
                    )
                  }
                }

                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = statusBg,
                  modifier = Modifier.border(1.dp, statusBorder.copy(alpha = 0.7f), RoundedCornerShape(8.dp)),
                ) {
                  Text(
                    text = statusLabel,
                    style =
                      MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                      ),
                    color = statusTextColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SessionSummaryMetricBox(
  label: String,
  value: String,
  valueColor: Color,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(10.dp))
        .background(VelvetElevated)
        .border(1.dp, RoyalGold.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
        .padding(horizontal = 6.dp, vertical = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MutedGoldText,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = value,
      style =
        MaterialTheme.typography.labelMedium.copy(
          fontFamily = JetBrainsMonoFontFamily,
          fontWeight = FontWeight.ExtraBold,
        ),
      color = valueColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun NumberBadgeCircle(number: Int, sizeDp: Int = 30) {
  val bg =
    when (AdminDomainRules.getColor(number)) {
      NumberColor.GREEN -> EmeraldFelt
      NumberColor.RED -> CrimsonTile
      NumberColor.BLACK -> SlateTile
    }
  Box(
    modifier =
      Modifier.size(sizeDp.dp)
        .clip(CircleShape)
        .background(bg)
        .border(1.dp, RoyalGold.copy(alpha = 0.7f), CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = number.toString(),
      style =
        MaterialTheme.typography.labelMedium.copy(
          fontFamily = JetBrainsMonoFontFamily,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 12.sp,
        ),
      color = CreamText,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminWinningAnnouncementCard(
  currentPeriodId: Long,
  latestResult: LatestColorResult?,
  onDeclareLatestResult: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedNumber by remember { mutableIntStateOf(latestResult?.winningNumber?.coerceIn(0, 9) ?: 0) }
  var dropdownExpanded by remember { mutableStateOf(false) }
  val mappedColour = AdminDomainRules.winningColourForDigit(selectedNumber)

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = VelvetCard,
    modifier =
      modifier
        .fillMaxWidth()
        .border(1.2.dp, GoldBright.copy(alpha = 0.72f), RoundedCornerShape(16.dp))
        .testTag("admin_winning_announcement_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Filled.Campaign,
            contentDescription = null,
            tint = GoldBright,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "Winning Number & Colour Announcement",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = GoldBright,
          )
        }
        Text(
          text = "Period #$currentPeriodId",
          style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
          color = EmeraldBright,
        )
      }

      Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
          onClick = { dropdownExpanded = true },
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = CreamText, containerColor = VelvetElevated),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_latest_num_dropdown"),
        ) {
          Text(
            text = "Winning Number: $selectedNumber  ($mappedColour)",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.weight(1f),
          )
          Icon(imageVector = Icons.Filled.ArrowDropDown, contentDescription = null, tint = GoldBright)
        }
        DropdownMenu(
          expanded = dropdownExpanded,
          onDismissRequest = { dropdownExpanded = false },
        ) {
          (0..9).forEach { digit ->
            val label = AdminDomainRules.winningColourForDigit(digit)
            DropdownMenuItem(
              text = { Text(text = "$digit — $label", fontWeight = FontWeight.Bold) },
              onClick = {
                selectedNumber = digit
                dropdownExpanded = false
              },
            )
          }
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        (0..9).forEach { digit ->
          val isSelected = digit == selectedNumber
          val chipBg = primaryColorForDigit(AdminDomainRules.winningColourForDigit(digit))
          Box(
            modifier =
              Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (isSelected) chipBg else VelvetElevated)
                .border(
                  width = if (isSelected) 2.dp else 1.dp,
                  color = if (isSelected) GoldBright else chipBg.copy(alpha = 0.7f),
                  shape = RoundedCornerShape(8.dp),
                )
                .clickable { selectedNumber = digit }
                .testTag("admin_digit_chip_$digit"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = digit.toString(),
              style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold),
              color = CreamText,
            )
          }
        }
      }

      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(VelvetElevated)
            .border(1.dp, RoyalGold.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Auto Winning Colour:",
          style = MaterialTheme.typography.labelMedium,
          color = MutedGoldText,
        )
        AdminColourBadges(winningColour = mappedColour)
      }

      Button(
        onClick = { onDeclareLatestResult(selectedNumber) },
        colors = ButtonDefaults.buttonColors(containerColor = GoldBright, contentColor = RoyalVelvetBlack),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_declare_latest_result_button"),
      ) {
        Text(
          text = "📢 Declare Result / Announce Winner",
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
        )
      }

      if (latestResult != null) {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(EmeraldFeltDark.copy(alpha = 0.65f))
              .border(1.dp, EmeraldBright.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
              .padding(horizontal = 10.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "${latestResult.announcementTitle} • Period #${latestResult.periodId}",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = EmeraldBright,
            )
            Text(
              text = "Number: ${latestResult.winningNumber} (${latestResult.winningColour})",
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
              color = CreamText,
            )
          }
          AdminColourBadges(winningColour = latestResult.winningColour)
        }
      }
    }
  }
}

@Composable
private fun AdminColourBadges(winningColour: String) {
  val parts = winningColour.split("+").map { it.trim() }.filter { it.isNotEmpty() }
  Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
    parts.forEach { part ->
      val bg =
        when {
          part.equals("Red", ignoreCase = true) -> AnnouncementRed
          part.equals("Green", ignoreCase = true) -> AnnouncementGreen
          part.equals("Violet", ignoreCase = true) -> AnnouncementViolet
          else -> RoyalGold
        }
      Box(
        modifier =
          Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 4.dp),
      ) {
        Text(
          text = part,
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
          color = CreamText,
        )
      }
    }
  }
}

private fun primaryColorForDigit(winningColour: String) =
  when {
    winningColour.startsWith("Red", ignoreCase = true) -> AnnouncementRed
    winningColour.startsWith("Green", ignoreCase = true) -> AnnouncementGreen
    else -> AnnouncementViolet
  }
