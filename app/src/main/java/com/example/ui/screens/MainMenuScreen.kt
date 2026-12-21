package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AshGray
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.BrassAmber
import com.example.ui.theme.ClinicalTeal
import com.example.ui.theme.MistBorder
import com.example.ui.theme.ObsidianBlack

@Composable
fun MainMenuScreen(
  hasSave: Boolean,
  onStartNew: () -> Unit,
  onContinue: () -> Unit,
  onOpenLobby: () -> Unit,
  onOpenSettings: () -> Unit,
  onSignOut: () -> Unit,
) {
  val inf = rememberInfiniteTransition(label = "menu_bg")
  val scale by inf.animateFloat(
    initialValue = 1.0f,
    targetValue = 1.09f,
    animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse),
    label = "bg_zoom",
  )
  val titleFlicker by inf.animateFloat(
    initialValue = 0.88f,
    targetValue = 1.0f,
    animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Reverse),
    label = "title_flicker",
  )

  Box(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
    Image(
      painter = painterResource(id = R.drawable.img_hospital_hero_1797845806106),
      contentDescription = stringResource(id = R.string.app_name),
      contentScale = ContentScale.Crop,
      modifier = Modifier
        .fillMaxSize()
        .graphicsLayer {
          scaleX = scale
          scaleY = scale
        },
    )

    // Cinematic dark horror gradient vignette
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.horizontalGradient(
            0f to ObsidianBlack.copy(alpha = 0.35f),
            0.48f to ObsidianBlack.copy(alpha = 0.72f),
            1f to ObsidianBlack.copy(alpha = 0.94f),
          ),
        ),
    )

    Column(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 32.dp, vertical = 20.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.Start,
    ) {
      // Minimal Kurdish HDR / 90FPS badge
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .background(ObsidianBlack.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
          .border(1.dp, ClinicalTeal.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
          .padding(horizontal = 10.dp, vertical = 4.dp),
      ) {
        Text(
          text = "کوالێتی بەرز • ٩٠ فریم • ئۆنڵاین",
          style = MaterialTheme.typography.labelSmall,
          color = ClinicalTeal,
          letterSpacing = 0.4.sp,
        )
      }

      Spacer(modifier = Modifier.height(10.dp))

      Text(
        text = stringResource(id = R.string.app_name),
        style = MaterialTheme.typography.displayLarge,
        color = BoneWhite.copy(alpha = titleFlicker),
      )

      Text(
        text = stringResource(id = R.string.menu_subtitle),
        style = MaterialTheme.typography.titleMedium,
        color = BrassAmber.copy(alpha = 0.9f),
      )

      Spacer(modifier = Modifier.height(20.dp))

      Column(
        modifier = Modifier.fillMaxWidth(0.42f),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onOpenLobby,
          modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("private_room_button"),
          shape = RoundedCornerShape(8.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = ClinicalTeal,
            contentColor = ObsidianBlack,
          ),
          contentPadding = PaddingValues(horizontal = 18.dp),
        ) {
          Icon(Icons.Filled.Group, contentDescription = null, modifier = Modifier.size(20.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "ژووری تایبەتی ئۆنڵاین",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          )
        }

        if (hasSave) {
          Button(
            onClick = onContinue,
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("continue_button"),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = BrassAmber,
              contentColor = ObsidianBlack,
            ),
            contentPadding = PaddingValues(horizontal = 18.dp),
          ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(id = R.string.btn_continue),
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
          }
        }

        Button(
          onClick = onStartNew,
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("new_game_button"),
          shape = RoundedCornerShape(8.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = if (hasSave) ObsidianBlack.copy(alpha = 0.72f) else BrassAmber,
            contentColor = if (hasSave) BoneWhite else ObsidianBlack,
          ),
          border = if (hasSave) androidx.compose.foundation.BorderStroke(1.dp, MistBorder) else null,
          contentPadding = PaddingValues(horizontal = 18.dp),
        ) {
          Icon(
            if (hasSave) Icons.Filled.Replay else Icons.Filled.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(19.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "یاری تاکەکەسی",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = onOpenSettings,
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("menu_settings_button"),
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, MistBorder),
            colors = ButtonDefaults.outlinedButtonColors(
              containerColor = ObsidianBlack.copy(alpha = 0.55f),
              contentColor = AshGray,
            ),
            contentPadding = PaddingValues(horizontal = 10.dp),
          ) {
            Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(
              text = stringResource(id = R.string.btn_settings),
              style = MaterialTheme.typography.labelLarge,
            )
          }

          OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier
              .height(48.dp)
              .testTag("sign_out_button"),
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, MistBorder),
            colors = ButtonDefaults.outlinedButtonColors(
              containerColor = ObsidianBlack.copy(alpha = 0.55f),
              contentColor = AshGray,
            ),
            contentPadding = PaddingValues(horizontal = 12.dp),
          ) {
            Icon(Icons.Filled.Logout, contentDescription = "دەرچوون لە هەژمار", modifier = Modifier.size(18.dp))
          }
        }
      }
    }

    // Bottom subtle atmospheric cue
    Box(
      modifier = Modifier
        .align(Alignment.BottomEnd)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 24.dp, vertical = 14.dp),
    ) {
      Text(
        text = "چیرۆکی لارا • ٨ کلیل • ٢٦ چەکمەجە • ژووری تایبەت",
        style = MaterialTheme.typography.labelMedium,
        color = Color.White.copy(alpha = 0.52f),
      )
    }
  }
}
