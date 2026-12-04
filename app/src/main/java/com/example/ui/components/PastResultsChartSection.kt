package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LocalizedStrings
import com.example.model.PastResultsStats
import com.example.model.RouletteRules
import com.example.model.TileColor
import com.example.ui.theme.CreamText
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonTile
import com.example.ui.theme.EmeraldBright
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
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PastResultsChartSection(
  history: List<Int>,
  stats: PastResultsStats,
  currentRoundNumber: Long,
  roundSecondsRemaining: Int,
  isLockedOverride: Boolean,
  forcedWinningNumber: Int?,
  strings: LocalizedStrings,
  modifier: Modifier = Modifier,
) {
  var isExpanded by rememberSaveable { mutableStateOf(false) }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = VelvetElevated,
    modifier =
      modifier
        .fillMaxWidth()
        .border(1.dp, RoyalGold.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
        .testTag("past_results_chart_card"),
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = strings.last10Title,
          style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
          color = MutedGoldText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(6.dp))
        val roundTag =
          if (isLockedOverride && forcedWinningNumber != null) {
            String.format(
              Locale.US,
              "R#%d • %02ds • LOCK #%d",
              currentRoundNumber,
              roundSecondsRemaining,
              forcedWinningNumber,
            )
          } else {
            String.format(
              Locale.US,
              "R#%d • %02ds • 24/7 AUTO",
              currentRoundNumber,
              roundSecondsRemaining,
            )
          }
        Text(
          text = roundTag,
          style =
            MaterialTheme.typography.labelSmall.copy(
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.Bold,
            ),
          color = if (isLockedOverride) GoldBright else EmeraldBright,
          modifier =
            Modifier.clip(RoundedCornerShape(8.dp))
              .background(EmeraldFeltDark.copy(alpha = 0.85f))
              .border(
                1.dp,
                if (isLockedOverride) GoldBright.copy(alpha = 0.65f)
                else EmeraldBright.copy(alpha = 0.45f),
                RoundedCornerShape(8.dp),
              )
              .padding(horizontal = 7.dp, vertical = 3.dp)
              .testTag("main_round_timer_badge"),
        )
      }

      Spacer(modifier = Modifier.height(8.dp))

      if (history.isEmpty()) {
        Text(
          text = strings.emptyHistoryHint,
          style = MaterialTheme.typography.bodyMedium,
          color = MutedGoldText.copy(alpha = 0.7f),
        )
      } else {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .testTag("past_results_strip"),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          history.take(RouletteRules.MAX_HISTORY_SIZE).forEachIndexed { index, num ->
            val bg =
              when (RouletteRules.tileColorFor(num)) {
                TileColor.EMERALD -> EmeraldBright
                TileColor.RED -> CrimsonTile
                TileColor.SLATE -> SlateTileDark
              }
            val isNewest = index == 0
            Box(
              modifier =
                Modifier.size(34.dp)
                  .clip(CircleShape)
                  .background(bg)
                  .border(
                    width = if (isNewest) 2.dp else 1.dp,
                    color = if (isNewest) GoldBright else SlateBorder,
                    shape = CircleShape,
                  ),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = num.toString(),
                style =
                  MaterialTheme.typography.labelSmall.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily,
                  ),
                color = CreamText,
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedButton(
          onClick = { isExpanded = !isExpanded },
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .testTag("toggle_results_stats_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.BarChart,
            contentDescription = null,
            tint = GoldBright,
            modifier = Modifier.size(17.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = if (isExpanded) strings.hideFullStatsButton else strings.viewFullStatsButton,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
            color = GoldBright,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Icon(
            imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = null,
            tint = GoldBright,
            modifier = Modifier.size(18.dp),
          )
        }

        AnimatedVisibility(
          visible = isExpanded,
          enter = fadeIn() + expandVertically(),
          exit = fadeOut() + shrinkVertically(),
        ) {
          Column(
            modifier =
              Modifier.fillMaxWidth()
                .padding(top = 10.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(VelvetCard)
                .border(1.dp, RoyalGold.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                .padding(12.dp)
                .testTag("past_results_stats_panel"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            // 1. Color Distribution Bar (RED vs BLACK vs GREEN)
            Text(
              text = strings.colorBreakdownTitle,
              style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
              color = GoldBright,
            )
            if (stats.totalSpins > 0) {
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(RoyalVelvetBlack)
                    .border(1.dp, SlateBorder, RoundedCornerShape(7.dp)),
              ) {
                if (stats.redCount > 0) {
                  Box(
                    modifier =
                      Modifier.weight(stats.redCount.toFloat())
                        .fillMaxHeight()
                        .background(CrimsonBright)
                  )
                }
                if (stats.blackCount > 0) {
                  Box(
                    modifier =
                      Modifier.weight(stats.blackCount.toFloat())
                        .fillMaxHeight()
                        .background(SlateTile)
                  )
                }
                if (stats.greenCount > 0) {
                  Box(
                    modifier =
                      Modifier.weight(stats.greenCount.toFloat())
                        .fillMaxHeight()
                        .background(EmeraldBright)
                  )
                }
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "🔴 RED ${stats.redPercent}% (${stats.redCount})",
                  style =
                    MaterialTheme.typography.labelSmall.copy(
                      fontFamily = JetBrainsMonoFontFamily,
                    ),
                  color = CreamText,
                )
                Text(
                  text = "⚫ BLACK ${stats.blackPercent}% (${stats.blackCount})",
                  style =
                    MaterialTheme.typography.labelSmall.copy(
                      fontFamily = JetBrainsMonoFontFamily,
                    ),
                  color = MutedGoldText,
                )
                Text(
                  text = "🟢 0: ${stats.greenPercent}% (${stats.greenCount})",
                  style =
                    MaterialTheme.typography.labelSmall.copy(
                      fontFamily = JetBrainsMonoFontFamily,
                    ),
                  color = EmeraldBright,
                )
              }
            }

            HorizontalDivider(color = RoyalGold.copy(alpha = 0.16f))

            // 2. Even vs Odd Ratio
            Text(
              text = strings.evenOddRatioTitle,
              style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
              color = GoldBright,
            )
            val parityTotal = stats.evenCount + stats.oddCount
            if (parityTotal > 0) {
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(RoyalVelvetBlack)
                    .border(1.dp, SlateBorder, RoundedCornerShape(6.dp)),
              ) {
                if (stats.evenCount > 0) {
                  Box(
                    modifier =
                      Modifier.weight(stats.evenCount.toFloat())
                        .fillMaxHeight()
                        .background(EvenSapphire)
                  )
                }
                if (stats.oddCount > 0) {
                  Box(
                    modifier =
                      Modifier.weight(stats.oddCount.toFloat())
                        .fillMaxHeight()
                        .background(OddPlum)
                  )
                }
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "${strings.evenBadge}: ${stats.evenPercent}% (${stats.evenCount})",
                  style =
                    MaterialTheme.typography.labelSmall.copy(
                      fontFamily = JetBrainsMonoFontFamily,
                    ),
                  color = CreamText,
                )
                Text(
                  text = "${strings.oddBadge}: ${stats.oddPercent}% (${stats.oddCount})",
                  style =
                    MaterialTheme.typography.labelSmall.copy(
                      fontFamily = JetBrainsMonoFontFamily,
                    ),
                  color = MutedGoldText,
                )
              }
            } else {
              Text(
                text = "0 (Green) — 0%",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                color = MutedGoldText,
              )
            }

            HorizontalDivider(color = RoyalGold.copy(alpha = 0.16f))

            // 3. Hot Numbers
            if (stats.hotNumbers.isNotEmpty()) {
              Text(
                text = strings.hotNumbersTitle,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                color = GoldBright,
              )
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                stats.hotNumbers.forEach { stat ->
                  val chipBg =
                    when (RouletteRules.tileColorFor(stat.number)) {
                      TileColor.EMERALD -> EmeraldBright
                      TileColor.RED -> CrimsonTile
                      TileColor.SLATE -> SlateTileDark
                    }
                  Row(
                    modifier =
                      Modifier.clip(RoundedCornerShape(10.dp))
                        .background(chipBg)
                        .border(1.dp, GoldBright.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                  ) {
                    Text(
                      text = "#${stat.number}",
                      style =
                        MaterialTheme.typography.labelLarge.copy(
                          fontFamily = JetBrainsMonoFontFamily,
                          fontSize = 12.sp,
                        ),
                      color = CreamText,
                    )
                    Text(
                      text = "${stat.count}x",
                      style =
                        MaterialTheme.typography.labelSmall.copy(
                          fontFamily = JetBrainsMonoFontFamily,
                          fontWeight = FontWeight.ExtraBold,
                        ),
                      color = GoldBright,
                    )
                  }
                }
              }
            }

            // 4. Cold Numbers
            if (stats.coldNumbers.isNotEmpty()) {
              Text(
                text = strings.coldNumbersTitle,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                color = MutedGoldText,
              )
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                stats.coldNumbers.forEach { coldNum ->
                  Box(
                    modifier =
                      Modifier.clip(RoundedCornerShape(8.dp))
                        .background(RoyalVelvetBlack)
                        .border(1.dp, SlateBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                  ) {
                    Text(
                      text = "#$coldNum",
                      style =
                        MaterialTheme.typography.labelSmall.copy(
                          fontFamily = JetBrainsMonoFontFamily,
                        ),
                      color = MutedGoldText,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
