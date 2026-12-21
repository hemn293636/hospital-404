package com.example.engine

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.game.AppScreen
import com.example.game.GameViewModel
import com.example.game.HandAction
import com.example.game.HandAnimator
import com.example.game.HandPose
import com.example.game.HandSlot
import com.example.game.HospitalWorld
import com.example.game.InteractActionType
import com.example.game.InteractPrompt
import com.example.game.InteractTarget
import com.example.game.ItemType
import com.example.game.KeyId
import com.example.game.MinimapRoom
import com.example.game.MinimapSnapshot
import com.example.game.PlayerController
import com.example.game.RemotePlayerLabel
import com.example.game.RemotePlayerMarker
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * High-performance OpenGL ES 3.0 Survival Horror Hospital Renderer (HDR + 90fps target):
 * - ACES Filmic tone mapping + wet floor specular + dynamic flashlight dual cone
 * - Flickering hospital fluorescent lights + electrical breaker boost
 * - Hollow animated sliding drawers carrying real collectible items/keys inside
 * - Hinged swinging doors with lock/unlock progression
 * - Eerie translucent 3D apparition spirits that appear & vanish with audio/haptic surge
 * - Articulated 3D Left & Right First-Person Arms/Hands with fingers, sleeves, and props
 * - Drifting volumetric dust particles + HDR post-processing vignette/grain/scare pass
 */
