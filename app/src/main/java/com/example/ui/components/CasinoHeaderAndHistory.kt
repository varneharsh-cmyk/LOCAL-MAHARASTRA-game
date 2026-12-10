package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import com.example.R
import com.example.model.AppLanguage
import com.example.model.LocalizedStrings
import com.example.model.PastResultsStats
import com.example.model.RouletteRules
import com.example.model.TileColor
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.CreamText
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonTile
import com.example.ui.theme.CrimsonTileDark
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldFeltDark
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldDeep
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MutedGoldText
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalVelvetBlack
import com.example.ui.theme.SlateTile
import com.example.ui.theme.VelvetCard
import com.example.ui.theme.VelvetElevated

@Composable
fun CasinoTopHeader(
  language: AppLanguage,
  isMuted: Boolean,
  strings: LocalizedStrings,
  onSelectLanguage: (AppLanguage) -> Unit,
  onToggleMute: () -> Unit,
  onSignOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
      ) {
        Box(
          modifier =
            Modifier
              .clip(RoundedCornerShape(14.dp))
              .background(
                Brush.verticalGradient(
                  listOf(Color(0xFF2A0808), Color(0xFF140404))
                )
              )
              .border(
                1.5.dp,
                Brush.horizontalGradient(listOf(GoldBright, RoyalGold, GoldDeep)),
                RoundedCornerShape(14.dp),
              )
              .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Box(
                modifier =
                  Modifier.size(24.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(GoldBright, RoyalGold, GoldDeep)))
                    .border(1.dp, CreamText.copy(alpha = 0.8f), CircleShape),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Filled.Casino,
                  contentDescription = null,
                  tint = RoyalVelvetBlack,
                  modifier = Modifier.size(14.dp),
                )
              }
              Text(
                text = strings.brandTitle,
                style =
                  MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = CinzelFontFamily,
                    fontWeight = FontWeight.Black,
                    fontSize = 17.sp,
                    letterSpacing = 2.sp,
                  ),
                color = GoldBright,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = RoyalVelvetBlack.copy(alpha = 0.85f),
              modifier = Modifier.border(0.8.dp, GoldBright.copy(alpha = 0.6f), RoundedCornerShape(6.dp)),
            ) {
              Text(
                text = "★ ${strings.brandSubtitle.uppercase()} ★",
                style =
                  MaterialTheme.typography.labelSmall.copy(
                    fontFamily = CinzelFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.sp,
                    letterSpacing = 1.5.sp,
                  ),
                color = GoldBright,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
              )
            }
          }
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = onToggleMute,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("sound_toggle_button"),
        ) {
          Icon(
            imageVector =
              if (isMuted) Icons.AutoMirrored.Filled.VolumeOff
              else Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = stringResource(R.string.cd_sound_toggle),
            tint = if (isMuted) MutedGoldText else GoldBright,
          )
        }
        IconButton(
          onClick = onSignOut,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("sign_out_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Logout,
            contentDescription = stringResource(R.string.cd_sign_out),
            tint = MutedGoldText,
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    // Hindi / Marathi / English Language Toggle
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(VelvetElevated)
          .border(1.dp, RoyalGold.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
          .padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      AppLanguage.entries.forEach { lang ->
        val selected = lang == language
        Box(
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(9.dp))
              .background(
                if (selected) Brush.horizontalGradient(listOf(RoyalGold, GoldBright))
                else Brush.horizontalGradient(listOf(VelvetElevated, VelvetElevated))
              )
              .clickable { onSelectLanguage(lang) }
              .testTag("lang_${lang.code.lowercase()}"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = lang.nativeLabel,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) RoyalVelvetBlack else MutedGoldText,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
          )
        }
      }
    }
  }
}

@Composable
fun AnnouncementTickerBanner(
  announcementText: String,
  strings: LocalizedStrings,
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(
    visible = announcementText.isNotBlank(),
    enter = expandVertically(),
    exit = shrinkVertically(),
    modifier = modifier,
  ) {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = VelvetElevated,
      modifier =
        Modifier.fillMaxWidth()
          .border(1.dp, GoldBright.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
          .testTag("announcement_ticker_banner"),
    ) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .background(Brush.horizontalGradient(listOf(GoldDeep.copy(alpha = 0.25f), VelvetElevated)))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Campaign,
          contentDescription = stringResource(R.string.cd_announcement_ticker),
          tint = GoldBright,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = strings.announcementLabel,
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
          color = RoyalVelvetBlack,
          modifier =
            Modifier.clip(RoundedCornerShape(6.dp))
              .background(GoldBright)
              .padding(horizontal = 6.dp, vertical = 2.dp),
        )
        Text(
          text = announcementText.trim(),
          style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
          color = CreamText,
          maxLines = 1,
          modifier = Modifier.weight(1f).basicMarquee(),
        )
      }
    }
  }
}

@Composable
fun ReconnectStatusBanner(
  isOffline: Boolean,
  strings: LocalizedStrings,
  onRetrySync: () -> Unit,
  modifier: Modifier = Modifier,
) {
  AnimatedVisibility(
    visible = isOffline,
    enter = expandVertically(),
    exit = shrinkVertically(),
    modifier = modifier,
  ) {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = CrimsonTileDark,
      modifier =
        Modifier.fillMaxWidth()
          .border(1.2.dp, CrimsonBright, RoundedCornerShape(12.dp))
          .testTag("reconnect_banner"),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Filled.WifiOff,
            contentDescription = stringResource(R.string.cd_reconnect_banner),
            tint = GoldBright,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = strings.reconnectingMessage,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
            color = CreamText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
        TextButton(
          onClick = onRetrySync,
          colors = ButtonDefaults.textButtonColors(contentColor = GoldBright),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("retry_sync_button"),
        ) {
          Text(strings.retrySyncButton, fontWeight = FontWeight.ExtraBold)
        }
      }
    }
  }
}

