package com.example

import android.app.Application
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.engine.HospitalGLSurfaceView
import com.example.game.AppScreen
import com.example.game.GameViewModel
import com.example.network.AuthResult
import com.example.network.GoogleAuthHelper
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.EscapeScreen
import com.example.ui.screens.GameHud
import com.example.ui.screens.MainMenuScreen
import com.example.ui.screens.NoteOverlay
import com.example.ui.screens.PauseOverlay
import com.example.ui.screens.PrivateRoomLobbyScreen
import com.example.ui.screens.SettingsDialog
import com.example.ui.screens.StoryIntroOverlay
import com.example.ui.theme.Ward404Theme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    hideSystemBars()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      val lp = window.attributes
      lp.preferredRefreshRate = 90f
      window.attributes = lp
    }

    setContent {
      Ward404Theme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          Ward404AuthGate(onApplyRefreshRate = ::applyRefreshRate)
        }
      }
    }
  }

  private fun applyRefreshRate(targetFps: Int) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      val lp = window.attributes
      lp.preferredRefreshRate = targetFps.toFloat()
      window.attributes = lp
    }
  }

  override fun onResume() {
    super.onResume()
    hideSystemBars()
  }

  private fun hideSystemBars() {
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    controller.hide(WindowInsetsCompat.Type.systemBars())
  }
}

@Composable
private fun Ward404AuthGate(
  onApplyRefreshRate: (Int) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var currentUid by remember { mutableStateOf(Firebase.auth.currentUser?.uid) }
  var authLoading by remember { mutableStateOf(currentUid == null) }
  var authError by remember { mutableStateOf("") }

  LaunchedEffect(Unit) {
    if (currentUid == null) {
      when (val res = GoogleAuthHelper.attemptAutoSignIn(context)) {
        is AuthResult.Success -> currentUid = res.user.uid
        else -> {}
      }
      authLoading = false
    }
  }

  if (currentUid == null) {
    AuthScreen(
      isLoading = authLoading,
      errorMessage = authError,
      onSignInClick = {
        scope.launch {
          authLoading = true
          authError = ""
          when (val res = GoogleAuthHelper.signInWithGoogle(context)) {
            is AuthResult.Success -> currentUid = res.user.uid
            AuthResult.Cancelled -> authError = ""
            AuthResult.NoCredential -> authError = "هیچ هەژمارێکی گووگڵ نەدۆزرایەوە."
            is AuthResult.Error -> authError = res.messageKurdish
          }
          authLoading = false
        }
      },
    )
  } else {
    val uid = currentUid!!
    val app = context.applicationContext as Application
    key(uid) {
      val vm: GameViewModel = viewModel(
        key = uid,
        factory = ViewModelProvider.AndroidViewModelFactory.getInstance(app),
      )
      Ward404Root(
        vm = vm,
        onApplyRefreshRate = onApplyRefreshRate,
        onSignOut = {
          scope.launch {
            vm.leavePrivateRoomNow()
            vm.audio.stopAmbience()
            GoogleAuthHelper.signOut(context)
            currentUid = null
          }
        },
      )
    }
  }
}

@Composable
private fun Ward404Root(
  vm: GameViewModel,
  onApplyRefreshRate: (Int) -> Unit,
  onSignOut: () -> Unit,
) {
  val ui by vm.uiState.collectAsStateWithLifecycle()
  val lobby by vm.lobbyState.collectAsStateWithLifecycle()
  val context = LocalContext.current

  val glView = remember { HospitalGLSurfaceView(context, vm) }
  LaunchedEffect(ui.settings.targetFps) {
    onApplyRefreshRate(ui.settings.targetFps)
    glView.applyTargetFrameRate(ui.settings.targetFps)
  }
  val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner, glView) {
    val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
      when (event) {
        androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
          glView.onResume()
          vm.audio.resumeAmbience()
        }
        androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> {
          glView.onPause()
          vm.audio.pauseAmbience()
        }
        else -> {}
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  // Handle system back button cleanly during gameplay/lobby/overlays
  BackHandler(
    enabled = ui.showSettings || ui.activeNote != null || ui.showStoryIntro ||
      ui.screen == AppScreen.LOBBY || ui.screen == AppScreen.PLAYING || ui.screen == AppScreen.PAUSED,
  ) {
    when {
      ui.showSettings -> vm.setSettingsOpen(false)
      ui.activeNote != null -> vm.dismissNote()
      ui.showStoryIntro -> vm.dismissStoryIntro()
      ui.screen == AppScreen.LOBBY -> {
        vm.leavePrivateRoom()
        vm.returnToMenu()
      }
      ui.screen == AppScreen.PLAYING -> vm.pauseGame()
      ui.screen == AppScreen.PAUSED -> vm.resumeGame()
    }
  }

  Box(modifier = Modifier.fillMaxSize()) {
    // Live OpenGL ES 3.0 3D Hospital Engine fills entire screen continuously!
    AndroidView(
      factory = { glView },
      modifier = Modifier.fillMaxSize(),
    )

    when (ui.screen) {
      AppScreen.MENU -> {
        MainMenuScreen(
          hasSave = ui.hasSave,
          onStartNew = vm::startNewGame,
          onContinue = vm::continueSavedGame,
          onOpenLobby = vm::openPrivateLobby,
          onOpenSettings = { vm.setSettingsOpen(true) },
          onSignOut = onSignOut,
        )
      }
      AppScreen.LOBBY -> {
        PrivateRoomLobbyScreen(
          lobby = lobby,
          onDisplayNameChange = vm::updateDisplayName,
          onJoinCodeChange = vm::updateJoinCode,
          onCreateRoom = vm::createPrivateRoom,
          onJoinRoom = vm::joinPrivateRoom,
          onStartRoomGame = vm::startOnlineRoomGame,
          onLeaveRoom = vm::leavePrivateRoom,
          onBackToMenu = vm::returnToMenu,
        )
      }
      AppScreen.PLAYING -> {
        GameHud(
          ui = ui,
          onMoveInput = { x, y ->
            vm.moveInputX = x
            vm.moveInputY = y
          },
          onSprintHold = { vm.sprintHeld = it },
          onCrouchToggle = vm::triggerCrouchToggle,
          onJump = vm::triggerJump,
          onFlashlightToggle = vm::triggerFlashlightToggle,
          onInteract = vm::triggerInteract,
          onSelectSlot = vm::selectSlot,
          onUseActiveItem = vm::useMedkitOrBattery,
          onPause = vm::pauseGame,
          onToggleMinimap = vm::toggleMinimap,
        )
      }
      AppScreen.PAUSED -> {
        PauseOverlay(
          onResume = vm::resumeGame,
          onSettings = { vm.setSettingsOpen(true) },
          onRestart = vm::startNewGame,
          onMainMenu = vm::returnToMenu,
        )
      }
      AppScreen.ESCAPED -> {
        EscapeScreen(
          ui = ui,
          onRestart = vm::startNewGame,
          onMainMenu = vm::returnToMenu,
        )
      }
    }

    if (ui.showStoryIntro && ui.screen == AppScreen.PLAYING) {
      StoryIntroOverlay(onDismiss = vm::dismissStoryIntro)
    }

    ui.activeNote?.let { note ->
      NoteOverlay(note = note, onClose = vm::dismissNote)
    }

    if (ui.showSettings) {
      SettingsDialog(
        settings = ui.settings,
        onUpdate = vm::updateSettings,
        onDismiss = { vm.setSettingsOpen(false) },
      )
    }
  }
}
