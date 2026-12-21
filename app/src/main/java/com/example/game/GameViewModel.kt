package com.example.game

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.engine.ProceduralTextures
import com.example.network.GameRoom
import com.example.network.RoomPlayer
import com.example.network.RoomRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LobbyUiState(
  val displayName: String = "",
  val joinCodeInput: String = "",
  val activeRoom: GameRoom? = null,
  val players: List<RoomPlayer> = emptyList(),
  val loading: Boolean = false,
  val errorMessage: String = "",
)

class GameViewModel(app: Application) : AndroidViewModel(app) {
  private val prefs = app.getSharedPreferences("ward404_save", Context.MODE_PRIVATE)
  val audio = HorrorAudioEngine(app)
  private val roomRepo = RoomRepository(app)

  private var roomObserveJob: Job? = null
  private var playersObserveJob: Job? = null

  private val _uiState = MutableStateFlow(
    GameUiState(
      hasSave = prefs.getBoolean("has_save", false),
      settings = loadSettings(),
      playerDisplayName = prefs.getString("player_name", "").orEmpty(),
    ),
  )
  val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

  private val _lobbyState = MutableStateFlow(
    LobbyUiState(displayName = prefs.getString("player_name", "").orEmpty()),
  )
  val lobbyState: StateFlow<LobbyUiState> = _lobbyState.asStateFlow()

  // Live remote state read directly by GL render thread (zero blocking, 90fps smooth!)
  @Volatile var remotePlayersSnapshot: List<RoomPlayer> = emptyList()
  @Volatile var remoteRoomSnapshot: GameRoom? = null

  // Live control inputs read directly by the GL render thread
  @Volatile var moveInputX: Float = 0f
  @Volatile var moveInputY: Float = 0f
  @Volatile var sprintHeld: Boolean = false
  @Volatile var pendingLookYaw: Float = 0f
  @Volatile var pendingLookPitch: Float = 0f
  @Volatile var pendingJump: Boolean = false
  @Volatile var pendingCrouchToggle: Boolean = false
  @Volatile var pendingInteract: Boolean = false
  @Volatile var pendingFlashlightToggle: Boolean = false
  @Volatile var pendingUseMedkit: Boolean = false
  @Volatile var pendingResetWorld: Boolean = false
  @Volatile var pendingLoadSnapshot: SaveSnapshot? = null

  data class SaveSnapshot(
    val px: Float, val pz: Float, val yaw: Float,
    val keys: Set<KeyId>,
    val openedDrawers: Set<String>,
    val unlockedDoors: Set<String>,
    val collectedItems: Set<String>,
    val battery: Float, val health: Float, val sanity: Float,
    val hasCrowbar: Boolean, val medkits: Int, val batteries: Int,
    val breakerOn: Boolean, val elapsedSec: Int, val scares: Int,
  )

  private var lastHudSyncMs = 0L
  private var lastTransformPushMs = 0L

  init {
    ProceduralTextures.initTypeface(app)
    audio.enabled = _uiState.value.settings.soundEnabled
  }

  fun openPrivateLobby() {
    _lobbyState.update { it.copy(errorMessage = "") }
    _uiState.update { it.copy(screen = AppScreen.LOBBY) }
  }

  fun updateDisplayName(name: String) {
    val clean = name.take(24)
    prefs.edit().putString("player_name", clean).apply()
    _lobbyState.update { it.copy(displayName = clean, errorMessage = "") }
    _uiState.update { it.copy(playerDisplayName = clean) }
  }

  fun updateJoinCode(code: String) {
    val normalized = roomRepo.normalizeRoomCode(code)
    _lobbyState.update { it.copy(joinCodeInput = normalized, errorMessage = "") }
  }

  fun clearLobbyError() {
    _lobbyState.update { it.copy(errorMessage = "") }
  }

