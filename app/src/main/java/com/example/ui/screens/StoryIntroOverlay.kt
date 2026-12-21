package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BloodCrimson
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.BrassAmber
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SlateVoid

@Composable
fun StoryIntroOverlay(
  onDismiss: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(ObsidianBlack.copy(alpha = 0.88f))
      .padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 560.dp)
        .fillMaxWidth()
        .background(SlateVoid.copy(alpha = 0.96f), RoundedCornerShape(14.dp))
        .border(1.5.dp, BloodCrimson.copy(alpha = 0.78f), RoundedCornerShape(14.dp))
        .padding(horizontal = 24.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "چیرۆکی نەخۆشخانەی ٤٠٤",
        style = MaterialTheme.typography.headlineMedium,
        color = BloodCrimson,
      )
      Text(
        text = "ساڵی ٢٠١٧، کچێکی گەنج بە ناوی «لارا» لە شەوێکی بارانیدا هێنرایە نهۆمی سێیەمی ئەم نەخۆشخانەیە و بە شێوەیەکی نهێنی گیانی لەدەستدا...\n\nدوای مردنی، دەرگاکان قفلکران و دەنگی گریان و چرپەی ئەو هەموو ڕێڕەوەکەی داپۆشی. بەشێک لە ژوورەکان کراوەن، بەڵام کلیلی سەرەکی دەرچوون لەناو ساردخانەی مردووان شاردراوەتەوە.\n\nلایتەکەت بگرە، تابلۆ کوردییەکانی سەر دیوار بخوێنەرەوە، و ئاگاداربە... لارا لەناو تاریکییەکەدا چاوەڕێیە!",
        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
        color = BoneWhite,
        textAlign = TextAlign.Center,
      )
      Button(
        onClick = onDismiss,
        modifier = Modifier
          .fillMaxWidth(0.65f)
          .height(48.dp)
          .testTag("story_intro_continue_button"),
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = BrassAmber, contentColor = ObsidianBlack),
      ) {
        Text(
          text = "چوونە ناو نەخۆشخانە",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
      }
    }
  }
}
