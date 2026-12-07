package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.model.LocalizedStrings
import com.example.model.ParityType
import com.example.model.RangeGroup
import com.example.model.RouletteRules
import com.example.model.TileColor
import com.example.ui.theme.CreamText
import com.example.ui.theme.CrimsonTile
import com.example.ui.theme.CrimsonTileDark
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldFelt
import com.example.ui.theme.EmeraldFeltDark
import com.example.ui.theme.EvenSapphire
import com.example.ui.theme.GoldBright
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MutedGoldText
import com.example.ui.theme.OddPlum
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalVelvetBlack
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTile
import com.example.ui.theme.SlateTileDark
import com.example.ui.theme.VelvetCard
import com.example.ui.theme.VelvetElevated

@Composable
fun CompactBettingPanel(
  selectedChip: Long,
  customChipInput: String,
  numberBets: Map<Int, Long>,
  evenBet: Long,
  oddBet: Long,
  redBet: Long,
  blackBet: Long,
  rangeBets: Map<RangeGroup, Long>,
  winningNumberHighlight: Int?,
  canUndo: Boolean,
  hasAnyBet: Boolean,
  canRepeatLastBet: Boolean,
  isBettingLocked: Boolean,
  strings: LocalizedStrings,
  onSelectChip: (Long) -> Unit,
  onCustomInputChanged: (String) -> Unit,
  onApplyCustomChip: () -> Unit,
  onPlaceNumberBet: (Int) -> Unit,
  onPlaceEvenBet: () -> Unit,
  onPlaceOddBet: () -> Unit,
  onPlaceRedBet: () -> Unit,
  onPlaceBlackBet: () -> Unit,
  onPlaceRangeBet: (RangeGroup) -> Unit,
  onUndo: () -> Unit,
  onClearBets: () -> Unit,
  onRepeatLastBet: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showCustomChipDialog by remember { mutableStateOf(false) }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = VelvetCard,
    modifier =
      modifier
        .fillMaxWidth()
        .border(1.dp, RoyalGold.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .background(Brush.verticalGradient(listOf(EmeraldFeltDark.copy(alpha = 0.5f), VelvetCard)))
          .padding(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      // Coin Selection Row
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        RouletteRules.CHIP_DENOMINATIONS.forEach { amount ->
          val isSelected = selectedChip == amount
          val chipBg =
            when (amount) {
              2L -> Color(0xFF0F766E)
              10L -> Color(0xFF1D4ED8)
              50L -> Color(0xFF7E22CE)
              100L -> Color(0xFFB91C1C)
              500L -> Color(0xFF111827)
              1000L -> Color(0xFF78350F)
              else -> EmeraldFelt
            }
          Box(
            modifier =
              Modifier
                .weight(1f)
                .height(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (isSelected) GoldBright else chipBg)
                .border(
                  width = if (isSelected) 1.5.dp else 1.dp,
                  color = if (isSelected) CreamText else RoyalGold.copy(alpha = 0.45f),
                  shape = RoundedCornerShape(8.dp),
                )
                .clickable(enabled = !isBettingLocked) { onSelectChip(amount) }
                .testTag("chip_$amount"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "₹$amount",
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontSize = if (amount >= 1000L) 10.sp else 11.sp,
                  fontWeight = FontWeight.ExtraBold,
                ),
              color = if (isSelected) RoyalVelvetBlack else CreamText,
              maxLines = 1,
            )
          }
        }
      }

      // Custom Chip + Repeat + Undo + Clear Tools Row
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedButton(
          onClick = { showCustomChipDialog = true },
          enabled = !isBettingLocked,
          shape = RoundedCornerShape(8.dp),
          contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
          modifier = Modifier.height(30.dp).testTag("open_custom_chip_button"),
        ) {
          val isCustomActive = selectedChip !in RouletteRules.CHIP_DENOMINATIONS
          Text(
            text = if (isCustomActive) "₹$selectedChip" else "+Custom",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.ExtraBold),
            color = if (isCustomActive) EmeraldBright else GoldBright,
            maxLines = 1,
          )
        }

        OutlinedButton(
          onClick = onRepeatLastBet,
          enabled = canRepeatLastBet && !isBettingLocked,
          shape = RoundedCornerShape(8.dp),
          contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
          modifier = Modifier.weight(1f).height(30.dp).testTag("repeat_last_bet_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Replay,
            contentDescription = stringResource(R.string.cd_repeat_last_bet),
            tint = if (canRepeatLastBet && !isBettingLocked) GoldBright else MutedGoldText.copy(alpha = 0.4f),
            modifier = Modifier.size(13.dp),
          )
          Spacer(modifier = Modifier.width(3.dp))
          Text(
            text = strings.repeatLastBet,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            color = if (canRepeatLastBet && !isBettingLocked) GoldBright else MutedGoldText.copy(alpha = 0.4f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        OutlinedButton(
          onClick = onUndo,
          enabled = canUndo && !isBettingLocked,
          shape = RoundedCornerShape(8.dp),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
          modifier = Modifier.height(30.dp).testTag("undo_bet_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Undo,
            contentDescription = stringResource(R.string.cd_undo_bet),
            tint = if (canUndo && !isBettingLocked) GoldBright else MutedGoldText.copy(alpha = 0.4f),
            modifier = Modifier.size(13.dp),
          )
          Spacer(modifier = Modifier.width(3.dp))
          Text(
            text = strings.undoBet,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            color = if (canUndo && !isBettingLocked) CreamText else MutedGoldText.copy(alpha = 0.4f),
            maxLines = 1,
          )
        }

        OutlinedButton(
          onClick = onClearBets,
          enabled = hasAnyBet && !isBettingLocked,
          shape = RoundedCornerShape(8.dp),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
          modifier = Modifier.height(30.dp).testTag("clear_bets_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.ClearAll,
            contentDescription = stringResource(R.string.cd_clear_bets),
            tint = if (hasAnyBet && !isBettingLocked) CrimsonTile else MutedGoldText.copy(alpha = 0.4f),
            modifier = Modifier.size(13.dp),
          )
          Spacer(modifier = Modifier.width(3.dp))
          Text(
            text = strings.clearBets,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            color = if (hasAnyBet && !isBettingLocked) CreamText else MutedGoldText.copy(alpha = 0.4f),
            maxLines = 1,
          )
        }
      }

      // 0 Tile
      CompactZeroTile(
        betAmount = numberBets[0] ?: 0L,
        isWinner = winningNumberHighlight == 0,
        enabled = !isBettingLocked,
        onClick = { onPlaceNumberBet(0) },
      )

      // 6x6 Compact Number Grid (Fits cleanly inside 100vh without vertical scroll)
      Column(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        for (row in 0 until 6) {
          Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            for (col in 1..6) {
              val num = row * 6 + col
              CompactGridNumberTile(
                number = num,
                betAmount = numberBets[num] ?: 0L,
                isWinner = winningNumberHighlight == num,
                enabled = !isBettingLocked,
                onClick = { onPlaceNumberBet(num) },
                modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 24.dp),
              )
            }
          }
        }
      }

      // Compact 3-Range Row (1-12, 13-24, 25-36)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        listOf(
          Triple(RangeGroup.PART_1, "1–12", strings.part1Summary),
          Triple(RangeGroup.PART_2, "13–24", strings.part2Summary),
          Triple(RangeGroup.PART_3, "25–36", strings.part3Summary),
        ).forEach { (group, shortLabel, _) ->
          val betAmt = rangeBets[group] ?: 0L
          val isWinner = winningNumberHighlight != null && winningNumberHighlight in group
          CompactOutsideBetButton(
            label = shortLabel,
            betAmount = betAmt,
            isWinner = isWinner,
            bgColor = EmeraldFelt,
            enabled = !isBettingLocked,
            onClick = { onPlaceRangeBet(group) },
            modifier = Modifier.weight(1f).height(30.dp).testTag("bet_range_${group.name.lowercase()}"),
          )
        }
      }

      // Compact 4-Column Color & Parity Row (RED | BLACK | EVEN | ODD)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        CompactOutsideBetButton(
          label = "RED",
          betAmount = redBet,
          isWinner = winningNumberHighlight != null && RouletteRules.tileColorFor(winningNumberHighlight) == TileColor.RED,
          bgColor = CrimsonTile,
          enabled = !isBettingLocked,
          onClick = onPlaceRedBet,
          modifier = Modifier.weight(1f).height(32.dp).testTag("bet_red_button"),
        )
        CompactOutsideBetButton(
          label = "BLACK",
          betAmount = blackBet,
          isWinner = winningNumberHighlight != null && RouletteRules.tileColorFor(winningNumberHighlight) == TileColor.SLATE,
          bgColor = SlateTileDark,
          enabled = !isBettingLocked,
          onClick = onPlaceBlackBet,
          modifier = Modifier.weight(1f).height(32.dp).testTag("bet_black_button"),
        )
        CompactOutsideBetButton(
          label = "EVEN",
          betAmount = evenBet,
          isWinner = winningNumberHighlight != null && RouletteRules.parityFor(winningNumberHighlight) == ParityType.EVEN,
          bgColor = EvenSapphire,
          enabled = !isBettingLocked,
          onClick = onPlaceEvenBet,
          modifier = Modifier.weight(1f).height(32.dp).testTag("bet_even_button"),
        )
        CompactOutsideBetButton(
          label = "ODD",
          betAmount = oddBet,
          isWinner = winningNumberHighlight != null && RouletteRules.parityFor(winningNumberHighlight) == ParityType.ODD,
          bgColor = OddPlum,
          enabled = !isBettingLocked,
          onClick = onPlaceOddBet,
          modifier = Modifier.weight(1f).height(32.dp).testTag("bet_odd_button"),
        )
      }
    }
  }

  if (showCustomChipDialog) {
    Dialog(onDismissRequest = { showCustomChipDialog = false }) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = VelvetCard,
        modifier = Modifier.fillMaxWidth().border(1.2.dp, GoldBright, RoundedCornerShape(16.dp)),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = strings.chipsTitle,
            style = MaterialTheme.typography.titleMedium,
            color = GoldBright,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = customChipInput,
              onValueChange = onCustomInputChanged,
              singleLine = true,
              placeholder = { Text(strings.customBetHint, color = MutedGoldText.copy(alpha = 0.7f)) },
              prefix = {
                Text("₹", color = GoldBright, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
              },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
              keyboardActions = KeyboardActions(onDone = {
                onApplyCustomChip()
                showCustomChipDialog = false
              }),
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
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.weight(1f).testTag("custom_bet_input"),
            )
            Button(
              onClick = {
                onApplyCustomChip()
                showCustomChipDialog = false
              },
              colors = ButtonDefaults.buttonColors(containerColor = RoyalGold, contentColor = RoyalVelvetBlack),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.minimumInteractiveComponentSize().testTag("apply_custom_chip_button"),
            ) {
              Text(strings.applyLabel, fontWeight = FontWeight.ExtraBold)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CompactZeroTile(
  betAmount: Long,
  isWinner: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .height(27.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(Brush.horizontalGradient(listOf(EmeraldBright, EmeraldFelt)))
        .border(
          width = if (isWinner || betAmount > 0L) 1.5.dp else 1.dp,
          color = if (isWinner) GoldBright else if (betAmount > 0L) RoyalGold else EmeraldBright.copy(alpha = 0.8f),
          shape = RoundedCornerShape(8.dp),
        )
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 12.dp)
        .testTag("tile_0"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = "0 (GREEN • 35x)",
      style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp),
      color = CreamText,
    )
    if (betAmount > 0L) {
      Text(
        text = "₹$betAmount",
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp),
        color = RoyalVelvetBlack,
        modifier =
          Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(GoldBright)
            .padding(horizontal = 6.dp, vertical = 1.dp),
      )
    }
  }
}

