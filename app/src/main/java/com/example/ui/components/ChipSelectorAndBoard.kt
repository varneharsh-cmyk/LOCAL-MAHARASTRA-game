package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.example.ui.theme.GoldDeep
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
fun ChipSelectorSection(
  selectedChip: Long,
  customChipInput: String,
  isBettingLocked: Boolean,
  strings: LocalizedStrings,
  onSelectChip: (Long) -> Unit,
  onCustomInputChanged: (String) -> Unit,
  onApplyCustomChip: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = VelvetCard,
    modifier =
      modifier.fillMaxWidth()
        .border(1.dp, RoyalGold.copy(alpha = 0.28f), RoundedCornerShape(16.dp)),
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = strings.chipsTitle,
          style = MaterialTheme.typography.titleMedium,
          color = GoldBright,
        )
        Text(
          text = RouletteRules.formatRupees(selectedChip),
          style =
            MaterialTheme.typography.labelLarge.copy(
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.ExtraBold,
            ),
          color = CreamText,
          modifier =
            Modifier.clip(RoundedCornerShape(8.dp))
              .background(EmeraldFelt)
              .border(1.dp, GoldBright.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
              .padding(horizontal = 10.dp, vertical = 4.dp),
        )
      }

      Spacer(modifier = Modifier.height(10.dp))

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        RouletteRules.CHIP_DENOMINATIONS.forEach { amount ->
          CasinoChipButton(
            amount = amount,
            isSelected = selectedChip == amount,
            enabled = !isBettingLocked,
            onClick = { onSelectChip(amount) },
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      // Custom Bet Input Box
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = customChipInput,
          onValueChange = onCustomInputChanged,
          enabled = !isBettingLocked,
          singleLine = true,
          placeholder = {
            Text(
              text = strings.customBetHint,
              color = MutedGoldText.copy(alpha = 0.7f),
            )
          },
          prefix = {
            Text(
              text = "₹",
              color = GoldBright,
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.Bold,
            )
          },
          keyboardOptions =
            KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
          keyboardActions = KeyboardActions(onDone = { onApplyCustomChip() }),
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
          modifier = Modifier.weight(1f).testTag("custom_bet_input"),
        )

        Button(
          onClick = onApplyCustomChip,
          enabled = !isBettingLocked,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = RoyalGold,
              contentColor = RoyalVelvetBlack,
            ),
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("apply_custom_chip_button"),
        ) {
          Text(
            text = strings.applyLabel,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
          )
        }
      }
    }
  }
}

@Composable
private fun CasinoChipButton(
  amount: Long,
  isSelected: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by
    animateFloatAsState(
      targetValue = if (isPressed) 0.90f else if (isSelected) 1.07f else 1.0f,
      animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
      label = "chip_scale",
    )

  val chipColor =
    when (amount) {
      2L -> Color(0xFF0F766E)
      10L -> Color(0xFF1D4ED8)
      20L -> Color(0xFFB45309)
      50L -> Color(0xFF7E22CE)
      100L -> Color(0xFFB91C1C)
      500L -> Color(0xFF111827)
      1000L -> Color(0xFF78350F)
      else -> EmeraldFelt
    }

  Box(
    modifier =
      Modifier.size(54.dp)
        .graphicsLayer {
          scaleX = scale
          scaleY = scale
        }
        .clip(CircleShape)
        .background(chipColor)
        .border(
          width = if (isSelected) 3.dp else 2.dp,
          color = if (isSelected) GoldBright else CreamText.copy(alpha = 0.55f),
          shape = CircleShape,
        )
        .padding(4.dp)
        .clip(CircleShape)
        .border(1.dp, GoldBright.copy(alpha = if (isSelected) 0.9f else 0.35f), CircleShape)
        .clickable(
          enabled = enabled,
          interactionSource = interactionSource,
          indication = null,
          onClick = onClick,
        )
        .testTag("chip_$amount"),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = "₹$amount",
      style =
        MaterialTheme.typography.labelSmall.copy(
          fontSize = if (amount >= 1000L) 10.sp else if (amount >= 100L) 11.sp else 12.sp,
          fontWeight = FontWeight.ExtraBold,
        ),
      color = if (amount >= 500L) GoldBright else CreamText,
    )
  }
}

