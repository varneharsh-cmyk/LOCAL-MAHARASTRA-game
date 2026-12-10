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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.admin.data.AdminRoundPhase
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
import com.example.admin.ui.theme.CrimsonTileDark
import com.example.admin.ui.theme.EmeraldBright
import com.example.admin.ui.theme.EmeraldFelt
import com.example.admin.ui.theme.EmeraldFeltDark
import com.example.admin.ui.theme.GoldBright
import com.example.admin.ui.theme.JetBrainsMonoFontFamily
import com.example.admin.ui.theme.MutedGoldText
import com.example.admin.ui.theme.RoyalGold
import com.example.admin.ui.theme.RoyalVelvetBlack
import com.example.admin.ui.theme.VelvetCard
import com.example.admin.ui.theme.VelvetElevated

@Composable
fun AdminMonitorTab(
  settings: AdminGameSettings,
  roundSecondsRemaining: Int,
  spinSecondsRemaining: Int = 0,
  displayedRoundNumber: Long = settings.roundNumber,
  isPhase2SpinningOrResult: Boolean = false,
  roundPhase: AdminRoundPhase = AdminRoundPhase.BETTING_OPEN,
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
        val effectivePhase =
          when {
            !settings.gameEnabled || settings.maintenanceMode -> AdminRoundPhase.PAUSED
            isPhase2SpinningOrResult || roundPhase == AdminRoundPhase.SPINNING -> AdminRoundPhase.SPINNING
            roundPhase == AdminRoundPhase.BETS_LOCKED || roundSecondsRemaining <= 5 -> AdminRoundPhase.BETS_LOCKED
            else -> AdminRoundPhase.BETTING_OPEN
          }
        val lastWinnerNum = settings.lastWinningNumber ?: recentSpins.firstOrNull()?.winningNumber
        val lastWinnerRound =
          if (settings.lastWinningRoundNumber > 0L) settings.lastWinningRoundNumber
          else recentSpins.firstOrNull()?.roundNumber ?: 0L

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "Round #$displayedRoundNumber • 24/7 AUTO",
                style = MaterialTheme.typography.titleMedium,
                color = GoldBright,
              )
              val (phaseBadgeText, phaseBadgeBg, phaseBadgeBorder) =
                when (effectivePhase) {
                  AdminRoundPhase.PAUSED -> Triple("PAUSED", CrimsonTileDark, CrimsonBright)
                  AdminRoundPhase.SPINNING -> Triple("SPINNING", CrimsonTileDark, GoldBright)
                  AdminRoundPhase.BETS_LOCKED -> Triple("LOCKED", CrimsonTileDark, CrimsonBright)
                  AdminRoundPhase.BETTING_OPEN -> Triple("BETTING OPEN", EmeraldFelt, EmeraldBright)
                }
              Text(
                text = phaseBadgeText,
                style =
                  MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.sp,
                  ),
                color = CreamText,
                modifier =
                  Modifier.clip(RoundedCornerShape(6.dp))
                    .background(phaseBadgeBg)
                    .border(1.dp, phaseBadgeBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
                    .testTag("admin_phase_badge"),
              )
            }
            Text(
              text =
                when (effectivePhase) {
                  AdminRoundPhase.PAUSED -> "Game Paused / Maintenance"
                  AdminRoundPhase.SPINNING -> "🎰 Spinning & Settling Result (${spinSecondsRemaining.coerceAtLeast(1)}s)"
                  AdminRoundPhase.BETS_LOCKED -> "🔒 Final 5 Seconds — Bets Locked"
                  AdminRoundPhase.BETTING_OPEN -> "🟢 Accepting Live Player Bets"
                },
              style = MaterialTheme.typography.bodySmall,
              color = MutedGoldText,
            )
          }
          val isUrgentOrSpin = effectivePhase != AdminRoundPhase.BETTING_OPEN
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (isUrgentOrSpin) CrimsonTileDark else EmeraldFelt,
            modifier =
              Modifier.border(
                1.dp,
                if (effectivePhase == AdminRoundPhase.SPINNING) GoldBright
                else if (isUrgentOrSpin) CrimsonBright
                else EmeraldBright,
                RoundedCornerShape(10.dp),
              ),
          ) {
            Text(
              text =
                when (effectivePhase) {
                  AdminRoundPhase.PAUSED -> "PAUSE"
                  AdminRoundPhase.SPINNING ->
                    if (spinSecondsRemaining > 0) "SPIN ${spinSecondsRemaining}s" else "SPIN"
                  else -> "${roundSecondsRemaining}s"
                },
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

        // Real-Time 3-Step Round Cycle Stepper
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          MonitorPhaseStepChip(
            label = "1. Betting",
            active = effectivePhase == AdminRoundPhase.BETTING_OPEN,
            activeColor = EmeraldBright,
            modifier = Modifier.weight(1f),
          )
          MonitorPhaseStepChip(
            label = "2. Lock (≤5s)",
            active = effectivePhase == AdminRoundPhase.BETS_LOCKED,
            activeColor = CrimsonBright,
            modifier = Modifier.weight(1f),
          )
          MonitorPhaseStepChip(
            label = "3. Spin & Result",
            active = effectivePhase == AdminRoundPhase.SPINNING,
            activeColor = GoldBright,
            modifier = Modifier.weight(1f),
          )
        }

        if (lastWinnerNum != null) {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(VelvetElevated)
                .border(1.dp, GoldBright.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("admin_last_winner_banner"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text =
                if (lastWinnerRound > 0L) "🏆 Last Winner (Round #$lastWinnerRound)"
                else "🏆 Last Winning Number",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              color = GoldBright,
            )
            NumberBadgeCircle(number = lastWinnerNum, sizeDp = 26)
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
          text = "🎯 Next Spin Result Controller (0–36)",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = GoldBright,
        )

        OutlinedTextField(
          value = forcedNumberInput,
          onValueChange = { raw ->
            forcedNumberInput = raw.filter { it.isDigit() }.take(2)
          },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          placeholder = { Text(text = "Enter number 0 to 36 to force win", color = MutedGoldText) },
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_forced_number_input"),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = {
              val submitted = forcedNumberInput.trim()
              if (submitted.isNotEmpty()) {
                onLockWinningNumber(submitted)
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = GoldBright, contentColor = RoyalVelvetBlack),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).height(48.dp).testTag("admin_lock_number_button"),
          ) {
            Icon(imageVector = Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = "Lock Winning Number", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
          }

          OutlinedButton(
            onClick = {
              forcedNumberInput = ""
              onResetToAutoMode()
            },
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldBright),
            modifier = Modifier.height(48.dp).testTag("admin_reset_auto_button"),
          ) {
            Icon(imageVector = Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(text = "Auto", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
          }
        }
      }
    }
  }
}