  fun createPrivateRoom() {
    val name = _lobbyState.value.displayName.trim()
    if (name.isEmpty()) {
      _lobbyState.update { it.copy(errorMessage = "تکایە سەرەتا ناوی خۆت بنووسە!") }
      return
    }
    prefs.edit().putString("player_name", name).apply()
    viewModelScope.launch {
      _lobbyState.update { it.copy(loading = true, errorMessage = "") }
      val result = roomRepo.createRoom(name)
      result.fold(
        onSuccess = { room ->
          _lobbyState.update { it.copy(loading = false, activeRoom = room, errorMessage = "") }
          _uiState.update { it.copy(activeRoomCode = room.roomCode, playerDisplayName = name) }
          startObservingRoom(room.roomCode)
        },
        onFailure = { err ->
          _lobbyState.update {
            it.copy(loading = false, errorMessage = err.message ?: "نەتوانرا ژوور دروست بکرێت.")
          }
        },
      )
    }
  }

  fun joinPrivateRoom() {
    val name = _lobbyState.value.displayName.trim()
    val code = _lobbyState.value.joinCodeInput.trim()
    if (name.isEmpty()) {
      _lobbyState.update { it.copy(errorMessage = "تکایە سەرەتا ناوی خۆت بنووسە!") }
      return
    }
    if (code.length != 6) {
      _lobbyState.update { it.copy(errorMessage = "کۆدی ژوور دەبێت ٦ پیت یان ژمارە بێت!") }
      return
    }
    prefs.edit().putString("player_name", name).apply()
    viewModelScope.launch {
      _lobbyState.update { it.copy(loading = true, errorMessage = "") }
      val result = roomRepo.joinRoomByCode(code, name)
      result.fold(
        onSuccess = { room ->
          _lobbyState.update { it.copy(loading = false, activeRoom = room, errorMessage = "") }
          _uiState.update { it.copy(activeRoomCode = room.roomCode, playerDisplayName = name) }
          startObservingRoom(room.roomCode)
          if (room.status == "playing") {
            enterGameplay(showIntro = true)
          }
        },
        onFailure = { err ->
          _lobbyState.update {
            it.copy(loading = false, errorMessage = err.message ?: "نەتوانرا بچیتە ناو ژوورەکە.")
          }
        },
      )
    }
  }

  private fun startObservingRoom(roomCode: String) {
    roomObserveJob?.cancel()
    playersObserveJob?.cancel()
    val myUid = Firebase.auth.currentUser?.uid
    roomObserveJob = viewModelScope.launch {
      roomRepo.observeRoom(roomCode).collect { room ->
        remoteRoomSnapshot = room
        if (room == null) {
          if (_uiState.value.screen == AppScreen.LOBBY) {
            _lobbyState.update { st ->
              st.copy(activeRoom = null, players = emptyList(), errorMessage = "ئەم ژوورە داخرا یان سڕایەوە.")
            }
            _uiState.update { it.copy(activeRoomCode = null, onlinePlayerCount = 1, remoteLabels = emptyList()) }
          }
          return@collect
        }
        _lobbyState.update { st ->
          st.copy(activeRoom = room)
        }
        if (room.status == "playing" && _uiState.value.screen == AppScreen.LOBBY) {
          enterGameplay(showIntro = true)
        }
      }
    }
    playersObserveJob = viewModelScope.launch {
      roomRepo.observePlayers(roomCode).collect { players ->
        _lobbyState.update { it.copy(players = players) }
        remotePlayersSnapshot = players.filter { it.userId != myUid }
        _uiState.update { it.copy(onlinePlayerCount = players.size.coerceAtLeast(1)) }
      }
    }
  }

  fun getLocalSpawnPoint(): Pair<Float, Float>? {
    val room = _lobbyState.value.activeRoom ?: return null
    val myUid = Firebase.auth.currentUser?.uid ?: return null
    val idx = room.memberUids.indexOf(myUid)
    if (idx < 0) return null
    return com.example.network.computeLobbySpawn(idx)
  }

  fun startOnlineRoomGame() {
    val room = _lobbyState.value.activeRoom ?: return
    if (_lobbyState.value.loading) return
    viewModelScope.launch {
      _lobbyState.update { it.copy(loading = true, errorMessage = "") }
      val result = roomRepo.startRoomGame(room.roomCode)
      result.fold(
        onSuccess = {
          _lobbyState.update { it.copy(loading = false, errorMessage = "") }
          if (_uiState.value.screen == AppScreen.LOBBY) {
            enterGameplay(showIntro = true)
          }
        },
        onFailure = { err ->
          _lobbyState.update {
            it.copy(loading = false, errorMessage = err.message ?: "نەتوانرا یارییەکە دەست پێبکرێت.")
          }
        },
      )
    }
  }