class HospitalRenderer(
  private val vm: GameViewModel,
) : GLSurfaceView.Renderer {

  private val world = HospitalWorld()
  private val player = PlayerController(world)
  private val handAnimator = HandAnimator()

  // GPU resources
  private var worldProg = 0
  private var postProg = 0
  private var textures: Map<TexId, Int> = emptyMap()
  private val pendingTextures = java.util.concurrent.ConcurrentLinkedQueue<Pair<TexId, android.graphics.Bitmap>>()
  private lateinit var boxMesh: GpuMesh
  private lateinit var cylMesh: GpuMesh
  private lateinit var cylZMesh: GpuMesh
  private lateinit var ghostMesh: GpuMesh
  private val humanRenderer = HumanCharacterRenderer()
  private val drawerMeshes = HashMap<String, GpuMesh>()
  private val projVec = FloatArray(4)
  private val clipVec = FloatArray(4)

  // Uniform locations (cached for zero-overhead 90fps rendering)
  private var uMvp = 0; private var uModel = 0; private var uTex = 0
  private var uColorTint = 0; private var uRoughness = 0; private var uEmissive = 0
  private var uAlpha = 0; private var uIsGhost = 0; private var uTime = 0
  private var uCamPos = 0; private var uFlashPos = 0; private var uFlashDir = 0
  private var uFlashIntensity = 0
  private var uPointCount = 0; private var uPointPos = 0; private var uPointColor = 0
  private var uPointIntensity = 0
  private var uExposure = 0; private var uHdrContrast = 0; private var uScareAmount = 0
  private var uHighlight = 0; private var uFogColor = 0; private var uFogDensity = 0

  private var postTime = 0; private var postScare = 0; private var postSanity = 0; private var postFlash = 0
  private var emptyVao = 0

  // Matrices (reused every frame for zero GC pauses!)
  private val projMat = FloatArray(16)
  private val viewMat = FloatArray(16)
  private val modelMat = FloatArray(16)
  private val mvpMat = FloatArray(16)
  private val tempMat = FloatArray(16)
  private val handProjMat = FloatArray(16)
  private val armBaseMat = FloatArray(16)
  private val lookDir = FloatArray(3)
  private val ptPosArr = FloatArray(12)
  private val ptColArr = FloatArray(12)
  private val ptIntArr = FloatArray(4)

  // Texture bind cache for zero-overhead 90/120fps drawing
  private var lastBoundTexId = -1
  private var nextMonsterBreathTime = 14f

  // Floating atmospheric dust particles
  private val dustCount = 30
  private val dustPos = FloatArray(dustCount * 3)
  private val dustPhase = FloatArray(dustCount)

  // Game runtime state
  private var collectedKeys = mutableSetOf<KeyId>()
  private var hasCrowbar = false
  private var medkitCount = 1
  private var batteryCount = 2
  private var flashlightOn = true
  private var flashlightBattery = 100f
  private var health = 100f
  private var sanity = 100f
  private var scaresWitnessed = 0
  private var scareFlash = 0f
  private var elapsedSecFloat = 0f
  private var escaped = false

  private var aspect = 16f / 9f
  private var totalTime = 0f
  private var lastFrameNs = 0L
  private var fpsAccum = 0f
  private var fpsFrames = 0
  private var currentFps = 90
  private var saveTimer = 0f

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    GLES30.glClearColor(0.015f, 0.022f, 0.026f, 1f)
    GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    GLES30.glEnable(GLES30.GL_CULL_FACE)
    GLES30.glCullFace(GLES30.GL_BACK)
    GLES30.glEnable(GLES30.GL_BLEND)
    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

    worldProg = Shaders.compileProgram(Shaders.WORLD_VERTEX, Shaders.WORLD_FRAGMENT)
    postProg = Shaders.compileProgram(Shaders.POST_VERTEX, Shaders.POST_FRAGMENT)
    cacheUniforms()

    val vaoArr = IntArray(1)
    GLES30.glGenVertexArrays(1, vaoArr, 0)
    emptyVao = vaoArr[0]

    // Instant 1x1 placeholders keep Frame 1 under 30ms (zero SurfaceSyncGroup timeout!)
    // Full 512x512 bloody horror textures stream seamlessly from background thread right after!
    while (pendingTextures.isNotEmpty()) {
      pendingTextures.poll()?.second?.takeIf { !it.isRecycled }?.recycle()
    }
    textures = ProceduralTextures.createPlaceholders()
    ProceduralTextures.startAsyncGeneration(pendingTextures)

    boxMesh = MeshBuilder.unitBox()
    cylMesh = MeshBuilder.unitCylinder(alongZ = false, segments = 14)
    cylZMesh = MeshBuilder.unitCylinder(alongZ = true, segments = 16)
    ghostMesh = MeshBuilder.apparitionFigure()
    humanRenderer.initMeshes()
    drawerMeshes.clear()
    val sizeCache = HashMap<String, GpuMesh>()
    for (dr in world.drawers) {
      val key = "${(dr.width * 100).toInt()}x${(dr.height * 100).toInt()}x${(dr.depth * 100).toInt()}"
      drawerMeshes[dr.id] = sizeCache.getOrPut(key) { MeshBuilder.hollowDrawer(dr.width, dr.height, dr.depth) }
    }

    // Seed dust motes around lobby & corridor
    val rng = Random(404)
    for (i in 0 until dustCount) {
      dustPos[i * 3] = (rng.nextFloat() - 0.5f) * 20f
      dustPos[i * 3 + 1] = 0.4f + rng.nextFloat() * 2.5f
      dustPos[i * 3 + 2] = -22f + rng.nextFloat() * 32f
      dustPhase[i] = rng.nextFloat() * 6.28f
    }
    lastFrameNs = System.nanoTime()
  }

  private fun cacheUniforms() {
    uMvp = GLES30.glGetUniformLocation(worldProg, "uMvp")
    uModel = GLES30.glGetUniformLocation(worldProg, "uModel")
    uTex = GLES30.glGetUniformLocation(worldProg, "uTex")
    uColorTint = GLES30.glGetUniformLocation(worldProg, "uColorTint")
    uRoughness = GLES30.glGetUniformLocation(worldProg, "uRoughness")
    uEmissive = GLES30.glGetUniformLocation(worldProg, "uEmissive")
    uAlpha = GLES30.glGetUniformLocation(worldProg, "uAlpha")
    uIsGhost = GLES30.glGetUniformLocation(worldProg, "uIsGhost")
    uTime = GLES30.glGetUniformLocation(worldProg, "uTime")
    uCamPos = GLES30.glGetUniformLocation(worldProg, "uCamPos")
    uFlashPos = GLES30.glGetUniformLocation(worldProg, "uFlashPos")
    uFlashDir = GLES30.glGetUniformLocation(worldProg, "uFlashDir")
    uFlashIntensity = GLES30.glGetUniformLocation(worldProg, "uFlashIntensity")
    uPointCount = GLES30.glGetUniformLocation(worldProg, "uPointCount")
    uPointPos = GLES30.glGetUniformLocation(worldProg, "uPointPos")
    uPointColor = GLES30.glGetUniformLocation(worldProg, "uPointColor")
    uPointIntensity = GLES30.glGetUniformLocation(worldProg, "uPointIntensity")
    uExposure = GLES30.glGetUniformLocation(worldProg, "uExposure")
    uHdrContrast = GLES30.glGetUniformLocation(worldProg, "uHdrContrast")
    uScareAmount = GLES30.glGetUniformLocation(worldProg, "uScareAmount")
    uHighlight = GLES30.glGetUniformLocation(worldProg, "uHighlight")
    uFogColor = GLES30.glGetUniformLocation(worldProg, "uFogColor")
    uFogDensity = GLES30.glGetUniformLocation(worldProg, "uFogDensity")

    postTime = GLES30.glGetUniformLocation(postProg, "uTime")
    postScare = GLES30.glGetUniformLocation(postProg, "uScare")
    postSanity = GLES30.glGetUniformLocation(postProg, "uSanityLoss")
    postFlash = GLES30.glGetUniformLocation(postProg, "uFlashOn")
  }

  override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
    GLES30.glViewport(0, 0, width, height)
    aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
    Matrix.perspectiveM(handProjMat, 0, 56f, aspect, 0.05f, 4.0f)
  }

  override fun onDrawFrame(gl: GL10?) {
    val now = System.nanoTime()
    val dt = ((now - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
    lastFrameNs = now
    totalTime += dt

    // Live FPS tracker
    fpsAccum += dt
    fpsFrames++
    if (fpsAccum >= 0.5f) {
      currentFps = (fpsFrames / fpsAccum).toInt().coerceIn(1, 144)
      fpsAccum = 0f
      fpsFrames = 0
    }

    // Stream up to 2 completed high-detail procedural textures per frame with zero hitching!
    var uploaded = 0
    while (uploaded < 2) {
      val next = pendingTextures.poll() ?: break
      val texId = textures[next.first]
      if (texId != null) {
        ProceduralTextures.uploadIntoExisting(texId, next.second, next.first)
        lastBoundTexId = -1
      } else if (!next.second.isRecycled) {
        next.second.recycle()
      }
      uploaded++
    }

    handlePendingCommands()

    val ui = vm.uiState.value
    val isPlaying = ui.screen == AppScreen.PLAYING && ui.activeNote == null && !ui.showSettings && !ui.showStoryIntro

    val target = if (isPlaying) {
      stepGameplay(dt, ui)
    } else {
      // Gentle atmospheric menu camera sway down dark corridor!
      player.yawDeg = sin(totalTime * 0.16f) * 14f
      player.pitchDeg = -2f + sin(totalTime * 0.25f) * 1.5f
      InteractTarget.None
    }

    // --- 3D WORLD PASS ---
    GLES30.glClearColor(0.002f, 0.0025f, 0.003f, 1f)
    GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
    GLES30.glUseProgram(worldProg)
    Matrix.perspectiveM(projMat, 0, player.currentFov, aspect, 0.08f, 48f)
    val (ex, ey, ez) = player.eyePosition()
    GLMath.setViewMatrix(viewMat, ex, ey, ez, player.yawDeg, player.pitchDeg, player.rollDeg)
    GLMath.setLookDirection(lookDir, player.yawDeg, player.pitchDeg)

    uploadSceneLighting(ex, ey, ez, ui)

    lastBoundTexId = -1
    // Draw all static hospital architecture & furniture (tight pitch-dark distance culling for zero lag!)
    for (box in world.boxes) {
      val dx = box.x - ex; val dz = box.z - ez
      if (dx * dx + dz * dz > 280f && box.sx < 6f && box.sz < 6f) continue
      Matrix.setIdentityM(modelMat, 0)
      Matrix.translateM(modelMat, 0, box.x, box.y, box.z)
      Matrix.scaleM(modelMat, 0, box.sx, box.sy, box.sz)
      val em = when (box.tex) {
        TexId.SIGN_EXIT -> 0.85f
        TexId.PLAQUE_LARA, TexId.PLAQUE_WARD, TexId.PLAQUE_OR, TexId.PLAQUE_MORGUE -> 0.34f
        else -> 0f
      }
      drawMesh(boxMesh, box.tex, box.tintR, box.tintG, box.tintB, box.roughness, em, 1f, 0f)
    }

    // Dynamic breaker status lamp (bright red when off, bright green when emergency power is ON)
    Matrix.setIdentityM(modelMat, 0)
    Matrix.translateM(modelMat, 0, 9.33f, 1.44f, 2.7f)
    Matrix.scaleM(modelMat, 0, 0.06f, 0.14f, 0.10f)
    if (world.breaker.isOn) {
      drawMesh(boxMesh, TexId.PAPER_NOTE, 0.18f, 1.0f, 0.36f, 0.15f, 2.8f, 1f, 0f)
    } else {
      drawMesh(boxMesh, TexId.PAPER_NOTE, 1.0f, 0.14f, 0.12f, 0.15f, 2.2f, 1f, 0f)
    }

    // Draw Breaker switch highlight when targeted
    if (target is InteractTarget.Breaker) {
      Matrix.setIdentityM(modelMat, 0)
      Matrix.translateM(modelMat, 0, world.breaker.x, world.breaker.y, world.breaker.z)
      Matrix.scaleM(modelMat, 0, 0.34f, 0.88f, 0.66f)
      drawMesh(boxMesh, TexId.METAL_RUST, 1f, 0.9f, 0.6f, 0.4f, 0.25f, 0.4f, 1f)
    }

    // Draw all 26 animated hollow sliding drawers!
    for (dr in world.drawers) {
      val (cx, cy, cz) = dr.currentCenter()
      val isHit = target is InteractTarget.Drawer && target.drawer.id == dr.id
      Matrix.setIdentityM(modelMat, 0)
      Matrix.translateM(modelMat, 0, cx, cy, cz)
      Matrix.rotateM(modelMat, 0, dr.yawDeg(), 0f, 1f, 0f)
      val mesh = drawerMeshes[dr.id] ?: continue
      val tex = if (dr.isMetal) TexId.METAL_MORGUE else TexId.WOOD_DARK
      val tintR = if (dr.jammedRemaining) 1.0f else 0.94f
      val tintG = if (dr.jammedRemaining) 0.72f else 0.94f
      val tintB = if (dr.jammedRemaining) 0.62f else 0.94f
      drawMesh(mesh, tex, tintR, tintG, tintB, if (dr.isMetal) 0.35f else 0.72f, 0f, 1f, if (isHit) 1f else 0f)
    }

    // Draw all hinged swinging doors!
    for (door in world.doors) {
      val isHit = target is InteractTarget.Door && target.door.id == door.id
      Matrix.setIdentityM(modelMat, 0)
      Matrix.translateM(modelMat, 0, door.hingeX, door.height * 0.5f, door.hingeZ)
      Matrix.rotateM(modelMat, 0, door.currentTotalYaw(), 0f, 1f, 0f)
      Matrix.translateM(modelMat, 0, door.width * 0.5f, 0f, 0f)
      Matrix.scaleM(modelMat, 0, door.width, door.height, door.thickness)
      val tex = if (door.isExitDoor) TexId.METAL_RUST else TexId.WOOD_DOOR
      val em = if (door.isExitDoor && door.isUnlocked) 0.25f else 0f
      drawMesh(boxMesh, tex, 1f, 1f, 1f, 0.55f, em, 1f, if (isHit) 1f else 0f)
      // Brass doorknob handle
      Matrix.setIdentityM(modelMat, 0)
      Matrix.translateM(modelMat, 0, door.hingeX, 1.02f, door.hingeZ)
      Matrix.rotateM(modelMat, 0, door.currentTotalYaw(), 0f, 1f, 0f)
      Matrix.translateM(modelMat, 0, door.width - 0.14f, 0f, 0f)
      Matrix.scaleM(modelMat, 0, 0.08f, 0.08f, 0.22f)
      drawMesh(boxMesh, TexId.BRASS, 1f, 0.9f, 0.5f, 0.25f, if (door.isUnlocked) 0.2f else 0f, 1f, if (isHit) 1f else 0f)
    }

    // Draw visible collectible items (keys, batteries, medkits, crowbar, notes)
    for (item in world.items) {
      if (!item.isVisible(world.drawersById)) continue
      val (ix, iy, iz) = item.worldPosition(world.drawersById)
      val isHit = target is InteractTarget.Item && target.item.id == item.id
      val bob = sin(totalTime * 3.5f + ix * 4f) * 0.015f
      Matrix.setIdentityM(modelMat, 0)
      Matrix.translateM(modelMat, 0, ix, iy + bob, iz)
      Matrix.rotateM(modelMat, 0, (totalTime * 32f) % 360f, 0f, 1f, 0f)
      when (item.type) {
        ItemType.KEY -> {
          Matrix.scaleM(modelMat, 0, 0.16f, 0.03f, 0.06f)
          drawMesh(boxMesh, TexId.BRASS, 1.0f, 0.86f, 0.42f, 0.2f, 0.85f, 1f, if (isHit) 1.2f else 0.35f)
        }
        ItemType.BATTERY -> {
          Matrix.scaleM(modelMat, 0, 0.07f, 0.12f, 0.07f)
          drawMesh(cylMesh, TexId.BRASS, 0.95f, 0.72f, 0.25f, 0.3f, 0.45f, 1f, if (isHit) 1f else 0.15f)
        }
        ItemType.MEDKIT -> {
          Matrix.scaleM(modelMat, 0, 0.18f, 0.12f, 0.14f)
          drawMesh(boxMesh, TexId.WALL_TILE_OR, 1.0f, 0.45f, 0.45f, 0.5f, 0.45f, 1f, if (isHit) 1f else 0.15f)
        }
        ItemType.CROWBAR -> {
          Matrix.rotateM(modelMat, 0, 90f, 0f, 0f, 1f)
          Matrix.scaleM(modelMat, 0, 0.045f, 0.52f, 0.045f)
          drawMesh(boxMesh, TexId.METAL_RUST, 0.85f, 0.32f, 0.28f, 0.3f, 0.35f, 1f, if (isHit) 1f else 0.2f)
        }
        ItemType.NOTE -> {
          Matrix.scaleM(modelMat, 0, 0.24f, 0.015f, 0.30f)
          drawMesh(boxMesh, TexId.PAPER_NOTE, 1f, 0.96f, 0.88f, 0.9f, 0.38f, 1f, if (isHit) 1f else 0.2f)
        }
      }
    }

    // Draw drifting volumetric dust motes in flashlight beam
    for (i in 0 until dustCount) {
      val px = dustPos[i * 3] + sin(totalTime * 0.4f + dustPhase[i]) * 0.35f
      val py = dustPos[i * 3 + 1] + cos(totalTime * 0.28f + dustPhase[i]) * 0.18f
      val pz = dustPos[i * 3 + 2]
      val dSq = (px - ex) * (px - ex) + (pz - ez) * (pz - ez)
      if (dSq > 120f) continue
      Matrix.setIdentityM(modelMat, 0)
      Matrix.translateM(modelMat, 0, px, py, pz)
      Matrix.scaleM(modelMat, 0, 0.025f, 0.025f, 0.025f)
      drawMesh(boxMesh, TexId.PAPER_NOTE, 0.95f, 0.92f, 0.82f, 1f, 0.45f, 0.34f, 0f)
    }

    // Draw TERRIFYING 3D Monster Apparitions with glowing crimson eyes, bloody jaw & lunging twitch!
    for (ap in world.apparitions) {
      if (!ap.isActive) continue
      val p = (ap.activeTimer / ap.durationSec).coerceIn(0f, 1f)
      val fade = when {
        p < 0.08f -> p / 0.08f
        p > 0.78f -> (1f - p) / 0.22f
        else -> 1f
      }
      val drift = if (ap.driftsToward) p * 3.2f else p * 0.8f
      val yawRad = Math.toRadians(ap.faceYawDeg.toDouble())
      val gx = ap.spawnX + sin(yawRad).toFloat() * drift
      val gz = ap.spawnZ + cos(yawRad).toFloat() * drift
      val twitchX = sin(totalTime * 46f) * 0.06f
      val twitchY = kotlin.math.abs(sin(totalTime * 29f)) * 0.05f
      val headTwist = sin(totalTime * 38f) * 18f

      // Dark blood-stained gaunt monster spectral body
      GLES30.glUniform1i(uIsGhost, 1)
      Matrix.setIdentityM(modelMat, 0)
      Matrix.translateM(modelMat, 0, gx + twitchX, twitchY, gz)
      Matrix.rotateM(modelMat, 0, ap.faceYawDeg + sin(totalTime * 19f) * 10f, 0f, 1f, 0f)
      drawMesh(ghostMesh, TexId.BLOOD_WALL, 0.78f, 0.14f, 0.12f, 0.4f, 1.45f, fade * 0.94f, 0.6f)

      // Disable uIsGhost so glowing crimson eyes & screaming dark mouth honor uColorTint + uEmissive!
      GLES30.glUniform1i(uIsGhost, 0)
      // Glowing piercing crimson eyes that burn in the darkness!
      for (eyeSide in listOf(-0.055f, 0.055f)) {
        Matrix.setIdentityM(modelMat, 0)
        Matrix.translateM(modelMat, 0, gx + twitchX, 1.97f + twitchY, gz)
        Matrix.rotateM(modelMat, 0, ap.faceYawDeg + headTwist * 0.3f, 0f, 1f, 0f)
        Matrix.translateM(modelMat, 0, eyeSide, 0f, 0.29f)
        Matrix.scaleM(modelMat, 0, 0.052f, 0.030f, 0.03f)
        drawMesh(boxMesh, TexId.PAPER_NOTE, 1.0f, 0.05f, 0.04f, 0.1f, 6.2f, fade, 1f)
      }

      // Screaming jagged pitch-crimson mouth gap
      Matrix.setIdentityM(modelMat, 0)
      Matrix.translateM(modelMat, 0, gx + twitchX, 1.85f + twitchY, gz)
      Matrix.rotateM(modelMat, 0, ap.faceYawDeg, 0f, 1f, 0f)
      Matrix.translateM(modelMat, 0, 0f, 0f, 0.29f)
      Matrix.scaleM(modelMat, 0, 0.12f, 0.085f, 0.03f)
      drawMesh(boxMesh, TexId.PAPER_NOTE, 0.62f, 0.02f, 0.02f, 0.2f, 2.2f, fade * 0.98f, 0.4f)
    }
    GLES30.glUniform1i(uIsGhost, 0)

    // --- DRAW REALISTIC ARTICULATED ONLINE MULTIPLAYER TEAMMATES (up to 15) ---
    val remotePlayers = vm.remotePlayersSnapshot
    humanRenderer.pruneStalePlayers(remotePlayers)
    val remoteMarkers = ArrayList<RemotePlayerMarker>(remotePlayers.size)
    val remoteLabels = ArrayList<RemotePlayerLabel>(remotePlayers.size)
    for (rp in remotePlayers) {
      val rx = rp.x.toFloat()
      val rz = rp.z.toFloat()
      val dist = sqrt((rx - ex) * (rx - ex) + (rz - ez) * (rz - ez))
      remoteMarkers.add(RemotePlayerMarker(rp.userId, rp.displayName, rx, rz, rp.flashOn))
      if (dist > 34f) continue

      val headTopY = humanRenderer.drawTeammate(
        rp = rp,
        dt = dt,
        totalTime = totalTime,
        camX = ex,
        camZ = ez,
        cylZMesh = cylZMesh,
        boxMesh = boxMesh,
      ) { mat, mesh, tex, r, g, b, rough, emissive, alpha ->
        System.arraycopy(mat, 0, modelMat, 0, 16)
        drawMesh(mesh, tex, r, g, b, rough, emissive, alpha, 0f)
      }

      // Project teammate head top to normalized screen space for floating Kurdish nameplate!
      projVec[0] = rx; projVec[1] = rp.y.toFloat() + headTopY + 0.14f; projVec[2] = rz; projVec[3] = 1f
      Matrix.multiplyMV(tempMat, 0, viewMat, 0, projVec, 0)
      Matrix.multiplyMV(clipVec, 0, projMat, 0, tempMat, 0)
      if (clipVec[3] > 0.2f) {
        val ndcX = clipVec[0] / clipVec[3]
        val ndcY = clipVec[1] / clipVec[3]
        if (ndcX in -0.95f..0.95f && ndcY in -0.92f..0.92f && dist < 24f) {
          remoteLabels.add(
            RemotePlayerLabel(
              userId = rp.userId,
              displayName = rp.displayName,
              normX = (ndcX + 1f) * 0.5f,
              normY = (1f - ndcY) * 0.5f,
              distanceMeters = dist,
            ),
          )
        }
      }
    }

    // --- VIEW-SPACE ARTICULATED 3D FIRST-PERSON HANDS & EQUIPMENT ---
    if (ui.screen == AppScreen.PLAYING || ui.screen == AppScreen.PAUSED) {
      drawFirstPersonHands(ui.selectedSlot)
    }

    // --- HDR POST-PROCESSING PASS (Vignette, Film Grain, Scare Red Pulse, Flashlight Bloom) ---
    GLES30.glDisable(GLES30.GL_DEPTH_TEST)
    GLES30.glUseProgram(postProg)
    GLES30.glUniform1f(postTime, totalTime)
    GLES30.glUniform1f(postScare, scareFlash)
    GLES30.glUniform1f(postSanity, (1f - sanity / 100f).coerceIn(0f, 1f))
    GLES30.glUniform1f(postFlash, if (flashlightOn && flashlightBattery > 1f) 1f else 0f)
    GLES30.glBindVertexArray(emptyVao)
    GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
    GLES30.glEnable(GLES30.GL_DEPTH_TEST)

    // Push throttled snapshot to Compose HUD
    val prompt = buildPrompt(target)
    val roomName = world.roomNameAt(player.posX, player.posZ)
    val minimap = MinimapSnapshot(
      playerX = player.posX,
      playerZ = player.posZ,
      playerYaw = player.yawDeg,
      rooms = world.rooms.map { MinimapRoom(it.name, it.minX, it.maxX, it.minZ, it.maxZ, it.explored) },
      exitX = world.exitX,
      exitZ = world.exitZ,
      remotePlayers = remoteMarkers,
    )
    vm.syncFromEngine(
      fps = currentFps,
      roomName = roomName,
      flashlightOn = flashlightOn,
      battery = flashlightBattery,
      batteryCount = batteryCount,
      stamina = player.stamina,
      health = health,
      sanity = sanity,
      isCrouching = player.isCrouching,
      isSprinting = player.isSprinting,
      isGrounded = player.isGrounded,
      prompt = prompt,
      keys = collectedKeys.toSet(),
      hasCrowbar = hasCrowbar,
      medkits = medkitCount,
      drawersOpened = world.drawers.count { it.everOpened },
      scares = scaresWitnessed,
      breakerOn = world.breaker.isOn,
      scareFlash = scareFlash,
      elapsedSec = elapsedSecFloat.toInt(),
      minimap = minimap,
      remoteLabels = remoteLabels,
      escaped = escaped,
    )
  }

  private fun stepGameplay(dt: Float, ui: com.example.game.GameUiState): InteractTarget {
    elapsedSecFloat += dt
    scareFlash = GLMath.expDamp(scareFlash, 0f, 3.2f, dt)

    // Apply look input queued from touch listener
    val dy = vm.pendingLookYaw; val dp = vm.pendingLookPitch
    vm.pendingLookYaw = 0f; vm.pendingLookPitch = 0f
    if (dy != 0f || dp != 0f) {
      player.applyLook(dy, dp, ui.settings.lookSensitivity)
    }

    if (vm.pendingJump) {
      vm.pendingJump = false
      player.jump()
    }
    if (vm.pendingCrouchToggle) {
      vm.pendingCrouchToggle = false
      player.toggleCrouch()
    }
    if (vm.pendingFlashlightToggle) {
      vm.pendingFlashlightToggle = false
      if (!flashlightOn && flashlightBattery <= 1f && batteryCount > 0) {
        batteryCount--
        flashlightBattery = 100f
        vm.postBanner("پاتری نوێ خرایە ناو لایتەکە")
      }
      flashlightOn = !flashlightOn
      vm.audio.playFlashlightClick()
      vm.vibrate(22L)
      handAnimator.triggerAction(HandAction.TOGGLE_FLASH, 0.28f)
    }
    if (vm.pendingUseMedkit) {
      vm.pendingUseMedkit = false
      if (medkitCount > 0) {
        medkitCount--
        health = (health + 45f).coerceAtMost(100f)
        sanity = (sanity + 55f).coerceAtMost(100f)
        vm.audio.playItemPickup()
        handAnimator.triggerAction(HandAction.USE_MEDKIT, 0.65f)
        vm.postBanner("تەندروستی و ئارامی گەڕایەوە")
      }
    }

    player.update(dt, vm.moveInputX, vm.moveInputY, vm.sprintHeld)
    vm.pushLocalPlayerTransform(
      player.posX, 0f, player.posZ, player.yawDeg, player.pitchDeg, flashlightOn, player.isCrouching,
    )
    applyRemoteRoomSync()
    player.footstepEvent?.let { (spr, cr) -> vm.audio.playFootstep(spr, cr) }
    if (player.landEventIntensity > 0f) {
      vm.audio.playLand(player.landEventIntensity)
      handAnimator.onLand(player.landEventIntensity)
      if (player.landEventIntensity > 0.55f) vm.vibrate(32L)
    }

    // Battery drain gently when flashlight is on (auto-reload prompt when low)
    if (flashlightOn && flashlightBattery > 0f) {
      flashlightBattery = (flashlightBattery - dt * 0.42f).coerceAtLeast(0f)
      if (flashlightBattery <= 0f) {
        if (batteryCount > 0) {
          batteryCount--
          flashlightBattery = 100f
          vm.postBanner("پاتری بەخۆی گۆڕدرا!")
        } else {
          flashlightOn = false
          vm.postBanner("پاتری لایت تەواو بوو!")
        }
      }
    }

    // Sanity drains slowly in total pitch darkness; recovers gently when flashlight is on
    val nearLight = if (flashlightOn) 0.65f else -1.6f
    sanity = (sanity + dt * nearLight).coerceIn(14f, 100f)
    vm.audio.setTension((1f - sanity / 100f) * 0.72f + scareFlash * 0.92f)

    // Occasional eerie distant monster growl/breath echoing down the pitch-dark hospital
    if (totalTime >= nextMonsterBreathTime) {
      vm.audio.playDistantMonsterBreath()
      nextMonsterBreathTime = totalTime + 16f + (sin(totalTime * 1.7f) * 0.5f + 0.5f) * 16f
    }

    // Smoothly animate drawers sliding open/closed & doors swinging!
    for (dr in world.drawers) {
      val goal = if (dr.isOpen) 1f else 0f
      dr.slideProgress = GLMath.expDamp(dr.slideProgress, goal, 7.2f, dt)
    }
    for (door in world.doors) {
      val goal = if (door.isOpen) door.openSwingDeg else 0f
      door.currentAngle = GLMath.expDamp(door.currentAngle, goal, 5.4f, dt)
    }

    // Trigger scripted Apparition Scares!
    for (ap in world.apparitions) {
      if (!ap.triggered) {
        val dx = player.posX - ap.triggerX
        val dz = player.posZ - ap.triggerZ
        if (dx * dx + dz * dz < ap.triggerRadius * ap.triggerRadius) {
          ap.triggered = true
          ap.isActive = true
          ap.activeTimer = 0f
          scaresWitnessed++
          scareFlash = 1.0f
          sanity = (sanity - 22f).coerceAtLeast(15f)
          player.scareShake = 1.0f
          vm.audio.playScareSting()
          vm.vibrate(180L, strong = true)
          handAnimator.triggerAction(HandAction.SCARE_RECOIL, 0.58f)
        }
      } else if (ap.isActive) {
        ap.activeTimer += dt
        if (ap.activeTimer >= ap.durationSec) {
          ap.isActive = false
        }
      }
    }

    // Check raycast interaction target
    val target = player.findInteractTarget()
    if (vm.pendingInteract) {
      vm.pendingInteract = false
      executeInteract(target)
    }

    // Update articulated 3D First-Person Left & Right Hand Animations!
    handAnimator.update(
      dt = dt,
      moveSpeedRatio = player.moveSpeedRatio,
      isSprinting = player.isSprinting,
      isCrouching = player.isCrouching,
      isGrounded = player.isGrounded,
      verticalVel = player.velY,
      turnDeltaYaw = player.turnDeltaYaw,
      turnDeltaPitch = player.turnDeltaPitch,
      walkPhase = player.walkPhase,
      slot = ui.selectedSlot,
      flashlightOn = flashlightOn,
    )

    // Auto-save checkpoint periodically
    saveTimer += dt
    if (saveTimer > 8f) {
      saveTimer = 0f
      saveCurrentCheckpoint()
    }

    return target
  }

  private fun executeInteract(target: InteractTarget) {
    when (target) {
      is InteractTarget.Drawer -> {
        val dr = target.drawer
        if (dr.jammedRemaining) {
          if (hasCrowbar) {
            dr.jammedRemaining = false
            dr.isOpen = true
            dr.everOpened = true
            vm.selectSlot(HandSlot.CROWBAR)
            vm.audio.playCrowbarPry()
            vm.vibrate(95L, strong = true)
            handAnimator.triggerAction(HandAction.PRY_CROWBAR, 0.55f)
            vm.postBanner("${dr.nameKurdish} بە میلە ئاسن شکێندرا و کرایەوە!")
          } else {
            vm.audio.playLockedRattle()
            vm.vibrate(45L)
            vm.postBanner("ئەم چەکمەجەیە گیربووە — پێویستی بە میلە ئاسنە!")
          }
        } else {
          dr.isOpen = !dr.isOpen
          if (dr.isOpen) dr.everOpened = true
          vm.audio.playDrawerSlide(dr.isMetal, dr.isOpen)
          vm.vibrate(32L)
          handAnimator.triggerAction(HandAction.PULL_DRAWER, 0.54f)
        }
        saveCurrentCheckpoint()
        if (dr.isOpen) vm.pushWorldEvent(openedDrawerId = dr.id)
      }

      is InteractTarget.Door -> {
        val door = target.door
        if (!door.isUnlocked) {
          val req = door.requiredKey
          if (req != null && collectedKeys.contains(req)) {
            door.isUnlocked = true
            door.isOpen = true
            vm.selectSlot(HandSlot.KEY)
            vm.audio.playUnlock()
            vm.vibrate(75L)
            handAnimator.triggerAction(HandAction.UNLOCK_KEY, 0.62f)
            vm.pushWorldEvent(unlockedDoorId = door.id, escaped = door.isExitDoor)
            if (door.isExitDoor) {
              escaped = true
              vm.clearSave()
            } else {
              vm.postBanner("${door.nameKurdish} قفلکرایەوە!")
            }
          } else {
            vm.audio.playLockedRattle()
            vm.vibrate(45L)
            vm.postBanner("داخراوە! پێویستت بە ${req?.titleKurdish ?: "کلیل"} هەیە")
          }
        } else {
          door.isOpen = !door.isOpen
          vm.audio.playDoorCreak(door.isOpen)
          vm.vibrate(28L)
          handAnimator.triggerAction(HandAction.PUSH_DOOR, 0.52f)
          if (door.isExitDoor && door.isOpen) {
            escaped = true
            vm.pushWorldEvent(unlockedDoorId = door.id, escaped = true)
            vm.clearSave()
          }
        }
        saveCurrentCheckpoint()
      }

      is InteractTarget.Item -> {
        val item = target.item
        item.collected = true
        handAnimator.triggerAction(HandAction.GRAB_ITEM, 0.42f)
        vm.audio.playItemPickup()
        vm.vibrate(40L)
        when (item.type) {
          ItemType.KEY -> {
            item.keyId?.let {
              collectedKeys.add(it)
              vm.pushWorldEvent(collectedKeyId = it.name)
            }
            vm.selectSlot(HandSlot.KEY)
            vm.postBanner("کلیل دۆزرایەوە: ${item.nameKurdish}")
          }
          ItemType.BATTERY -> {
            batteryCount++
            vm.postBanner("پاتری لایت هەڵگیرا (+١)")
          }
          ItemType.MEDKIT -> {
            medkitCount++
            vm.postBanner("دەرمانی هێورکەرەوە هەڵگیرا (+١)")
          }
          ItemType.CROWBAR -> {
            hasCrowbar = true
            vm.selectSlot(HandSlot.CROWBAR)
            vm.postBanner("میلە ئاسن دۆزرایەوە! ئێستا دەتوانیت چەکمەجە قورسەکان بشکێنیت")
          }
          ItemType.NOTE -> {
            item.note?.let { vm.openNote(it) }
            vm.selectSlot(HandSlot.NOTE)
          }
        }
        saveCurrentCheckpoint()
      }

      InteractTarget.Breaker -> {
        world.breaker.isOn = !world.breaker.isOn
        vm.audio.playBreakerClunk()
        vm.vibrate(65L)
        handAnimator.triggerAction(HandAction.PUSH_DOOR, 0.45f)
        vm.pushWorldEvent(breakerOn = world.breaker.isOn)
        vm.postBanner(if (world.breaker.isOn) "کارەبای فریاکەوتن هەڵکرا!" else "کارەبای فریاکەوتن کوژێنرایەوە")
        saveCurrentCheckpoint()
      }

      InteractTarget.None -> {}
    }
  }

  private fun applyRemoteRoomSync() {
    val room = vm.remoteRoomSnapshot ?: return
    if (room.breakerOn && !world.breaker.isOn) {
      world.breaker.isOn = true
    }
    for (doorId in room.unlockedDoors) {
      world.doors.firstOrNull { it.id == doorId && !it.isUnlocked }?.let {
        it.isUnlocked = true
        it.isOpen = true
      }
    }
    for (drId in room.openedDrawers) {
      world.drawersById[drId]?.let {
        if (!it.isOpen) {
          it.isOpen = true
          it.everOpened = true
          it.jammedRemaining = false
        }
      }
    }
    for (kName in room.collectedKeys) {
      val k = runCatching { KeyId.valueOf(kName) }.getOrNull() ?: continue
      // Also hide the 3D key mesh inside drawers so teammates don't see duplicate floating keys!
      world.items.firstOrNull { it.keyId == k && !it.collected }?.collected = true
      if (collectedKeys.add(k)) {
        vm.postBanner("هاوڕێیەکت کلیلی دۆزییەوە: ${k.titleKurdish}")
      }
    }
    if (room.status == "escaped" && !escaped) {
      escaped = true
    }
  }

  private fun drawFirstPersonHands(slot: HandSlot) {
    // Clear depth buffer so hands render crisp in front of everything without wall clipping!
    GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
    // Set view matrix to identity for view-space hands
    Matrix.setIdentityM(viewMat, 0)
    System.arraycopy(handProjMat, 0, projMat, 0, 16)
    // Clean view-space lighting so hands, fingers, sleeves, and props read crisply in every room
    GLES30.glUniform1i(uPointCount, 0)
    GLES30.glUniform3f(uCamPos, 0f, 0f, 0f)
    GLES30.glUniform3f(uFlashPos, 0.10f, 0.18f, 0.16f)
    GLES30.glUniform3f(uFlashDir, 0f, -0.18f, -1f)
    GLES30.glUniform1f(uFlashIntensity, if (flashlightOn && flashlightBattery > 1f) 1.55f else 0.72f)
    GLES30.glUniform1f(uFogDensity, 0.0f)

    // Draw Left Arm & Hand (enters during sprint, crouch, jump, and EVERY drawer/door/item interaction!)
    drawArticulatedArm(handAnimator.left, isRight = false, slot = HandSlot.FLASHLIGHT)

    // Draw Right Arm & Hand holding active slot item!
    drawArticulatedArm(handAnimator.right, isRight = true, slot = slot)
  }

  private fun drawArticulatedArm(pose: HandPose, isRight: Boolean, slot: HandSlot) {
    Matrix.setIdentityM(armBaseMat, 0)
    Matrix.translateM(armBaseMat, 0, pose.x, pose.y, pose.z)
    Matrix.rotateM(armBaseMat, 0, pose.rotY, 0f, 1f, 0f)
    Matrix.rotateM(armBaseMat, 0, pose.rotX, 1f, 0f, 0f)
    Matrix.rotateM(armBaseMat, 0, pose.rotZ, 0f, 0f, 1f)
    val baseMat = armBaseMat

    val sign = if (isRight) 1f else -1f

    // 1. Forearm fabric sleeve
    drawHandPart(baseMat, 0.03f * sign, -0.10f, 0.24f, 14f, 0f, 0f, 0.10f, 0.095f, 0.34f, TexId.SLEEVE, 0.9f, 0.92f, 0.95f, 0.92f)
    // 2. Exposed wrist
    drawHandPart(baseMat, 0.01f * sign, -0.025f, 0.09f, 4f, 0f, 0f, 0.068f, 0.056f, 0.10f, TexId.SKIN, 0.96f, 0.92f, 0.88f, 0.72f)
    // 3. Sculpted palm
    drawHandPart(baseMat, 0f, 0f, 0.015f, 0f, 0f, 0f, 0.088f, 0.040f, 0.105f, TexId.SKIN, 0.98f, 0.94f, 0.90f, 0.68f)

    // 4. Four articulated fingers curling realistically around flashlight / drawer handle!
    val curlAngle = -pose.fingerCurl * 76f
    for (f in 0 until 4) {
      val fx = (-0.032f + f * 0.021f) * sign
      val flen = if (f == 1 || f == 2) 0.068f else 0.056f
      drawHandPart(baseMat, fx, 0.008f, -0.046f, curlAngle, 0f, 0f, 0.017f, 0.017f, flen, TexId.SKIN, 0.98f, 0.92f, 0.88f, 0.68f)
    }

    // 5. Articulated Thumb (visibly presses flashlight switch!)
    val thumbPitch = -18f - pose.thumbPress * 32f
    drawHandPart(baseMat, -0.048f * sign, 0.018f, -0.005f, thumbPitch, 26f * sign, 0f, 0.021f, 0.020f, 0.062f, TexId.SKIN, 0.98f, 0.92f, 0.88f, 0.68f)

    if (!isRight) return

    // 6. Held Equipment Prop in Right Hand!
    when (slot) {
      HandSlot.FLASHLIGHT -> {
        // Metallic knurled body
        drawHandPart(baseMat, 0f, 0.022f, -0.04f, 0f, 0f, 0f, 0.044f, 0.044f, 0.21f, TexId.FLASHLIGHT_METAL, 0.85f, 0.88f, 0.92f, 0.28f, isCylZ = true)
        // Flared bezel head
        drawHandPart(baseMat, 0f, 0.022f, -0.145f, 0f, 0f, 0f, 0.066f, 0.066f, 0.055f, TexId.FLASHLIGHT_METAL, 0.95f, 0.96f, 0.98f, 0.22f, isCylZ = true)
        // Glowing glass lens disc
        val lensEm = if (flashlightOn && flashlightBattery > 1f) 3.4f else 0.04f
        drawHandPart(baseMat, 0f, 0.022f, -0.172f, 0f, 0f, 0f, 0.054f, 0.054f, 0.010f, TexId.PAPER_NOTE, 1.0f, 0.94f, 0.80f, 0.10f, emissive = lensEm, isCylZ = true)
        // Side click switch button
        drawHandPart(baseMat, 0f, 0.048f - pose.thumbPress * 0.008f, -0.03f, 0f, 0f, 0f, 0.018f, 0.014f, 0.034f, TexId.BRASS, 0.8f, 0.28f, 0.24f, 0.4f)
      }
      HandSlot.KEY -> {
        // Ornate brass hospital master key
        drawHandPart(baseMat, 0f, 0.025f, -0.065f, 0f, 0f, 0f, 0.044f, 0.044f, 0.012f, TexId.BRASS, 1.0f, 0.86f, 0.42f, 0.20f, emissive = 0.25f)
        drawHandPart(baseMat, 0f, 0.025f, -0.135f, 0f, 0f, 0f, 0.014f, 0.014f, 0.12f, TexId.BRASS, 1.0f, 0.86f, 0.42f, 0.20f, emissive = 0.25f)
        drawHandPart(baseMat, 0.018f, 0.025f, -0.175f, 0f, 0f, 0f, 0.028f, 0.014f, 0.024f, TexId.BRASS, 1.0f, 0.86f, 0.42f, 0.20f, emissive = 0.25f)
      }
      HandSlot.CROWBAR -> {
        // Heavy steel prybar angled forward
        drawHandPart(baseMat, 0f, 0.06f, -0.12f, -24f, 0f, 0f, 0.026f, 0.026f, 0.48f, TexId.METAL_RUST, 0.82f, 0.26f, 0.22f, 0.35f)
        drawHandPart(baseMat, 0f, 0.23f, -0.25f, 46f, 0f, 0f, 0.030f, 0.020f, 0.14f, TexId.METAL_MORGUE, 0.9f, 0.92f, 0.95f, 0.25f)
      }
      HandSlot.MEDKIT -> {
        drawHandPart(baseMat, 0f, 0.03f, -0.05f, 0f, 0f, 0f, 0.055f, 0.095f, 0.055f, TexId.WALL_TILE_OR, 0.95f, 0.40f, 0.38f, 0.4f, emissive = 0.18f)
        drawHandPart(baseMat, 0f, 0.085f, -0.05f, 0f, 0f, 0f, 0.038f, 0.028f, 0.038f, TexId.PAPER_NOTE, 0.95f, 0.95f, 0.92f, 0.6f)
      }
      HandSlot.NOTE -> {
        drawHandPart(baseMat, -0.02f, 0.06f, -0.12f, -38f, -12f, 0f, 0.18f, 0.008f, 0.24f, TexId.PAPER_NOTE, 1f, 0.95f, 0.85f, 0.92f, emissive = 0.28f)
      }
    }
  }

  private fun drawHandPart(
    parent: FloatArray,
    tx: Float, ty: Float, tz: Float,
    rx: Float, ry: Float, rz: Float,
    sx: Float, sy: Float, sz: Float,
    tex: TexId, r: Float, g: Float, b: Float,
    roughness: Float, emissive: Float = 0f,
    isCylZ: Boolean = false,
  ) {
    System.arraycopy(parent, 0, modelMat, 0, 16)
    Matrix.translateM(modelMat, 0, tx, ty, tz)
    if (ry != 0f) Matrix.rotateM(modelMat, 0, ry, 0f, 1f, 0f)
    if (rx != 0f) Matrix.rotateM(modelMat, 0, rx, 1f, 0f, 0f)
    if (rz != 0f) Matrix.rotateM(modelMat, 0, rz, 0f, 0f, 1f)
    Matrix.scaleM(modelMat, 0, sx, sy, sz)
    drawMesh(if (isCylZ) cylZMesh else boxMesh, tex, r, g, b, roughness, emissive, 1f, 0f)
  }

  private fun uploadSceneLighting(ex: Float, ey: Float, ez: Float, ui: com.example.game.GameUiState) {
    GLES30.glUniform1f(uTime, totalTime)
    GLES30.glUniform3f(uCamPos, ex, ey, ez)
    // Slight offset so flashlight casts dramatic shadows from the right hand!
    val yawRad = Math.toRadians(player.yawDeg.toDouble())
    val rx = cos(yawRad).toFloat() * 0.18f
    val rz = sin(yawRad).toFloat() * 0.18f
    GLES30.glUniform3f(uFlashPos, ex + rx, ey - 0.14f, ez + rz)
    GLES30.glUniform3f(uFlashDir, lookDir[0], lookDir[1], lookDir[2])

    val flashStr = if (flashlightOn && flashlightBattery > 0.5f) {
      val lowFlicker = if (flashlightBattery < 14f) (0.45f + 0.55f * sin(totalTime * 38f)) else 1f
      1.65f * lowFlicker
    } else 0f
    GLES30.glUniform1f(uFlashIntensity, flashStr)

    // PITCH-DARK MODE: ZERO overhead hospital room lights — ONLY your handheld flashlight lights the world!
    // Only if the player explicitly flips the emergency breaker do 2 tiny dim crimson emergency points appear.
    if (world.breaker.isOn) {
      ptPosArr[0] = 0f; ptPosArr[1] = 2.6f; ptPosArr[2] = 0f
      ptPosArr[3] = 0f; ptPosArr[4] = 2.6f; ptPosArr[5] = -14f
      ptColArr[0] = 0.72f; ptColArr[1] = 0.08f; ptColArr[2] = 0.06f
      ptColArr[3] = 0.72f; ptColArr[4] = 0.08f; ptColArr[5] = 0.06f
      val ePulse = 0.35f + 0.15f * sin(totalTime * 4.5f)
      ptIntArr[0] = ePulse; ptIntArr[1] = ePulse
      GLES30.glUniform1i(uPointCount, 2)
      GLES30.glUniform3fv(uPointPos, 2, ptPosArr, 0)
      GLES30.glUniform3fv(uPointColor, 2, ptColArr, 0)
      GLES30.glUniform1fv(uPointIntensity, 2, ptIntArr, 0)
    } else {
      GLES30.glUniform1i(uPointCount, 0)
    }

    GLES30.glUniform1f(uExposure, ui.settings.brightness * 0.92f)
    GLES30.glUniform1f(uHdrContrast, (ui.settings.hdrQuality + 0.25f).coerceAtMost(1.6f))
    GLES30.glUniform1f(uScareAmount, scareFlash)
    GLES30.glUniform3f(uFogColor, 0.002f, 0.0025f, 0.003f)
    GLES30.glUniform1f(uFogDensity, 0.38f)
  }

  private fun drawMesh(
    mesh: GpuMesh,
    tex: TexId,
    r: Float, g: Float, b: Float,
    roughness: Float,
    emissive: Float,
    alpha: Float,
    highlight: Float,
  ) {
    Matrix.multiplyMM(tempMat, 0, viewMat, 0, modelMat, 0)
    Matrix.multiplyMM(mvpMat, 0, projMat, 0, tempMat, 0)
    GLES30.glUniformMatrix4fv(uMvp, 1, false, mvpMat, 0)
    GLES30.glUniformMatrix4fv(uModel, 1, false, modelMat, 0)
    GLES30.glUniform3f(uColorTint, r, g, b)
    GLES30.glUniform1f(uRoughness, roughness)
    GLES30.glUniform1f(uEmissive, emissive)
    GLES30.glUniform1f(uAlpha, alpha)
    GLES30.glUniform1f(uHighlight, highlight)
    val glTex = textures[tex] ?: 0
    if (glTex != lastBoundTexId) {
      GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
      GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, glTex)
      GLES30.glUniform1i(uTex, 0)
      lastBoundTexId = glTex
    }
    mesh.draw()
  }

  private fun buildPrompt(target: InteractTarget): InteractPrompt = when (target) {
    is InteractTarget.Drawer -> {
      val dr = target.drawer
      when {
        dr.jammedRemaining -> InteractPrompt(
          action = InteractActionType.PRY_DRAWER,
          targetName = dr.nameKurdish,
          actionLabel = if (hasCrowbar) "شکاندن بە میلە ئاسن" else "گیربووە",
          detail = if (hasCrowbar) "" else "پێویستت بە میلە ئاسن هەیە",
          isLocked = !hasCrowbar,
        )
        dr.isOpen -> InteractPrompt(InteractActionType.CLOSE_DRAWER, dr.nameKurdish, "داخستن")
        else -> InteractPrompt(InteractActionType.OPEN_DRAWER, dr.nameKurdish, "کردنەوە")
      }
    }
    is InteractTarget.Door -> {
      val d = target.door
      when {
        d.isExitDoor && !d.isUnlocked -> InteractPrompt(
          InteractActionType.ESCAPE_DOOR, d.nameKurdish,
          if (collectedKeys.contains(KeyId.EXIT_MASTER)) "کردنەوە و دەرچوون!" else "قفلە",
          if (collectedKeys.contains(KeyId.EXIT_MASTER)) "" else "پێویستت بە کلیلی سەرەکی دەرچوونە",
          isLocked = !collectedKeys.contains(KeyId.EXIT_MASTER),
        )
        !d.isUnlocked -> {
          val hasK = d.requiredKey != null && collectedKeys.contains(d.requiredKey)
          InteractPrompt(
            InteractActionType.UNLOCK_DOOR, d.nameKurdish,
            if (hasK) "قفلکردنەوە" else "داخراوە",
            if (hasK) "" else d.requiredKey?.titleKurdish.orEmpty(),
            isLocked = !hasK,
          )
        }
        d.isOpen -> InteractPrompt(InteractActionType.CLOSE_DOOR, d.nameKurdish, "داخستن")
        else -> InteractPrompt(InteractActionType.OPEN_DOOR, d.nameKurdish, "کردنەوە")
      }
    }
    is InteractTarget.Item -> InteractPrompt(
      action = if (target.item.type == ItemType.NOTE) InteractActionType.READ_NOTE else InteractActionType.TAKE_ITEM,
      targetName = target.item.nameKurdish,
      actionLabel = if (target.item.type == ItemType.NOTE) "خوێندنەوە" else "هەڵگرتن",
    )
    InteractTarget.Breaker -> InteractPrompt(
      action = InteractActionType.FLIP_BREAKER,
      targetName = "تابلۆی کارەبای فریاکەوتن",
      actionLabel = if (world.breaker.isOn) "کوژاندنەوە" else "هەڵکردن",
    )
    InteractTarget.None -> InteractPrompt()
  }

  private fun handlePendingCommands() {
    if (vm.pendingResetWorld) {
      vm.pendingResetWorld = false
      resetAll()
    }
    vm.pendingLoadSnapshot?.let { snap ->
      vm.pendingLoadSnapshot = null
      resetAll()
      player.posX = snap.px
      player.posZ = snap.pz
      player.yawDeg = snap.yaw
      collectedKeys.addAll(snap.keys)
      world.drawers.forEach {
        if (snap.openedDrawers.contains(it.id)) {
          it.isOpen = true; it.everOpened = true; it.jammedRemaining = false; it.slideProgress = 1f
        }
      }
      world.doors.forEach {
        if (snap.unlockedDoors.contains(it.id)) it.isUnlocked = true
      }
      world.items.forEach {
        if (snap.collectedItems.contains(it.id)) it.collected = true
      }
      flashlightBattery = snap.battery
      health = snap.health
      sanity = snap.sanity
      hasCrowbar = snap.hasCrowbar
      medkitCount = snap.medkits
      batteryCount = snap.batteries
      world.breaker.isOn = snap.breakerOn
      elapsedSecFloat = snap.elapsedSec.toFloat()
      scaresWitnessed = snap.scares
    }
  }

  private fun resetAll() {
    player.reset()
    vm.getLocalSpawnPoint()?.let { (sx, sz) ->
      player.posX = sx
      player.posZ = sz
    }
    collectedKeys.clear()
    hasCrowbar = false
    medkitCount = 1
    batteryCount = 2
    flashlightOn = true
    flashlightBattery = 100f
    health = 100f
    sanity = 100f
    scaresWitnessed = 0
    scareFlash = 0f
    elapsedSecFloat = 0f
    escaped = false
    world.breaker.isOn = false
    world.drawers.forEach {
      it.isOpen = false; it.everOpened = false; it.slideProgress = 0f; it.jammedRemaining = it.isJammed
    }
    world.doors.forEach {
      it.isOpen = false; it.currentAngle = 0f; it.isUnlocked = it.requiredKey == null
    }
    world.items.forEach { it.collected = false }
    world.apparitions.forEach { it.triggered = false; it.isActive = false; it.activeTimer = 0f }
  }

  private fun saveCurrentCheckpoint() {
    vm.persistCheckpoint(
      GameViewModel.SaveSnapshot(
        px = player.posX,
        pz = player.posZ,
        yaw = player.yawDeg,
        keys = collectedKeys.toSet(),
        openedDrawers = world.drawers.filter { it.isOpen || it.everOpened }.map { it.id }.toSet(),
        unlockedDoors = world.doors.filter { it.isUnlocked }.map { it.id }.toSet(),
        collectedItems = world.items.filter { it.collected }.map { it.id }.toSet(),
        battery = flashlightBattery,
        health = health,
        sanity = sanity,
        hasCrowbar = hasCrowbar,
        medkits = medkitCount,
        batteries = batteryCount,
        breakerOn = world.breaker.isOn,
        elapsedSec = elapsedSecFloat.toInt(),
        scares = scaresWitnessed,
      ),
    )
  }
}
