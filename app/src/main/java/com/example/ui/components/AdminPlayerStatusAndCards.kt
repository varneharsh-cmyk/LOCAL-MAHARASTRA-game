package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LmPlayer
import com.example.model.LocalizedStrings
import com.example.model.RouletteRules
import com.example.model.UserStatusCounts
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
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTileDark
import com.example.ui.theme.VelvetCard
import com.example.ui.theme.VelvetElevated
import com.example.viewmodel.PlayerStatusFilter

@Composable
fun AdminUserStatusCounterBar(
  counts: UserStatusCounts,
  strings: LocalizedStrings,
  modifier: Modifier = Modifier,
) {
  val pulseTransition = rememberInfiniteTransition(label = "live_kpi_pulse")
  val liveDotAlpha by
    pulseTransition.animateFloat(
      initialValue = 0.45f,
      targetValue = 1.0f,
      animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
      label = "live_dot_alpha",
    )

  Row(
    modifier = modifier.fillMaxWidth().testTag("admin_user_status_counter_bar"),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // 1. Total Created IDs
    KpiCounterCard(
      label = strings.totalCreatedIdsLabel,
      count = counts.totalCreatedIds,
      accentColor = GoldBright,
      borderColor = RoyalGold.copy(alpha = 0.55f),
      containerBrush = Brush.verticalGradient(listOf(VelvetCard, VelvetElevated)),
      leadingBadge = {
        Icon(
          imageVector = Icons.Filled.Groups,
          contentDescription = null,
          tint = GoldBright,
          modifier = Modifier.size(16.dp),
        )
      },
      modifier = Modifier.weight(1f).testTag("kpi_total_ids_card"),
    )

    // 2. Live Online Users (lastActive within 25s, refreshed every 5s)
    KpiCounterCard(
      label = strings.liveOnlineUsersLabel,
      count = counts.liveOnlineUsers,
      accentColor = EmeraldBright,
      borderColor = EmeraldBright.copy(alpha = if (counts.liveOnlineUsers > 0) liveDotAlpha else 0.4f),
      containerBrush = Brush.verticalGradient(listOf(EmeraldFeltDark, VelvetCard)),
      leadingBadge = {
        Box(
          modifier =
            Modifier.size(10.dp)
              .clip(CircleShape)
              .background(EmeraldBright.copy(alpha = if (counts.liveOnlineUsers > 0) liveDotAlpha else 0.6f))
        )
      },
      modifier = Modifier.weight(1f).testTag("kpi_live_users_card"),
    )

    // 3. Offline Users (Total - Live)
    KpiCounterCard(
      label = strings.offlineUsersLabel,
      count = counts.offlineUsers,
      accentColor = MutedGoldText,
      borderColor = SlateBorder,
      containerBrush = Brush.verticalGradient(listOf(SlateTileDark, VelvetElevated)),
      leadingBadge = {
        Box(
          modifier =
            Modifier.size(10.dp)
              .clip(CircleShape)
              .background(SlateBorder)
        )
      },
      modifier = Modifier.weight(1f).testTag("kpi_offline_users_card"),
    )
  }
}

@Composable
private fun KpiCounterCard(
  label: String,
  count: Int,
  accentColor: Color,
  borderColor: Color,
  containerBrush: Brush,
  leadingBadge: @Composable () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(12.dp))
        .background(containerBrush)
        .border(1.dp, borderColor, RoundedCornerShape(12.dp))
        .padding(horizontal = 8.dp, vertical = 9.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      leadingBadge()
      Text(
        text = count.toString(),
        style =
          MaterialTheme.typography.titleMedium.copy(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 18.sp,
          ),
        color = accentColor,
      )
    }
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
      color = CreamText.copy(alpha = 0.9f),
      textAlign = TextAlign.Center,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun PlayerStatusFilterRow(
  selectedFilter: PlayerStatusFilter,
  counts: UserStatusCounts,
  strings: LocalizedStrings,
  onSelectFilter: (PlayerStatusFilter) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .background(VelvetElevated)
        .border(1.dp, RoyalGold.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
        .padding(4.dp)
        .testTag("player_status_filter_row"),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    StatusFilterChip(
      label = "${strings.filterAllLabel} (${counts.totalCreatedIds})",
      selected = selectedFilter == PlayerStatusFilter.ALL,
      activeColor = RoyalGold,
      onClick = { onSelectFilter(PlayerStatusFilter.ALL) },
      modifier = Modifier.weight(1f).testTag("filter_all_players"),
    )
    StatusFilterChip(
      label = "${strings.filterLiveOnlyLabel} (${counts.liveOnlineUsers})",
      selected = selectedFilter == PlayerStatusFilter.LIVE_ONLY,
      activeColor = EmeraldBright,
      onClick = { onSelectFilter(PlayerStatusFilter.LIVE_ONLY) },
      modifier = Modifier.weight(1f).testTag("filter_live_players"),
    )
    StatusFilterChip(
      label = "${strings.filterOfflineOnlyLabel} (${counts.offlineUsers})",
      selected = selectedFilter == PlayerStatusFilter.OFFLINE_ONLY,
      activeColor = MutedGoldText,
      onClick = { onSelectFilter(PlayerStatusFilter.OFFLINE_ONLY) },
      modifier = Modifier.weight(1f).testTag("filter_offline_players"),
    )
  }
}