  fun leavePrivateRoom() {
    val code = _lobbyState.value.activeRoom?.roomCode
    roomObserveJob?.cancel()
    playersObserveJob?.cancel()
    remotePlayersSnapshot = emptyList()
    remoteRoomSnapshot = null
    if (code != null) {
      viewModelScope.launch { roomRepo.leaveRoom(code) }
    }
    _lobbyState.update { it.copy(activeRoom = null, players = emptyList(), errorMessage = "") }
    _uiState.update { it.copy(activeRoomCode = null, onlinePlayerCount = 1, remoteLabels = emptyList()) }
  }

  suspend fun leavePrivateRoomNow() {
    val code = _lobbyState.value.activeRoom?.roomCode
    roomObserveJob?.cancel()
    playersObserveJob?.cancel()
    remotePlayersSnapshot = emptyList()
    remoteRoomSnapshot = null
    if (code != null) {
      runCatching { roomRepo.leaveRoom(code) }
    }
    _lobbyState.update { it.copy(activeRoom = null, players = emptyList(), errorMessage = "") }
    _uiState.update { it.copy(activeRoomCode = null, onlinePlayerCount = 1, remoteLabels = emptyList()) }
  }

  fun pushLocalPlayerTransform(
    x: Float, y: Float, z: Float, yaw: Float, pitch: Float, flashOn: Boolean, crouching: Boolean,
  ) {
    val code = _uiState.value.activeRoomCode ?: return
    val now = android.os.SystemClock.uptimeMillis()
    if (now - lastTransformPushMs < 140L) return // ~7 Hz smooth network sync without spam
    lastTransformPushMs = now
    val name = _uiState.value.playerDisplayName.ifBlank { "یاریزان" }
    viewModelScope.launch {
      roomRepo.updatePlayerTransform(code, name, x, y, z, yaw, pitch, flashOn, crouching)
    }
  }

  fun pushWorldEvent(
    unlockedDoorId: String? = null,
    openedDrawerId: String? = null,
    collectedKeyId: String? = null,
    breakerOn: Boolean? = null,
    escaped: Boolean = false,
  ) {
    val code = _uiState.value.activeRoomCode ?: return
    viewModelScope.launch {
      roomRepo.syncWorldEvent(code, unlockedDoorId, openedDrawerId, collectedKeyId, breakerOn, escaped)
    }
  }

  fun startNewGame() {
    // Offline solo game
    leavePrivateRoom()
    clearSave()
    enterGameplay(showIntro = true)
  }

  private fun enterGameplay(showIntro: Boolean) {
    audio.enabled = _uiState.value.settings.soundEnabled
    audio.startAmbience()
    pendingResetWorld = true
    _uiState.update { st ->
      GameUiState(
        screen = AppScreen.PLAYING,
        hasSave = false,
        settings = st.settings,
        showStoryIntro = showIntro,
        activeRoomCode = st.activeRoomCode,
        playerDisplayName = st.playerDisplayName,
        onlinePlayerCount = st.onlinePlayerCount,
      )
    }
  }

  fun dismissStoryIntro() {
    _uiState.update { it.copy(showStoryIntro = false) }
  }

  fun continueSavedGame() {
    leavePrivateRoom()
    val snap = readSaveSnapshot() ?: run {
      startNewGame()
      return
    }
    audio.enabled = _uiState.value.settings.soundEnabled
    audio.startAmbience()
    pendingLoadSnapshot = snap
    _uiState.update {
      it.copy(
        screen = AppScreen.PLAYING,
        collectedKeys = snap.keys,
        hasCrowbar = snap.hasCrowbar,
        medkitCount = snap.medkits,
        batteryCount = snap.batteries,
        flashlightBattery = snap.battery,
        health = snap.health,
        sanity = snap.sanity,
        breakerPowerOn = snap.breakerOn,
        elapsedSeconds = snap.elapsedSec,
        scaresWitnessed = snap.scares,
        activeNote = null,
        showSettings = false,
        showStoryIntro = false,
      )
    }
  }

  fun pauseGame() {
    _uiState.update { it.copy(screen = AppScreen.PAUSED, showMinimap = false) }
  }

