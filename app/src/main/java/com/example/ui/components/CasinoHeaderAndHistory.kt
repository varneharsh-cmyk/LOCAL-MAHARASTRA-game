package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.AppLanguage
import com.example.model.LocalizedStrings
import com.example.model.PastResultsStats
import com.example.model.RouletteRules
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.CreamText
import com.example.ui.theme.EmeraldFeltDark
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldDeep
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MutedGoldText
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalVelvetBlack
import com.example.ui.theme.VelvetCard
import com.example.ui.theme.VelvetElevated

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CasinoTopHeader(
  language: AppLanguage,
  isMuted: Boolean,
  strings: LocalizedStrings,
  onSelectLanguage: (AppLanguage) -> Unit,
  onToggleMute: () -> Unit,
  onSignOut: () -> Unit,
  onHiddenAdminTrigger: () -> Unit = {},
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
        modifier =
          Modifier.weight(1f)
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(
              onClick = {},
              onLongClick = onHiddenAdminTrigger,
            )
            .testTag("hidden_admin_header_trigger"),
      ) {
        Box(
          modifier =
            Modifier.size(38.dp)
              .clip(CircleShape)
              .background(Brush.linearGradient(listOf(GoldBright, RoyalGold, GoldDeep)))
              .border(1.5.dp, CreamText.copy(alpha = 0.6f), CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.Casino,
            contentDescription = null,
            tint = RoyalVelvetBlack,
            modifier = Modifier.size(22.dp),
          )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column {
          Text(
            text = strings.brandTitle,
            style =
              MaterialTheme.typography.titleLarge.copy(
                fontFamily = CinzelFontFamily,
                letterSpacing = 1.2.sp,
              ),
            color = GoldBright,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = strings.brandSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MutedGoldText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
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
fun WalletAndHistorySection(
  walletBalance: Long,
  activePlayerName: String?,
  history: List<Int>,
  pastResultsStats: PastResultsStats,
  currentRoundNumber: Long,
  roundSecondsRemaining: Int,
  isLockedOverride: Boolean,
  forcedWinningNumber: Int?,
  strings: LocalizedStrings,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Live Admin-Controlled Wallet Card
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
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .background(Brush.horizontalGradient(listOf(EmeraldFeltDark, VelvetCard)))
            .padding(horizontal = 14.dp, vertical = 12.dp),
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