@Composable
private fun StatusFilterChip(
  label: String,
  selected: Boolean,
  activeColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(8.dp))
        .background(if (selected) activeColor else VelvetCard)
        .border(
          1.dp,
          if (selected) activeColor else SlateBorder.copy(alpha = 0.6f),
          RoundedCornerShape(8.dp),
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 6.dp, vertical = 8.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style =
        MaterialTheme.typography.labelSmall.copy(
          fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
          fontSize = 11.sp,
        ),
      color = if (selected) RoyalVelvetBlack else CreamText,
      textAlign = TextAlign.Center,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerLedgerCard(
  player: LmPlayer,
  isActive: Boolean,
  isLive: Boolean,
  lastSeenLabel: String,
  amountInput: String,
  isBusy: Boolean,
  strings: LocalizedStrings,
  onAmountChanged: (String) -> Unit,
  onSelectActive: () -> Unit,
  onDeposit: () -> Unit,
  onWithdraw: () -> Unit,
  onSettleToZero: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = VelvetCard,
    modifier =
      Modifier.fillMaxWidth()
        .border(
          width = if (isActive || isLive) 1.6.dp else 1.dp,
          brush =
            Brush.linearGradient(
              when {
                isActive || isLive -> listOf(EmeraldBright, GoldBright)
                else -> listOf(RoyalGold.copy(alpha = 0.6f), GoldDeep.copy(alpha = 0.4f))
              }
            ),
          shape = RoundedCornerShape(16.dp),
        )
        .testTag("ledger_player_card_${player.id}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          FlowRow(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = player.username,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = CreamText,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )

            // Real-Time LIVE / OFFLINE (Last seen) status badge
            Text(
              text =
                if (isLive) strings.statusLiveBadge
                else "${strings.statusOfflinePrefix} ($lastSeenLabel)",
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 10.sp,
                ),
              color = if (isLive) RoyalVelvetBlack else MutedGoldText,
              modifier =
                Modifier.clip(RoundedCornerShape(6.dp))
                  .background(if (isLive) EmeraldBright else SlateTileDark)
                  .border(
                    1.dp,
                    if (isLive) GoldBright.copy(alpha = 0.7f) else SlateBorder,
                    RoundedCornerShape(6.dp),
                  )
                  .padding(horizontal = 6.dp, vertical = 2.dp)
                  .testTag("player_status_badge_${player.id}"),
            )

            if (isActive) {
              Text(
                text = strings.activePlayerBadge,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = RoyalVelvetBlack,
                modifier =
                  Modifier.clip(RoundedCornerShape(6.dp))
                    .background(GoldBright)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
          Text(
            text =
              "${strings.ledgerDepositedLabel}: ${RouletteRules.formatRupees(player.totalDeposited)}  •  " +
                "${strings.ledgerWithdrawnLabel}: ${RouletteRules.formatRupees(player.totalWithdrawn)}",
            style = MaterialTheme.typography.bodySmall,
            color = MutedGoldText,
          )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(horizontalAlignment = Alignment.End) {
          Text(
            text = strings.ledgerBalanceLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MutedGoldText,
          )
          Text(
            text = RouletteRules.formatRupees(player.balance),
            style =
              MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
              ),
            color = if (player.balance > 0L) GoldBright else MutedGoldText,
            modifier = Modifier.testTag("ledger_balance_${player.id}"),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = amountInput,
          onValueChange = onAmountChanged,
          singleLine = true,
          enabled = !isBusy,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          placeholder = {
            Text(
              text = strings.amountHint,
              color = MutedGoldText.copy(alpha = 0.7f),
              style = MaterialTheme.typography.bodySmall,
            )
          },
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = GoldBright,
              unfocusedBorderColor = RoyalGold.copy(alpha = 0.35f),
              focusedTextColor = CreamText,
              unfocusedTextColor = CreamText,
              cursorColor = GoldBright,
              focusedContainerColor = VelvetElevated,
              unfocusedContainerColor = VelvetElevated,
            ),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.weight(1f).testTag("ledger_amount_input_${player.id}"),
        )

        FilledTonalButton(
          onClick = onDeposit,
          enabled = !isBusy,
          colors =
            ButtonDefaults.filledTonalButtonColors(
              containerColor = EmeraldBright,
              contentColor = RoyalVelvetBlack,
            ),
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .testTag("ledger_deposit_button_${player.id}"),
        ) {
          Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = strings.depositButton.removePrefix("+ "),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
          )
        }

        FilledTonalButton(
          onClick = onWithdraw,
          enabled = !isBusy && player.balance > 0L,
          colors =
            ButtonDefaults.filledTonalButtonColors(
              containerColor = CrimsonTile,
              contentColor = CreamText,
            ),
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .testTag("ledger_withdraw_button_${player.id}"),
        ) {
          Icon(
            imageVector = Icons.Filled.Remove,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = strings.withdrawButton.removePrefix("- "),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilledTonalButton(
          onClick = onSelectActive,
          enabled = !isBusy && !isActive,
          colors =
            ButtonDefaults.filledTonalButtonColors(
              containerColor = EmeraldFelt,
              contentColor = GoldBright,
            ),
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
          modifier =
            Modifier.weight(1f)
              .height(48.dp)
              .testTag("ledger_activate_button_${player.id}"),
        ) {
          Icon(
            imageVector = if (isActive) Icons.Filled.CheckCircle else Icons.Filled.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = if (isActive) strings.activePlayerBadge else strings.activatePlayerButton,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        OutlinedButton(
          onClick = onSettleToZero,
          enabled = !isBusy && player.balance > 0L,
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = EmeraldFeltDark.copy(alpha = 0.55f),
              contentColor = GoldBright,
            ),
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
          modifier =
            Modifier.weight(1f)
              .height(48.dp)
              .testTag("ledger_settle_zero_button_${player.id}"),
        ) {
          Icon(
            imageVector = Icons.Filled.CleaningServices,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = strings.settleZeroButton,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}
