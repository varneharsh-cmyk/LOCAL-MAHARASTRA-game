package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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

import java.util.Locale

private val WheelSpinEasing = CubicBezierEasing(0.08f, 0.88f, 0.16f, 1.0f)

@Composable
fun CompactLiveResultAndTimerCard(
  currentRoundNumber: Long,
  roundSecondsRemaining: Int,
  roundDurationSeconds: Int,
  resultHoldSecondsRemaining: Int,
  pendingWinningNumber: Int?,
  isSpinning: Boolean,
  isLast5SecondsLocked: Boolean,
  lastOutcome: SpinOutcome?,
  history: List<Int>,
  lockedNumbers: List<Int> = emptyList(),
  globalLiveResult: Int? = null,
  strings: LocalizedStrings,
  driveSpinAnimation: Boolean = true,
  onPocketTick: () -> Unit,
  onSpinFinished: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val isResultHold = resultHoldSecondsRemaining > 0 && !isSpinning
  val isLockedVisual = isSpinning || isLast5SecondsLocked || isResultHold
  val borderColor = if (isLast5SecondsLocked) CrimsonTile else RoyalGold.copy(alpha = 0.65f)
  val totalSec = roundDurationSeconds.coerceAtLeast(10).toFloat()
  val progress =
    when {
      isSpinning || isResultHold -> 1f
      else -> (roundSecondsRemaining / totalSec).coerceIn(0f, 1f)
    }
  val phaseLabel =
    when {
      isSpinning -> strings.timerPhaseSpinning
      isResultHold && lastOutcome != null ->
        String.format(
          Locale.US,
          strings.timerPhaseResultHoldTemplate,
          lastOutcome.winningNumber,
          resultHoldSecondsRemaining,
        )
      isLast5SecondsLocked -> strings.timerPhaseBetsLocked
      else -> strings.timerPhasePlaceBets
    }
  val timerDigit =
    when {
      isSpinning -> "SPIN"
      isResultHold -> "${resultHoldSecondsRemaining}s"
      else -> String.format(Locale.US, "%02ds", roundSecondsRemaining)
    }
  val activeHighlightNumber =
    if (!isSpinning) (lastOutcome?.winningNumber ?: globalLiveResult ?: history.firstOrNull())
    else null

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = VelvetCard,
    modifier =
      modifier
        .fillMaxWidth()
        .border(1.2.dp, borderColor, RoundedCornerShape(14.dp))
        .testTag("live_round_countdown_banner"),
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .background(
            Brush.horizontalGradient(
              if (isLast5SecondsLocked) listOf(Color(0xFF450A0A), VelvetCard)
              else listOf(EmeraldFeltDark.copy(alpha = 0.8f), VelvetCard)
            )
          )
          .padding(horizontal = 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      RouletteWheelCanvas(
        wheelDiameter = 94.dp,
        pendingWinningNumber = pendingWinningNumber,
        isSpinning = isSpinning && driveSpinAnimation,
        lastOutcome = lastOutcome,
        highlightWinningNumber = activeHighlightNumber,
        driveSpinAnimation = driveSpinAnimation,
        onPocketTick = onPocketTick,
        onSpinFinished = onSpinFinished,
        modifier = Modifier.alpha(if (driveSpinAnimation) 1f else 0.15f),
      )

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Text(
                text = "Round #$currentRoundNumber • 24/7 AUTO",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                color = MutedGoldText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (lockedNumbers.isNotEmpty()) {
                Text(
                  text = "🔒 ${lockedNumbers.joinToString(",") { "#$it" }}",
                  style =
                    MaterialTheme.typography.labelSmall.copy(
                      fontFamily = JetBrainsMonoFontFamily,
                      fontWeight = FontWeight.ExtraBold,
                      fontSize = 9.sp,
                    ),
                  color = GoldBright,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier =
                    Modifier
                      .clip(RoundedCornerShape(5.dp))
                      .background(RoyalVelvetBlack.copy(alpha = 0.7f))
                      .border(0.8.dp, GoldBright.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
                      .padding(horizontal = 4.dp, vertical = 1.dp)
                      .testTag("global_locked_numbers_badge"),
                )
              }
            }
            Text(
              text = phaseLabel,
              style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, fontWeight = FontWeight.ExtraBold),
              color = if (isLockedVisual) GoldBright else CreamText,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Text(
            text = timerDigit,
            style =
              MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp,
              ),
            color = if (isLast5SecondsLocked) Color(0xFFFCA5A5) else GoldBright,
            modifier =
              Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(RoyalVelvetBlack.copy(alpha = 0.7f))
                .border(1.dp, borderColor.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }

        LinearProgressIndicator(
          progress = { progress },
          color = if (isLast5SecondsLocked) CrimsonTile else EmeraldBright,
          trackColor = CreamText.copy(alpha = 0.14f),
          modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)),
        )

        // Compact Live Result Summary Pill
        val fallbackLiveWin = globalLiveResult ?: history.firstOrNull()
        val outcomeText =
          when {
            isSpinning -> strings.spinningLabel
            lastOutcome != null -> {
              val winNum = lastOutcome.winningNumber
              val colorName =
                when (RouletteRules.tileColorFor(winNum)) {
                  TileColor.EMERALD -> "GREEN"
                  TileColor.RED -> "RED"
                  TileColor.SLATE -> "BLACK"
                }
              if (lastOutcome.payoutWon > 0L) {
                "🏆 #${winNum} ($colorName) • ${strings.winBannerPrefix} +${RouletteRules.formatRupees(lastOutcome.payoutWon)}"
              } else {
                "🎯 ${strings.resultPrefix}: #${winNum} ($colorName)"
              }
            }
            fallbackLiveWin != null && fallbackLiveWin in 0..36 -> {
              val colorName =
                when (RouletteRules.tileColorFor(fallbackLiveWin)) {
                  TileColor.EMERALD -> "GREEN"
                  TileColor.RED -> "RED"
                  TileColor.SLATE -> "BLACK"
                }
              "🎯 ${strings.resultPrefix}: #${fallbackLiveWin} ($colorName)"
            }
            else -> strings.emptyHistoryHint
          }

        Text(
          text = outcomeText,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
          color = if (lastOutcome != null && lastOutcome.payoutWon > 0L) EmeraldBright else GoldBright,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(6.dp))
              .background(RoyalVelvetBlack.copy(alpha = 0.5f))
              .padding(horizontal = 6.dp, vertical = 2.dp),
        )

        // Last 10 mini-balls row
        val last10 = history.take(10)
        if (last10.isNotEmpty()) {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("top_last10_strip"),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            last10.forEachIndexed { idx, num ->
              val bg =
                when (RouletteRules.tileColorFor(num)) {
                  TileColor.EMERALD -> EmeraldBright
                  TileColor.RED -> CrimsonTile
                  TileColor.SLATE -> SlateTile
                }
              Box(
                modifier =
                  Modifier
                    .size(21.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .border(
                      width = if (idx == 0) 1.5.dp else 0.8.dp,
                      color = if (idx == 0) GoldBright else RoyalGold.copy(alpha = 0.45f),
                      shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = num.toString(),
                  style =
                    MaterialTheme.typography.labelSmall.copy(
                      fontFamily = JetBrainsMonoFontFamily,
                      fontWeight = FontWeight.ExtraBold,
                      fontSize = 9.sp,
                    ),
                  color = CreamText,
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
fun RouletteWheelSection(
  pendingWinningNumber: Int?,
  isSpinning: Boolean,
  lastOutcome: SpinOutcome?,
  strings: LocalizedStrings,
  driveSpinAnimation: Boolean = true,
  onPocketTick: () -> Unit,
  onSpinFinished: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    BoxWithConstraints(
      modifier = Modifier.fillMaxWidth(),
      contentAlignment = Alignment.Center,
    ) {
      val wheelDiameter = minOf(maxWidth, 300.dp)
      RouletteWheelCanvas(
        wheelDiameter = wheelDiameter,
        pendingWinningNumber = pendingWinningNumber,
        isSpinning = isSpinning && driveSpinAnimation,
        lastOutcome = lastOutcome,
        highlightWinningNumber = if (!isSpinning) lastOutcome?.winningNumber else null,
        driveSpinAnimation = driveSpinAnimation,
        onPocketTick = onPocketTick,
        onSpinFinished = onSpinFinished,
      )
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
private fun RouletteWheelCanvas(
  wheelDiameter: Dp,
  pendingWinningNumber: Int?,
  isSpinning: Boolean,
  lastOutcome: SpinOutcome?,
  highlightWinningNumber: Int? = null,
  driveSpinAnimation: Boolean = true,
  onPocketTick: () -> Unit,
  onSpinFinished: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val wheelRotation = remember { Animatable(0f) }
  var ballProgress by remember { mutableFloatStateOf(0f) }
  val ballAnim = remember { Animatable(0f) }

  LaunchedEffect(highlightWinningNumber, isSpinning) {
    if (!isSpinning && highlightWinningNumber != null && highlightWinningNumber in 0..36) {
      val sweep = 360f / RouletteRules.POCKET_COUNT
      val desiredMod = ((360f - highlightWinningNumber * sweep) % 360f + 360f) % 360f
      val currMod = ((wheelRotation.value % 360f) + 360f) % 360f
      val diff = kotlin.math.abs(currMod - desiredMod)
      if (diff > 0.5f && diff < 359.5f) {
        wheelRotation.snapTo(desiredMod)
      }
    }
  }

  LaunchedEffect(isSpinning, pendingWinningNumber, driveSpinAnimation) {
    if (driveSpinAnimation && isSpinning && pendingWinningNumber != null) {
      val sweep = 360f / RouletteRules.POCKET_COUNT
      val currentDeg = wheelRotation.value
      val desiredMod = ((360f - pendingWinningNumber * sweep) % 360f + 360f) % 360f
      val currentMod = ((currentDeg % 360f) + 360f) % 360f
      val deltaMod = ((desiredMod - currentMod) + 360f) % 360f
      val targetDeg = currentDeg + 6f * 360f + deltaMod

      var lastTickStep = (currentDeg / sweep).toInt()
      var lastTickSoundMs = 0L

      ballAnim.snapTo(0f)
      coroutineScope {
        launch {
          ballAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 3800, easing = WheelSpinEasing),
          )
        }
        wheelRotation.animateTo(
          targetValue = targetDeg,
          animationSpec = tween(durationMillis = 3800, easing = WheelSpinEasing),
        ) {
          val step = (value / sweep).toInt()
          if (step != lastTickStep) {
            lastTickStep = step
            val nowMs = android.os.SystemClock.elapsedRealtime()
            if (nowMs - lastTickSoundMs >= 28L) {
              lastTickSoundMs = nowMs
              onPocketTick()
            }
          }
          ballProgress = ballAnim.value
        }
      }
      onSpinFinished(pendingWinningNumber)
    }
  }

  val textMeasurer = rememberTextMeasurer()
  val wheelCd = stringResource(R.string.cd_roulette_wheel)
  val ledTransition = rememberInfiniteTransition(label = "wheel_led_chase")
  val ledPhaseRaw by
    ledTransition.animateFloat(
      initialValue = 0f,
      targetValue = 24f,
      animationSpec = infiniteRepeatable(tween(durationMillis = 1200, easing = LinearEasing)),
      label = "wheel_led_phase",
    )
  val ledPhase = if (isSpinning) (ledPhaseRaw * 2f).toInt() else (ledPhaseRaw * 0.25f).toInt()

  Box(
    modifier =
      modifier
        .size(wheelDiameter)
        .shadow(if (isSpinning) 16.dp else 8.dp, CircleShape)
        .semantics { contentDescription = wheelCd },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val outerRadius = size.minDimension / 2f
      val center = Offset(size.width / 2f, size.height / 2f)
      val rimWidth = outerRadius * 0.145f
      val wheelRadius = outerRadius - rimWidth
      val innerHubRadius = wheelRadius * 0.35f
      val sweep = 360f / RouletteRules.POCKET_COUNT

      // 1. Glossy 3D metallic / neon outer glow halo
      drawCircle(
        brush =
          Brush.radialGradient(
            colors =
              if (isSpinning) {
                listOf(GoldBright.copy(alpha = 0.55f), EmeraldBright.copy(alpha = 0.22f), Color.Transparent)
              } else {
                listOf(RoyalGold.copy(alpha = 0.32f), Color.Transparent)
              },
            center = center,
            radius = outerRadius,
          ),
        radius = outerRadius,
        center = center,
      )

      // 2. Glossy 3D metallic gold outer bezel
      drawCircle(
        brush =
          Brush.linearGradient(
            colors =
              listOf(
                Color(0xFF6E4E0A),
                GoldBright,
                Color(0xFFFFF4B8),
                RoyalGold,
                Color(0xFF5C3F08),
              ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
          ),
        radius = outerRadius - 1.5.dp.toPx(),
        center = center,
      )

      // Recessed dark velvet LED track channel
      drawCircle(
        color = Color(0xFF0B110F),
        radius = wheelRadius + rimWidth * 0.72f,
        center = center,
      )
      drawCircle(
        color = GoldBright,
        radius = wheelRadius + rimWidth * 0.72f,
        center = center,
        style = Stroke(width = 1.dp.toPx()),
      )

      // 3. 24 Glowing LED light dots around the rim (blink & chase during spin)
      val ledCount = 24
      val ledRingRadius = wheelRadius + rimWidth * 0.38f
      val ledDotRadius = (outerRadius * 0.025f).coerceAtLeast(1.8.dp.toPx())
      for (i in 0 until ledCount) {
        val rad = ((i.toFloat() / ledCount) * 360f - 90f) * PI / 180.0
        val lx = center.x + (ledRingRadius * cos(rad)).toFloat()
        val ly = center.y + (ledRingRadius * sin(rad)).toFloat()
        val ledPos = Offset(lx, ly)
        val isLit = if (isSpinning) ((i + ledPhase) % 2 == 0) else (i % 2 == 0)
        val isNeonAccent = (i + ledPhase) % 4 == 0
        if (isSpinning && isLit) {
          drawCircle(
            color = if (isNeonAccent) EmeraldBright.copy(alpha = 0.55f) else GoldBright.copy(alpha = 0.65f),
            radius = ledDotRadius * 2.0f,
            center = ledPos,
          )
          drawCircle(
            color = if (isNeonAccent) Color(0xFF86EFAC) else Color(0xFFFFF9C4),
            radius = ledDotRadius,
            center = ledPos,
          )
        } else if (isLit) {
          drawCircle(
            color = GoldBright.copy(alpha = 0.35f),
            radius = ledDotRadius * 1.5f,
            center = ledPos,
          )
          drawCircle(
            color = GoldBright,
            radius = ledDotRadius * 0.9f,
            center = ledPos,
          )
        } else {
          drawCircle(
            color = Color(0xFF4D3C14),
            radius = ledDotRadius * 0.85f,
            center = ledPos,
          )
        }
      }

      // Inner gold ring bordering the pocket wheel
      drawCircle(
        color = GoldBright,
        radius = wheelRadius + 1.dp.toPx(),
        center = center,
        style = Stroke(width = 1.4.dp.toPx()),
      )

      // 4. Rotating pocket wheel (0 to 36)
      rotate(degrees = wheelRotation.value, pivot = center) {
        RouletteRules.WHEEL_NUMBERS.forEachIndexed { index, num ->
          val startAngle = -90f - sweep / 2f + index * sweep
          val pocketColor =
            when (RouletteRules.tileColorFor(num)) {
              TileColor.EMERALD -> EmeraldBright
              TileColor.RED -> CrimsonTile
              TileColor.SLATE -> SlateTile
            }
          val isWinnerPocket = !isSpinning && highlightWinningNumber == num
          drawArc(
            color = pocketColor,
            startAngle = startAngle,
            sweepAngle = sweep,
            useCenter = true,
            topLeft = Offset(center.x - wheelRadius, center.y - wheelRadius),
            size = Size(wheelRadius * 2f, wheelRadius * 2f),
          )
          if (isWinnerPocket) {
            drawArc(
              color = GoldBright.copy(alpha = 0.48f),
              startAngle = startAngle,
              sweepAngle = sweep,
              useCenter = true,
              topLeft = Offset(center.x - wheelRadius, center.y - wheelRadius),
              size = Size(wheelRadius * 2f, wheelRadius * 2f),
            )
          }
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
            color = if (isWinnerPocket) Color(0xFFFFF59D) else GoldBright.copy(alpha = 0.8f),
            start = startPt,
            end = endPt,
            strokeWidth = if (isWinnerPocket) 2.dp.toPx() else 1.1.dp.toPx(),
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
                    color = if (isWinnerPocket) Color(0xFFFFF59D) else CreamText,
                    fontSize = (wheelRadius * 0.105f / density).sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = JetBrainsMonoFontFamily,
                  ),
              )
            drawText(
              textLayoutResult = textLayout,
              topLeft =
                Offset(
                  center.x - textLayout.size.width / 2f,
                  center.y - wheelRadius * 0.90f,
                ),
            )
          }
        }

        // Inner pocket ring divider
        drawCircle(
          color = RoyalGold.copy(alpha = 0.85f),
          radius = wheelRadius * 0.68f,
          center = center,
          style = Stroke(width = 1.5.dp.toPx()),
        )
      }

      // 5. Deep inner 3D bevel shadows (outer rim shadow + hub drop shadow)
      drawCircle(
        brush =
          Brush.radialGradient(
            colorStops =
              arrayOf(
                0.0f to Color.Transparent,
                0.72f to Color.Transparent,
                0.88f to Color.Black.copy(alpha = 0.25f),
                1.0f to Color.Black.copy(alpha = 0.68f),
              ),
            center = center,
            radius = wheelRadius,
          ),
        radius = wheelRadius,
        center = center,
      )

      // Orbiting ivory ball during spin, resting in winning pocket at 12 o'clock when idle
      val ballOrbitRadius =
        if (isSpinning) {
          val dropT = ((ballProgress - 0.58f) / 0.42f).coerceIn(0f, 1f)
          val outerTrack = wheelRadius * 0.94f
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
      if (isSpinning || lastOutcome != null || highlightWinningNumber != null) {
        val ballRad = (ballAngleDeg * PI / 180.0).toFloat()
        val ballPos =
          Offset(
            center.x + ballOrbitRadius * cos(ballRad),
            center.y + ballOrbitRadius * sin(ballRad),
          )
        drawCircle(
          color = Color.Black.copy(alpha = 0.5f),
          radius = 4.6.dp.toPx(),
          center = ballPos + Offset(1.5f, 2f),
        )
        drawCircle(
          brush =
            Brush.radialGradient(
              colors = listOf(Color.White, Color(0xFFDDE3EA)),
              center = ballPos - Offset(1.2f, 1.2f),
              radius = 5.dp.toPx(),
            ),
          radius = 4.dp.toPx(),
          center = ballPos,
        )
      }

      // Center hub recessed shadow ring + metallic 3D gold collar
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
            center = center,
            radius = innerHubRadius * 1.45f,
          ),
        radius = innerHubRadius * 1.45f,
        center = center,
      )
      drawCircle(
        brush = Brush.linearGradient(listOf(GoldBright, RoyalGold, GoldDeep)),
        radius = innerHubRadius,
        center = center,
      )

      // 6. Shiny 3D faceted top pointer needle at 12 o'clock
      val pointerTipY = center.y - wheelRadius + 3.dp.toPx()
      val pointerTopY = center.y - outerRadius + 0.5.dp.toPx()
      val pointerHalfW = (outerRadius * 0.115f).coerceAtLeast(6.5.dp.toPx())
      val pointerMidY = pointerTopY + rimWidth * 0.28f

      val shadowPath =
        Path().apply {
          moveTo(center.x, pointerTipY + 2.dp.toPx())
          lineTo(center.x - pointerHalfW - 1.dp.toPx(), pointerTopY + 1.5.dp.toPx())
          lineTo(center.x + pointerHalfW + 1.dp.toPx(), pointerTopY + 1.5.dp.toPx())
          close()
        }
      drawPath(path = shadowPath, color = Color.Black.copy(alpha = 0.6f))

      val leftFacet =
        Path().apply {
          moveTo(center.x, pointerTipY)
          lineTo(center.x - pointerHalfW, pointerTopY)
          lineTo(center.x, pointerMidY)
          close()
        }
      drawPath(path = leftFacet, color = Color(0xFFFFF5B8))

      val rightFacet =
        Path().apply {
          moveTo(center.x, pointerTipY)
          lineTo(center.x + pointerHalfW, pointerTopY)
          lineTo(center.x, pointerMidY)
          close()
        }
      drawPath(path = rightFacet, color = Color(0xFFC9971A))

      val outlinePath =
        Path().apply {
          moveTo(center.x, pointerTipY)
          lineTo(center.x - pointerHalfW, pointerTopY)
          lineTo(center.x, pointerMidY)
          lineTo(center.x + pointerHalfW, pointerTopY)
          close()
        }
      drawPath(
        path = outlinePath,
        color = Color(0xFF3D2804),
        style = Stroke(width = 1.dp.toPx()),
      )
      drawCircle(
        color = Color(0xFFFDE047),
        radius = (outerRadius * 0.032f).coerceAtLeast(2.dp.toPx()),
        center = Offset(center.x, pointerTopY + rimWidth * 0.18f),
      )
    }

    // Fixed & upright circular 'Local Maharashtra' logo badge right in dead center of wheel hub
    Image(
      painter = painterResource(id = R.drawable.img_local_maharashtra_logo),
      contentDescription = "Local Maharashtra Wheel Center Logo",
      contentScale = ContentScale.Crop,
      modifier =
        Modifier
          .size(wheelDiameter * 0.31f)
          .shadow(6.dp, CircleShape)
          .clip(CircleShape)
          .border(1.8.dp, GoldBright, CircleShape)
          .testTag("wheel_center_logo"),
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
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Image(
              painter = painterResource(id = R.drawable.img_local_maharashtra_logo),
              contentDescription = "Local Maharashtra Result Badge",
              contentScale = ContentScale.Crop,
              modifier =
                Modifier
                  .size(30.dp)
                  .clip(CircleShape)
                  .border(1.5.dp, GoldBright, CircleShape)
                  .testTag("result_card_brand_logo"),
            )
            Text(
              text = "LOCAL MAHARASHTRA • LIVE RESULT",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp),
              color = GoldBright,
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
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

@Composable
fun CompactResultAnnouncementPopup(
  visible: Boolean,
  roundNumber: Long,
  outcome: SpinOutcome?,
  strings: LocalizedStrings,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(
    visible = visible && outcome != null,
    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = tween(200)),
    exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.94f, animationSpec = tween(160)),
    modifier = modifier,
  ) {
    val safeOutcome = outcome ?: return@AnimatedVisibility
    val ballColor =
      when (RouletteRules.tileColorFor(safeOutcome.winningNumber)) {
        TileColor.EMERALD -> EmeraldBright
        TileColor.RED -> CrimsonTile
        TileColor.SLATE -> SlateTile
      }
    val colorLabel =
      when (RouletteRules.tileColorFor(safeOutcome.winningNumber)) {
        TileColor.EMERALD -> "GREEN"
        TileColor.RED -> strings.redBadge
        TileColor.SLATE -> strings.blackBadge
      }
    val isWin = safeOutcome.payoutWon > 0L

    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .background(Color.Black.copy(alpha = 0.56f))
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onDismiss,
          )
          .padding(horizontal = 24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = VelvetCard,
        modifier =
          Modifier
            .fillMaxWidth()
            .widthIn(max = 330.dp)
            .shadow(18.dp, RoundedCornerShape(20.dp))
            .border(
              2.dp,
              Brush.linearGradient(listOf(GoldBright, RoyalGold, GoldDeep)),
              RoundedCornerShape(20.dp),
            )
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
              onClick = {},
            ),
      ) {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(Brush.verticalGradient(listOf(EmeraldFeltDark.copy(alpha = 0.9f), VelvetCard)))
              .padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(modifier = Modifier.fillMaxWidth()) {
            Image(
              painter = painterResource(id = R.drawable.img_local_maharashtra_logo),
              contentDescription = "Local Maharashtra Result Popup Logo",
              contentScale = ContentScale.Crop,
              modifier =
                Modifier
                  .align(Alignment.Center)
                  .size(54.dp)
                  .shadow(8.dp, CircleShape)
                  .clip(CircleShape)
                  .border(2.dp, GoldBright, CircleShape)
                  .testTag("result_popup_brand_logo"),
            )
            IconButton(
              onClick = onDismiss,
              modifier = Modifier.align(Alignment.TopEnd).minimumInteractiveComponentSize(),
            ) {
              Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Close",
                tint = CreamText,
              )
            }
          }

          Text(
            text = "LOCAL MAHARASHTRA • ROUND #$roundNumber",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp),
            color = MutedGoldText,
          )

          Box(
            modifier =
              Modifier
                .size(52.dp)
                .shadow(6.dp, CircleShape)
                .clip(CircleShape)
                .background(ballColor)
                .border(2.5.dp, GoldBright, CircleShape),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = safeOutcome.winningNumber.toString(),
              style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold),
              color = CreamText,
            )
          }

          Text(
            text =
              if (isWin) {
                "🏆 ${strings.winBannerPrefix} +${RouletteRules.formatRupees(safeOutcome.payoutWon)}"
              } else {
                "🎯 ${strings.winningNumberLabel}: #${safeOutcome.winningNumber} ($colorLabel)"
              },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = if (isWin) GoldBright else CreamText,
            textAlign = TextAlign.Center,
          )

          Text(
            text =
              if (isWin) {
                "#${safeOutcome.winningNumber} ($colorLabel) landed! Credited to wallet."
              } else {
                strings.noWinSub
              },
            style = MaterialTheme.typography.bodySmall,
            color = CreamText.copy(alpha = 0.85f),
            textAlign = TextAlign.Center,
          )
        }
      }
    }
  }
}

