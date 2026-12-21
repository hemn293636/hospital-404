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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AshGray
import com.example.ui.theme.BloodCrimson
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.BrassAmber
import com.example.ui.theme.ClinicalTeal
import com.example.ui.theme.MistBorder
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SlateVoid

@Composable
fun AuthScreen(
  isLoading: Boolean,
  errorMessage: String,
  onSignInClick: () -> Unit,
) {
  val inf = rememberInfiniteTransition(label = "auth_bg")
  val scale by inf.animateFloat(
    initialValue = 1.0f,
    targetValue = 1.08f,
    animationSpec = infiniteRepeatable(tween(15000, easing = LinearEasing), RepeatMode.Reverse),
    label = "auth_zoom",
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

    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.radialGradient(
            0f to ObsidianBlack.copy(alpha = 0.60f),
            1f to ObsidianBlack.copy(alpha = 0.96f),
          ),
        ),
    )

    Box(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier = Modifier
          .widthIn(max = 460.dp)
          .fillMaxWidth()
          .background(SlateVoid.copy(alpha = 0.90f), RoundedCornerShape(16.dp))
          .border(1.dp, MistBorder, RoundedCornerShape(16.dp))
          .padding(horizontal = 28.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "نەخۆشخانەی ٤٠٤",
          style = MaterialTheme.typography.displayMedium,
          color = BoneWhite,
        )
        Text(
          text = "ژووری تایبەتی ئۆنڵاین • چیرۆکی لارا",
          style = MaterialTheme.typography.labelLarge,
          color = ClinicalTeal,
        )
        Text(
          text = "بۆ دروستکردنی ژووری تایبەت و یاریکردن لەگەڵ هاوڕێکانت لە هەمان نەخۆشخانەدا، بە هەژماری گووگڵ بچۆ ژوورەوە.",
          style = MaterialTheme.typography.bodyMedium,
          color = AshGray,
          textAlign = TextAlign.Center,
        )

        if (errorMessage.isNotEmpty()) {
          Text(
            text = errorMessage,
            style = MaterialTheme.typography.bodySmall,
            color = BloodCrimson,
            textAlign = TextAlign.Center,
            modifier = Modifier
              .fillMaxWidth()
              .background(BloodCrimson.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
              .padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Button(
          onClick = onSignInClick,
          enabled = !isLoading,
          modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("google_sign_in_button"),
          shape = RoundedCornerShape(10.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = BrassAmber,
            contentColor = ObsidianBlack,
          ),
        ) {
          if (isLoading) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              color = ObsidianBlack,
              strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = "چاوەڕێ بکە...",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
          } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Filled.AccountCircle, contentDescription = null, modifier = Modifier.size(22.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "چوونەژوورەوە بە گووگڵ",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              )
            }
          }
        }
      }
    }
  }
}
