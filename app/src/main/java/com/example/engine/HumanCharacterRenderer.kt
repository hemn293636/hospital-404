package com.example.engine

import android.opengl.GLES30
import android.opengl.Matrix
import com.example.network.RoomPlayer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Distinct natural appearance profile assigned deterministically to each online player
 * so every teammate in a 15-player private room looks like an individual real human.
 */
data class HumanAppearance(
  val skinR: Float, val skinG: Float, val skinB: Float,
  val hairR: Float, val hairG: Float, val hairB: Float,
  val hairStyle: Int,
  val shirtR: Float, val shirtG: Float, val shirtB: Float,
  val pantsR: Float, val pantsG: Float, val pantsB: Float,
  val shoeR: Float, val shoeG: Float, val shoeB: Float,
  val heightScale: Float,
  val buildScale: Float,
)

private class RemoteAnimState(
  var x: Float,
  var y: Float,
  var z: Float,
  var yaw: Float,
  var pitch: Float,
  var speed: Float = 0f,
  var gaitPhase: Float = 0f,
  var breathPhase: Float = 0f,
  var crouchBlend: Float = 0f,
)

/**
 * Articulated, smooth, lifelike 3D human teammate renderer for up to 15 online players.
 * Handles smooth snapshot interpolation, walking/crouching/breathing/flashlight-aiming animation,
 * realistic facial features, unique clothing/hair/skin per player, and soft volumetric flashlight cones.
 */
class HumanCharacterRenderer {
  private lateinit var headMesh: GpuMesh
  private lateinit var hairMeshes: List<GpuMesh>
  private lateinit var torsoMesh: GpuMesh
  private lateinit var pelvisMesh: GpuMesh
  private lateinit var limbMesh: GpuMesh
  private lateinit var handMesh: GpuMesh
  private lateinit var shoeMesh: GpuMesh
  private lateinit var beamConeMesh: GpuMesh

  private val animStates = HashMap<String, RemoteAnimState>(16)
  private val activeIds = HashSet<String>(16)
  private val appearanceCache = HashMap<String, HumanAppearance>(16)

  // Reused scratch matrices (zero GC allocations at 90fps!)
  private val rootMat = FloatArray(16)
  private val torsoMat = FloatArray(16)
  private val headMat = FloatArray(16)
  private val hipMat = FloatArray(16)
  private val kneeMat = FloatArray(16)
  private val shoulderMat = FloatArray(16)
  private val elbowMat = FloatArray(16)
  private val flashMat = FloatArray(16)
  private val partMat = FloatArray(16)

  fun initMeshes() {
    headMesh = MeshBuilder.humanHead()
    hairMeshes = listOf(
      MeshBuilder.humanHair(0),
      MeshBuilder.humanHair(1),
      MeshBuilder.humanHair(2),
    )
    torsoMesh = MeshBuilder.humanTorso()
    pelvisMesh = MeshBuilder.humanPelvis()
    limbMesh = MeshBuilder.humanLimb()
    handMesh = MeshBuilder.humanHand()
    shoeMesh = MeshBuilder.humanShoe()
    beamConeMesh = MeshBuilder.humanBeamCone()
  }