@Composable
fun NumberBettingBoard(
  numberBets: Map<Int, Long>,
  evenBet: Long,
  oddBet: Long,
  redBet: Long,
  blackBet: Long,
  rangeBets: Map<RangeGroup, Long>,
  winningNumberHighlight: Int?,
  canUndo: Boolean,
  hasAnyBet: Boolean,
  canRepeatLastBet: Boolean = false,
  isBettingLocked: Boolean,
  strings: LocalizedStrings,
  onPlaceNumberBet: (Int) -> Unit,
  onPlaceEvenBet: () -> Unit,
  onPlaceOddBet: () -> Unit,
  onPlaceRedBet: () -> Unit,
  onPlaceBlackBet: () -> Unit,
  onPlaceRangeBet: (RangeGroup) -> Unit,
  onUndo: () -> Unit,
  onClearBets: () -> Unit,
  onRepeatLastBet: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = VelvetCard,
    modifier =
      modifier.fillMaxWidth()
        .border(1.2.dp, RoyalGold.copy(alpha = 0.38f), RoundedCornerShape(18.dp)),
  ) {
    Column(
      modifier =
        Modifier.background(
          Brush.verticalGradient(listOf(EmeraldFeltDark.copy(alpha = 0.7f), VelvetCard))
        )
          .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Board Title + Repeat / Undo / Clear Actions
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = strings.boardTitle,
          style = MaterialTheme.typography.titleMedium,
          color = GoldBright,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          OutlinedButton(
            onClick = onRepeatLastBet,
            enabled = canRepeatLastBet && !isBettingLocked,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("repeat_last_bet_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Replay,
              contentDescription = stringResource(R.string.cd_repeat_last_bet),
              tint = if (canRepeatLastBet && !isBettingLocked) GoldBright else MutedGoldText.copy(alpha = 0.4f),
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = strings.repeatLastBet,
              style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
              color = if (canRepeatLastBet && !isBettingLocked) GoldBright else MutedGoldText.copy(alpha = 0.4f),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          OutlinedButton(
            onClick = onUndo,
            enabled = canUndo && !isBettingLocked,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("undo_bet_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Undo,
              contentDescription = stringResource(R.string.cd_undo_bet),
              tint = if (canUndo && !isBettingLocked) GoldBright else MutedGoldText.copy(alpha = 0.4f),
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = strings.undoBet,
              style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
              color = if (canUndo && !isBettingLocked) CreamText else MutedGoldText.copy(alpha = 0.4f),
              maxLines = 1,
            )
          }

          OutlinedButton(
            onClick = onClearBets,
            enabled = hasAnyBet && !isBettingLocked,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("clear_bets_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.ClearAll,
              contentDescription = stringResource(R.string.cd_clear_bets),
              tint = if (hasAnyBet && !isBettingLocked) GoldBright else MutedGoldText.copy(alpha = 0.4f),
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = strings.clearBets,
              style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
              color = if (hasAnyBet && !isBettingLocked) CreamText else MutedGoldText.copy(alpha = 0.4f),
              maxLines = 1,
            )
          }
        }
      }

      // 0 Tile in glowing Emerald Green at the top
      NumberTile(
        number = 0,
        betAmount = numberBets[0] ?: 0L,
        isWinner = winningNumberHighlight == 0,
        enabled = !isBettingLocked,
        onClick = { onPlaceNumberBet(0) },
        modifier = Modifier.fillMaxWidth().height(54.dp),
      )

      // 1 to 36 arranged in a clean 3-column grid (alternating Red and Dark Slate tiles)
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in 0 until 12) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            for (col in 1..3) {
              val num = row * 3 + col
              NumberTile(
                number = num,
                betAmount = numberBets[num] ?: 0L,
                isWinner = winningNumberHighlight == num,
                enabled = !isBettingLocked,
                onClick = { onPlaceNumberBet(num) },
                modifier = Modifier.weight(1f).height(52.dp),
              )
            }
          }
        }
      }

      // 3-Section Range Betting Board (Part 1: 1-12, Part 2: 13-24, Part 3: 25-36)
      Text(
        text = strings.rangeSectionTitle,
        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
        color = MutedGoldText,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val rangeCards =
          listOf(
            Triple(RangeGroup.PART_1, strings.part1Title, strings.part1Short),
            Triple(RangeGroup.PART_2, strings.part2Title, strings.part2Short),
            Triple(RangeGroup.PART_3, strings.part3Title, strings.part3Short),
          )
        rangeCards.forEach { (group, title, sub) ->
          val betAmt = rangeBets[group] ?: 0L
          val isRangeWin = winningNumberHighlight != null && winningNumberHighlight in group
          RangeBetCard(
            title = title,
            subtitle = sub,
            betAmount = betAmt,
            isWinner = isRangeWin,
            enabled = !isBettingLocked,
            onClick = { onPlaceRangeBet(group) },
            modifier = Modifier.weight(1f).testTag("bet_range_${group.name.lowercase()}"),
          )
        }
      }

      // Even (सम संख्या) and Odd (विषम संख्या) special betting buttons
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        ParityBetCard(
          title = strings.evenTitle,
          subtitle = strings.evenSub,
          betAmount = evenBet,
          isWinner = winningNumberHighlight != null && RouletteRules.parityFor(winningNumberHighlight) == ParityType.EVEN,
          containerColor = EvenSapphire,
          enabled = !isBettingLocked,
          onClick = onPlaceEvenBet,
          modifier = Modifier.weight(1f).testTag("bet_even_button"),
        )
        ParityBetCard(
          title = strings.oddTitle,
          subtitle = strings.oddSub,
          betAmount = oddBet,
          isWinner = winningNumberHighlight != null && RouletteRules.parityFor(winningNumberHighlight) == ParityType.ODD,
          containerColor = OddPlum,
          enabled = !isBettingLocked,
          onClick = onPlaceOddBet,
          modifier = Modifier.weight(1f).testTag("bet_odd_button"),
        )
      }

      // RED (लाल) and BLACK (काला) Color Betting Buttons (1:1 Profit / 2x Total Return)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        ParityBetCard(
          title = strings.redTitle,
          subtitle = strings.redSub,
          betAmount = redBet,
          isWinner = winningNumberHighlight != null && RouletteRules.tileColorFor(winningNumberHighlight) == TileColor.RED,
          containerColor = CrimsonTile,
          enabled = !isBettingLocked,
          onClick = onPlaceRedBet,
          modifier = Modifier.weight(1f).testTag("bet_red_button"),
        )
        ParityBetCard(
          title = strings.blackTitle,
          subtitle = strings.blackSub,
          betAmount = blackBet,
          isWinner = winningNumberHighlight != null && RouletteRules.tileColorFor(winningNumberHighlight) == TileColor.SLATE,
          containerColor = SlateTileDark,
          enabled = !isBettingLocked,
          onClick = onPlaceBlackBet,
          modifier = Modifier.weight(1f).testTag("bet_black_button"),
        )
      }
    }
  }
}

