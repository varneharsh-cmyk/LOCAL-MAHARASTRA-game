package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LocalizedStrings
import com.example.model.RouletteRules
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.CreamText
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonTile
import com.example.ui.theme.CrimsonTileDark
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldFelt
import com.example.ui.theme.EmeraldFeltDark
import com.example.ui.theme.GoldBright
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalVelvetBlack
import com.example.ui.theme.SlateTile
import com.example.ui.theme.SubtleText
import com.example.ui.theme.VelvetElevated
import com.example.ui.theme.VelvetSurface
import java.util.Locale

@Composable
fun PayoutCalculatorAndSpinFooter(
  totalBet: Long,
  potentialMaxWin: Long,
  roundSecondsRemaining: Int,
  resultHoldSecondsRemaining: Int,
  lastWinningNumber: Int?,
  isSpinning: Boolean,
  isLast5SecondsLocked: Boolean,
  isInsufficientBalance: Boolean,
  insufficientBalanceMessage: String,
  strings: LocalizedStrings,
  isConfirmed: Boolean = false,
  compactMode: Boolean = false,
  onConfirmBet: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val isResultHold = resultHoldSecondsRemaining > 0 && !isSpinning

  Surface(
    color = VelvetSurface.copy(alpha = 0.96f),
    tonalElevation = 8.dp,
    modifier =
      modifier.fillMaxWidth()
        .border(1.dp, RoyalGold.copy(alpha = 0.35f), RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)),
    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = if (compactMode) 10.dp else 16.dp, vertical = if (compactMode) 6.dp else 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Live Payout Calculator Preview Bar
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .widthIn(max = 600.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(VelvetElevated)
            .border(1.dp, RoyalGold.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 9.dp)
            .testTag("payout_calculator_bar"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${strings.totalBet}: ${RouletteRules.formatRupees(totalBet)}",
          style =
            MaterialTheme.typography.labelLarge.copy(
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 13.sp,
            ),
          color = CreamText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "|",
          color = RoyalGold.copy(alpha = 0.6f),
          modifier = Modifier.padding(horizontal = 6.dp),
        )
        Text(
          text = "${strings.potentialMaxWin}: ${RouletteRules.formatRupees(potentialMaxWin)}",
          style =
            MaterialTheme.typography.labelLarge.copy(
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 13.sp,
            ),
          color = GoldBright,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Spacer(modifier = Modifier.height(if (compactMode) 5.dp else 8.dp))

      if (isInsufficientBalance && !isSpinning && !isResultHold) {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .widthIn(max = 600.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(CrimsonTile.copy(alpha = 0.3f))
              .border(1.dp, CrimsonBright.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
              .padding(horizontal = 10.dp, vertical = if (compactMode) 4.dp else 7.dp)
              .testTag("insufficient_balance_banner"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Filled.WarningAmber,
            contentDescription = null,
            tint = GoldBright,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = insufficientBalanceMessage,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            color = CreamText,
            maxLines = if (compactMode) 1 else 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Spacer(modifier = Modifier.height(if (compactMode) 5.dp else 8.dp))
      }

      if (onConfirmBet != null) {
        val isLocked = isSpinning || isResultHold || isLast5SecondsLocked
        val buttonBg =
          when {
            isLocked -> SlateTile
            isConfirmed && totalBet > 0L -> EmeraldBright
            else -> RoyalGold
          }
        val buttonText =
          when {
            isSpinning -> strings.spinningLabel
            isResultHold && lastWinningNumber != null ->
              String.format(Locale.US, strings.timerPhaseResultHoldTemplate, lastWinningNumber, resultHoldSecondsRemaining)
            isLast5SecondsLocked -> "${strings.timerPhaseBetsLocked} (${roundSecondsRemaining}s)"
            isConfirmed && totalBet > 0L -> "${strings.betConfirmedButton} (${RouletteRules.formatRupees(totalBet)})"
            totalBet > 0L -> "${strings.confirmBetButton} (${RouletteRules.formatRupees(totalBet)})"
            else -> strings.confirmBetButton
          }
        Button(
          onClick = onConfirmBet,
          enabled = !isLocked,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = buttonBg,
              contentColor = RoyalVelvetBlack,
              disabledContainerColor = VelvetElevated,
              disabledContentColor = GoldBright,
            ),
          shape = RoundedCornerShape(12.dp),
          modifier =
            Modifier
              .fillMaxWidth()
              .widthIn(max = 600.dp)
              .height(48.dp)
              .minimumInteractiveComponentSize()
              .testTag("confirm_bet_button"),
        ) {
          Icon(
            imageVector =
              when {
                isLast5SecondsLocked -> Icons.Filled.Lock
                isSpinning -> Icons.Filled.Autorenew
                isResultHold -> Icons.Filled.EmojiEvents
                else -> Icons.Filled.CheckCircle
              },
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = buttonText,
            style =
              MaterialTheme.typography.titleSmall.copy(
                fontFamily = CinzelFontFamily,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.5.sp,
              ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      } else {
        // Fallback Auto-Spin Status Bar
        val statusBrush =
          when {
            isLast5SecondsLocked -> Brush.horizontalGradient(listOf(CrimsonTileDark, CrimsonTile, CrimsonTileDark))
            isSpinning || isResultHold -> Brush.horizontalGradient(listOf(EmeraldFeltDark, EmeraldFelt, EmeraldFeltDark))
            else -> Brush.horizontalGradient(listOf(EmeraldFeltDark, VelvetElevated, EmeraldFeltDark))
          }
        val statusBorder =
          when {
            isLast5SecondsLocked -> CrimsonBright
            isSpinning || isResultHold -> GoldBright
            else -> RoyalGold.copy(alpha = 0.6f)
          }
        val statusLabel =
          when {
            isSpinning -> strings.timerPhaseSpinning
            isResultHold && lastWinningNumber != null ->
              String.format(Locale.US, strings.timerPhaseResultHoldTemplate, lastWinningNumber, resultHoldSecondsRemaining)
            isLast5SecondsLocked -> "${strings.timerPhaseBetsLocked} (${roundSecondsRemaining}s)"
            else -> String.format(Locale.US, strings.autoSpinStatusTemplate, roundSecondsRemaining)
          }

        Box(
          modifier =
            Modifier.fillMaxWidth()
              .widthIn(max = 600.dp)
              .height(48.dp)
              .clip(RoundedCornerShape(14.dp))
              .background(statusBrush)
              .border(1.4.dp, statusBorder, RoundedCornerShape(14.dp))
              .padding(horizontal = 14.dp)
              .testTag("auto_spin_status_bar"),
          contentAlignment = Alignment.Center,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
          ) {
            Icon(
              imageVector =
                when {
                  isLast5SecondsLocked -> Icons.Filled.Lock
                  isSpinning -> Icons.Filled.Autorenew
                  isResultHold -> Icons.Filled.EmojiEvents
                  else -> Icons.Filled.Timer
                },
              contentDescription = null,
              tint = if (isLast5SecondsLocked) CrimsonBright else GoldBright,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = statusLabel,
              style =
                MaterialTheme.typography.titleSmall.copy(
                  fontFamily = CinzelFontFamily,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.6.sp,
                ),
              color =
                when {
                  isLast5SecondsLocked -> CreamText
                  isSpinning || isResultHold -> GoldBright
                  else -> EmeraldBright
                },
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      if (!compactMode) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = strings.disclaimerFooter,
          style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
          color = SubtleText,
          textAlign = TextAlign.Center,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp).testTag("disclaimer_footer"),
        )
      }
    }
  }
}