  /**
   * Renders one realistic articulated human teammate and returns their world-space head height
   * so the floating Kurdish nameplate sits cleanly right above their head.
   */
  fun drawTeammate(
    rp: RoomPlayer,
    dt: Float,
    totalTime: Float,
    camX: Float,
    camZ: Float,
    cylZMesh: GpuMesh,
    boxMesh: GpuMesh,
    drawFn: (mat: FloatArray, mesh: GpuMesh, tex: TexId, r: Float, g: Float, b: Float, rough: Float, emissive: Float, alpha: Float) -> Unit,
  ): Float {
    val uid = rp.userId.ifEmpty { rp.id }
    val app = appearanceCache.getOrPut(uid) { createAppearance(uid) }

    val targetX = rp.x.toFloat()
    val targetY = rp.y.toFloat()
    val targetZ = rp.z.toFloat()
    val targetYaw = rp.yaw.toFloat()
    val targetPitch = rp.pitch.toFloat().coerceIn(-65f, 65f)

    val st = animStates.getOrPut(uid) {
      RemoteAnimState(
        x = targetX,
        y = targetY,
        z = targetZ,
        yaw = targetYaw,
        pitch = targetPitch,
        breathPhase = (uid.hashCode() and 0xFF) * 0.024f,
        crouchBlend = if (rp.crouching) 1f else 0f,
      )
    }

    // Smoothly interpolate position & rotation so friends glide naturally between 7Hz sync updates
    val lerp = (dt * 11f).coerceIn(0.05f, 1f)
    val prevX = st.x; val prevZ = st.z
    val dDist = sqrt((targetX - st.x) * (targetX - st.x) + (targetZ - st.z) * (targetZ - st.z))
    if (dDist > 4.5f) {
      // Snap on teleport / respawn
      st.x = targetX; st.y = targetY; st.z = targetZ
    } else {
      st.x += (targetX - st.x) * lerp
      st.y += (targetY - st.y) * lerp
      st.z += (targetZ - st.z) * lerp
    }
    var yawDiff = targetYaw - st.yaw
    while (yawDiff > 180f) yawDiff -= 360f
    while (yawDiff < -180f) yawDiff += 360f
    st.yaw += yawDiff * lerp
    st.pitch += (targetPitch - st.pitch) * lerp

    val moveStep = sqrt((st.x - prevX) * (st.x - prevX) + (st.z - prevZ) * (st.z - prevZ))
    val instantSpeed = if (dt > 0.0005f) (moveStep / dt).coerceIn(0f, 6f) else 0f
    st.speed += (instantSpeed - st.speed) * (dt * 8f).coerceIn(0.05f, 1f)

    val crouchTarget = if (rp.crouching) 1f else 0f
    st.crouchBlend += (crouchTarget - st.crouchBlend) * (dt * 9f).coerceIn(0.05f, 1f)

    if (st.speed > 0.14f) {
      st.gaitPhase += dt * (4.6f + st.speed * 2.2f)
    }
    st.breathPhase += dt * 1.9f

    val walkAmt = (st.speed / 2.2f).coerceIn(0f, 1f)
    val sinG = sin(st.gaitPhase)
    val cosG = sin(st.gaitPhase + (PI * 0.5).toFloat())
    val strideBob = abs(sinG) * 0.042f * walkAmt
    val breathRise = sin(st.breathPhase) * 0.012f
    val crouchDrop = st.crouchBlend * 0.34f
    val hipY = (0.90f - crouchDrop) * app.heightScale + strideBob

    val distSq = (st.x - camX) * (st.x - camX) + (st.z - camZ) * (st.z - camZ)
    val isClose = distSq < 22f * 22f

    // Root world transform (faces local +Z toward player's look direction)
    Matrix.setIdentityM(rootMat, 0)
    Matrix.translateM(rootMat, 0, st.x, st.y, st.z)
    Matrix.rotateM(rootMat, 0, -st.yaw + 180f, 0f, 1f, 0f)

    // Subtle human emissive bounce keeps realistic contours readable inside dark rooms
    val clothEm = 0.085f
    val skinEm = 0.105f

    // --- PELVIS / HIPS & BELT ---
    Matrix.setIdentityM(partMat, 0)
    Matrix.translateM(partMat, 0, 0f, hipY - 0.09f * app.heightScale, 0f)
    Matrix.scaleM(partMat, 0, app.buildScale, app.heightScale, app.buildScale)
    multiplyInto(partMat, rootMat, partMat)
    drawFn(partMat, pelvisMesh, TexId.PAPER_NOTE, app.pantsR, app.pantsG, app.pantsB, 0.88f, clothEm, 1f)

    // --- DARK LEATHER BELT ---
    Matrix.setIdentityM(partMat, 0)
    Matrix.translateM(partMat, 0, 0f, hipY + 0.06f * app.heightScale, 0f)
    Matrix.scaleM(partMat, 0, 0.34f * app.buildScale, 0.042f, 0.22f * app.buildScale)
    multiplyInto(partMat, rootMat, partMat)
    drawFn(partMat, boxMesh, TexId.PAPER_NOTE, 0.14f, 0.11f, 0.09f, 0.45f, 0.05f, 1f)

    // --- LEGS (Left & Right Thigh -> Bent Knee -> Calf -> Contoured Boot) ---
    val thighLen = 0.44f * app.heightScale
    val calfLen = 0.44f * app.heightScale
    val crouchHipAngle = -36f * st.crouchBlend
    val crouchKneeAngle = 62f * st.crouchBlend

    for (legSide in listOf(-1f, 1f)) {
      val swing = if (legSide < 0f) sinG else -sinG
      val lift = if (legSide < 0f) (-cosG).coerceAtLeast(0f) else cosG.coerceAtLeast(0f)
      val hipAngle = swing * 32f * walkAmt + crouchHipAngle
      val kneeAngle = (lift * 46f + 6f) * walkAmt + crouchKneeAngle

      // Thigh pivot at hip socket
      Matrix.setIdentityM(hipMat, 0)
      Matrix.translateM(hipMat, 0, legSide * 0.10f * app.buildScale, hipY, 0f)
      Matrix.rotateM(hipMat, 0, hipAngle, 1f, 0f, 0f)
      multiplyInto(hipMat, rootMat, hipMat)

      Matrix.setIdentityM(partMat, 0)
      Matrix.scaleM(partMat, 0, 1.18f * app.buildScale, thighLen, 1.24f * app.buildScale)
      multiplyInto(partMat, hipMat, partMat)
      drawFn(partMat, limbMesh, TexId.PAPER_NOTE, app.pantsR, app.pantsG, app.pantsB, 0.88f, clothEm, 1f)

      // Calf pivot at knee
      Matrix.setIdentityM(kneeMat, 0)
      Matrix.translateM(kneeMat, 0, 0f, -thighLen, 0f)
      Matrix.rotateM(kneeMat, 0, kneeAngle, 1f, 0f, 0f)
      multiplyInto(kneeMat, hipMat, kneeMat)

      Matrix.setIdentityM(partMat, 0)
      Matrix.scaleM(partMat, 0, 0.96f * app.buildScale, calfLen, 1.02f * app.buildScale)
      multiplyInto(partMat, kneeMat, partMat)
      drawFn(partMat, limbMesh, TexId.PAPER_NOTE, app.pantsR * 0.94f, app.pantsG * 0.94f, app.pantsB * 0.94f, 0.88f, clothEm, 1f)

      // Contoured Shoe/Boot at ankle
      Matrix.setIdentityM(partMat, 0)
      Matrix.translateM(partMat, 0, 0f, -calfLen - 0.02f, -0.02f)
      Matrix.rotateM(partMat, 0, -crouchKneeAngle * 0.45f, 1f, 0f, 0f)
      Matrix.scaleM(partMat, 0, app.buildScale, 1f, 1f)
      multiplyInto(partMat, kneeMat, partMat)
      drawFn(partMat, shoeMesh, TexId.PAPER_NOTE, app.shoeR, app.shoeG, app.shoeB, 0.50f, 0.05f, 1f)
    }

    // --- SCULPTED TORSO (jacket/shirt with breathing & forward crouch lean) ---
    val torsoLean = 18f * st.crouchBlend + 4f * walkAmt
    val torsoSway = -sinG * 2.5f * walkAmt
    Matrix.setIdentityM(torsoMat, 0)
    Matrix.translateM(torsoMat, 0, 0f, hipY + 0.03f * app.heightScale + breathRise, 0f)
    Matrix.rotateM(torsoMat, 0, torsoLean, 1f, 0f, 0f)
    Matrix.rotateM(torsoMat, 0, torsoSway, 0f, 1f, 0f)
    multiplyInto(torsoMat, rootMat, torsoMat)

    Matrix.setIdentityM(partMat, 0)
    Matrix.scaleM(partMat, 0, app.buildScale, app.heightScale, app.buildScale)
    multiplyInto(partMat, torsoMat, partMat)
    drawFn(partMat, torsoMesh, TexId.PAPER_NOTE, app.shirtR, app.shirtG, app.shirtB, 0.86f, clothEm, 1f)

    // Subtle zipper / shirt placket stripe down the center chest for crisp realism
    Matrix.setIdentityM(partMat, 0)
    Matrix.translateM(partMat, 0, 0f, 0.30f * app.heightScale, 0.128f * app.buildScale)
    Matrix.scaleM(partMat, 0, 0.024f, 0.46f * app.heightScale, 0.016f)
    multiplyInto(partMat, torsoMat, partMat)
    drawFn(partMat, boxMesh, TexId.PAPER_NOTE, app.shirtR * 0.52f, app.shirtG * 0.52f, app.shirtB * 0.52f, 0.65f, 0.04f, 1f)

    // --- HEAD, NECK, REALISTIC FACE & UNIQUE HAIRSTYLE ---
    Matrix.setIdentityM(headMat, 0)
    Matrix.translateM(headMat, 0, 0f, 0.54f * app.heightScale, 0.01f)
    Matrix.rotateM(headMat, 0, (st.pitch * 0.45f).coerceIn(-28f, 28f), 1f, 0f, 0f)
    Matrix.rotateM(headMat, 0, sin(totalTime * 0.9f + st.breathPhase) * 2.5f, 0f, 1f, 0f)
    multiplyInto(headMat, torsoMat, headMat)

    // Sculpted anatomical head + ears + nose + chin
    drawFn(headMat, headMesh, TexId.SKIN, app.skinR, app.skinG, app.skinB, 0.62f, skinEm, 1f)
    // Unique sculpted hair style
    val hairMesh = hairMeshes[app.hairStyle % hairMeshes.size]
    drawFn(headMat, hairMesh, TexId.PAPER_NOTE, app.hairR, app.hairG, app.hairB, 0.82f, 0.055f, 1f)

    if (isClose) {
      // Realistic human eyes (sclera + dark iris), eyebrows, and lips
      for (eyeSide in listOf(-0.036f, 0.036f)) {
        // White sclera
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, eyeSide, 0.198f, 0.095f)
        Matrix.scaleM(partMat, 0, 0.025f, 0.014f, 0.012f)
        multiplyInto(partMat, headMat, partMat)
        drawFn(partMat, boxMesh, TexId.PAPER_NOTE, 0.94f, 0.94f, 0.92f, 0.2f, 0.16f, 1f)

        // Dark pupil/iris
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, eyeSide, 0.198f, 0.102f)
        Matrix.scaleM(partMat, 0, 0.012f, 0.012f, 0.008f)
        multiplyInto(partMat, headMat, partMat)
        drawFn(partMat, boxMesh, TexId.PAPER_NOTE, 0.10f, 0.08f, 0.07f, 0.1f, 0.02f, 1f)

        // Natural eyebrow ridge
        Matrix.setIdentityM(partMat, 0)
        Matrix.translateM(partMat, 0, eyeSide, 0.220f, 0.098f)
        Matrix.scaleM(partMat, 0, 0.032f, 0.008f, 0.012f)
        multiplyInto(partMat, headMat, partMat)
        drawFn(partMat, boxMesh, TexId.PAPER_NOTE, app.hairR * 0.85f, app.hairG * 0.85f, app.hairB * 0.85f, 0.8f, 0.03f, 1f)
      }

