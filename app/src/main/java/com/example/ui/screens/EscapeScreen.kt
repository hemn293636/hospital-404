package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.GameUiState
import com.example.ui.theme.AshGray
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.BrassAmber
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.ClinicalTeal
import com.example.ui.theme.MistBorder
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SlateVoid

@Composable
fun EscapeScreen(
  ui: GameUiState,
  onRestart: () -> Unit,
  onMainMenu: () -> Unit,
) {
  val mins = ui.elapsedSeconds / 60
  val secs = ui.elapsedSeconds % 60
  val timeText = String.format("%02d:%02d", mins, secs)

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(ObsidianBlack.copy(alpha = 0.90f)),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 520.dp)
        .fillMaxWidth(0.84f)
        .background(SlateVoid, RoundedCornerShape(16.dp))
        .border(1.dp, ClinicalTeal, RoundedCornerShape(16.dp))
        .padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = stringResource(id = R.string.escape_title),
        style = MaterialTheme.typography.displayMedium,
        color = BrassAmber,
      )
      Text(
        text = stringResource(id = R.string.escape_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = AshGray,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        StatCard(stringResource(R.string.stat_time), timeText, Modifier.weight(1f))
        StatCard(stringResource(R.string.stat_keys), "${ui.collectedKeys.size}/8", Modifier.weight(1f))
        StatCard(stringResource(R.string.stat_drawers), "${ui.drawersOpenedCount}", Modifier.weight(1f))
        StatCard(stringResource(R.string.stat_scares), "${ui.scaresWitnessed}", Modifier.weight(1f))
      }

      Spacer(modifier = Modifier.height(6.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
          onClick = onRestart,
          modifier = Modifier.height(48.dp).testTag("escape_restart_button"),
          colors = ButtonDefaults.buttonColors(containerColor = BrassAmber, contentColor = ObsidianBlack),
        ) {
          Text(stringResource(R.string.btn_restart), style = MaterialTheme.typography.labelLarge)
        }
        OutlinedButton(
          onClick = onMainMenu,
          modifier = Modifier.height(48.dp).testTag("escape_menu_button"),
          border = androidx.compose.foundation.BorderStroke(1.dp, MistBorder),
        ) {
          Text(stringResource(R.string.btn_main_menu), style = MaterialTheme.typography.labelLarge, color = BoneWhite)
        }
      }
    }
  }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
  Column(
    modifier = modifier
      .background(CharcoalPanel, RoundedCornerShape(8.dp))
      .border(1.dp, MistBorder, RoundedCornerShape(8.dp))
      .padding(10.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(text = value, style = MaterialTheme.typography.titleMedium, color = ClinicalTeal)
    Text(text = label, style = MaterialTheme.typography.labelSmall, color = AshGray)
  }
}