@Composable
private fun NumberTile(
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
      number == 0 -> EmeraldBright.copy(alpha = 0.85f)
      else -> SlateBorder.copy(alpha = 0.7f)
    }

  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by
    animateFloatAsState(
      targetValue = if (isPressed) 0.94f else 1.0f,
      animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
      label = "tile_scale",
    )

  Box(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .graphicsLayer {
          scaleX = scale
          scaleY = scale
        }
        .clip(RoundedCornerShape(10.dp))
        .background(bgBrush)
        .border(
          width = if (isWinner || betAmount > 0L) 2.dp else 1.dp,
          color = borderColor,
          shape = RoundedCornerShape(10.dp),
        )
        .clickable(
          enabled = enabled,
          interactionSource = interactionSource,
          indication = null,
          onClick = onClick,
        )
        .testTag("tile_$number"),
  ) {
    Text(
      text = number.toString(),
      style =
        MaterialTheme.typography.titleMedium.copy(
          fontFamily = JetBrainsMonoFontFamily,
          fontWeight = FontWeight.ExtraBold,
          fontSize = if (number == 0) 20.sp else 17.sp,
        ),
      color = CreamText,
      modifier = Modifier.align(Alignment.Center),
    )

    if (betAmount > 0L) {
      Box(
        modifier =
          Modifier.align(Alignment.TopEnd)
            .padding(3.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(GoldBright)
            .border(0.8.dp, RoyalVelvetBlack, RoundedCornerShape(6.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp),
      ) {
        Text(
          text = "₹$betAmount",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
          color = RoyalVelvetBlack,
          fontWeight = FontWeight.ExtraBold,
        )
      }
    }
  }
}

@Composable
private fun ParityBetCard(
  title: String,
  subtitle: String,
  betAmount: Long,
  isWinner: Boolean,
  containerColor: Color,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val borderColor =
    when {
      isWinner -> GoldBright
      betAmount > 0L -> RoyalGold
      else -> RoyalGold.copy(alpha = 0.35f)
    }

  Box(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(14.dp))
        .background(
          Brush.verticalGradient(
            listOf(containerColor, containerColor.copy(alpha = 0.75f))
          )
        )
        .border(
          width = if (isWinner || betAmount > 0L) 2.dp else 1.dp,
          color = borderColor,
          shape = RoundedCornerShape(14.dp),
        )
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 12.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = CreamText,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
        color = MutedGoldText,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (betAmount > 0L) {
        Spacer(modifier = Modifier.height(6.dp))
        Box(
          modifier =
            Modifier.clip(RoundedCornerShape(8.dp))
              .background(GoldBright)
              .padding(horizontal = 8.dp, vertical = 2.dp),
        ) {
          Text(
            text = RouletteRules.formatRupees(betAmount),
            style = MaterialTheme.typography.labelSmall,
            color = RoyalVelvetBlack,
            fontWeight = FontWeight.ExtraBold,
          )
        }
      }
    }
  }
}

