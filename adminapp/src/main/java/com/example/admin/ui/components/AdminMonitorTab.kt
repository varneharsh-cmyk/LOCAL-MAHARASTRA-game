package com.example.admin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.admin.data.AdminDomainRules
import com.example.admin.data.AdminGameSettings
import com.example.admin.data.AdminSpinRecord
import com.example.admin.data.NumberBetSummary
import com.example.admin.data.NumberColor
import com.example.admin.ui.adminFieldColors
import com.example.admin.ui.theme.CreamText
import com.example.admin.ui.theme.CrimsonBright
import com.example.admin.ui.theme.CrimsonTile
import com.example.admin.ui.theme.CrimsonTileDark
import com.example.admin.ui.theme.EmeraldBright
import com.example.admin.ui.theme.EmeraldFelt
import com.example.admin.ui.theme.GoldBright
import com.example.admin.ui.theme.JetBrainsMonoFontFamily
import com.example.admin.ui.theme.MutedGoldText
import com.example.admin.ui.theme.RoyalGold
import com.example.admin.ui.theme.RoyalVelvetBlack
import com.example.admin.ui.theme.SlateTile
import com.example.admin.ui.theme.VelvetCard
import com.example.admin.ui.theme.VelvetElevated

@Composable
fun AdminMonitorTab(
  settings: AdminGameSettings,
  roundSecondsRemaining: Int,
  topBetNumbers: List<NumberBetSummary>,
  recentSpins: List<AdminSpinRecord>,
  onLockWinningNumber: (String) -> Unit,
  onResetToAutoMode: () -> Unit,
) {
  var forcedNumberInput by remember(settings.forcedWinningNumber) {
    mutableStateOf(settings.forcedWinningNumber?.toString().orEmpty())
  }
  val isLockedMode = settings.mode == "LOCKED" && settings.forcedWinningNumber != null

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
          Column {
            Text(
              text = "Round #${settings.roundNumber}",
              style = MaterialTheme.typography.titleMedium,
              color = GoldBright,
            )
            Text(
              text =
                if (!settings.gameEnabled || settings.maintenanceMode) "Game Paused / Maintenance"
                else if (roundSecondsRemaining <= 5) "Bets Locked — Spinning Soon"
                else "Accepting Live Player Bets",
              style = MaterialTheme.typography.bodySmall,
              color = MutedGoldText,
            )
          }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (roundSecondsRemaining <= 5) CrimsonTileDark else EmeraldFelt,
            modifier =
              Modifier.border(
                1.dp,
                if (roundSecondsRemaining <= 5) CrimsonBright else EmeraldBright,
                RoundedCornerShape(10.dp),
              ),
          ) {
            Text(
              text = "${roundSecondsRemaining}s",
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
              if (isLockedMode) "🔒 LOCKED MODE — Next Winner Forced to #${settings.forcedWinningNumber}"
              else "🎲 24/7 AUTO RANDOM MODE (0–36)",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (isLockedMode) CreamText else EmeraldBright,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }
    }

    // Top 3 Most Bet Numbers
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
          text = "Top 3 Most Bet Numbers (Current Round)",
          style = MaterialTheme.typography.titleSmall,
          color = GoldBright,
        )
        if (topBetNumbers.isEmpty()) {
          Text(
            text = "No active number bets recorded for Round #${settings.roundNumber} yet.",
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
                    text = "${item.bettorCount} player(s)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedGoldText,
                  )
                }
              }
              Text(
                text = AdminDomainRules.formatRupees(item.totalAmount),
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
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = { onLockWinningNumber(forcedNumberInput) },
            colors =
              ButtonDefaults.buttonColors(
                containerColor = CrimsonTile,
                contentColor = CreamText,
              ),
            shape = RoundedCornerShape(12.dp),
            modifier =
              Modifier.weight(1f)
                .minimumInteractiveComponentSize()
                .height(48.dp)
                .testTag("admin_lock_number_button"),
          ) {
            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Lock Number", fontWeight = FontWeight.Bold)
          }
          OutlinedButton(
            onClick = {
              forcedNumberInput = ""
              onResetToAutoMode()
            },
            shape = RoundedCornerShape(12.dp),
            modifier =
              Modifier.weight(1f)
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
            Spacer(modifier = Modifier.width(6.dp))
            Text("Auto 24/7", color = EmeraldBright, fontWeight = FontWeight.Bold)
          }
        }
      }
    }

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
