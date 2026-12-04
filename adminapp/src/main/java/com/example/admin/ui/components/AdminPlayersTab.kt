package com.example.admin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.admin.data.AdminDomainRules
import com.example.admin.data.AdminPlayer
import com.example.admin.data.PlayerStatusFilter
import com.example.admin.data.UserStatusCounts
import com.example.admin.ui.adminFieldColors
import com.example.admin.ui.theme.CreamText
import com.example.admin.ui.theme.CrimsonTile
import com.example.admin.ui.theme.EmeraldBright
import com.example.admin.ui.theme.EmeraldFelt
import com.example.admin.ui.theme.EmeraldFeltDark
import com.example.admin.ui.theme.GoldBright
import com.example.admin.ui.theme.JetBrainsMonoFontFamily
import com.example.admin.ui.theme.MutedGoldText
import com.example.admin.ui.theme.RoyalGold
import com.example.admin.ui.theme.RoyalVelvetBlack
import com.example.admin.ui.theme.SlateBorder
import com.example.admin.ui.theme.VelvetCard
import com.example.admin.ui.theme.VelvetElevated

@Composable
fun AdminPlayersTab(
  players: List<AdminPlayer>,
  counts: UserStatusCounts,
  filter: PlayerStatusFilter,
  evaluationEpochMs: Long,
  onSelectFilter: (PlayerStatusFilter) -> Unit,
  onCreatePlayer: (username: String, password: String) -> Unit,
  onDeposit: (playerId: String, amount: String) -> Unit,
  onWithdraw: (playerId: String, amount: String) -> Unit,
  onSettleToZero: (playerId: String) -> Unit,
) {
  var usernameInput by remember { mutableStateOf("") }
  var passwordInput by remember { mutableStateOf("") }
  val amountInputs = remember { mutableStateMapOf<String, String>() }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // Create Player Card (₹0 Starting Balance)
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = VelvetCard,
      modifier =
        Modifier.fillMaxWidth()
          .border(1.dp, RoyalGold.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "Create Player ID (Starts at ₹0)",
          style = MaterialTheme.typography.titleSmall,
          color = GoldBright,
        )
        OutlinedTextField(
          value = usernameInput,
          onValueChange = { if (it.length <= 32) usernameInput = it },
          label = { Text("Player Username (e.g. Rahul99)") },
          singleLine = true,
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_new_player_name"),
        )
        OutlinedTextField(
          value = passwordInput,
          onValueChange = { if (it.length <= 64) passwordInput = it },
          label = { Text("Player Login Password (4+ chars)") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          colors = adminFieldColors(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_new_player_pass"),
        )
        Button(
          onClick = {
            onCreatePlayer(usernameInput, passwordInput)
            if (usernameInput.trim().length in 2..32 && passwordInput.length in 4..64) {
              usernameInput = ""
              passwordInput = ""
            }
          },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = RoyalGold,
              contentColor = RoyalVelvetBlack,
            ),
          shape = RoundedCornerShape(12.dp),
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .height(48.dp)
              .testTag("admin_create_player_button"),
        ) {
          Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Create Player ID (₹0)", fontWeight = FontWeight.ExtraBold)
        }
      }
    }

    // Filter Pills
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FilterChipButton(
        label = "All (${counts.totalIds})",
        selected = filter == PlayerStatusFilter.ALL,
        onClick = { onSelectFilter(PlayerStatusFilter.ALL) },
        modifier = Modifier.weight(1f),
      )
      FilterChipButton(
        label = "Live (${counts.liveOnline})",
        selected = filter == PlayerStatusFilter.LIVE_ONLY,
        onClick = { onSelectFilter(PlayerStatusFilter.LIVE_ONLY) },
        modifier = Modifier.weight(1f),
      )
      FilterChipButton(
        label = "Offline (${counts.offline})",
        selected = filter == PlayerStatusFilter.OFFLINE_ONLY,
        onClick = { onSelectFilter(PlayerStatusFilter.OFFLINE_ONLY) },
        modifier = Modifier.weight(1f),
      )
    }

    val filtered =
      remember(players, filter, evaluationEpochMs) {
        when (filter) {
          PlayerStatusFilter.ALL -> players
          PlayerStatusFilter.LIVE_ONLY ->
            players.filter { AdminDomainRules.isPlayerLive(it.lastActiveMs, evaluationEpochMs) }
          PlayerStatusFilter.OFFLINE_ONLY ->
            players.filter { !AdminDomainRules.isPlayerLive(it.lastActiveMs, evaluationEpochMs) }
        }
      }

    if (filtered.isEmpty()) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(VelvetElevated)
            .border(1.dp, RoyalGold.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
            .padding(20.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text =
            if (players.isEmpty()) "No player IDs created yet."
            else "No players match the selected filter.",
          style = MaterialTheme.typography.bodyMedium,
          color = MutedGoldText,
        )
      }
    } else {
      filtered.forEach { player ->
        val isLive = AdminDomainRules.isPlayerLive(player.lastActiveMs, evaluationEpochMs)
        val lastSeen = AdminDomainRules.formatLastSeen(player.lastActiveMs, evaluationEpochMs)
        val amountText = amountInputs[player.id] ?: ""

        Surface(
          shape = RoundedCornerShape(14.dp),
          color = VelvetCard,
          modifier =
            Modifier.fillMaxWidth()
              .border(
                1.dp,
                if (isLive) EmeraldBright.copy(alpha = 0.5f) else RoyalGold.copy(alpha = 0.35f),
                RoundedCornerShape(14.dp),
              ),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = player.username,
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = CreamText,
                )
                Text(
                  text = "ID: ${player.id}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MutedGoldText,
                )
              }
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isLive) EmeraldFeltDark else VelvetElevated,
                modifier =
                  Modifier.border(
                    1.dp,
                    if (isLive) EmeraldBright else SlateBorder,
                    RoundedCornerShape(999.dp),
                  ),
              ) {
                Text(
                  text = if (isLive) "🟢 LIVE" else "⚫ OFFLINE ($lastSeen)",
                  style = MaterialTheme.typography.labelSmall,
                  color = if (isLive) EmeraldBright else MutedGoldText,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = AdminDomainRules.formatRupees(player.balance),
                style =
                  MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                  ),
                color = GoldBright,
              )
              Text(
                text =
                  "In: ${AdminDomainRules.formatRupees(player.totalDeposited)} • Out: ${AdminDomainRules.formatRupees(player.totalWithdrawn)}",
                style = MaterialTheme.typography.bodySmall,
                color = MutedGoldText,
              )
            }

            OutlinedTextField(
              value = amountText,
              onValueChange = { raw ->
                amountInputs[player.id] = raw.filter { it.isDigit() }.take(8)
              },
              label = { Text("Amount (₹)") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              colors = adminFieldColors(),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth(),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = {
                  onDeposit(player.id, amountText)
                  if ((amountText.toLongOrNull() ?: 0L) > 0L) {
                    amountInputs[player.id] = ""
                  }
                },
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = EmeraldFelt,
                    contentColor = CreamText,
                  ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().height(46.dp),
              ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Deposit", fontWeight = FontWeight.Bold)
              }
              Button(
                onClick = {
                  onWithdraw(player.id, amountText)
                  if ((amountText.toLongOrNull() ?: 0L) in 1L..player.balance) {
                    amountInputs[player.id] = ""
                  }
                },
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = CrimsonTile,
                    contentColor = CreamText,
                  ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().height(46.dp),
              ) {
                Icon(Icons.Filled.Remove, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Withdraw", fontWeight = FontWeight.Bold)
              }
              OutlinedButton(
                onClick = { onSettleToZero(player.id) },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.weight(0.9f).minimumInteractiveComponentSize().height(46.dp),
              ) {
                Icon(
                  Icons.Filled.DoneAll,
                  contentDescription = null,
                  tint = GoldBright,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("₹0", color = GoldBright, fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FilterChipButton(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier
        .height(44.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(if (selected) RoyalGold else VelvetElevated)
        .border(1.dp, if (selected) GoldBright else SlateBorder, RoundedCornerShape(10.dp))
        .clickable(onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
      color = if (selected) RoyalVelvetBlack else CreamText,
    )
  }
}