  fun resumeGame() {
    _uiState.update { it.copy(screen = AppScreen.PLAYING, showSettings = false, activeNote = null) }
  }

  fun returnToMenu() {
    audio.stopAmbience()
    leavePrivateRoom()
    _uiState.update {
      it.copy(
        screen = AppScreen.MENU,
        showSettings = false,
        activeNote = null,
        showMinimap = false,
        showStoryIntro = false,
        hasSave = prefs.getBoolean("has_save", false),
      )
    }
  }

  fun setSettingsOpen(open: Boolean) {
    _uiState.update { it.copy(showSettings = open) }
  }

  fun updateSettings(transform: (GameSettings) -> GameSettings) {
    _uiState.update { st ->
      val next = transform(st.settings)
      saveSettings(next)
      audio.enabled = next.soundEnabled
      st.copy(settings = next)
    }
  }

  fun toggleMinimap() {
    _uiState.update { it.copy(showMinimap = !it.showMinimap) }
  }

  fun dismissNote() {
    _uiState.update { it.copy(activeNote = null) }
  }

  fun openNote(note: NoteEntry) {
    audio.duckMusicBriefly(2200L)
    _uiState.update { st ->
      val list = if (st.collectedNotes.any { it.id == note.id }) st.collectedNotes else st.collectedNotes + note
      st.copy(activeNote = note, collectedNotes = list)
    }
  }

  fun selectSlot(slot: HandSlot) {
    _uiState.update { st ->
      if (slot == HandSlot.NOTE && st.collectedNotes.isNotEmpty() && st.selectedSlot == HandSlot.NOTE) {
        st.copy(activeNote = st.collectedNotes.last())
      } else {
        st.copy(selectedSlot = slot)
      }
    }
  }

  fun useMedkitOrBattery() {
    val st = _uiState.value
    if (st.selectedSlot == HandSlot.MEDKIT && st.medkitCount > 0) {
      pendingUseMedkit = true
    } else if (st.selectedSlot == HandSlot.NOTE && st.collectedNotes.isNotEmpty()) {
      openNote(st.collectedNotes.last())
    }
  }

  fun triggerInteract() {
    pendingInteract = true
  }

  fun triggerJump() {
    pendingJump = true
  }

  fun triggerCrouchToggle() {
    pendingCrouchToggle = true
  }

  fun triggerFlashlightToggle() {
    pendingFlashlightToggle = true
  }

  fun postBanner(msg: String) {
    _uiState.update { it.copy(statusBanner = msg, statusBannerId = System.nanoTime()) }
  }

