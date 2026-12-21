package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.NoteEntry
import com.example.ui.theme.ObsidianBlack

@Composable
fun NoteOverlay(
  note: NoteEntry,
  onClose: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(ObsidianBlack.copy(alpha = 0.78f)),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 480.dp)
        .fillMaxWidth(0.82f)
        .background(Color(0xFFD7CAAF), RoundedCornerShape(8.dp))
        .border(2.dp, Color(0xFF6B5B40), RoundedCornerShape(8.dp))
        .padding(24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = note.title,
        style = MaterialTheme.typography.headlineMedium,
        color = Color(0xFF2B2115),
      )
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(1.dp)
          .background(Color(0xFF8B7758)),
      )
      Text(
        text = note.body,
        style = MaterialTheme.typography.bodyLarge,
        color = Color(0xFF2B2115),
      )
      Spacer(modifier = Modifier.height(6.dp))
      Button(
        onClick = onClose,
        modifier = Modifier
          .align(Alignment.End)
          .height(48.dp)
          .testTag("note_close_button"),
        shape = RoundedCornerShape(6.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = Color(0xFF3E301F),
          contentColor = Color(0xFFEDE4CE),
        ),
      ) {
        Text(text = stringResource(id = R.string.btn_close), style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}
