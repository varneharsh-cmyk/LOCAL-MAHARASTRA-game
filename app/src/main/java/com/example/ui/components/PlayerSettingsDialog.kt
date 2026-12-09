package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.model.AppLanguage
import com.example.model.InviteSharePayload
import com.example.model.LocalizedStrings
import com.example.model.RouletteRules
import com.example.ui.theme.CreamText
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonTile
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldFeltDark
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldDeep
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MutedGoldText
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalVelvetBlack
import com.example.ui.theme.VelvetCard
import com.example.ui.theme.VelvetElevated

@Composable
fun CompactPlayerTopBar(
  walletBalance: Long,
  liveBalance: Long,
  winningCoins: Long = 0L,
  isMuted: Boolean = false,
  strings: LocalizedStrings,
  onToggleMute: () -> Unit = {},
  onOpenAdminPanel: () -> Unit = {},
  onOpenSettings: () -> Unit,
  onLogout: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = VelvetCard,
    modifier =
      modifier
        .fillMaxWidth()
        .border(1.dp, RoyalGold.copy(alpha = 0.55f), RoundedCornerShape(12.dp)),
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .background(Brush.horizontalGradient(listOf(EmeraldFeltDark.copy(alpha = 0.78f), VelvetCard)))
          .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
      ) {
        Image(
          painter = painterResource(id = R.drawable.img_local_maharashtra_logo),
          contentDescription = "Local Maharashtra",
          contentScale = ContentScale.Crop,
          modifier =
            Modifier
              .size(30.dp)
              .shadow(4.dp, CircleShape)
              .clip(CircleShape)
              .border(1.5.dp, GoldBright, CircleShape)
              .testTag("top_bar_brand_logo"),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column {
          Text(
            text = "LOCAL MAHARASHTRA",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp),
            color = GoldBright,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = RouletteRules.formatRupees(walletBalance),
              style =
                MaterialTheme.typography.titleMedium.copy(
                  fontFamily = JetBrainsMonoFontFamily,
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 14.sp,
                ),
              color = if (walletBalance > 0L) GoldBright else MutedGoldText,
              modifier = Modifier.testTag("wallet_balance_text"),
            )
            Text(
              text = "Main: ${RouletteRules.formatRupees(liveBalance)}",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
              color = EmeraldBright,
              modifier =
                Modifier
                  .clip(RoundedCornerShape(6.dp))
                  .background(EmeraldFeltDark)
                  .border(0.8.dp, EmeraldBright.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                  .padding(horizontal = 4.dp, vertical = 1.dp)
                  .testTag("main_coins_badge"),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "Win: ${RouletteRules.formatRupees(winningCoins)}",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
              color = GoldBright,
              modifier =
                Modifier
                  .clip(RoundedCornerShape(6.dp))
                  .background(GoldDeep.copy(alpha = 0.25f))
                  .border(0.8.dp, GoldBright.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                  .padding(horizontal = 4.dp, vertical = 1.dp)
                  .testTag("winning_coins_text"),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      IconButton(
        onClick = onToggleMute,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("top_bar_sound_toggle"),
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
        onClick = onOpenAdminPanel,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("open_admin_panel_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.AdminPanelSettings,
          contentDescription = stringResource(R.string.cd_open_admin_panel),
          tint = EmeraldBright,
        )
      }

      IconButton(
        onClick = onOpenSettings,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("open_settings_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.Settings,
          contentDescription = stringResource(R.string.cd_open_settings),
          tint = GoldBright,
        )
      }

      Surface(
        shape = RoundedCornerShape(9.dp),
        color = CrimsonTile.copy(alpha = 0.28f),
        modifier =
          Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(9.dp))
            .border(1.dp, CrimsonBright.copy(alpha = 0.75f), RoundedCornerShape(9.dp))
            .clickable(onClick = onLogout)
            .testTag("game_logout_button"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Logout,
            contentDescription = stringResource(R.string.cd_sign_out),
            tint = CrimsonBright,
            modifier = Modifier.size(15.dp),
          )
          Text(
            text = strings.logoutRedButton,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.ExtraBold),
            color = CreamText,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
fun PlayerSettingsModalDialog(
  playerName: String?,
  liveBalance: Long,
  winningCoins: Long = 0L,
  totalAddedBalance: Long,
  totalWithdrawn: Long,
  language: AppLanguage,
  isMuted: Boolean,
  invitePayload: InviteSharePayload,
  strings: LocalizedStrings,
  onSelectLanguage: (AppLanguage) -> Unit,
  onToggleMute: () -> Unit,
  onOpenHistory: () -> Unit,
  onOpenAdminPanel: () -> Unit = {},
  onCopyReferralLink: () -> Unit,
  onShareReferral: () -> Unit,
  onLogout: () -> Unit,
  onDismiss: () -> Unit,
) {
  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = VelvetCard,
      modifier =
        Modifier
          .fillMaxWidth()
          .border(1.5.dp, GoldBright, RoundedCornerShape(18.dp)),
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "⚙️ ${strings.settingsTitle}",
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
              color = GoldBright,
            )
            if (!playerName.isNullOrBlank()) {
              Text(
                text = playerName,
                style = MaterialTheme.typography.bodySmall,
                color = MutedGoldText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("close_settings_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = null,
              tint = CreamText,
            )
          }
        }

        // Wallet Summary (2x2 Grid) + Admin Note
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            SettingsStatPill(
              label = strings.totalAddedLabel,
              value = RouletteRules.formatRupees(totalAddedBalance),
              valueColor = EmeraldBright,
              modifier = Modifier.weight(1f),
            )
            SettingsStatPill(
              label = strings.totalWithdrawnLabel,
              value = RouletteRules.formatRupees(totalWithdrawn),
              valueColor = CrimsonBright,
              modifier = Modifier.weight(1f),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            SettingsStatPill(
              label = strings.liveBalanceLabel,
              value = RouletteRules.formatRupees(liveBalance),
              valueColor = GoldBright,
              modifier = Modifier.weight(1f),
            )
            SettingsStatPill(
              label = strings.winningCoinsLabel,
              value = RouletteRules.formatRupees(winningCoins),
              valueColor = EmeraldBright,
              modifier = Modifier.weight(1f).testTag("settings_winning_coins_text"),
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(10.dp),
          color = EmeraldFeltDark.copy(alpha = 0.65f),
          modifier =
            Modifier
              .fillMaxWidth()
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

        // Sound & My History Utilities
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onToggleMute,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldBright),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("sound_toggle_button"),
          ) {
            Icon(
              imageVector =
                if (isMuted) Icons.AutoMirrored.Filled.VolumeOff
                else Icons.AutoMirrored.Filled.VolumeUp,
              contentDescription = stringResource(R.string.cd_sound_toggle),
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = if (isMuted) "Muted" else "Sound ON",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
            )
          }

          OutlinedButton(
            onClick = {
              onDismiss()
              onOpenHistory()
            },
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldBright),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("open_my_history_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.History,
              contentDescription = stringResource(R.string.cd_bet_history),
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = strings.myHistoryButton,
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        OutlinedButton(
          onClick = {
            onDismiss()
            onOpenAdminPanel()
          },
          shape = RoundedCornerShape(10.dp),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldBright),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("settings_open_admin_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.AdminPanelSettings,
            contentDescription = stringResource(R.string.cd_open_admin_panel),
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "🛡️ Open Super Admin Panel",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        // Language Toggle inside Settings
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(VelvetElevated)
              .border(1.dp, RoyalGold.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
              .padding(4.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          AppLanguage.entries.forEach { lang ->
            val selected = lang == language
            Box(
              modifier =
                Modifier
                  .weight(1f)
                  .minimumInteractiveComponentSize()
                  .clip(RoundedCornerShape(8.dp))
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
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) RoyalVelvetBlack else MutedGoldText,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
              )
            }
          }
        }

        // Primary Option 1: Invite Friends (Copy Link & Share)
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = VelvetElevated,
          modifier =
            Modifier
              .fillMaxWidth()
              .border(1.2.dp, RoyalGold.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
              .testTag("invite_friends_card"),
        ) {
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(EmeraldFeltDark.copy(alpha = 0.55f), VelvetElevated)))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.CardGiftcard,
                  contentDescription = null,
                  tint = GoldBright,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = strings.inviteFriendsTitle,
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                  color = GoldBright,
                )
              }
              Text(
                text = invitePayload.referralCode,
                style =
                  MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                  ),
                color = CreamText,
                modifier =
                  Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(RoyalVelvetBlack)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }

            Text(
              text = strings.inviteFriendsSubtitle,
              style = MaterialTheme.typography.bodySmall,
              color = CreamText.copy(alpha = 0.85f),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = onCopyReferralLink,
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = RoyalGold,
                    contentColor = RoyalVelvetBlack,
                  ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("invite_copy_link_button"),
              ) {
                Icon(
                  imageVector = Icons.Filled.ContentCopy,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = strings.copyLinkButton,
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                  maxLines = 1,
                )
              }

              Button(
                onClick = onShareReferral,
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = EmeraldBright,
                    contentColor = RoyalVelvetBlack,
                  ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("invite_system_share_button"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Share,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = strings.shareInviteShort,
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                  maxLines = 1,
                )
              }
            }
          }
        }

        // Primary Option 2: Logout in Red
        Button(
          onClick = {
            onDismiss()
            onLogout()
          },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = CrimsonTile,
              contentColor = CreamText,
            ),
          shape = RoundedCornerShape(12.dp),
          modifier =
            Modifier
              .fillMaxWidth()
              .height(48.dp)
              .minimumInteractiveComponentSize()
              .testTag("sign_out_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Logout,
            contentDescription = stringResource(R.string.cd_sign_out),
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = strings.logoutRedButton,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
          )
        }
      }
    }
  }
}

@Composable
private fun SettingsStatPill(
  label: String,
  value: String,
  valueColor: Color,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(10.dp))
        .background(VelvetElevated)
        .border(1.dp, RoyalGold.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
        .padding(horizontal = 6.dp, vertical = 6.dp),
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