  fun vibrate(ms: Long, strong: Boolean = false) {
    if (!_uiState.value.settings.hapticsEnabled) return
    val app = getApplication<Application>()
    try {
      val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val mgr = app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        mgr.defaultVibrator
      } else {
        @Suppress("DEPRECATION")
        app.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vib.vibrate(VibrationEffect.createOneShot(ms, if (strong) 240 else 120))
      } else {
        @Suppress("DEPRECATION")
        vib.vibrate(ms)
      }
    } catch (_: Exception) {}
  }

  fun syncFromEngine(
    fps: Int,
    roomName: String,
    flashlightOn: Boolean,
    battery: Float,
    batteryCount: Int,
    stamina: Float,
    health: Float,
    sanity: Float,
    isCrouching: Boolean,
    isSprinting: Boolean,
    isGrounded: Boolean,
    prompt: InteractPrompt,
    keys: Set<KeyId>,
    hasCrowbar: Boolean,
    medkits: Int,
    drawersOpened: Int,
    scares: Int,
    breakerOn: Boolean,
    scareFlash: Float,
    elapsedSec: Int,
    minimap: MinimapSnapshot,
    remoteLabels: List<RemotePlayerLabel>,
    escaped: Boolean,
  ) {
    val now = android.os.SystemClock.uptimeMillis()
    if (!escaped && now - lastHudSyncMs < 55L) return
    lastHudSyncMs = now

    _uiState.update { st ->
      st.copy(
        screen = if (escaped) AppScreen.ESCAPED else st.screen,
        fps = fps,
        currentRoomName = roomName,
        flashlightOn = flashlightOn,
        flashlightBattery = battery,
        batteryCount = batteryCount,
        stamina = stamina,
        health = health,
        sanity = sanity,
        isCrouching = isCrouching,
        isSprinting = isSprinting,
        isGrounded = isGrounded,
        interactPrompt = prompt,
        collectedKeys = keys,
        hasCrowbar = hasCrowbar,
        medkitCount = medkits,
        drawersOpenedCount = drawersOpened,
        scaresWitnessed = scares,
        breakerPowerOn = breakerOn,
        scareFlash = scareFlash,
        elapsedSeconds = elapsedSec,
        minimap = minimap,
        remoteLabels = remoteLabels,
      )
    }
  }

  fun persistCheckpoint(snap: SaveSnapshot) {
    prefs.edit()
      .putBoolean("has_save", true)
      .putFloat("px", snap.px)
      .putFloat("pz", snap.pz)
      .putFloat("yaw", snap.yaw)
      .putStringSet("keys", snap.keys.map { it.name }.toSet())
      .putStringSet("drawers", snap.openedDrawers)
      .putStringSet("doors", snap.unlockedDoors)
      .putStringSet("items", snap.collectedItems)
      .putFloat("battery", snap.battery)
      .putFloat("health", snap.health)
      .putFloat("sanity", snap.sanity)
      .putBoolean("crowbar", snap.hasCrowbar)
      .putInt("medkits", snap.medkits)
      .putInt("batteries", snap.batteries)
      .putBoolean("breaker", snap.breakerOn)
      .putInt("elapsed", snap.elapsedSec)
      .putInt("scares", snap.scares)
      .apply()
    _uiState.update { it.copy(hasSave = true) }
  }

  fun clearSave() {
    prefs.edit().putBoolean("has_save", false).apply()
  }

  private fun readSaveSnapshot(): SaveSnapshot? {
    if (!prefs.getBoolean("has_save", false)) return null
    val keyNames = prefs.getStringSet("keys", emptySet()).orEmpty()
    val keys = keyNames.mapNotNull { runCatching { KeyId.valueOf(it) }.getOrNull() }.toSet()
    return SaveSnapshot(
      px = prefs.getFloat("px", 0f),
      pz = prefs.getFloat("pz", 9.2f),
      yaw = prefs.getFloat("yaw", 0f),
      keys = keys,
      openedDrawers = prefs.getStringSet("drawers", emptySet()).orEmpty().toSet(),
      unlockedDoors = prefs.getStringSet("doors", emptySet()).orEmpty().toSet(),
      collectedItems = prefs.getStringSet("items", emptySet()).orEmpty().toSet(),
      battery = prefs.getFloat("battery", 100f),
      health = prefs.getFloat("health", 100f),
      sanity = prefs.getFloat("sanity", 100f),
      hasCrowbar = prefs.getBoolean("crowbar", false),
      medkits = prefs.getInt("medkits", 1),
      batteries = prefs.getInt("batteries", 2),
      breakerOn = prefs.getBoolean("breaker", false),
      elapsedSec = prefs.getInt("elapsed", 0),
      scares = prefs.getInt("scares", 0),
    )
  }

  private fun loadSettings(): GameSettings = GameSettings(
    hdrQuality = prefs.getFloat("s_hdr", 1.0f),
    targetFps = prefs.getInt("s_fps", 90),
    brightness = prefs.getFloat("s_bright", 1.15f),
    lookSensitivity = prefs.getFloat("s_sens", 1.0f),
    soundEnabled = prefs.getBoolean("s_sound", true),
    hapticsEnabled = prefs.getBoolean("s_haptics", true),
    showFps = prefs.getBoolean("s_show_fps", true),
  )

  private fun saveSettings(s: GameSettings) {
    prefs.edit()
      .putFloat("s_hdr", s.hdrQuality)
      .putInt("s_fps", s.targetFps)
      .putFloat("s_bright", s.brightness)
      .putFloat("s_sens", s.lookSensitivity)
      .putBoolean("s_sound", s.soundEnabled)
      .putBoolean("s_haptics", s.hapticsEnabled)
      .putBoolean("s_show_fps", s.showFps)
      .apply()
  }

  override fun onCleared() {
    roomObserveJob?.cancel()
    playersObserveJob?.cancel()
    audio.stopAmbience()
    super.onCleared()
  }
}
