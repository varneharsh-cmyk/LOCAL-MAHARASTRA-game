package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.SpinRecord
import com.example.model.LocalizedStrings
import com.example.model.RouletteRules
import com.example.model.SessionBetRecord
import com.example.model.SessionBetStatus
import com.example.model.WalletTransactionRecord
import com.example.model.WalletTxType
import com.example.ui.theme.CreamText
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.GoldBright
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MutedGoldText
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalVelvetBlack
import com.example.ui.theme.VelvetCard
import com.example.ui.theme.VelvetElevated
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MyHistoryTransactionsDialog(
  sessionBets: List<SessionBetRecord>,
  recentSpins: List<SpinRecord>,
  transactions: List<WalletTransactionRecord>,
  strings: LocalizedStrings,
  onDismiss: () -> Unit,
) {
  var selectedTab by remember { mutableIntStateOf(0) }
  val timeFormatter = remember { SimpleDateFormat("hh:mm a", Locale.US) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth(0.94f)
          .heightIn(max = 560.dp)
          .border(1.5.dp, RoyalGold, RoundedCornerShape(20.dp))
          .testTag("my_history_transactions_dialog"),
    ) {
      Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = strings.myHistoryTransactionsTitle,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = GoldBright,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("close_history_dialog_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Close history",
              tint = MutedGoldText,
            )
          }
        }

        TabRow(
          selectedTabIndex = selectedTab,
          containerColor = VelvetElevated,
          contentColor = GoldBright,
          indicator = { tabPositions ->
            if (selectedTab < tabPositions.size) {
              TabRowDefaults.SecondaryIndicator(
                modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                color = GoldBright,
              )
            }
          },
          modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)),
        ) {
          Tab(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            text = { Text(strings.myBetsTabLabel, fontWeight = FontWeight.Bold) },
            modifier = Modifier.testTag("history_tab_bets"),
          )
          Tab(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            text = { Text(strings.walletTxTabLabel, fontWeight = FontWeight.Bold) },
            modifier = Modifier.testTag("history_tab_tx"),
          )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (selectedTab == 0) {
          val betRows =
            if (sessionBets.isNotEmpty()) {
              sessionBets.sortedByDescending { it.placedAtMs }
            } else {
              emptyList()
            }
          if (betRows.isEmpty() && recentSpins.isEmpty()) {
            Box(
              modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(strings.noSpinHistoryAdmin, color = MutedGoldText)
            }
          } else {
            LazyColumn(
              modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (betRows.isNotEmpty()) {
                items(betRows, key = { "${it.sessionId}_${it.betId}" }) { b ->
                  val statusText =
                    when (b.status) {
                      SessionBetStatus.PENDING -> "LIVE / PENDING"
                      SessionBetStatus.WON -> "WON (+${RouletteRules.formatRupees(b.winAmount)})"
                      SessionBetStatus.LOST -> "LOST (₹0)"
                    }
                  val statusColor =
                    when (b.status) {
                      SessionBetStatus.PENDING -> GoldBright
                      SessionBetStatus.WON -> EmeraldBright
                      SessionBetStatus.LOST -> CrimsonBright
                    }
                  Row(
                    modifier =
                      Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(VelvetElevated)
                        .border(1.dp, RoyalGold.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = "Round #${b.roundNumber} • ${b.selectedLabel}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = CreamText,
                      )
                      Text(
                        text = "Bet ${RouletteRules.formatRupees(b.betAmount)} • ${timeFormatter.format(Date(b.placedAtMs))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedGoldText,
                      )
                    }
                    Text(
                      text = statusText,
                      style =
                        MaterialTheme.typography.labelMedium.copy(
                          fontFamily = JetBrainsMonoFontFamily,
                          fontWeight = FontWeight.ExtraBold,
                        ),
                      color = statusColor,
                    )
                  }
                }
              } else {
                items(recentSpins.take(20), key = { it.id }) { s ->
                  val won = s.payoutWon > 0L
                  Row(
                    modifier =
                      Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(VelvetElevated)
                        .border(1.dp, RoyalGold.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = "Round #${s.roundNumber} • Winner #${s.winningNumber}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = CreamText,
                      )
                      Text(
                        text = s.betSummary.ifBlank { "Auto Watch" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedGoldText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    Text(
                      text =
                        if (won) "+${RouletteRules.formatRupees(s.payoutWon)}"
                        else if (s.totalBet > 0L) "-${RouletteRules.formatRupees(s.totalBet)}"
                        else "WATCH",
                      style =
                        MaterialTheme.typography.labelMedium.copy(
                          fontFamily = JetBrainsMonoFontFamily,
                          fontWeight = FontWeight.ExtraBold,
                        ),
                      color = if (won) EmeraldBright else if (s.totalBet > 0L) CrimsonBright else MutedGoldText,
                    )
                  }
                }
              }
            }
          }
        } else {
          if (transactions.isEmpty()) {
            Box(
              modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(strings.noTransactionsHint, color = MutedGoldText)
            }
          } else {
            LazyColumn(
              modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(transactions, key = { "${it.txId}_${it.timestampMs}" }) { tx ->
                val isPositive = tx.type == WalletTxType.DEPOSIT || tx.type == WalletTxType.WIN
                val sign = if (isPositive) "+" else "-"
                Row(
                  modifier =
                    Modifier.fillMaxWidth()
                      .clip(RoundedCornerShape(12.dp))
                      .background(VelvetElevated)
                      .border(1.dp, RoyalGold.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                      .padding(horizontal = 12.dp, vertical = 10.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "${tx.type.name} • ${tx.note}",
                      style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                      color = CreamText,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text =
                        "${timeFormatter.format(Date(tx.timestampMs))} • Bal ${RouletteRules.formatRupees(tx.balanceAfter)}",
                      style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                      color = MutedGoldText,
                    )
                  }
                  Text(
                    text = "$sign${RouletteRules.formatRupees(tx.amount)}",
                    style =
                      MaterialTheme.typography.labelLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                      ),
                    color = if (isPositive) EmeraldBright else CrimsonBright,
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
