package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.GameUiState
import com.example.game.HandSlot
import com.example.game.InteractActionType
import com.example.ui.theme.AshGray
import com.example.ui.theme.BloodCrimson
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.BrassAmber
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.ClinicalTeal
import com.example.ui.theme.MistBorder
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SlateVoid
import kotlinx.coroutines.delay
import kotlin.math.sqrt

@Composable
fun GameHud(
  ui: GameUiState,
  onMoveInput: (Float, Float) -> Unit,
  onSprintHold: (Boolean) -> Unit,
  onCrouchToggle: () -> Unit,
  onJump: () -> Unit,
  onFlashlightToggle: () -> Unit,
  onInteract: () -> Unit,
  onSelectSlot: (HandSlot) -> Unit,
  onUseActiveItem: () -> Unit,
  onPause: () -> Unit,
  onToggleMinimap: () -> Unit,
) {
  var visibleBanner by remember { mutableStateOf("") }
  LaunchedEffect(ui.statusBannerId) {
    if (ui.statusBanner.isNotEmpty()) {
      visibleBanner = ui.statusBanner
      delay(3000L)
      visibleBanner = ""
    }
  }

  // Keep joystick physically LEFT and action buttons physically RIGHT even in Kurdish RTL
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
      val hudW = maxWidth
      val hudH = maxHeight

      // Floating projected Kurdish nameplates above online teammates inside 3D view!
      ui.remoteLabels.forEach { lbl ->
        Text(
          text = "${lbl.displayName} (${lbl.distanceMeters.toInt()}م)",
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = ClinicalTeal,
          modifier = Modifier
            .offset(
              x = (hudW * lbl.normX - 36.dp).coerceIn(8.dp, hudW - 88.dp),
              y = (hudH * lbl.normY - 22.dp).coerceIn(8.dp, hudH - 36.dp),
            )
            .background(ObsidianBlack.copy(alpha = 0.72f), RoundedCornerShape(6.dp))
            .border(1.dp, ClinicalTeal.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        )
      }
      // --- TOP MINIMAL STATUS BAR ---
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .align(Alignment.TopCenter)
          .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Left: Pause + Map + Room name
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          IconButton(
            onClick = onPause,
            modifier = Modifier
              .background(ObsidianBlack.copy(alpha = 0.62f), CircleShape)
              .border(1.dp, MistBorder, CircleShape)
              .testTag("pause_button"),
          ) {
            Icon(Icons.Filled.Pause, contentDescription = "وەستان", tint = BoneWhite, modifier = Modifier.size(20.dp))
          }
          IconButton(
            onClick = onToggleMinimap,
            modifier = Modifier
              .background(
                if (ui.showMinimap) ClinicalTeal.copy(alpha = 0.4f) else ObsidianBlack.copy(alpha = 0.62f),
                CircleShape,
              )
              .border(1.dp, if (ui.showMinimap) ClinicalTeal else MistBorder, CircleShape)
              .testTag("minimap_button"),
          ) {
            Icon(Icons.Filled.Map, contentDescription = "نەخشە", tint = BoneWhite, modifier = Modifier.size(19.dp))
          }
          Column(
            modifier = Modifier
              .background(ObsidianBlack.copy(alpha = 0.56f), RoundedCornerShape(8.dp))
              .padding(horizontal = 10.dp, vertical = 4.dp),
          ) {
            Text(
              text = ui.currentRoomName,
              style = MaterialTheme.typography.labelLarge,
              color = BoneWhite,
            )
            Text(
              text = "کلیلەکان: ${ui.collectedKeys.size}/8  •  چەکمەجە: ${ui.drawersOpenedCount}",
              style = MaterialTheme.typography.labelSmall,
              color = BrassAmber,
            )
          }
          if (ui.activeRoomCode != null) {
            Text(
              text = "ژوور: ${ui.activeRoomCode} • ${ui.onlinePlayerCount}",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = ClinicalTeal,
              modifier = Modifier
                .background(ObsidianBlack.copy(alpha = 0.68f), RoundedCornerShape(6.dp))
                .border(1.dp, ClinicalTeal.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }

        // Right: Battery / Stamina micro-bars + live FPS badge
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Column(
            modifier = Modifier
              .background(ObsidianBlack.copy(alpha = 0.56f), RoundedCornerShape(8.dp))
              .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            MicroStatBar(
              label = "لایت",
              value = ui.flashlightBattery / 100f,
              color = if (ui.flashlightBattery < 20f) BloodCrimson else BrassAmber,
              suffix = "×${ui.batteryCount}",
            )
            MicroStatBar(
              label = "هێز",
              value = ui.stamina / 100f,
              color = ClinicalTeal,
            )
          }
          if (ui.settings.showFps) {
            Text(
              text = "${ui.fps} فریم",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = if (ui.fps >= 55) ClinicalTeal else BrassAmber,
              modifier = Modifier
                .background(ObsidianBlack.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                .border(1.dp, MistBorder, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
      }

      // Optional Blueprint Minimap
      if (ui.showMinimap) {
        MinimapOverlay(
          map = ui.minimap,
          modifier = Modifier
            .align(Alignment.TopStart)
            .padding(start = 16.dp, top = 66.dp),
        )
      }

      // Floating Kurdish notification banner
      AnimatedVisibility(
        visible = visibleBanner.isNotEmpty(),
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
          .align(Alignment.TopCenter)
          .padding(top = 62.dp),
      ) {
        Text(
          text = visibleBanner,
          style = MaterialTheme.typography.labelLarge,
          color = BoneWhite,
          modifier = Modifier
            .background(ObsidianBlack.copy(alpha = 0.86f), RoundedCornerShape(8.dp))
            .border(1.dp, BrassAmber.copy(alpha = 0.75f), RoundedCornerShape(8.dp))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        )
      }

      // --- CENTER INTERACTION RETICLE & TARGET LABEL ---
      val hasTarget = ui.interactPrompt.action != InteractActionType.NONE
      Column(
        modifier = Modifier.align(Alignment.Center),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Box(
          modifier = Modifier
            .size(if (hasTarget) 14.dp else 6.dp)
            .background(
              if (hasTarget) BrassAmber.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.72f),
              CircleShape,
            )
            .border(
              width = if (hasTarget) 1.5.dp else 0.dp,
              color = if (hasTarget) {
                if (ui.interactPrompt.isLocked) BloodCrimson else BrassAmber
              } else Color.Transparent,
              shape = CircleShape,
            ),
        )
        if (hasTarget) {
          Spacer(modifier = Modifier.height(6.dp))
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
              .background(ObsidianBlack.copy(alpha = 0.78f), RoundedCornerShape(6.dp))
              .padding(horizontal = 10.dp, vertical = 3.dp),
          ) {
            Text(
              text = ui.interactPrompt.targetName,
              style = MaterialTheme.typography.labelSmall,
              color = BoneWhite,
            )
            if (ui.interactPrompt.detail.isNotEmpty()) {
              Text(
                text = ui.interactPrompt.detail,
                style = MaterialTheme.typography.labelSmall,
                color = if (ui.interactPrompt.isLocked) BloodCrimson else BrassAmber,
                fontSize = 9.sp,
              )
            }
          }
        }
      }

      // --- LEFT VIRTUAL MOVEMENT JOYSTICK ---
      VirtualJoystick(
        modifier = Modifier
          .align(Alignment.BottomStart)
          .padding(start = 26.dp, bottom = 24.dp),
        onMove = onMoveInput,
      )

      // --- RIGHT ERGONOMIC ACTION CLUSTER (Sprint, Crouch, Jump, Flashlight, Interact) ---
      Box(
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(end = 20.dp, bottom = 18.dp),
      ) {
        Column(
          horizontalAlignment = Alignment.End,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          // Contextual Interact button glows amber when looking at a drawer / door / item!
          AnimatedVisibility(visible = hasTarget) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .clip(RoundedCornerShape(24.dp))
                .background(
                  if (ui.interactPrompt.isLocked) BloodCrimson.copy(alpha = 0.85f)
                  else BrassAmber.copy(alpha = 0.92f),
                )
                .clickable(onClick = onInteract)
                .padding(horizontal = 18.dp, vertical = 12.dp)
                .testTag("interact_button"),
            ) {
              Icon(
                Icons.Filled.TouchApp,
                contentDescription = ui.interactPrompt.actionLabel,
                tint = ObsidianBlack,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = ui.interactPrompt.actionLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = ObsidianBlack,
              )
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            // Flashlight Toggle
            HudActionButton(
              icon = if (ui.flashlightOn) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
              label = stringResource(R.string.hud_light),
              active = ui.flashlightOn,
              accent = BrassAmber,
              onClick = onFlashlightToggle,
              tag = "flashlight_button",
            )
            // Jump
            HudActionButton(
              icon = Icons.Filled.KeyboardArrowUp,
              label = stringResource(R.string.hud_jump),
              active = !ui.isGrounded,
              accent = ClinicalTeal,
              onClick = onJump,
              tag = "jump_button",
            )
          }

          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            // Crouch / Sit toggle
            HudActionButton(
              icon = Icons.Filled.KeyboardArrowDown,
              label = stringResource(R.string.hud_crouch),
              active = ui.isCrouching,
              accent = ClinicalTeal,
              onClick = onCrouchToggle,
              tag = "crouch_button",
            )
            // Sprint hold button
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(
                  if (ui.isSprinting) BrassAmber.copy(alpha = 0.85f)
                  else ObsidianBlack.copy(alpha = 0.62f),
                )
                .border(
                  1.5.dp,
                  if (ui.isSprinting) BrassAmber else MistBorder,
                  CircleShape,
                )
                .pointerInput(Unit) {
                  awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onSprintHold(true)
                    while (true) {
                      val event = awaitPointerEvent()
                      if (event.changes.none { it.pressed }) break
                    }
                    onSprintHold(false)
                  }
                }
                .testTag("sprint_button"),
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                  Icons.Filled.DirectionsRun,
                  contentDescription = stringResource(R.string.hud_sprint),
                  tint = if (ui.isSprinting) ObsidianBlack else BoneWhite,
                  modifier = Modifier.size(22.dp),
                )
                Text(
                  text = stringResource(R.string.hud_sprint),
                  style = MaterialTheme.typography.labelSmall,
                  color = if (ui.isSprinting) ObsidianBlack else AshGray,
                  fontSize = 8.sp,
                )
              }
            }
          }
        }
      }

      // --- BOTTOM CENTER: 5-SLOT HAND ITEM SWITCHER ---
      Row(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .padding(bottom = 14.dp)
          .background(ObsidianBlack.copy(alpha = 0.68f), RoundedCornerShape(12.dp))
          .border(1.dp, MistBorder, RoundedCornerShape(12.dp))
          .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        SlotButton(
          slot = HandSlot.FLASHLIGHT,
          icon = Icons.Filled.FlashlightOn,
          selected = ui.selectedSlot == HandSlot.FLASHLIGHT,
          badge = if (ui.flashlightOn) "کارا" else "",
          onClick = { onSelectSlot(HandSlot.FLASHLIGHT) },
        )
        SlotButton(
          slot = HandSlot.KEY,
          icon = Icons.Filled.Key,
          selected = ui.selectedSlot == HandSlot.KEY,
          badge = "${ui.collectedKeys.size}",
          onClick = { onSelectSlot(HandSlot.KEY) },
        )
        SlotButton(
          slot = HandSlot.CROWBAR,
          icon = Icons.Filled.Build,
          selected = ui.selectedSlot == HandSlot.CROWBAR,
          badge = if (ui.hasCrowbar) "✓" else "",
          dimmed = !ui.hasCrowbar,
          onClick = { onSelectSlot(HandSlot.CROWBAR) },
        )
        SlotButton(
          slot = HandSlot.MEDKIT,
          icon = Icons.Filled.MedicalServices,
          selected = ui.selectedSlot == HandSlot.MEDKIT,
          badge = "${ui.medkitCount}",
          dimmed = ui.medkitCount == 0,
          onClick = {
            if (ui.selectedSlot == HandSlot.MEDKIT) onUseActiveItem()
            else onSelectSlot(HandSlot.MEDKIT)
          },
        )
        SlotButton(
          slot = HandSlot.NOTE,
          icon = Icons.Filled.MenuBook,
          selected = ui.selectedSlot == HandSlot.NOTE,
          badge = "${ui.collectedNotes.size}",
          dimmed = ui.collectedNotes.isEmpty(),
          onClick = {
            if (ui.selectedSlot == HandSlot.NOTE) onUseActiveItem()
            else onSelectSlot(HandSlot.NOTE)
          },
        )
      }
    }
  }
}

