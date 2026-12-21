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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.GameSettings
import com.example.ui.theme.AshGray
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.BrassAmber
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.ClinicalTeal
import com.example.ui.theme.MistBorder
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SlateVoid

@Composable
fun SettingsDialog(
  settings: GameSettings,
  onUpdate: ((GameSettings) -> GameSettings) -> Unit,
  onDismiss: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(ObsidianBlack.copy(alpha = 0.78f)),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 520.dp)
        .fillMaxWidth(0.86f)
        .background(SlateVoid.copy(alpha = 0.96f), RoundedCornerShape(14.dp))
        .border(1.dp, MistBorder, RoundedCornerShape(14.dp))
        .verticalScroll(rememberScrollState())
        .padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = stringResource(id = R.string.settings_title),
        style = MaterialTheme.typography.headlineMedium,
        color = BrassAmber,
      )

      // FPS target selector (60 / 90 / 120)
      Text(
        text = stringResource(id = R.string.setting_fps),
        style = MaterialTheme.typography.labelLarge,
        color = BoneWhite,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(60, 90, 120).forEach { fps ->
          FilterChip(
            selected = settings.targetFps == fps,
            onClick = { onUpdate { it.copy(targetFps = fps) } },
            label = { Text("$fps فریم") },
            modifier = Modifier.testTag("fps_chip_$fps"),
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = BrassAmber,
              selectedLabelColor = ObsidianBlack,
              containerColor = CharcoalPanel,
              labelColor = AshGray,
            ),
          )
        }
      }

      SettingSlider(
        label = stringResource(id = R.string.setting_hdr),
        value = settings.hdrQuality,
        range = 0.6f..1.4f,
        onChange = { v -> onUpdate { it.copy(hdrQuality = v) } },
      )
      SettingSlider(
        label = stringResource(id = R.string.setting_brightness),
        value = settings.brightness,
        range = 0.7f..1.85f,
        onChange = { v -> onUpdate { it.copy(brightness = v) } },
      )
      SettingSlider(
        label = stringResource(id = R.string.setting_sensitivity),
        value = settings.lookSensitivity,
        range = 0.4f..2.2f,
        onChange = { v -> onUpdate { it.copy(lookSensitivity = v) } },
      )

      SettingToggle(
        label = stringResource(id = R.string.setting_sound),
        checked = settings.soundEnabled,
        onChecked = { c -> onUpdate { it.copy(soundEnabled = c) } },
      )
      SettingToggle(
        label = stringResource(id = R.string.setting_haptics),
        checked = settings.hapticsEnabled,
        onChecked = { c -> onUpdate { it.copy(hapticsEnabled = c) } },
      )
      SettingToggle(
        label = stringResource(id = R.string.setting_show_fps),
        checked = settings.showFps,
        onChecked = { c -> onUpdate { it.copy(showFps = c) } },
      )

      Spacer(modifier = Modifier.height(6.dp))
      Button(
        onClick = onDismiss,
        modifier = Modifier
          .fillMaxWidth()
          .height(48.dp)
          .testTag("settings_close_button"),
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = BrassAmber, contentColor = ObsidianBlack),
      ) {
        Text(text = stringResource(id = R.string.btn_close), style = MaterialTheme.typography.titleMedium)
      }
    }
  }
}

@Composable
private fun SettingSlider(
  label: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  onChange: (Float) -> Unit,
) {
  Column {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(text = label, style = MaterialTheme.typography.bodyMedium, color = BoneWhite)
      Text(text = "${(value * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = ClinicalTeal)
    }
    Slider(
      value = value,
      onValueChange = onChange,
      valueRange = range,
      colors = SliderDefaults.colors(
        thumbColor = BrassAmber,
        activeTrackColor = BrassAmber,
        inactiveTrackColor = CharcoalPanel,
      ),
    )
  }
}

@Composable
private fun SettingToggle(
  label: String,
  checked: Boolean,
  onChecked: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(text = label, style = MaterialTheme.typography.bodyMedium, color = BoneWhite)
    Switch(
      checked = checked,
      onCheckedChange = onChecked,
      colors = SwitchDefaults.colors(
        checkedThumbColor = ObsidianBlack,
        checkedTrackColor = BrassAmber,
        uncheckedThumbColor = AshGray,
        uncheckedTrackColor = CharcoalPanel,
      ),
    )
  }
}
