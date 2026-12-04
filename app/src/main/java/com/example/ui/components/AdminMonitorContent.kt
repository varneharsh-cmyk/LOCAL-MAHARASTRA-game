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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.example.model.RouletteRules
import com.example.model.TileColor
import com.example.ui.theme.CreamText
import com.example.ui.theme.CrimsonTile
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

        if (isLocked) {
          OutlinedButton(
            onClick = onResetToAutoMode,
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
    }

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
