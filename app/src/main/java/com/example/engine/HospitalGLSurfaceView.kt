package com.example.engine

import android.content.Context
import android.opengl.GLSurfaceView
import android.os.Build
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import com.example.game.GameViewModel

/**
 * High-refresh OpenGL ES 3.0 GLSurfaceView targeting 90fps/120fps smooth playback
 * with dedicated right-half drag-to-look touch handling.
 */
class HospitalGLSurfaceView(
  context: Context,
  private val vm: GameViewModel,
) : GLSurfaceView(context) {

  val renderer: HospitalRenderer
  private var lookPointerId = -1
  private var lastLookX = 0f
  private var lastLookY = 0f

  init {
    setEGLContextClientVersion(3)
    setEGLConfigChooser(8, 8, 8, 8, 24, 0)
    preserveEGLContextOnPause = true
    renderer = HospitalRenderer(vm)
    setRenderer(renderer)
    renderMode = RENDERMODE_CONTINUOUSLY
  }

  fun applyTargetFrameRate(fps: Int) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      runCatching {
        holder.surface?.setFrameRate(fps.toFloat(), Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE)
      }
    }
  }

  override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
    super.surfaceChanged(holder, format, width, height)
    applyTargetFrameRate(vm.uiState.value.settings.targetFps)
  }

  override fun onTouchEvent(event: MotionEvent): Boolean {
    val ui = vm.uiState.value
    if (ui.screen != com.example.game.AppScreen.PLAYING || ui.activeNote != null || ui.showSettings || ui.showStoryIntro) {
      lookPointerId = -1
      return false
    }
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
        val idx = event.actionIndex
        val x = event.getX(idx)
        // Right 62% of screen serves as silky smooth camera drag area
        if (x > width * 0.34f && lookPointerId == -1) {
          lookPointerId = event.getPointerId(idx)
          lastLookX = x
          lastLookY = event.getY(idx)
          return true
        }
      }
      MotionEvent.ACTION_MOVE -> {
        if (lookPointerId != -1) {
          val idx = event.findPointerIndex(lookPointerId)
          if (idx >= 0) {
            val x = event.getX(idx)
            val y = event.getY(idx)
            val dx = x - lastLookX
            val dy = y - lastLookY
            lastLookX = x
            lastLookY = y
            vm.pendingLookYaw += dx * 0.16f
            vm.pendingLookPitch -= dy * 0.13f
            return true
          }
        }
      }
      MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
        val idx = event.actionIndex
        if (event.getPointerId(idx) == lookPointerId) {
          lookPointerId = -1
        }
      }
    }
    return super.onTouchEvent(event)
  }
}