@Composable
private fun CompactGridNumberTile(
  number: Int,
  betAmount: Long,
  isWinner: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val bgBrush =
    when (RouletteRules.tileColorFor(number)) {
      TileColor.EMERALD -> Brush.verticalGradient(listOf(EmeraldBright, EmeraldFelt))
      TileColor.RED -> Brush.verticalGradient(listOf(CrimsonTile, CrimsonTileDark))
      TileColor.SLATE -> Brush.verticalGradient(listOf(SlateTile, SlateTileDark))
    }
  val borderColor =
    when {
      isWinner -> GoldBright
      betAmount > 0L -> RoyalGold
      else -> SlateBorder.copy(alpha = 0.65f)
    }
  Box(
    modifier =
      modifier
        .clip(RoundedCornerShape(7.dp))
        .background(bgBrush)
        .border(
          width = if (isWinner || betAmount > 0L) 1.6.dp else 0.8.dp,
          color = borderColor,
          shape = RoundedCornerShape(7.dp),
        )
        .clickable(enabled = enabled, onClick = onClick)
        .testTag("tile_$number"),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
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
        maxLines = 1,
      )
      if (betAmount > 0L) {
        Text(
          text = "₹$betAmount",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.ExtraBold),
          color = RoyalVelvetBlack,
          maxLines = 1,
          modifier =
            Modifier
              .clip(RoundedCornerShape(4.dp))
              .background(GoldBright)
              .padding(horizontal = 3.dp, vertical = 0.dp),
        )
      }
    }
  }
}

@Composable
private fun CompactOutsideBetButton(
  label: String,
  betAmount: Long,
  isWinner: Boolean,
  bgColor: Color,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val borderColor =
    when {
      isWinner -> GoldBright
      betAmount > 0L -> RoyalGold
      else -> RoyalGold.copy(alpha = 0.38f)
    }
  Box(
    modifier =
      modifier
        .clip(RoundedCornerShape(8.dp))
        .background(bgColor)
        .border(
          width = if (isWinner || betAmount > 0L) 1.5.dp else 1.dp,
          color = borderColor,
          shape = RoundedCornerShape(8.dp),
        )
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 4.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.ExtraBold),
        color = CreamText,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (betAmount > 0L) {
        Text(
          text = "₹$betAmount",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.ExtraBold),
          color = RoyalVelvetBlack,
          maxLines = 1,
          modifier =
            Modifier
              .clip(RoundedCornerShape(4.dp))
              .background(GoldBright)
              .padding(horizontal = 4.dp, vertical = 0.dp),
        )
      }
    }
  }
}