@Composable
fun ExpandedSpinWheelOverlay(
  visible: Boolean,
  roundNumber: Long,
  isSpinning: Boolean,
  pendingWinningNumber: Int?,
  outcome: SpinOutcome?,
  isMuted: Boolean,
  strings: LocalizedStrings,
  onToggleMute: () -> Unit,
  onPocketTick: () -> Unit,
  onSpinFinished: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val backdropAlpha by
    animateFloatAsState(
      targetValue = if (visible) 0.82f else 0f,
      animationSpec = tween(durationMillis = 360),
      label = "expanded_wheel_backdrop_alpha",
    )

  AnimatedVisibility(
    visible = visible,
    enter =
      fadeIn(tween(260)) +
        scaleIn(initialScale = 0.34f, animationSpec = tween(420, easing = FastOutSlowInEasing)) +
        slideInVertically(animationSpec = tween(420, easing = FastOutSlowInEasing)) { -it / 3 },
    exit =
      fadeOut(tween(340)) +
        scaleOut(targetScale = 0.34f, animationSpec = tween(460, easing = FastOutSlowInEasing)) +
        slideOutVertically(animationSpec = tween(460, easing = FastOutSlowInEasing)) { -it / 3 },
    modifier = modifier.fillMaxSize().testTag("expanded_spin_wheel_overlay"),
  ) {
    BoxWithConstraints(
      modifier =
        Modifier
          .fillMaxSize()
          .background(Color.Black.copy(alpha = backdropAlpha))
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = {},
          )
          .padding(horizontal = 16.dp, vertical = 20.dp),
      contentAlignment = Alignment.Center,
    ) {
      val wheelSize = minOf(maxWidth * 0.80f, maxHeight * 0.44f, 296.dp)
      val revealNum = if (!isSpinning) outcome?.winningNumber else null

      IconButton(
        onClick = onToggleMute,
        modifier =
          Modifier
            .align(Alignment.TopEnd)
            .padding(top = 12.dp, end = 4.dp)
            .clip(CircleShape)
            .background(VelvetCard.copy(alpha = 0.88f))
            .border(1.2.dp, RoyalGold.copy(alpha = 0.7f), CircleShape)
            .minimumInteractiveComponentSize()
            .testTag("overlay_sound_toggle"),
      ) {
        Icon(
          imageVector =
            if (isMuted) Icons.AutoMirrored.Filled.VolumeOff
            else Icons.AutoMirrored.Filled.VolumeUp,
          contentDescription = stringResource(R.string.cd_sound_toggle),
          tint = if (isMuted) MutedGoldText else GoldBright,
        )
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = VelvetCard.copy(alpha = 0.92f),
          modifier = Modifier.border(1.2.dp, GoldBright.copy(alpha = 0.75f), RoundedCornerShape(999.dp)),
        ) {
          Text(
            text =
              if (isSpinning) "🎰 ROUND #$roundNumber • SPINNING..."
              else "🏆 ROUND #$roundNumber • RESULT #${revealNum ?: "--"}",
            style =
              MaterialTheme.typography.labelLarge.copy(
                fontFamily = CinzelFontFamily,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp,
              ),
            color = GoldBright,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
          )
        }

        RouletteWheelCanvas(
          wheelDiameter = wheelSize,
          pendingWinningNumber = pendingWinningNumber,
          isSpinning = isSpinning,
          lastOutcome = outcome,
          highlightWinningNumber = revealNum,
          driveSpinAnimation = true,
          onPocketTick = onPocketTick,
          onSpinFinished = onSpinFinished,
        )

        AnimatedVisibility(
          visible = !isSpinning && outcome != null,
          enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.85f, animationSpec = tween(260)),
          exit = fadeOut(tween(180)),
        ) {
          val safeOutcome = outcome ?: return@AnimatedVisibility
          val ballColor =
            when (RouletteRules.tileColorFor(safeOutcome.winningNumber)) {
              TileColor.EMERALD -> EmeraldBright
              TileColor.RED -> CrimsonTile
              TileColor.SLATE -> SlateTile
            }
          val colorLabel =
            when (RouletteRules.tileColorFor(safeOutcome.winningNumber)) {
              TileColor.EMERALD -> "GREEN"
              TileColor.RED -> strings.redBadge
              TileColor.SLATE -> strings.blackBadge
            }
          val isWin = safeOutcome.payoutWon > 0L

          Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (isWin) EmeraldFeltDark else VelvetCard,
            modifier =
              Modifier
                .fillMaxWidth()
                .widthIn(max = 330.dp)
                .shadow(16.dp, RoundedCornerShape(18.dp))
                .border(2.dp, GoldBright, RoundedCornerShape(18.dp))
                .testTag("expanded_wheel_result_card"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Box(
                modifier =
                  Modifier
                    .size(48.dp)
                    .shadow(8.dp, CircleShape)
                    .clip(CircleShape)
                    .background(ballColor)
                    .border(2.5.dp, GoldBright, CircleShape),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = safeOutcome.winningNumber.toString(),
                  style =
                    MaterialTheme.typography.titleLarge.copy(
                      fontFamily = JetBrainsMonoFontFamily,
                      fontWeight = FontWeight.ExtraBold,
                    ),
                  color = CreamText,
                )
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text =
                    if (isWin) "🏆 ${strings.winBannerPrefix} +${RouletteRules.formatRupees(safeOutcome.payoutWon)}"
                    else "🎯 ${strings.winningNumberLabel}: #${safeOutcome.winningNumber} ($colorLabel)",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                  color = if (isWin) GoldBright else CreamText,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text =
                    if (isWin) "#${safeOutcome.winningNumber} ($colorLabel) • Credited to Wallet"
                    else strings.noWinSub,
                  style = MaterialTheme.typography.bodySmall,
                  color = CreamText.copy(alpha = 0.85f),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }
  }
}
