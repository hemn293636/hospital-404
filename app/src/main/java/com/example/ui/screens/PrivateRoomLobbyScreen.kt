package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.LobbyUiState
import com.example.ui.theme.AshGray
import com.example.ui.theme.BloodCrimson
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.BrassAmber
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.ClinicalTeal
import com.example.ui.theme.MistBorder
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SlateVoid
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrivateRoomLobbyScreen(
  lobby: LobbyUiState,
  onDisplayNameChange: (String) -> Unit,
  onJoinCodeChange: (String) -> Unit,
  onCreateRoom: () -> Unit,
  onJoinRoom: () -> Unit,
  onStartRoomGame: () -> Unit,
  onLeaveRoom: () -> Unit,
  onBackToMenu: () -> Unit,
) {
  val context = LocalContext.current
  var copiedFeedback by remember { mutableStateOf(false) }
  val currentUid = remember { Firebase.auth.currentUser?.uid }
  val activeRoom = lobby.activeRoom
  val isHost = activeRoom != null && activeRoom.hostId == currentUid

  val textFieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = BrassAmber,
    unfocusedBorderColor = MistBorder,
    focusedTextColor = BoneWhite,
    unfocusedTextColor = BoneWhite,
    focusedLabelColor = BrassAmber,
    unfocusedLabelColor = AshGray,
    cursorColor = BrassAmber,
    focusedContainerColor = CharcoalPanel.copy(alpha = 0.85f),
    unfocusedContainerColor = CharcoalPanel.copy(alpha = 0.65f),
  )

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(ObsidianBlack.copy(alpha = 0.90f))
      .windowInsetsPadding(WindowInsets.safeDrawing)
      .padding(horizontal = 20.dp, vertical = 14.dp),
  ) {
    // Back button
    IconButton(
      onClick = {
        if (activeRoom != null) onLeaveRoom()
        onBackToMenu()
      },
      modifier = Modifier
        .align(Alignment.TopStart)
        .background(SlateVoid.copy(alpha = 0.9f), CircleShape)
        .border(1.dp, MistBorder, CircleShape)
        .testTag("lobby_back_button"),
    ) {
      Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "گەڕانەوە", tint = BoneWhite)
    }

    Column(
      modifier = Modifier
        .align(Alignment.Center)
        .widthIn(max = 760.dp)
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .background(SlateVoid.copy(alpha = 0.94f), RoundedCornerShape(16.dp))
        .border(1.dp, MistBorder, RoundedCornerShape(16.dp))
        .padding(horizontal = 22.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(Icons.Filled.Group, contentDescription = null, tint = BrassAmber, modifier = Modifier.size(24.dp))
        Text(
          text = "ژووری تایبەتی ئۆنڵاین",
          style = MaterialTheme.typography.headlineMedium,
          color = BrassAmber,
        )
      }

      if (activeRoom == null) {
        // Player custom display name input
        OutlinedTextField(
          value = lobby.displayName,
          onValueChange = onDisplayNameChange,
          label = { Text("ناوی خۆت بنووسە (بۆ نموونە: ئارام، لارا)") },
          singleLine = true,
          leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null, tint = ClinicalTeal) },
          colors = textFieldColors,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("player_name_input"),
        )

        // Two-column landscape layout: Create Room vs Join by Code
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          // CREATE ROOM CARD
          Column(
            modifier = Modifier
              .weight(1f)
              .background(CharcoalPanel.copy(alpha = 0.68f), RoundedCornerShape(12.dp))
              .border(1.dp, BrassAmber.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
              .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = "دروستکردنی ژوور",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = BoneWhite,
            )
            Text(
              text = "ژوورێکی تایبەت دروست بکە (تا ١٥ کەس) و کۆدەکە بنێرە بۆ هاوڕێکانت.",
              style = MaterialTheme.typography.bodySmall,
              color = AshGray,
              textAlign = TextAlign.Center,
            )
            Button(
              onClick = onCreateRoom,
              enabled = !lobby.loading,
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("create_room_button"),
              shape = RoundedCornerShape(8.dp),
              colors = ButtonDefaults.buttonColors(containerColor = BrassAmber, contentColor = ObsidianBlack),
            ) {
              Icon(Icons.Filled.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("دروستکردنی ژوور", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
          }

          // JOIN BY CODE CARD
          Column(
            modifier = Modifier
              .weight(1f)
              .background(CharcoalPanel.copy(alpha = 0.68f), RoundedCornerShape(12.dp))
              .border(1.dp, ClinicalTeal.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
              .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = "چوونە ژوورەوە بە کۆد",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = BoneWhite,
            )
            OutlinedTextField(
              value = lobby.joinCodeInput,
              onValueChange = onJoinCodeChange,
              label = { Text("کۆدی ٦ پیتی ژوور") },
              singleLine = true,
              colors = textFieldColors,
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("join_code_input"),
            )
            Button(
              onClick = onJoinRoom,
              enabled = !lobby.loading,
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("join_room_button"),
              shape = RoundedCornerShape(8.dp),
              colors = ButtonDefaults.buttonColors(containerColor = ClinicalTeal, contentColor = ObsidianBlack),
            ) {
              Icon(Icons.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("چوونە ژوورەکە", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
          }
        }
      } else {
        // --- WAITING ROOM VIEW WITH SHAREABLE CODE ---
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .background(CharcoalPanel, RoundedCornerShape(12.dp))
            .border(1.dp, BrassAmber, RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text("کۆدی ژووری تایبەت (بیدە بە هاوڕێکانت):", style = MaterialTheme.typography.labelMedium, color = AshGray)
            Text(
              text = activeRoom.roomCode,
              style = MaterialTheme.typography.headlineLarge.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 5.sp,
              ),
              color = BrassAmber,
            )
          }
          OutlinedButton(
            onClick = {
              val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              cm.setPrimaryClip(ClipData.newPlainText("Ward404Code", activeRoom.roomCode))
              copiedFeedback = true
            },
            modifier = Modifier.height(48.dp).testTag("copy_room_code_button"),
            border = androidx.compose.foundation.BorderStroke(1.dp, ClinicalTeal),
          ) {
            Icon(Icons.Filled.ContentCopy, contentDescription = "کۆپیکردنی کۆد", tint = ClinicalTeal, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (copiedFeedback) "کۆپی کرا ✓" else "کۆپیکردن", color = ClinicalTeal)
          }
        }

        // Players in room list (wraps neatly for up to 15 players)
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val playerCount = lobby.players.size.coerceAtLeast(1)
          Text(
            text = "یاریزانەکانی ناو ژوور ($playerCount/15):",
            style = MaterialTheme.typography.labelLarge,
            color = BoneWhite,
          )
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            lobby.players.forEach { p ->
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .background(CharcoalPanel, RoundedCornerShape(8.dp))
                  .border(1.dp, if (p.userId == activeRoom.hostId) BrassAmber else MistBorder, RoundedCornerShape(8.dp))
                  .padding(horizontal = 10.dp, vertical = 6.dp),
              ) {
                Icon(
                  Icons.Filled.Person,
                  contentDescription = null,
                  tint = if (p.userId == activeRoom.hostId) BrassAmber else ClinicalTeal,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = if (p.userId == activeRoom.hostId) "${p.displayName} (سەرپەرشت)" else p.displayName,
                  style = MaterialTheme.typography.labelMedium,
                  color = BoneWhite,
                )
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          if (isHost) {
            val countNow = lobby.players.size.coerceAtLeast(1)
            Button(
              onClick = onStartRoomGame,
              enabled = !lobby.loading,
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("start_online_game_button"),
              colors = ButtonDefaults.buttonColors(containerColor = BrassAmber, contentColor = ObsidianBlack),
            ) {
              Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                "دەستپێکردنی یاری ($countNow یاریزان)",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              )
            }
          } else {
            Box(
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .background(CharcoalPanel, RoundedCornerShape(8.dp))
                .border(1.dp, MistBorder, RoundedCornerShape(8.dp)),
              contentAlignment = Alignment.Center,
            ) {
              Text("چاوەڕێی سەرپەرشتیار بکە تا یارییەکە دەست پێبکات...", color = ClinicalTeal, style = MaterialTheme.typography.labelLarge)
            }
          }
          OutlinedButton(
            onClick = onLeaveRoom,
            modifier = Modifier.height(48.dp).testTag("leave_room_button"),
            border = androidx.compose.foundation.BorderStroke(1.dp, BloodCrimson),
          ) {
            Text("بەجێهێشتنی ژوور", color = BloodCrimson)
          }
        }
      }

      if (lobby.loading) {
        CircularProgressIndicator(color = BrassAmber, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
      }

      if (lobby.errorMessage.isNotEmpty()) {
        Text(
          text = lobby.errorMessage,
          style = MaterialTheme.typography.bodySmall,
          color = BloodCrimson,
          textAlign = TextAlign.Center,
          modifier = Modifier
            .fillMaxWidth()
            .background(BloodCrimson.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        )
      }
    }
  }
}