@Composable
private fun VirtualJoystick(
  modifier: Modifier = Modifier,
  onMove: (Float, Float) -> Unit,
) {
  var thumbOffset by remember { mutableStateOf(Offset.Zero) }
  val radiusPx = 110f

  Box(
    modifier = modifier
      .size(126.dp)
      .pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          val center = Offset(size.width * 0.5f, size.height * 0.5f)
          var activeId = down.id
          while (true) {
            val event = awaitPointerEvent()
            val ptr = event.changes.firstOrNull { it.id == activeId } ?: break
            if (!ptr.pressed) break
            val delta = ptr.position - center
            val dist = sqrt(delta.x * delta.x + delta.y * delta.y)
            val clamped = if (dist > radiusPx) {
              Offset(delta.x / dist * radiusPx, delta.y / dist * radiusPx)
            } else delta
            thumbOffset = clamped
            onMove(clamped.x / radiusPx, -clamped.y / radiusPx)
            ptr.consume()
          }
          thumbOffset = Offset.Zero
          onMove(0f, 0f)
        }
      }
      .testTag("movement_joystick"),
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val c = Offset(size.width * 0.5f, size.height * 0.5f)
      drawCircle(color = ObsidianBlack.copy(alpha = 0.42f), radius = size.minDimension * 0.46f, center = c)
      drawCircle(
        color = MistBorder.copy(alpha = 0.8f),
        radius = size.minDimension * 0.46f,
        center = c,
        style = Stroke(width = 2.5f),
      )
      val knobCenter = c + thumbOffset
      drawCircle(color = BrassAmber.copy(alpha = 0.65f), radius = 26.dp.toPx() * 0.5f, center = knobCenter)
      drawCircle(
        color = BoneWhite.copy(alpha = 0.7f),
        radius = 26.dp.toPx() * 0.5f,
        center = knobCenter,
        style = Stroke(width = 2f),
      )
    }
  }
}