@Composable
fun TopLast10ResultsStrip(
  history: List<Int>,
  strings: LocalizedStrings,
  modifier: Modifier = Modifier,
) {
  val last10 = history.take(10)
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = VelvetCard,
    modifier =
      modifier
        .fillMaxWidth()
        .border(1.dp, RoyalGold.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
        .testTag("top_last10_strip"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = strings.last10StripLabel,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = GoldBright,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (last10.isEmpty()) {
        Text(
          text = strings.emptyHistoryHint,
          style = MaterialTheme.typography.bodySmall,
          color = MutedGoldText,
        )
      } else {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                Modifier.size(32.dp)
                  .clip(CircleShape)
                  .background(bg)
                  .border(
                    width = if (idx == 0) 2.dp else 1.dp,
                    color = if (idx == 0) GoldBright else RoyalGold.copy(alpha = 0.45f),
                    shape = CircleShape,
                  ),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = num.toString(),
                style =
                  MaterialTheme.typography.labelLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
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

@Composable
fun WalletAndHistorySection(
  walletBalance: Long,
  liveBalance: Long = walletBalance,
  winningCoins: Long = 0L,
  totalAddedBalance: Long = 0L,
  totalWithdrawn: Long = 0L,
  activePlayerName: String?,
  history: List<Int>,
  pastResultsStats: PastResultsStats,
  currentRoundNumber: Long,
  roundSecondsRemaining: Int,
  isLockedOverride: Boolean,
  forcedWinningNumber: Int?,
  strings: LocalizedStrings,
  onOpenHistory: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Live Admin-Controlled Read-Only Wallet Card
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(
            1.2.dp,
            Brush.linearGradient(listOf(GoldBright, GoldDeep, RoyalGold)),
            RoundedCornerShape(18.dp),
          ),
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .background(Brush.horizontalGradient(listOf(EmeraldFeltDark, VelvetCard)))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              imageVector = Icons.Filled.AccountBalanceWallet,
              contentDescription = null,
              tint = GoldBright,
              modifier = Modifier.size(28.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              val labelText =
                if (!activePlayerName.isNullOrBlank()) {
                  "${strings.walletLabel} • $activePlayerName"
                } else {
                  strings.walletLabel
                }
              Text(
                text = labelText,
                style = MaterialTheme.typography.bodyMedium,
                color = MutedGoldText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = RouletteRules.formatRupees(walletBalance),
                style =
                  MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                  ),
                color = if (walletBalance > 0L) GoldBright else MutedGoldText,
                modifier = Modifier.testTag("wallet_balance_text"),
              )
            }
          }

          OutlinedButton(
            onClick = onOpenHistory,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldBright),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("open_my_history_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.History,
              contentDescription = stringResource(R.string.cd_bet_history),
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = strings.myHistoryButton,
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          WalletStatPill(
            label = strings.totalAddedLabel,
            value = RouletteRules.formatRupees(totalAddedBalance),
            valueColor = EmeraldBright,
            modifier = Modifier.weight(1f),
          )
          WalletStatPill(
            label = strings.totalWithdrawnLabel,
            value = RouletteRules.formatRupees(totalWithdrawn),
            valueColor = CrimsonBright,
            modifier = Modifier.weight(1f),
          )
          WalletStatPill(
            label = strings.liveBalanceLabel,
            value = RouletteRules.formatRupees(liveBalance),
            valueColor = GoldBright,
            modifier = Modifier.weight(1f),
          )
          WalletStatPill(
            label = strings.winningCoinsLabel,
            value = RouletteRules.formatRupees(winningCoins),
            valueColor = EmeraldBright,
            modifier = Modifier.weight(1f).testTag("wallet_winning_coins_text"),
          )
        }

        Surface(
          shape = RoundedCornerShape(10.dp),
          color = EmeraldFeltDark.copy(alpha = 0.65f),
          modifier =
            Modifier.fillMaxWidth()
              .border(1.dp, EmeraldBright.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
              .testTag("contact_admin_wallet_note"),
        ) {
          Text(
            text = strings.contactAdminWalletNote,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = EmeraldBright,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
      }
    }

    // Last 20 Winning Numbers Strip + Collapsible Full Results Chart & Stats
    PastResultsChartSection(
      history = history,
      stats = pastResultsStats,
      currentRoundNumber = currentRoundNumber,
      roundSecondsRemaining = roundSecondsRemaining,
      isLockedOverride = isLockedOverride,
      forcedWinningNumber = forcedWinningNumber,
      strings = strings,
    )
  }
}

@Composable
private fun WalletStatPill(
  label: String,
  value: String,
  valueColor: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(10.dp))
        .background(VelvetElevated)
        .border(1.dp, RoyalGold.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
        .padding(horizontal = 8.dp, vertical = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
      color = MutedGoldText,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = value,
      style =
        MaterialTheme.typography.labelMedium.copy(
          fontFamily = JetBrainsMonoFontFamily,
          fontWeight = FontWeight.ExtraBold,
        ),
      color = valueColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
