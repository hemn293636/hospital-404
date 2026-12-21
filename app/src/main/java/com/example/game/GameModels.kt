package com.example.game

enum class AppScreen {
  MENU,
  LOBBY,
  PLAYING,
  PAUSED,
  ESCAPED,
}

enum class HandSlot(val index: Int, val labelKurdish: String) {
  FLASHLIGHT(0, "لایت"),
  KEY(1, "کلیل"),
  CROWBAR(2, "میلە ئاسن"),
  MEDKIT(3, "دەرمان"),
  NOTE(4, "تێبینی"),
}

enum class KeyId(val titleKurdish: String, val hintKurdish: String) {
  NURSE_STATION("کلیلی بنکەی پەرستاران", "دەرگاکە کراوەتەوە — یاریدەدەری دۆزینەوەیە"),
  WARD_A("کلیلی بەشی نەخۆشان A", "دەرگاکە کراوەتەوە"),
  PHARMACY("کلیلی دەرمانخانە", "دەرگاکە کراوەتەوە"),
  LAB("کلیلی تاقیگە", "لەناو دۆڵابی دەرمانخانە"),
  OPERATING_ROOM("کلیلی ژووری نەشتەرگەری", "لەناو چەکمەجەی تاقیگە"),
  DIRECTOR("کلیلی نووسینگەی بەڕێوەبەر", "لە تەنیشت تەختی نەشتەرگەری"),
  MORGUE("کلیلی ساردخانەی مردووان", "لەناو چەکمەجەی بەڕێوەبەر"),
  EXIT_MASTER("کلیلی سەرەکی دەرچوون", "لەناو چەکمەجەی ساردخانەی مردووان"),
}

enum class ItemType {
  KEY,
  BATTERY,
  MEDKIT,
  CROWBAR,
  NOTE,
}

enum class InteractActionType {
  NONE,
  OPEN_DRAWER,
  CLOSE_DRAWER,
  PRY_DRAWER,
  OPEN_DOOR,
  CLOSE_DOOR,
  UNLOCK_DOOR,
  TAKE_ITEM,
  READ_NOTE,
  FLIP_BREAKER,
  ESCAPE_DOOR,
}

data class NoteEntry(
  val id: String,
  val title: String,
  val body: String,
)

data class InteractPrompt(
  val action: InteractActionType = InteractActionType.NONE,
  val targetName: String = "",
  val actionLabel: String = "",
  val detail: String = "",
  val isLocked: Boolean = false,
)

data class GameSettings(
  val hdrQuality: Float = 1.0f,       // 0.6f..1.4f exposure/contrast intensity
  val targetFps: Int = 90,            // 60, 90, 120
  val brightness: Float = 1.15f,      // 0.7f..1.8f
  val lookSensitivity: Float = 1.0f,  // 0.4f..2.2f
  val soundEnabled: Boolean = true,
  val hapticsEnabled: Boolean = true,
  val showFps: Boolean = true,
)

data class MinimapRoom(
  val name: String,
  val minX: Float,
  val maxX: Float,
  val minZ: Float,
  val maxZ: Float,
  val explored: Boolean,
)

data class RemotePlayerMarker(
  val userId: String,
  val displayName: String,
  val x: Float,
  val z: Float,
  val flashOn: Boolean,
)

data class RemotePlayerLabel(
  val userId: String,
  val displayName: String,
  val normX: Float, // 0..1 screen X
  val normY: Float, // 0..1 screen Y
  val distanceMeters: Float,
)

data class MinimapSnapshot(
  val playerX: Float = 0f,
  val playerZ: Float = 0f,
  val playerYaw: Float = 0f,
  val rooms: List<MinimapRoom> = emptyList(),
  val exitX: Float = 0f,
  val exitZ: Float = 0f,
  val remotePlayers: List<RemotePlayerMarker> = emptyList(),
)

data class GameUiState(
  val screen: AppScreen = AppScreen.MENU,
  val hasSave: Boolean = false,
  val settings: GameSettings = GameSettings(),
  val showSettings: Boolean = false,
  val showMinimap: Boolean = false,
  val showStoryIntro: Boolean = false,
  val activeNote: NoteEntry? = null,
  val collectedNotes: List<NoteEntry> = emptyList(),
  val collectedKeys: Set<KeyId> = emptySet(),
  val selectedSlot: HandSlot = HandSlot.FLASHLIGHT,
  val hasCrowbar: Boolean = false,
  val medkitCount: Int = 1,
  val batteryCount: Int = 2,
  val flashlightOn: Boolean = true,
  val flashlightBattery: Float = 100f,
  val stamina: Float = 100f,
  val health: Float = 100f,
  val sanity: Float = 100f,
  val isCrouching: Boolean = false,
  val isSprinting: Boolean = false,
  val isGrounded: Boolean = true,
  val interactPrompt: InteractPrompt = InteractPrompt(),
  val currentRoomName: String = "ڕاژەی سەرەکی",
  val statusBanner: String = "",
  val statusBannerId: Long = 0L,
  val fps: Int = 90,
  val elapsedSeconds: Int = 0,
  val drawersOpenedCount: Int = 0,
  val scaresWitnessed: Int = 0,
  val breakerPowerOn: Boolean = false,
  val scareFlash: Float = 0f,
  val minimap: MinimapSnapshot = MinimapSnapshot(),
  val activeRoomCode: String? = null,
  val playerDisplayName: String = "",
  val onlinePlayerCount: Int = 1,
  val remoteLabels: List<RemotePlayerLabel> = emptyList(),
)