      // Natural lips
      Matrix.setIdentityM(partMat, 0)
      Matrix.translateM(partMat, 0, 0f, 0.132f, 0.096f)
      Matrix.scaleM(partMat, 0, 0.042f, 0.012f, 0.014f)
      multiplyInto(partMat, headMat, partMat)
      drawFn(partMat, boxMesh, TexId.SKIN, app.skinR * 0.78f, app.skinG * 0.46f, app.skinB * 0.46f, 0.45f, 0.06f, 1f)
    }

    // --- LEFT ARM (natural swinging human arm + bent elbow + sculpted hand) ---
    val upperArmLen = 0.29f * app.heightScale
    val forearmLen = 0.26f * app.heightScale
    val leftShoulderSwing = -sinG * 28f * walkAmt
    val leftElbowBend = -(10f + 22f * walkAmt)

    Matrix.setIdentityM(shoulderMat, 0)
    Matrix.translateM(shoulderMat, 0, -0.228f * app.buildScale, 0.485f * app.heightScale, 0f)
    Matrix.rotateM(shoulderMat, 0, leftShoulderSwing, 1f, 0f, 0f)
    Matrix.rotateM(shoulderMat, 0, 7f, 0f, 0f, 1f)
    multiplyInto(shoulderMat, torsoMat, shoulderMat)

    Matrix.setIdentityM(partMat, 0)
    Matrix.scaleM(partMat, 0, 0.80f * app.buildScale, upperArmLen, 0.80f * app.buildScale)
    multiplyInto(partMat, shoulderMat, partMat)
    drawFn(partMat, limbMesh, TexId.PAPER_NOTE, app.shirtR * 0.96f, app.shirtG * 0.96f, app.shirtB * 0.96f, 0.86f, clothEm, 1f)

    Matrix.setIdentityM(elbowMat, 0)
    Matrix.translateM(elbowMat, 0, 0f, -upperArmLen, 0f)
    Matrix.rotateM(elbowMat, 0, leftElbowBend, 1f, 0f, 0f)
    multiplyInto(elbowMat, shoulderMat, elbowMat)

    Matrix.setIdentityM(partMat, 0)
    Matrix.scaleM(partMat, 0, 0.68f * app.buildScale, forearmLen, 0.68f * app.buildScale)
    multiplyInto(partMat, elbowMat, partMat)
    drawFn(partMat, limbMesh, TexId.SKIN, app.skinR, app.skinG, app.skinB, 0.62f, skinEm, 1f)

    Matrix.setIdentityM(partMat, 0)
    Matrix.translateM(partMat, 0, 0f, -forearmLen, 0f)
    multiplyInto(partMat, elbowMat, partMat)
    drawFn(partMat, handMesh, TexId.SKIN, app.skinR, app.skinG, app.skinB, 0.62f, skinEm, 1f)

    // --- RIGHT ARM (raised smoothly aiming tactical flashlight forward!) ---
    val rightShoulderAim = if (rp.flashOn) (-68f + st.pitch * 0.55f).coerceIn(-115f, -15f) else sinG * 22f * walkAmt
    val rightElbowAim = if (rp.flashOn) -18f else -(12f + 16f * walkAmt)

    Matrix.setIdentityM(shoulderMat, 0)
    Matrix.translateM(shoulderMat, 0, 0.228f * app.buildScale, 0.485f * app.heightScale, 0f)
    Matrix.rotateM(shoulderMat, 0, rightShoulderAim, 1f, 0f, 0f)
    Matrix.rotateM(shoulderMat, 0, -6f, 0f, 0f, 1f)
    multiplyInto(shoulderMat, torsoMat, shoulderMat)

    Matrix.setIdentityM(partMat, 0)
    Matrix.scaleM(partMat, 0, 0.80f * app.buildScale, upperArmLen, 0.80f * app.buildScale)
    multiplyInto(partMat, shoulderMat, partMat)
    drawFn(partMat, limbMesh, TexId.PAPER_NOTE, app.shirtR * 0.96f, app.shirtG * 0.96f, app.shirtB * 0.96f, 0.86f, clothEm, 1f)

    Matrix.setIdentityM(elbowMat, 0)
    Matrix.translateM(elbowMat, 0, 0f, -upperArmLen, 0f)
    Matrix.rotateM(elbowMat, 0, rightElbowAim, 1f, 0f, 0f)
    multiplyInto(elbowMat, shoulderMat, elbowMat)

    Matrix.setIdentityM(partMat, 0)
    Matrix.scaleM(partMat, 0, 0.68f * app.buildScale, forearmLen, 0.68f * app.buildScale)
    multiplyInto(partMat, elbowMat, partMat)
    drawFn(partMat, limbMesh, TexId.SKIN, app.skinR, app.skinG, app.skinB, 0.62f, skinEm, 1f)

    Matrix.setIdentityM(partMat, 0)
    Matrix.translateM(partMat, 0, 0f, -forearmLen, 0f)
    multiplyInto(partMat, elbowMat, partMat)
    drawFn(partMat, handMesh, TexId.SKIN, app.skinR, app.skinG, app.skinB, 0.62f, skinEm, 1f)

    // Tactical Flashlight held in right hand pointing straight out
    Matrix.setIdentityM(flashMat, 0)
    Matrix.translateM(flashMat, 0, 0f, -forearmLen - 0.03f, 0.02f)
    Matrix.rotateM(flashMat, 0, 86f, 1f, 0f, 0f)
    multiplyInto(flashMat, elbowMat, flashMat)

    Matrix.setIdentityM(partMat, 0)
    Matrix.scaleM(partMat, 0, 0.044f, 0.044f, 0.22f)
    multiplyInto(partMat, flashMat, partMat)
    drawFn(partMat, cylZMesh, TexId.FLASHLIGHT_METAL, 0.85f, 0.88f, 0.92f, 0.28f, 0.08f, 1f)

    if (rp.flashOn) {
      // Glowing lens cap
      Matrix.setIdentityM(partMat, 0)
      Matrix.translateM(partMat, 0, 0f, 0f, 0.115f)
      Matrix.scaleM(partMat, 0, 0.056f, 0.056f, 0.024f)
      multiplyInto(partMat, flashMat, partMat)
      drawFn(partMat, cylZMesh, TexId.PAPER_NOTE, 1.0f, 0.95f, 0.78f, 0.08f, 4.5f, 0.96f)

      // Soft translucent volumetric flashlight beam cone visible in dark hallways!
      GLES30.glDisable(GLES30.GL_CULL_FACE)
      GLES30.glDepthMask(false)
      Matrix.setIdentityM(partMat, 0)
      Matrix.translateM(partMat, 0, 0f, 0f, 0.12f)
      multiplyInto(partMat, flashMat, partMat)
      drawFn(partMat, beamConeMesh, TexId.PAPER_NOTE, 0.96f, 0.92f, 0.78f, 1f, 0.62f, 0.075f)
      GLES30.glDepthMask(true)
      GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    // Return exact world-space head top height for crisp floating nameplates
    return hipY + 0.95f * app.heightScale
  }

  fun pruneStalePlayers(currentPlayers: List<RoomPlayer>) {
    activeIds.clear()
    for (rp in currentPlayers) activeIds.add(rp.userId.ifEmpty { rp.id })
    animStates.keys.retainAll(activeIds)
  }

  private fun multiplyInto(out: FloatArray, parent: FloatArray, local: FloatArray) {
    val copy = local.clone()
    Matrix.multiplyMM(out, 0, parent, 0, copy, 0)
  }

  private fun createAppearance(uid: String): HumanAppearance {
    val h = (uid.hashCode() and 0x7FFFFFFF)
    val skins = listOf(
      Triple(1.06f, 0.96f, 0.90f), // fair warm
      Triple(1.00f, 0.90f, 0.80f), // olive light
      Triple(0.94f, 0.82f, 0.72f), // warm tan
      Triple(0.84f, 0.70f, 0.58f), // honey brown
      Triple(0.72f, 0.56f, 0.44f), // medium brown
      Triple(0.58f, 0.44f, 0.34f), // deep brown
    )
    val hairs = listOf(
      Triple(0.08f, 0.07f, 0.06f), // jet black
      Triple(0.18f, 0.12f, 0.08f), // dark espresso
      Triple(0.32f, 0.21f, 0.13f), // chestnut brown
      Triple(0.42f, 0.22f, 0.12f), // auburn
      Triple(0.56f, 0.46f, 0.30f), // dirty blonde
      Triple(0.46f, 0.46f, 0.48f), // silver gray
    )
    val jackets = listOf(
      Triple(0.20f, 0.32f, 0.46f), // navy jacket
      Triple(0.48f, 0.17f, 0.18f), // burgundy hoodie
      Triple(0.24f, 0.38f, 0.27f), // olive field coat
      Triple(0.18f, 0.44f, 0.46f), // clinical teal scrub
      Triple(0.34f, 0.34f, 0.37f), // charcoal jacket
      Triple(0.56f, 0.42f, 0.24f), // warm khaki coat
      Triple(0.34f, 0.22f, 0.38f), // dark plum sweater
      Triple(0.52f, 0.28f, 0.18f), // rust leather jacket
      Triple(0.72f, 0.74f, 0.76f), // doctor white coat
      Triple(0.25f, 0.36f, 0.54f), // denim blue shirt
      Triple(0.22f, 0.34f, 0.30f), // forest pine coat
      Triple(0.58f, 0.48f, 0.20f), // muted mustard
      Triple(0.40f, 0.32f, 0.26f), // mocha coat
      Triple(0.26f, 0.28f, 0.34f), // slate bomber
      Triple(0.62f, 0.56f, 0.48f), // sand trench
    )
    val pants = listOf(
      Triple(0.18f, 0.22f, 0.30f), // dark indigo jeans
      Triple(0.20f, 0.20f, 0.22f), // black trousers
      Triple(0.32f, 0.30f, 0.26f), // khaki chinos
      Triple(0.24f, 0.27f, 0.24f), // olive cargo
      Triple(0.28f, 0.30f, 0.34f), // slate denim
    )
    val shoes = listOf(
      Triple(0.14f, 0.11f, 0.09f), // dark brown leather
      Triple(0.12f, 0.12f, 0.13f), // black boots
      Triple(0.32f, 0.22f, 0.14f), // tan boots
    )

    val s = skins[h % skins.size]
    val hr = hairs[(h / 7) % hairs.size]
    val jk = jackets[(h / 13) % jackets.size]
    val pt = pants[(h / 19) % pants.size]
    val sh = shoes[(h / 29) % shoes.size]
    val heightScale = 0.94f + ((h / 37) % 12) * 0.01f // 0.94m..1.05m natural variation
    val buildScale = 0.93f + ((h / 53) % 13) * 0.01f

    return HumanAppearance(
      skinR = s.first, skinG = s.second, skinB = s.third,
      hairR = hr.first, hairG = hr.second, hairB = hr.third,
      hairStyle = (h / 11) % 3,
      shirtR = jk.first, shirtG = jk.second, shirtB = jk.third,
      pantsR = pt.first, pantsG = pt.second, pantsB = pt.third,
      shoeR = sh.first, shoeG = sh.second, shoeB = sh.third,
      heightScale = heightScale,
      buildScale = buildScale,
    )
  }
}