@Composable
private fun HudActionButton(
  icon: ImageVector,
  label: String,
  active: Boolean,
  accent: Color,
  onClick: () -> Unit,
  tag: String,
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(54.dp)
      .clip(CircleShape)
      .background(if (active) accent.copy(alpha = 0.82f) else ObsidianBlack.copy(alpha = 0.62f))
      .border(1.5.dp, if (active) accent else MistBorder, CircleShape)
      .clickable(onClick = onClick)
      .testTag(tag),
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (active) ObsidianBlack else BoneWhite,
        modifier = Modifier.size(20.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = if (active) ObsidianBlack else AshGray,
        fontSize = 8.sp,
      )
    }
  }
}

@Composable
private fun SlotButton(
  slot: HandSlot,
  icon: ImageVector,
  selected: Boolean,
  badge: String,
  dimmed: Boolean = false,
  onClick: () -> Unit,
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(width = 54.dp, height = 50.dp)
      .clip(RoundedCornerShape(8.dp))
      .background(if (selected) BrassAmber.copy(alpha = 0.24f) else CharcoalPanel.copy(alpha = 0.65f))
      .border(
        width = if (selected) 1.6.dp else 1.dp,
        color = if (selected) BrassAmber else MistBorder.copy(alpha = 0.65f),
        shape = RoundedCornerShape(8.dp),
      )
      .clickable(onClick = onClick)
      .testTag("slot_${slot.name.lowercase()}"),
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Icon(
        imageVector = icon,
        contentDescription = slot.labelKurdish,
        tint = when {
          selected -> BrassAmber
          dimmed -> AshGray.copy(alpha = 0.4f)
          else -> BoneWhite
        },
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = slot.labelKurdish,
        style = MaterialTheme.typography.labelSmall,
        color = if (selected) BrassAmber else AshGray,
        fontSize = 8.sp,
      )
    }
    if (badge.isNotEmpty()) {
      Text(
        text = badge,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
        color = if (selected) BrassAmber else ClinicalTeal,
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(end = 3.dp, top = 1.dp),
      )
    }
  }
}

