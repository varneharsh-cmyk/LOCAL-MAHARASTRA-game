package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LocalizedStrings
import com.example.model.RouletteRules
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.CreamText
import com.example.ui.theme.CrimsonBright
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
import com.example.ui.theme.VelvetCard
import com.example.ui.theme.VelvetElevated
import java.util.Locale

@Composable
fun LiveRoundCountdownBanner(
  currentRoundNumber: Long,
  roundSecondsRemaining: Int,
  roundDurationSeconds: Int = RouletteRules.DEFAULT_ROUND_DURATION_SECONDS,
  resultHoldSecondsRemaining: Int,
  isSpinning: Boolean,
  isLast5SecondsLocked: Boolean,
  isLockedOverride: Boolean,
  forcedWinningNumber: Int?,
  lastWinningNumber: Int?,
  strings: LocalizedStrings,
  modifier: Modifier = Modifier,
  lockedNumbers: List<Int> = emptyList(),
) {
  val isResultHold = resultHoldSecondsRemaining > 0 && !isSpinning

  val infiniteTransition = rememberInfiniteTransition(label = "countdown_pulse")
  val lockPulseAlpha by
    infiniteTransition.animateFloat(
      initialValue = 0.55f,
      targetValue = 1.0f,
      animationSpec = infiniteRepeatable(tween(450), RepeatMode.Reverse),
      label = "lock_pulse_alpha",
    )

  val accentColor by
    animateColorAsState(
      targetValue =
        when {
          isSpinning -> GoldBright
          isResultHold -> EmeraldBright
          isLast5SecondsLocked -> CrimsonBright
          else -> EmeraldBright
        },
      animationSpec = tween(250),
      label = "timer_accent",
    )

  val borderColor =
    when {
      isLast5SecondsLocked -> CrimsonBright.copy(alpha = lockPulseAlpha)
      isSpinning -> GoldBright
      isResultHold -> EmeraldBright
      else -> RoyalGold.copy(alpha = 0.72f)
    }

  val safeRoundDuration = roundDurationSeconds.coerceIn(10, 300).toFloat()
  val targetProgress =
    when {
      isSpinning -> 1f
      isResultHold ->
        (resultHoldSecondsRemaining.toFloat() / RouletteRules.RESULT_BANNER_HOLD_SECONDS.toFloat())
          .coerceIn(0f, 1f)
      else ->
        (roundSecondsRemaining.toFloat() / safeRoundDuration)
          .coerceIn(0f, 1f)
    }
  val animatedProgress by
    animateFloatAsState(
      targetValue = targetProgress,
      animationSpec = tween(350),
      label = "countdown_progress",
    )

  val phaseTitle =
    when {
      isSpinning -> strings.timerPhaseSpinning
      isResultHold && lastWinningNumber != null ->
        String.format(Locale.US, strings.timerPhaseResultHoldTemplate, lastWinningNumber, resultHoldSecondsRemaining)
      isLast5SecondsLocked -> strings.timerPhaseBetsLocked
      else -> strings.timerPhasePlaceBets
    }

  val timerDisplay =
    when {
      isSpinning -> "00s"
      isResultHold -> "${resultHoldSecondsRemaining}s"
      else -> String.format(Locale.US, "%02ds", roundSecondsRemaining)
    }

  val bgBrush =
    when {
      isLast5SecondsLocked ->
        Brush.horizontalGradient(listOf(CrimsonTileDark, VelvetCard, CrimsonTileDark))
      isSpinning || isResultHold ->
        Brush.horizontalGradient(listOf(EmeraldFeltDark, VelvetCard, EmeraldFeltDark))
      else ->
        Brush.horizontalGradient(listOf(EmeraldFeltDark, VelvetElevated, EmeraldFeltDark))
    }

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = VelvetCard,
    modifier =
      modifier
        .fillMaxWidth()
        .shadow(if (isLast5SecondsLocked || isSpinning) 10.dp else 4.dp, RoundedCornerShape(18.dp))
        .border(1.6.dp, borderColor, RoundedCornerShape(18.dp))
        .testTag("live_round_countdown_banner"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().background(bgBrush).padding(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        // Big glowing countdown badge
        Box(
          modifier =
            Modifier.size(58.dp)
              .clip(CircleShape)
              .background(
                Brush.radialGradient(
                  colors = listOf(accentColor.copy(alpha = 0.34f), RoyalVelvetBlack),
                )
              )
              .border(2.2.dp, accentColor, CircleShape)
              .testTag("countdown_seconds_circle"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = timerDisplay,
            style =
              MaterialTheme.typography.titleLarge.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 20.sp,
              ),
            color = if (isLast5SecondsLocked) CrimsonBright else GoldBright,
          )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector =
                when {
                  isLast5SecondsLocked -> Icons.Filled.Lock
                  isResultHold -> Icons.Filled.EmojiEvents
                  isSpinning -> Icons.Filled.Autorenew
                  else -> Icons.Filled.Timer
                },
              contentDescription = null,
              tint = if (isLast5SecondsLocked) CrimsonBright else GoldBright,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = "ROUND #$currentRoundNumber",
              style =
                MaterialTheme.typography.labelMedium.copy(
                  fontFamily = CinzelFontFamily,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.8.sp,
                ),
              color = MutedGoldText,
            )
            Text(
              text =
                when {
                  lockedNumbers.isNotEmpty() -> "LOCK ${lockedNumbers.joinToString(",") { "#$it" }}"
                  isLockedOverride && forcedWinningNumber != null -> "LOCK #$forcedWinningNumber"
                  else -> "24/7 AUTO"
                },
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontFamily = JetBrainsMonoFontFamily,
                  fontWeight = FontWeight.Bold,
                ),
              color = if (isLockedOverride) GoldBright else EmeraldBright,
              modifier =
                Modifier.clip(RoundedCornerShape(6.dp))
                  .background(RoyalVelvetBlack.copy(alpha = 0.65f))
                  .border(
                    1.dp,
                    if (isLockedOverride) GoldBright.copy(alpha = 0.6f) else EmeraldBright.copy(alpha = 0.5f),
                    RoundedCornerShape(6.dp),
                  )
                  .padding(horizontal = 6.dp, vertical = 1.dp),
            )
          }

          Text(
            text = phaseTitle,
            style =
              MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
              ),
            color =
              when {
                isLast5SecondsLocked -> CrimsonBright
                isSpinning || isResultHold -> GoldBright
                else -> CreamText
              },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("countdown_phase_label"),
          )
        }
      }

      LinearProgressIndicator(
        progress = { animatedProgress },
        color = accentColor,
        trackColor = RoyalVelvetBlack.copy(alpha = 0.7f),
        modifier =
          Modifier.fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(999.dp)),
      )
    }
  }
}
