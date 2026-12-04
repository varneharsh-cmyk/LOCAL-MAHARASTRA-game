package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.LocalizedStrings
import com.example.model.ParityType
import com.example.model.RangeGroup
import com.example.model.RouletteRules
import com.example.model.TileColor
import com.example.ui.theme.CinzelFontFamily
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
import com.example.ui.theme.SlateTile
import com.example.ui.theme.VelvetCard
import com.example.viewmodel.SpinOutcome
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private val WheelSpinEasing = CubicBezierEasing(0.08f, 0.88f, 0.16f, 1.0f)

@Composable
fun RouletteWheelSection(
  pendingWinningNumber: Int?,
  isSpinning: Boolean,
  lastOutcome: SpinOutcome?,
  strings: LocalizedStrings,
  onPocketTick: () -> Unit,
  onSpinFinished: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val wheelRotation = remember { Animatable(0f) }
  var ballProgress by remember { mutableFloatStateOf(0f) }
  val ballAnim = remember { Animatable(0f) }

  LaunchedEffect(isSpinning, pendingWinningNumber) {
    if (isSpinning && pendingWinningNumber != null) {
      val sweep = 360f / RouletteRules.POCKET_COUNT
      val currentDeg = wheelRotation.value
      val desiredMod = ((360f - pendingWinningNumber * sweep) % 360f + 360f) % 360f
      val currentMod = ((currentDeg % 360f) + 360f) % 360f
      val deltaMod = ((desiredMod - currentMod) + 360f) % 360f
      val targetDeg = currentDeg + 6f * 360f + deltaMod

      var lastTickStep = (currentDeg / sweep).toInt()

      ballAnim.snapTo(0f)
      // Run wheel and ball together over 4,000 ms
      coroutineScope {
        launch {
          ballAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 4000, easing = WheelSpinEasing),
          )
        }
        wheelRotation.animateTo(
          targetValue = targetDeg,
          animationSpec = tween(durationMillis = 4000, easing = WheelSpinEasing),
        ) {
          val step = (value / sweep).toInt()
          if (step != lastTickStep) {
            lastTickStep = step
            onPocketTick()
          }
          ballProgress = ballAnim.value
        }
      }
      onSpinFinished(pendingWinningNumber)
    }
  }

  val textMeasurer = rememberTextMeasurer()
  val wheelCd = stringResource(R.string.cd_roulette_wheel)

  Column(
    modifier = modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    BoxWithConstraints(
      modifier = Modifier.fillMaxWidth(),
      contentAlignment = Alignment.Center,
    ) {
      val wheelDiameter = minOf(maxWidth, 300.dp)
      Box(
        modifier =
          Modifier.size(wheelDiameter)
            .semantics { contentDescription = wheelCd },
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val outerRadius = size.minDimension / 2f
          val center = Offset(size.width / 2f, size.height / 2f)
          val rimWidth = outerRadius * 0.11f
          val wheelRadius = outerRadius - rimWidth * 0.55f
          val innerHubRadius = wheelRadius * 0.34f
          val sweep = 360f / RouletteRules.POCKET_COUNT

          // Soft ambient outer gold halo
          drawCircle(
            brush =
              Brush.radialGradient(
                colors = listOf(RoyalGold.copy(alpha = 0.28f), Color.Transparent),
                center = center,
                radius = outerRadius,
              ),
            radius = outerRadius,
            center = center,
          )

          // Outer dark wood & gold bezel
          drawCircle(
            brush =
              Brush.linearGradient(
                colors = listOf(GoldDeep, GoldBright, RoyalGold, GoldDeep),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
              ),
            radius = wheelRadius + rimWidth * 0.42f,
            center = center,
          )
          drawCircle(
            color = RoyalVelvetBlack,
            radius = wheelRadius + rimWidth * 0.18f,
            center = center,
          )

          // Rotating pocket wheel
          rotate(degrees = wheelRotation.value, pivot = center) {
            RouletteRules.WHEEL_NUMBERS.forEachIndexed { index, num ->
              val startAngle = -90f - sweep / 2f + index * sweep
              val pocketColor =
                when (RouletteRules.tileColorFor(num)) {
                  TileColor.EMERALD -> EmeraldBright
                  TileColor.RED -> CrimsonTile
                  TileColor.SLATE -> SlateTile
                }
              drawArc(
                color = pocketColor,
                startAngle = startAngle,
                sweepAngle = sweep,
                useCenter = true,
                topLeft = Offset(center.x - wheelRadius, center.y - wheelRadius),
                size = Size(wheelRadius * 2f, wheelRadius * 2f),
              )
              // Gold pocket fret divider
              val rad = (startAngle * PI / 180.0).toFloat()
              val startPt =
                Offset(
                  center.x + innerHubRadius * cos(rad),
                  center.y + innerHubRadius * sin(rad),
                )
              val endPt =
                Offset(
                  center.x + wheelRadius * cos(rad),
                  center.y + wheelRadius * sin(rad),
                )
              drawLine(
                color = RoyalGold.copy(alpha = 0.72f),
                start = startPt,
                end = endPt,
                strokeWidth = 1.4.dp.toPx(),
              )

              // Number label inside outer ring of pocket
              val labelAngle = startAngle + sweep / 2f
              rotate(degrees = labelAngle + 90f, pivot = center) {
                val labelText = num.toString()
                val textLayout =
                  textMeasurer.measure(
                    text = labelText,
                    style =
                      TextStyle(
                        color = CreamText,
                        fontSize = (wheelRadius * 0.088f / density).sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = JetBrainsMonoFontFamily,
                      ),
                  )
                drawText(
                  textLayoutResult = textLayout,
                  topLeft =
                    Offset(
                      center.x - textLayout.size.width / 2f,
                      center.y - wheelRadius * 0.89f,
                    ),
                )
              }
            }

            // Inner pocket ring divider
            drawCircle(
              color = RoyalGold,
              radius = wheelRadius * 0.67f,
              center = center,
              style = Stroke(width = 1.8.dp.toPx()),
            )
          }

          // Orbiting ivory ball during spin, resting in winning pocket at 12 o'clock when idle
          val ballOrbitRadius =
            if (isSpinning) {
              val dropT = ((ballProgress - 0.58f) / 0.42f).coerceIn(0f, 1f)
              val outerTrack = wheelRadius * 0.96f
              val pocketSeat = wheelRadius * 0.56f
              outerTrack + (pocketSeat - outerTrack) * dropT
            } else {
              wheelRadius * 0.56f
            }
          val ballAngleDeg =
            if (isSpinning) {
              -90f - ballProgress * 360f * 9f
            } else {
              -90f
            }
          if (isSpinning || lastOutcome != null) {
            val ballRad = (ballAngleDeg * PI / 180.0).toFloat()
            val ballPos =
              Offset(
                center.x + ballOrbitRadius * cos(ballRad),
                center.y + ballOrbitRadius * sin(ballRad),
              )
            drawCircle(
              color = Color.Black.copy(alpha = 0.45f),
              radius = 5.5.dp.toPx(),
              center = ballPos + Offset(1.5f, 2f),
            )
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(Color.White, Color(0xFFDDE3EA)),
                  center = ballPos - Offset(1.5f, 1.5f),
                  radius = 6.dp.toPx(),
                ),
              radius = 5.dp.toPx(),
              center = ballPos,
            )
          }

          // Royal emerald & gold center turret hub
          drawCircle(
            brush =
              Brush.radialGradient(
                colors = listOf(EmeraldFelt, EmeraldFeltDark),
                center = center,
                radius = innerHubRadius,
              ),
            radius = innerHubRadius,
            center = center,
          )
          drawCircle(
            brush = Brush.linearGradient(listOf(GoldBright, RoyalGold, GoldDeep)),
            radius = innerHubRadius,
            center = center,
            style = Stroke(width = 3.dp.toPx()),
          )
          // Crossed golden spokes on turret
          for (spoke in 0 until 4) {
            val a = (spoke * 45f + wheelRotation.value) * PI / 180.0
            val dx = (innerHubRadius * 0.65f * cos(a)).toFloat()
            val dy = (innerHubRadius * 0.65f * sin(a)).toFloat()
            drawLine(
              color = GoldBright.copy(alpha = 0.85f),
              start = center - Offset(dx, dy),
              end = center + Offset(dx, dy),
              strokeWidth = 2.5.dp.toPx(),
              cap = StrokeCap.Round,
            )
          }
          drawCircle(
            brush = Brush.radialGradient(listOf(GoldBright, GoldDeep)),
            radius = innerHubRadius * 0.28f,
            center = center,
          )

          // Top 12 o'clock stationary golden pointer marker
          val pointerTipY = center.y - wheelRadius + 2.dp.toPx()
          val pointerTopY = center.y - wheelRadius - rimWidth * 0.72f
          val pointerHalfW = 9.dp.toPx()
          val pointerPath =
            Path().apply {
              moveTo(center.x, pointerTipY)
              lineTo(center.x - pointerHalfW, pointerTopY)
              lineTo(center.x + pointerHalfW, pointerTopY)
              close()
            }
          drawPath(
            path = pointerPath,
            brush = Brush.verticalGradient(listOf(GoldBright, RoyalGold)),
          )
          drawPath(
            path = pointerPath,
            color = RoyalVelvetBlack,
            style = Stroke(width = 1.2.dp.toPx()),
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    // Outcome / Spin Status Banner
    SpinResultBanner(
      isSpinning = isSpinning,
      lastOutcome = lastOutcome,
      strings = strings,
    )
  }
}