@Composable
private fun MicroStatBar(label: String, value: Float, color: Color, suffix: String = "") {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    Text(text = label, style = MaterialTheme.typography.labelSmall, color = AshGray, fontSize = 9.sp)
    Box(
      modifier = Modifier
        .width(56.dp)
        .height(5.dp)
        .background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(3.dp)),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth(value.coerceIn(0f, 1f))
          .height(5.dp)
          .background(color, RoundedCornerShape(3.dp)),
      )
    }
    if (suffix.isNotEmpty()) {
      Text(text = suffix, style = MaterialTheme.typography.labelSmall, color = BoneWhite, fontSize = 9.sp)
    }
  }
}

@Composable
fun PauseOverlay(
  onResume: () -> Unit,
  onSettings: () -> Unit,
  onRestart: () -> Unit,
  onMainMenu: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(ObsidianBlack.copy(alpha = 0.78f)),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 360.dp)
        .fillMaxWidth(0.68f)
        .background(SlateVoid.copy(alpha = 0.96f), RoundedCornerShape(14.dp))
        .border(1.dp, MistBorder, RoundedCornerShape(14.dp))
        .padding(22.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = stringResource(id = R.string.pause_title),
        style = MaterialTheme.typography.headlineMedium,
        color = BrassAmber,
      )
      Button(
        onClick = onResume,
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("resume_button"),
        colors = ButtonDefaults.buttonColors(containerColor = BrassAmber, contentColor = ObsidianBlack),
      ) {
        Text(stringResource(id = R.string.btn_resume), style = MaterialTheme.typography.titleMedium)
      }
      OutlinedButton(
        onClick = onSettings,
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_settings_button"),
        border = androidx.compose.foundation.BorderStroke(1.dp, MistBorder),
      ) {
        Icon(Icons.Outlined.Settings, contentDescription = null, tint = BoneWhite, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(id = R.string.btn_settings), color = BoneWhite)
      }
      OutlinedButton(
        onClick = onRestart,
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_restart_button"),
        border = androidx.compose.foundation.BorderStroke(1.dp, MistBorder),
      ) {
        Text(stringResource(id = R.string.btn_restart), color = AshGray)
      }
      OutlinedButton(
        onClick = onMainMenu,
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pause_menu_button"),
        border = androidx.compose.foundation.BorderStroke(1.dp, MistBorder),
      ) {
        Text(stringResource(id = R.string.btn_main_menu), color = AshGray)
      }
    }
  }
}
