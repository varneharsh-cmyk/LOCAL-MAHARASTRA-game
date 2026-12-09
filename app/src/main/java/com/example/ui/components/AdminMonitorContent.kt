package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LiveRoundSettings
import com.example.data.SpinRecord
import com.example.model.LiveRoundAnalytics
import com.example.model.LocalizedStrings
import com.example.model.NumberBetAggregate
import com.example.model.OfficialWinningResult
import com.example.model.RouletteRules
import com.example.model.SessionBetRecord
import com.example.model.SessionBetStatus
import com.example.model.SessionBetTotals
import com.example.model.TileColor
import com.example.ui.theme.AnnouncementGreen
import com.example.ui.theme.AnnouncementRed
import com.example.ui.theme.AnnouncementViolet
import com.example.ui.theme.CreamText
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonTile
import com.example.ui.theme.CrimsonTileDark
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldFelt
import com.example.ui.theme.EmeraldFeltDark
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldDeep
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MutedGoldText
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalVelvetBlack
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTile
import com.example.ui.theme.VelvetCard
import com.example.ui.theme.VelvetElevated
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminMonitorContent(
  roundAnalytics: LiveRoundAnalytics,
  liveRoundSettings: LiveRoundSettings?,
  recentSpins: List<SpinRecord>,
  roundSecondsRemaining: Int,
  isSpinning: Boolean,
  isMonitorBusy: Boolean,
  monitorNotice: String?,
  strings: LocalizedStrings,
  activePlayerName: String? = null,
  currentSessionId: String = "",
  sessionBets: List<SessionBetRecord> = emptyList(),
  sessionBetTotals: SessionBetTotals = SessionBetTotals(),
  latestDeclaredResult: OfficialWinningResult? = null,
  onDeclareLatestResult: (Int) -> Unit = {},
  onLogoutPlayerSession: () -> Unit = {},
  onLockWinningNumber: (String) -> Unit,
  onResetToAutoMode: () -> Unit,
  onDismissNotice: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var forcedNumberInput by remember { mutableStateOf("") }
  val roundNum = (liveRoundSettings?.roundNumber ?: 1L).coerceAtLeast(1L)
  val forcedNumber = liveRoundSettings?.forcedWinningNumber
  val isLocked = liveRoundSettings?.mode == "LOCKED" && forcedNumber in 0..36

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .heightIn(max = 520.dp)
        .verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (!monitorNotice.isNullOrBlank()) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = EmeraldFelt,
        modifier =
          Modifier.fillMaxWidth()
            .border(1.dp, GoldBright.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .testTag("monitor_notice_banner"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = monitorNotice,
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

    WinningNumberAnnouncementCard(
      currentRoundNumber = roundNum,
      latestDeclaredResult = latestDeclaredResult,
      isBusy = isMonitorBusy,
      onDeclareLatestResult = onDeclareLatestResult,
    )

    // 1. Top 3 Highest Bet Numbers Card
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(
            1.2.dp,
            Brush.linearGradient(listOf(GoldBright, GoldDeep, RoyalGold)),
            RoundedCornerShape(16.dp),
          )
          .testTag("admin_top3_card"),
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
          Text(
            text = strings.top3Title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = GoldBright,
            modifier = Modifier.weight(1f),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text =
              "${strings.totalRoundStakeLabel}: ${RouletteRules.formatRupees(roundAnalytics.totalRoundStake)}",
            style =
              MaterialTheme.typography.labelMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
              ),
            color = CreamText,
            modifier =
              Modifier.clip(RoundedCornerShape(8.dp))
                .background(EmeraldFeltDark)
                .border(1.dp, EmeraldBright.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }

        if (roundAnalytics.top3HighestBetNumbers.isEmpty()) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(VelvetElevated)
                .border(1.dp, RoyalGold.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                .padding(14.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = strings.noActiveRoundBets,
              style = MaterialTheme.typography.bodyMedium,
              color = MutedGoldText,
            )
          }
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            roundAnalytics.top3HighestBetNumbers.forEachIndexed { index, entry ->
              TopBetRankRow(rank = index + 1, entry = entry, strings = strings)
            }
          }
        }

        // Lowest Bet Numbers (when non-zero bets exist outside top 3)
        val extraLowest =
          roundAnalytics.lowestBetNumbers.filter { low ->
            roundAnalytics.top3HighestBetNumbers.none { it.number == low.number }
          }
        if (extraLowest.isNotEmpty()) {
          Text(
            text = strings.lowestBetNumbersTitle,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MutedGoldText,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            extraLowest.forEach { item ->
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier =
                  Modifier.clip(RoundedCornerShape(8.dp))
                    .background(VelvetElevated)
                    .border(1.dp, RoyalGold.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
              ) {
                PocketBadge(number = item.number, sizeDp = 20)
                Text(
                  text = RouletteRules.formatRupees(item.totalBet),
                  style =
                    MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                  color = CreamText,
                )
              }
            }
          }
        }

        // Safe Numbers (₹0 Bet)
        Text(
          text = "${strings.safeNumbersTitle} (${roundAnalytics.zeroBetSafeNumbers.size})",
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
          color = EmeraldBright,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(5.dp),
          verticalArrangement = Arrangement.spacedBy(5.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_safe_numbers_flow"),
        ) {
          roundAnalytics.zeroBetSafeNumbers.forEach { num ->
            Box(
              modifier =
                Modifier.size(28.dp)
                  .clip(RoundedCornerShape(7.dp))
                  .background(EmeraldFeltDark.copy(alpha = 0.85f))
                  .border(1.dp, EmeraldBright.copy(alpha = 0.45f), RoundedCornerShape(7.dp)),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = num.toString(),
                style =
                  MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                  ),
                color = CreamText,
              )
            }
          }
        }
      }
    }

    // 2. Next Spin Result Controller & 24/7 Auto Mode Card
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(1.dp, RoyalGold.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
          .testTag("admin_result_controller_card"),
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
          Text(
            text = strings.resultControllerTitle,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = GoldBright,
            modifier = Modifier.weight(1f),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier.clip(RoundedCornerShape(10.dp))
                .background(EmeraldFeltDark)
                .border(1.dp, GoldBright.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("admin_round_countdown_badge"),
          ) {
            Icon(
              imageVector = Icons.Filled.Timer,
              contentDescription = null,
              tint = GoldBright,
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text =
                String.format(
                  Locale.US,
                  strings.roundCountdownTemplate,
                  roundNum,
                  roundSecondsRemaining,
                ),
              style =
                MaterialTheme.typography.labelMedium.copy(
                  fontFamily = JetBrainsMonoFontFamily,
                  fontWeight = FontWeight.ExtraBold,
                ),
              color = GoldBright,
            )
          }
        }

        // Mode Status Badge
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(if (isLocked) GoldDeep.copy(alpha = 0.25f) else EmeraldFeltDark.copy(alpha = 0.7f))
              .border(
                1.dp,
                if (isLocked) GoldBright else EmeraldBright.copy(alpha = 0.5f),
                RoundedCornerShape(10.dp),
              )
              .padding(horizontal = 10.dp, vertical = 8.dp)
              .testTag("admin_mode_status_badge"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = if (isLocked) Icons.Filled.Lock else Icons.Filled.Autorenew,
            contentDescription = null,
            tint = if (isLocked) GoldBright else EmeraldBright,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text =
              if (isLocked && forcedNumber != null) {
                String.format(Locale.US, strings.lockedModeTemplate, forcedNumber)
              } else {
                strings.autoModeBadge
              },
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = if (isLocked) GoldBright else CreamText,
          )
        }

        // Set Next Winning Number (0-36) + Lock Button
        OutlinedTextField(
          value = forcedNumberInput,
          onValueChange = { raw ->
            forcedNumberInput = raw.filter { it.isDigit() }.take(2)
          },
          singleLine = true,
          enabled = !isMonitorBusy && !isSpinning,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          placeholder = {
            Text(
              text = strings.setWinningNumberHint,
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
          modifier = Modifier.fillMaxWidth().testTag("forced_number_input"),
        )

        Button(
          onClick = {
            val submitted = forcedNumberInput
            onLockWinningNumber(submitted)
            val parsed = submitted.trim().toIntOrNull()
            if (parsed != null && parsed in 0..36) {
              forcedNumberInput = ""
            }
          },
          enabled = !isMonitorBusy && !isSpinning,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = RoyalGold,
              contentColor = RoyalVelvetBlack,
            ),
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          modifier =
            Modifier.fillMaxWidth()
              .height(48.dp)
              .testTag("lock_winning_number_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Lock,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = strings.lockWinningNumberButton,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        val excludedNumbers =
          (0..36).filter { num -> !roundAnalytics.zeroBetSafeNumbers.contains(num) }
        Text(
          text =
            if (isLocked && forcedNumber != null) {
              "⚡ Manual Override #$forcedNumber bypasses exclusion filter for this round only."
            } else if (excludedNumbers.isNotEmpty()) {
              "🛡️ Auto-Excluded from RNG (${excludedNumbers.size} user-bet): ${excludedNumbers.joinToString(", ")}"
            } else {
              "🎲 Regular Auto Mode: No user bets placed — all 0–36 eligible."
            },
          style = MaterialTheme.typography.bodySmall,
          color = if (isLocked) GoldBright else MutedGoldText,
          modifier = Modifier.testTag("admin_exclusion_status_text"),
        )

        OutlinedButton(
          onClick = {
            forcedNumberInput = ""
            onResetToAutoMode()
          },
          enabled = !isMonitorBusy && !isSpinning,
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = EmeraldFeltDark.copy(alpha = 0.55f),
              contentColor = EmeraldBright,
            ),
          shape = RoundedCornerShape(12.dp),
          modifier =
            Modifier.fillMaxWidth()
              .height(48.dp)
              .testTag("reset_auto_mode_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Autorenew,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = strings.resetAutoModeButton,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }

    // 2.5 Live Active Session Bet History (Login -> Logout)
    LiveActiveSessionMonitorCard(
      activePlayerName = activePlayerName,
      currentSessionId = currentSessionId,
      sessionBets = sessionBets,
      totals = sessionBetTotals,
      isSpinning = isSpinning,
      onLogoutSession = onLogoutPlayerSession,
    )

    // 3. Complete User Bet & Spin History Log
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(1.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
          .testTag("admin_spin_history_card"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = strings.adminRecentSpinsTitle,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = GoldBright,
        )
        if (recentSpins.isEmpty()) {
          Text(
            text = strings.noSpinHistoryAdmin,
            style = MaterialTheme.typography.bodyMedium,
            color = MutedGoldText,
          )
        } else {
          recentSpins.take(10).forEach { spin ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .background(VelvetElevated)
                  .border(1.dp, RoyalGold.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                  .padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              PocketBadge(number = spin.winningNumber, sizeDp = 30)
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = "R#${spin.roundNumber} • ${spin.playerName.ifBlank { "Main Wallet" }}",
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                  color = CreamText,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = spin.betSummary.ifBlank { "Bet: ${RouletteRules.formatRupees(spin.totalBet)}" },
                  style = MaterialTheme.typography.bodySmall,
                  color = MutedGoldText,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Column(horizontalAlignment = Alignment.End) {
                Text(
                  text = RouletteRules.formatRupees(spin.totalBet),
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                  color = CreamText,
                )
                Text(
                  text = "+${RouletteRules.formatRupees(spin.payoutWon)}",
                  style =
                    MaterialTheme.typography.labelMedium.copy(
                      fontFamily = JetBrainsMonoFontFamily,
                      fontWeight = FontWeight.ExtraBold,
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
}

@Composable
private fun TopBetRankRow(
  rank: Int,
  entry: NumberBetAggregate,
  strings: LocalizedStrings,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(VelvetElevated)
        .border(
          1.dp,
          if (rank == 1) GoldBright.copy(alpha = 0.75f) else RoyalGold.copy(alpha = 0.35f),
          RoundedCornerShape(12.dp),
        )
        .padding(horizontal = 12.dp, vertical = 9.dp)
        .testTag("top_bet_rank_$rank"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "#$rank",
        style =
          MaterialTheme.typography.labelLarge.copy(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.ExtraBold,
          ),
        color = if (rank == 1) GoldBright else MutedGoldText,
      )
      PocketBadge(number = entry.number, sizeDp = 32)
      Text(
        text = "${strings.singleTag} ${entry.number}",
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
        color = CreamText,
      )
    }

    Text(
      text = "${RouletteRules.formatRupees(entry.totalBet)} ${strings.totalBetShort}",
      style =
        MaterialTheme.typography.titleSmall.copy(
          fontFamily = JetBrainsMonoFontFamily,
          fontWeight = FontWeight.ExtraBold,
        ),
      color = GoldBright,
      fontSize = 14.sp,
    )
  }
}

@Composable
private fun PocketBadge(number: Int, sizeDp: Int) {
  val bg =
    when (RouletteRules.tileColorFor(number)) {
      TileColor.EMERALD -> EmeraldBright
      TileColor.RED -> CrimsonTile
      TileColor.SLATE -> SlateTile
    }
  Box(
    modifier =
      Modifier.size(sizeDp.dp)
        .clip(CircleShape)
        .background(bg)
        .border(1.2.dp, SlateBorder, CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = number.toString(),
      style =
        MaterialTheme.typography.labelMedium.copy(
          fontFamily = JetBrainsMonoFontFamily,
          fontWeight = FontWeight.ExtraBold,
        ),
      color = CreamText,
    )
  }
}

@Composable
private fun LiveActiveSessionMonitorCard(
  activePlayerName: String?,
  currentSessionId: String,
  sessionBets: List<SessionBetRecord>,
  totals: SessionBetTotals,
  isSpinning: Boolean,
  onLogoutSession: () -> Unit,
) {
  val sortedBets =
    remember(sessionBets) {
      sessionBets.sortedWith(
        compareByDescending<SessionBetRecord> { it.status == SessionBetStatus.PENDING }
          .thenByDescending { it.roundNumber }
          .thenByDescending { it.placedAtMs }
      )
    }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = VelvetCard,
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, RoyalGold.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
        .testTag("inapp_active_session_card"),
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
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "🟢 Active Session Bet History",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = GoldBright,
          )
          val userLabel = activePlayerName?.ifBlank { null } ?: "Main Wallet"
          Text(
            text =
              if (currentSessionId.isNotBlank()) "$userLabel • 🟢 LIVE (${sortedBets.size} bets)"
              else "No active betting session started yet.",
            style = MaterialTheme.typography.bodySmall,
            color = MutedGoldText,
          )
        }
        if (currentSessionId.isNotBlank()) {
          OutlinedButton(
            onClick = onLogoutSession,
            enabled = !isSpinning,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier =
              Modifier.minimumInteractiveComponentSize().testTag("end_active_session_button"),
          ) {
            Text(
              text = "End Session",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              color = CrimsonBright,
            )
          }
        }
      }

      if (currentSessionId.isNotBlank() || sortedBets.isNotEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          SessionStatMiniBox(
            label = "Total Bet",
            value = RouletteRules.formatRupees(totals.totalBet),
            valueColor = GoldBright,
            modifier = Modifier.weight(1f),
          )
          SessionStatMiniBox(
            label = "Total Won",
            value = RouletteRules.formatRupees(totals.totalWon),
            valueColor = EmeraldBright,
            modifier = Modifier.weight(1f),
          )
          SessionStatMiniBox(
            label = "Session P/L",
            value = RouletteRules.formatRupees(totals.netProfitLoss),
            valueColor =
              when {
                totals.netProfitLoss > 0L -> EmeraldBright
                totals.netProfitLoss < 0L -> CrimsonBright
                else -> MutedGoldText
              },
            modifier = Modifier.weight(1f),
          )
        }
      }

      if (sortedBets.isEmpty()) {
        Text(
          text = "Live & settled bets during this login session appear here until logout.",
          style = MaterialTheme.typography.bodySmall,
          color = MutedGoldText,
        )
      } else {
        sortedBets.take(25).forEachIndexed { idx, bet ->
          val timeStr =
            SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(bet.placedAtMs))
          val statusText =
            when (bet.status) {
              SessionBetStatus.PENDING -> "LIVE / PENDING"
              SessionBetStatus.WON -> "WON (+${RouletteRules.formatRupees(bet.winAmount)})"
              SessionBetStatus.LOST -> "LOST (₹0)"
            }
          val statusBg =
            when (bet.status) {
              SessionBetStatus.PENDING -> GoldDeep.copy(alpha = 0.25f)
              SessionBetStatus.WON -> EmeraldFelt
              SessionBetStatus.LOST -> CrimsonTileDark.copy(alpha = 0.7f)
            }
          val statusColor =
            when (bet.status) {
              SessionBetStatus.PENDING -> GoldBright
              SessionBetStatus.WON -> EmeraldBright
              SessionBetStatus.LOST -> CrimsonBright
            }

          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(VelvetElevated)
                .border(1.dp, RoyalGold.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .testTag("inapp_session_bet_row_$idx"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.weight(1f),
            ) {
              if (bet.selectedNumber != null) {
                PocketBadge(number = bet.selectedNumber, sizeDp = 28)
              }
              Column {
                Text(
                  text =
                    if (bet.selectedNumber != null) "R#${bet.roundNumber} • अंक #${bet.selectedNumber}"
                    else "R#${bet.roundNumber} • ${bet.selectedLabel}",
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                  color = CreamText,
                )
                Text(
                  text = "${bet.playerName} • Bet ${RouletteRules.formatRupees(bet.betAmount)} • $timeStr",
                  style = MaterialTheme.typography.bodySmall,
                  color = MutedGoldText,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            Text(
              text = statusText,
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontFamily = JetBrainsMonoFontFamily,
                  fontWeight = FontWeight.ExtraBold,
                ),
              color = statusColor,
              modifier =
                Modifier.clip(RoundedCornerShape(7.dp))
                  .background(statusBg)
                  .border(1.dp, statusColor.copy(alpha = 0.6f), RoundedCornerShape(7.dp))
                  .padding(horizontal = 7.dp, vertical = 4.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SessionStatMiniBox(
  label: String,
  value: String,
  valueColor: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(9.dp))
        .background(VelvetElevated)
        .border(1.dp, RoyalGold.copy(alpha = 0.25f), RoundedCornerShape(9.dp))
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WinningNumberAnnouncementCard(
  currentRoundNumber: Long,
  latestDeclaredResult: OfficialWinningResult?,
  isBusy: Boolean,
  onDeclareLatestResult: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedNumber by remember { mutableIntStateOf(latestDeclaredResult?.winningNumber?.coerceIn(0, 9) ?: 0) }
  var dropdownExpanded by remember { mutableStateOf(false) }
  val mappedColour = RouletteRules.winningColourForDigit(selectedNumber)

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = VelvetCard,
    modifier =
      modifier
        .fillMaxWidth()
        .border(1.2.dp, GoldBright.copy(alpha = 0.72f), RoundedCornerShape(16.dp))
        .testTag("winning_number_announcement_card"),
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
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
          text = "Period #$currentRoundNumber",
          style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
          color = EmeraldBright,
        )
      }

      // 0-9 Dropdown Selector
      Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
          onClick = { dropdownExpanded = true },
          enabled = !isBusy,
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = CreamText, containerColor = VelvetElevated),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("winning_number_dropdown_trigger"),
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
            val colourLabel = RouletteRules.winningColourForDigit(digit)
            DropdownMenuItem(
              text = { Text(text = "$digit — $colourLabel", fontWeight = FontWeight.Bold) },
              onClick = {
                selectedNumber = digit
                dropdownExpanded = false
              },
            )
          }
        }
      }

      // Quick 0-9 Chips
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        (0..9).forEach { digit ->
          val isSelected = digit == selectedNumber
          val chipBg = announcementPrimaryColor(RouletteRules.winningColourForDigit(digit))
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
                .clickable(enabled = !isBusy) { selectedNumber = digit }
                .testTag("winning_digit_chip_$digit"),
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

      // Auto-Mapped Winning Colour Preview Badges (#E53935, #43A047, #8E24AA)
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
        AnnouncementColourBadges(winningColour = mappedColour)
      }

      Button(
        onClick = { onDeclareLatestResult(selectedNumber) },
        enabled = !isBusy,
        colors = ButtonDefaults.buttonColors(containerColor = GoldBright, contentColor = RoyalVelvetBlack),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("declare_latest_result_button"),
      ) {
        Text(
          text = "📢 Declare Result / Announce Winner",
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
        )
      }

      if (latestDeclaredResult != null) {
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
              text = "${latestDeclaredResult.announcementTitle} • Period #${latestDeclaredResult.periodId}",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = EmeraldBright,
            )
            Text(
              text = "Number: ${latestDeclaredResult.winningNumber} (${latestDeclaredResult.winningColour})",
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
              color = CreamText,
            )
          }
          AnnouncementColourBadges(winningColour = latestDeclaredResult.winningColour)
        }
      }
    }
  }
}

@Composable
fun AnnouncementColourBadges(winningColour: String) {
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

private fun announcementPrimaryColor(winningColour: String) =
  when {
    winningColour.startsWith("Red", ignoreCase = true) -> AnnouncementRed
    winningColour.startsWith("Green", ignoreCase = true) -> AnnouncementGreen
    else -> AnnouncementViolet
  }