@Composable
private fun RangeBetCard(
  title: String,
  subtitle: String,
  betAmount: Long,
  isWinner: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val borderColor =
    when {
      isWinner -> GoldBright
      betAmount > 0L -> RoyalGold
      else -> RoyalGold.copy(alpha = 0.42f)
    }

  Box(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(12.dp))
        .background(
          Brush.verticalGradient(
            listOf(EmeraldFelt, EmeraldFeltDark)
          )
        )
        .border(
          width = if (isWinner || betAmount > 0L) 2.dp else 1.dp,
          color = borderColor,
          shape = RoundedCornerShape(12.dp),
        )
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 6.dp, vertical = 10.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
        color = GoldBright,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 10.sp),
        color = CreamText.copy(alpha = 0.85f),
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      if (betAmount > 0L) {
        Spacer(modifier = Modifier.height(6.dp))
        Box(
          modifier =
            Modifier.clip(RoundedCornerShape(8.dp))
              .background(GoldBright)
              .padding(horizontal = 8.dp, vertical = 2.dp),
        ) {
          Text(
            text = RouletteRules.formatRupees(betAmount),
            style = MaterialTheme.typography.labelSmall,
            color = RoyalVelvetBlack,
            fontWeight = FontWeight.ExtraBold,
          )
        }
      }
    }
  }
}