@Composable
private fun SpinResultBanner(
  isSpinning: Boolean,
  lastOutcome: SpinOutcome?,
  strings: LocalizedStrings,
) {
  val infiniteTransition = rememberInfiniteTransition(label = "win_pulse")
  val glowAlpha by
    infiniteTransition.animateFloat(
      initialValue = 0.45f,
      targetValue = 0.95f,
      animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
      label = "win_glow_alpha",
    )

  AnimatedContent(
    targetState = Triple(isSpinning, lastOutcome?.spinId, lastOutcome),
    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
    label = "result_banner",
  ) { (spinning, _, outcome) ->
    if (spinning) {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = VelvetCard,
        modifier =
          Modifier.fillMaxWidth()
            .widthIn(max = 520.dp)
            .border(1.dp, RoyalGold.copy(alpha = 0.55f), RoundedCornerShape(14.dp)),
      ) {
        Text(
          text = strings.spinningLabel,
          style = MaterialTheme.typography.titleMedium.copy(fontFamily = CinzelFontFamily),
          color = GoldBright,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(vertical = 12.dp, horizontal = 16.dp),
        )
      }
    } else if (outcome != null) {
      val badgeColor =
        when (RouletteRules.tileColorFor(outcome.winningNumber)) {
          TileColor.EMERALD -> EmeraldBright
          TileColor.RED -> CrimsonTile
          TileColor.SLATE -> SlateTile
        }
      val colorBadge =
        when (RouletteRules.tileColorFor(outcome.winningNumber)) {
          TileColor.RED -> strings.redBadge
          TileColor.SLATE -> strings.blackBadge
          TileColor.EMERALD -> null
        }
      val parityText =
        when (outcome.parity) {
          ParityType.EVEN -> strings.evenBadge
          ParityType.ODD -> strings.oddBadge
          ParityType.ZERO -> strings.zeroBadge
        }
      val rangeLabel =
        when (outcome.winningRange) {
          RangeGroup.PART_1 -> strings.part1Summary
          RangeGroup.PART_2 -> strings.part2Summary
          RangeGroup.PART_3 -> strings.part3Summary
          null -> null
        }
      val detailParts =
        buildList {
          if (colorBadge != null) add(colorBadge)
          add(parityText)
          if (rangeLabel != null) add(rangeLabel)
        }
      val summaryLine =
        "${strings.winningNumberLabel}: ${outcome.winningNumber} (${detailParts.joinToString(" | ")})"

      val wonParts = buildList {
        if (outcome.numberWin > 0L) {
          add("${strings.singleTag} #${outcome.winningNumber} (35x): +${RouletteRules.formatRupees(outcome.numberWin)}")
        }
        if (outcome.colorWin > 0L && colorBadge != null) {
          add("$colorBadge (2x): +${RouletteRules.formatRupees(outcome.colorWin)}")
        }
        if (outcome.parityWin > 0L) {
          add("$parityText (2x): +${RouletteRules.formatRupees(outcome.parityWin)}")
        }
        if (outcome.rangeWin > 0L && rangeLabel != null) {
          add("$rangeLabel (2x): +${RouletteRules.formatRupees(outcome.rangeWin)}")
        }
      }

      val isWin = outcome.payoutWon > 0L
      val borderColor = if (isWin) GoldBright.copy(alpha = glowAlpha) else RoyalGold.copy(alpha = 0.35f)

      Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isWin) EmeraldFelt else VelvetCard,
        modifier =
          Modifier.fillMaxWidth()
            .widthIn(max = 520.dp)
            .shadow(if (isWin) 10.dp else 2.dp, RoundedCornerShape(16.dp))
            .border(1.5.dp, borderColor, RoundedCornerShape(16.dp)),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier =
              Modifier.size(44.dp)
                .clip(CircleShape)
                .background(badgeColor)
                .border(2.dp, GoldBright, CircleShape),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = outcome.winningNumber.toString(),
              style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
              color = CreamText,
              fontWeight = FontWeight.ExtraBold,
            )
          }

          Column(modifier = Modifier.weight(1f)) {
            Text(
              text =
                if (isWin) {
                  "${strings.winBannerPrefix} +${RouletteRules.formatRupees(outcome.payoutWon)}"
                } else {
                  summaryLine
                },
              style = MaterialTheme.typography.titleMedium,
              color = if (isWin) GoldBright else CreamText,
              fontWeight = FontWeight.Bold,
            )
            if (isWin) {
              Text(
                text = summaryLine,
                style = MaterialTheme.typography.bodyMedium,
                color = CreamText.copy(alpha = 0.92f),
              )
              if (wonParts.isNotEmpty()) {
                Text(
                  text = wonParts.joinToString(" • "),
                  style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                  color = GoldBright.copy(alpha = 0.95f),
                )
              }
            } else {
              Text(
                text = strings.noWinSub,
                style = MaterialTheme.typography.bodyMedium,
                color = MutedGoldText,
              )
            }
          }
        }
      }
    } else {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = VelvetCard.copy(alpha = 0.7f),
        modifier =
          Modifier.fillMaxWidth()
            .widthIn(max = 520.dp)
            .border(1.dp, RoyalGold.copy(alpha = 0.25f), RoundedCornerShape(14.dp)),
      ) {
        Text(
          text = strings.emptyHistoryHint,
          style = MaterialTheme.typography.bodyMedium,
          color = MutedGoldText,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(vertical = 10.dp, horizontal = 14.dp),
        )
      }
    }
  }
}
