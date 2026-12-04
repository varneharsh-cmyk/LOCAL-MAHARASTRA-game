package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.GoldBright
import com.example.ui.theme.RoyalGold
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class ConfettiParticle(
  val startXFraction: Float,
  val speedY: Float,
  val driftX: Float,
  val sizeDp: Float,
  val color: Color,
  val spinSpeed: Float,
  val phase: Float,
)

@Composable
fun ConfettiOverlay(burstId: Long, modifier: Modifier = Modifier) {
  if (burstId == 0L) return

  val progress = remember { Animatable(0f) }
  var particles by remember(burstId) {
    val palette = listOf(GoldBright, RoyalGold, EmeraldBright, CrimsonBright, Color.White)
    mutableStateOf(
      List(52) {
        ConfettiParticle(
          startXFraction = Random.nextFloat(),
          speedY = 0.65f + Random.nextFloat() * 0.7f,
          driftX = (Random.nextFloat() - 0.5f) * 140f,
          sizeDp = 5f + Random.nextFloat() * 6f,
          color = palette[it % palette.size],
          spinSpeed = (Random.nextFloat() - 0.5f) * 720f,
          phase = Random.nextFloat() * 6.28f,
        )
      }
    )
  }

  LaunchedEffect(burstId) {
    progress.snapTo(0f)
    progress.animateTo(1f, tween(durationMillis = 2200, easing = LinearEasing))
  }

  if (progress.value >= 1f) return

  Canvas(modifier = modifier.fillMaxSize()) {
    val t = progress.value
    val alpha = (1f - (t - 0.65f).coerceAtLeast(0f) / 0.35f).coerceIn(0f, 1f)

    particles.forEach { p ->
      val x = p.startXFraction * size.width + p.driftX * t + sin(t * 9f + p.phase) * 16f
      val y = -24f + t * size.height * p.speedY
      val s = p.sizeDp.dp.toPx()
      val center = Offset(x, y)
      rotate(degrees = t * p.spinSpeed, pivot = center) {
        drawRect(
          color = p.color.copy(alpha = alpha),
          topLeft = Offset(x - s / 2f, y - s * 0.32f),
          size = Size(s, s * 0.64f),
        )
      }
    }
  }
}
