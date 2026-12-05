package com.example.ui.components

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.InviteSharePayload
import com.example.model.LocalizedStrings
import com.example.model.ReferralInviteHelper
import com.example.ui.theme.CreamText
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldFeltDark
import com.example.ui.theme.GoldBright
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MutedGoldText
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalVelvetBlack
import com.example.ui.theme.VelvetCard
import com.example.ui.theme.VelvetElevated

private val WhatsAppBrandGreen = Color(0xFF25D366)
private val TelegramBrandBlue = Color(0xFF229ED9)
private val FacebookBrandBlue = Color(0xFF1877F2)
private val InstagramBrandBerry = Color(0xFFE1306C)

object InviteShareDispatcher {
  fun copyTextToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
  }

  fun copyInviteLinkAndMessage(
    context: Context,
    payload: InviteSharePayload,
    copiedMessage: String,
    onFeedback: (String) -> Unit,
  ) {
    copyTextToClipboard(context, "Local Maharashtra Invite", payload.message)
    Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
    onFeedback(copiedMessage)
  }

  fun shareOnWhatsApp(
    context: Context,
    payload: InviteSharePayload,
    chooserTitle: String,
    onFeedback: (String) -> Unit,
  ) {
    val deepIntent =
      buildViewIntent(context, ReferralInviteHelper.buildWhatsAppDeepLink(payload.message))
    if (tryStartActivity(context, deepIntent)) return

    val webIntent =
      buildViewIntent(context, ReferralInviteHelper.buildWhatsAppWebFallbackUrl(payload.message))
    if (tryStartActivity(context, webIntent)) return

    openSystemShareChooser(context, payload.message, chooserTitle, onFeedback)
  }

  fun shareOnTelegram(
    context: Context,
    payload: InviteSharePayload,
    chooserTitle: String,
    onFeedback: (String) -> Unit,
  ) {
    val deepIntent =
      buildViewIntent(
        context,
        ReferralInviteHelper.buildTelegramDeepLink(payload.apkLink, payload.message),
      )
    if (tryStartActivity(context, deepIntent)) return

    val webIntent =
      buildViewIntent(
        context,
        ReferralInviteHelper.buildTelegramWebFallbackUrl(payload.apkLink, payload.message),
      )
    if (tryStartActivity(context, webIntent)) return

    openSystemShareChooser(context, payload.message, chooserTitle, onFeedback)
  }

  fun shareOnFacebook(
    context: Context,
    payload: InviteSharePayload,
    chooserTitle: String,
    onFeedback: (String) -> Unit,
  ) {
    copyTextToClipboard(context, "Local Maharashtra Invite", payload.message)
    if (payload.apkLink.startsWith("http://") || payload.apkLink.startsWith("https://")) {
      val fbShareIntent =
        buildViewIntent(
          context,
          ReferralInviteHelper.buildFacebookShareUrl(payload.apkLink, payload.message),
        )
      if (tryStartActivity(context, fbShareIntent)) return
    }
    openSystemShareChooser(context, payload.message, chooserTitle, onFeedback)
  }

  fun shareOnInstagram(
    context: Context,
    payload: InviteSharePayload,
    instagramToastMessage: String,
    chooserTitle: String,
    onFeedback: (String) -> Unit,
  ) {
    copyTextToClipboard(context, "Local Maharashtra Invite", payload.message)
    Toast.makeText(context, instagramToastMessage, Toast.LENGTH_LONG).show()
    onFeedback(instagramToastMessage)

    val igDeepLinkIntent =
      buildViewIntent(context, "instagram://app").apply {
        setPackage("com.instagram.android")
      }
    if (tryStartActivity(context, igDeepLinkIntent)) return

    val igLaunchIntent =
      context.packageManager.getLaunchIntentForPackage("com.instagram.android")?.apply {
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    if (igLaunchIntent != null && tryStartActivity(context, igLaunchIntent)) return

    openSystemShareChooser(context, payload.message, chooserTitle, onFeedback)
  }

  fun openSystemShareChooser(
    context: Context,
    message: String,
    chooserTitle: String,
    onFeedback: (String) -> Unit,
  ) {
    val sendIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, message)
      }
    val chooser =
      Intent.createChooser(sendIntent, chooserTitle).apply {
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    if (!tryStartActivity(context, chooser)) {
      copyTextToClipboard(context, "Local Maharashtra Invite", message)
      onFeedback("Invite message copied to clipboard!")
    }
  }

  private fun buildViewIntent(context: Context, url: String): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
      addCategory(Intent.CATEGORY_BROWSABLE)
      if (context !is Activity) {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    }

  private fun tryStartActivity(context: Context, intent: Intent): Boolean =
    try {
      context.startActivity(intent)
      true
    } catch (_: ActivityNotFoundException) {
      false
    } catch (_: SecurityException) {
      false
    }
}