@Composable
private fun MonitorPhaseStepChip(
  label: String,
  active: Boolean,
  activeColor: Color,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier
        .clip(RoundedCornerShape(8.dp))
        .background(if (active) activeColor.copy(alpha = 0.25f) else VelvetElevated)
        .border(
          width = if (active) 1.5.dp else 1.dp,
          color = if (active) activeColor else RoyalGold.copy(alpha = 0.3f),
          shape = RoundedCornerShape(8.dp),
        )
        .padding(vertical = 6.dp, horizontal = 4.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(
        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
        fontSize = 10.sp,
      ),
      color = if (active) activeColor else MutedGoldText,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun NumberBadgeCircle(number: Int, sizeDp: Int) {
  val color = AdminDomainRules.getColor(number)
  val bg =
    when (color) {
      NumberColor.RED -> AnnouncementRed
      NumberColor.GREEN -> AnnouncementGreen
      NumberColor.BLACK -> VelvetElevated
    }
  val borderCol =
    when (color) {
      NumberColor.RED -> AnnouncementRed
      NumberColor.GREEN -> EmeraldBright
      NumberColor.BLACK -> RoyalGold.copy(alpha = 0.5f)
    }
  Box(
    modifier =
      Modifier.size(sizeDp.dp)
        .clip(CircleShape)
        .background(bg)
        .border(1.dp, borderCol, CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = number.toString(),
      style = MaterialTheme.typography.labelSmall.copy(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 11.sp,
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