@Composable
fun InviteFriendsCard(
  payload: InviteSharePayload,
  strings: LocalizedStrings,
  isRefreshing: Boolean,
  onRefreshClick: () -> Unit,
  onShareWhatsApp: () -> Unit,
  onShareTelegram: () -> Unit,
  onShareFacebook: () -> Unit,
  onShareInstagram: () -> Unit,
  onCopyLink: () -> Unit,
  onSystemShare: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = VelvetCard,
    modifier =
      modifier
        .fillMaxWidth()
        .border(
          width = 1.2.dp,
          brush = Brush.linearGradient(listOf(GoldBright, EmeraldBright.copy(alpha = 0.7f), RoyalGold)),
          shape = RoundedCornerShape(18.dp),
        )
        .testTag("invite_friends_card"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .background(Brush.verticalGradient(listOf(EmeraldFeltDark.copy(alpha = 0.65f), VelvetCard)))
          .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = strings.inviteFriendsTitle,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = GoldBright,
          )
          Text(
            text = strings.inviteFriendsSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MutedGoldText,
          )
        }
        IconButton(
          onClick = onRefreshClick,
          enabled = !isRefreshing,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("invite_refresh_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = "Refresh referral code and APK link",
            tint = GoldBright,
          )
        }
      }

      // Referral Code & Copy Link Bar
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(VelvetElevated)
            .border(1.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = strings.referralCodeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MutedGoldText,
          )
          Text(
            text = payload.referralCode,
            style =
              MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
              ),
            color = GoldBright,
            modifier = Modifier.testTag("invite_referral_code_text"),
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        OutlinedButton(
          onClick = onCopyLink,
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .height(48.dp)
              .testTag("invite_copy_link_button"),
        ) {
          Icon(
            imageVector = Icons.Filled.ContentCopy,
            contentDescription = null,
            tint = GoldBright,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = strings.copyLinkButton,
            color = GoldBright,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
          )
        }
      }

      // Dynamic Invite Message Preview
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = RoyalVelvetBlack.copy(alpha = 0.65f),
        modifier =
          Modifier.fillMaxWidth()
            .border(1.dp, RoyalGold.copy(alpha = 0.25f), RoundedCornerShape(10.dp)),
      ) {
        Text(
          text = payload.message,
          style = MaterialTheme.typography.bodySmall,
          color = CreamText.copy(alpha = 0.92f),
          maxLines = 4,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(10.dp).testTag("invite_message_preview"),
        )
      }

      // Platform-Specific Direct Sharing Buttons (2x2 Grid)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SocialShareButton(
          label = strings.whatsappButton,
          icon = Icons.AutoMirrored.Filled.Chat,
          containerColor = WhatsAppBrandGreen,
          contentColor = RoyalVelvetBlack,
          tag = "invite_whatsapp_button",
          onClick = onShareWhatsApp,
          modifier = Modifier.weight(1f),
        )
        SocialShareButton(
          label = strings.telegramButton,
          icon = Icons.AutoMirrored.Filled.Send,
          containerColor = TelegramBrandBlue,
          contentColor = CreamText,
          tag = "invite_telegram_button",
          onClick = onShareTelegram,
          modifier = Modifier.weight(1f),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SocialShareButton(
          label = strings.facebookButton,
          icon = Icons.Filled.Public,
          containerColor = FacebookBrandBlue,
          contentColor = CreamText,
          tag = "invite_facebook_button",
          onClick = onShareFacebook,
          modifier = Modifier.weight(1f),
        )
        SocialShareButton(
          label = strings.instagramButton,
          icon = Icons.Filled.CameraAlt,
          containerColor = InstagramBrandBerry,
          contentColor = CreamText,
          tag = "invite_instagram_button",
          onClick = onShareInstagram,
          modifier = Modifier.weight(1f),
        )
      }

      // Universal OS Share Sheet Button
      OutlinedButton(
        onClick = onSystemShare,
        shape = RoundedCornerShape(10.dp),
        modifier =
          Modifier.fillMaxWidth()
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .testTag("invite_system_share_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.Share,
          contentDescription = null,
          tint = EmeraldBright,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = strings.shareChooserTitle,
          color = EmeraldBright,
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        )
      }
    }
  }
}

@Composable
private fun SocialShareButton(
  label: String,
  icon: ImageVector,
  containerColor: Color,
  contentColor: Color,
  tag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Button(
    onClick = onClick,
    colors =
      ButtonDefaults.buttonColors(
        containerColor = containerColor,
        contentColor = contentColor,
      ),
    shape = RoundedCornerShape(12.dp),
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    modifier = modifier.minimumInteractiveComponentSize().height(48.dp).testTag(tag),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      modifier = Modifier.size(18.dp),
    )
    Spacer(modifier = Modifier.width(6.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
