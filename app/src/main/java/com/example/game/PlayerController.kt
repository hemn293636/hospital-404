package com.example.game

import com.example.engine.AABB
import com.example.engine.GLMath
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

sealed class InteractTarget {
  object None : InteractTarget()
  data class Drawer(val drawer: WorldDrawer) : InteractTarget()
  data class Door(val door: WorldDoor) : InteractTarget()
  data class Item(val item: WorldItem) : InteractTarget()
  object Breaker : InteractTarget()
}

/**
 * First-person realistic survival horror movement physics:
 * - Smooth acceleration / friction ground movement
 * - Walking figure-8 head bob & subtle roll
 * - Sprinting speed burst + FOV kick + stamina drain + heavy footsteps
 * - Crouching / sitting smooth spring drop (to peer into low drawers & under beds)
 * - Jumping arc with gravity & velocity-scaled landing impact dip
 * - Responsive wall & closed-door sliding collision
 * - Center-reticle raycast interaction detector
 */
class PlayerController(private val world: HospitalWorld) {
  var posX = 0f
  var posY = 0f // feet Y
  var posZ = 9.2f
  var yawDeg = 0f
  var pitchDeg = -3f

  private var velX = 0f
  var velY = 0f
  private var velZ = 0f

  var eyeHeight = 1.66f
  var currentFov = 68f
  var walkPhase = 0f
  private var lastStepHalfCycle = 0

  var isGrounded = true
  var isCrouching = false
  var isSprinting = false
  var stamina = 100f
  var moveSpeedRatio = 0f

  // Camera animation offsets
  var bobOffsetX = 0f
  var bobOffsetY = 0f
  var rollDeg = 0f
  var landDip = 0f
  var scareShake = 0f

  // Input deltas for hand look-lag
  var turnDeltaYaw = 0f
  var turnDeltaPitch = 0f

  // Events polled by renderer/viewmodel
  var footstepEvent: Pair<Boolean, Boolean>? = null // sprint, crouch
  var landEventIntensity: Float = 0f

  private val playerRadius = 0.34f
  private val lookDir = FloatArray(3)

  fun reset() {
    posX = 0f; posY = 0f; posZ = 9.2f
    yawDeg = 0f; pitchDeg = -3f
    velX = 0f; velY = 0f; velZ = 0f
    eyeHeight = 1.66f; currentFov = 68f
    isGrounded = true; isCrouching = false; isSprinting = false
    stamina = 100f; walkPhase = 0f; lastStepHalfCycle = 0
    landDip = 0f; scareShake = 0f
  }

  fun applyLook(deltaYaw: Float, deltaPitch: Float, sensitivity: Float) {
    val dy = deltaYaw * sensitivity
    val dp = deltaPitch * sensitivity
    yawDeg = (yawDeg + dy) % 360f
    pitchDeg = GLMath.clamp(pitchDeg + dp, -78f, 78f)
    turnDeltaYaw = dy
    turnDeltaPitch = dp
  }

  fun jump() {
    if (isGrounded && !isCrouching) {
      velY = 4.6f
      isGrounded = false
    } else if (isCrouching) {
      isCrouching = false
    }
  }

  fun toggleCrouch() {
    isCrouching = !isCrouching
    if (isCrouching) isSprinting = false
  }

  fun update(dt: Float, inputX: Float, inputY: Float, sprintHeld: Boolean) {
    footstepEvent = null
    landEventIntensity = 0f

    val inputMag = sqrt(inputX * inputX + inputY * inputY).coerceAtMost(1f)
    val wantsSprint = (sprintHeld || inputMag > 0.92f) && inputY > 0.25f && !isCrouching && stamina > 6f
    isSprinting = wantsSprint && inputMag > 0.1f

    if (isSprinting) {
      stamina = (stamina - dt * 22f).coerceAtLeast(0f)
    } else {
      stamina = (stamina + dt * (if (inputMag < 0.1f) 24f else 11f)).coerceAtMost(100f)
    }

    val targetSpeed = when {
      isSprinting -> 5.05f
      isCrouching -> 1.65f
      else -> 2.95f
    }

    val yawRad = Math.toRadians(yawDeg.toDouble())
    val fwdX = sin(yawRad).toFloat()
    val fwdZ = -cos(yawRad).toFloat()
    val rightX = cos(yawRad).toFloat()
    val rightZ = sin(yawRad).toFloat()

    val desiredVx = (fwdX * inputY + rightX * inputX) * targetSpeed
    val desiredVz = (fwdZ * inputY + rightZ * inputX) * targetSpeed

    val accel = if (isGrounded) 13f else 4.5f
    velX = GLMath.expDamp(velX, desiredVx, accel, dt)
    velZ = GLMath.expDamp(velZ, desiredVz, accel, dt)

    // Slide collision along X then Z
    moveWithCollision(velX * dt, 0f)
    moveWithCollision(0f, velZ * dt)

    // Vertical gravity + realistic landing impact compression
    velY -= 12.8f * dt
    posY += velY * dt
    if (posY <= 0f) {
      if (!isGrounded && velY < -1.8f) {
        val impact = ((-velY) / 6.5f).coerceIn(0.2f, 1.0f)
        landDip = impact * 0.22f
        landEventIntensity = impact
      }
      posY = 0f
      velY = 0f
      isGrounded = true
    }

    // Smooth eye height transition for crouch/sit vs standing
    val targetEye = if (isCrouching) 0.96f else 1.66f
    eyeHeight = GLMath.expDamp(eyeHeight, targetEye, 10f, dt)
    landDip = GLMath.expDamp(landDip, 0f, 10f, dt)
    scareShake = GLMath.expDamp(scareShake, 0f, 5.5f, dt)

    // Dynamic FOV kick while sprinting
    val targetFov = when {
      isSprinting -> 77f
      isCrouching -> 64f
      else -> 68f
    }
    currentFov = GLMath.expDamp(currentFov, targetFov, 7f, dt)

    // Rhythmic walk/sprint head bob & synced footstep audio events
    val horizSpeed = sqrt(velX * velX + velZ * velZ)
    moveSpeedRatio = (horizSpeed / 3.0f).coerceIn(0f, 1.5f)
    if (isGrounded && horizSpeed > 0.28f) {
      val freq = when {
        isSprinting -> 11.8f
        isCrouching -> 5.2f
        else -> 7.8f
      }
      walkPhase += dt * freq
      val ampY = when {
        isSprinting -> 0.088f
        isCrouching -> 0.025f
        else -> 0.048f
      }
      val ampX = ampY * 0.72f
      bobOffsetY = GLMath.expDamp(bobOffsetY, abs(sin(walkPhase)) * ampY, 16f, dt)
      bobOffsetX = GLMath.expDamp(bobOffsetX, cos(walkPhase) * ampX, 16f, dt)
      val targetRoll = -inputX * 1.4f + cos(walkPhase) * (if (isSprinting) 2.2f else 0.75f)
      rollDeg = GLMath.expDamp(rollDeg, targetRoll, 9f, dt)

      val halfCycle = (walkPhase / Math.PI.toFloat()).toInt()
      if (halfCycle != lastStepHalfCycle) {
        lastStepHalfCycle = halfCycle
        footstepEvent = Pair(isSprinting, isCrouching)
      }
    } else {
      bobOffsetY = GLMath.expDamp(bobOffsetY, 0f, 10f, dt)
      bobOffsetX = GLMath.expDamp(bobOffsetX, 0f, 10f, dt)
      rollDeg = GLMath.expDamp(rollDeg, -inputX * 1.0f, 8f, dt)
    }

    // Decay turn delta after frame read
    turnDeltaYaw = GLMath.expDamp(turnDeltaYaw, 0f, 18f, dt)
    turnDeltaPitch = GLMath.expDamp(turnDeltaPitch, 0f, 18f, dt)
  }

  private fun moveWithCollision(dx: Float, dz: Float) {
    val nx = posX + dx
    val nz = posZ + dz
    val footMinY = posY + 0.1f
    val headMaxY = posY + eyeHeight + 0.12f

    var blocked = false
    for (box in world.boxes) {
      val col = box.collider ?: continue
      if (col.maxY < footMinY || col.minY > headMaxY) continue
      if (col.containsXZ(nx, nz, playerRadius)) {
        blocked = true
        break
      }
    }
    if (!blocked) {
      for (door in world.doors) {
        if (!door.blocksPlayer()) continue
        if (door.hitBox().containsXZ(nx, nz, playerRadius * 0.85f)) {
          blocked = true
          break
        }
      }
    }
    if (!blocked) {
      posX = nx
      posZ = nz
    }
  }

  fun eyePosition(): Triple<Float, Float, Float> {
    val shakeX = if (scareShake > 0.01f) sin(walkPhase * 19f + posZ * 31f) * scareShake * 0.04f else 0f
    val shakeY = if (scareShake > 0.01f) cos(walkPhase * 23f + posX * 27f) * scareShake * 0.03f else 0f
    return Triple(
      posX + bobOffsetX + shakeX,
      posY + eyeHeight + bobOffsetY - landDip + shakeY,
      posZ,
    )
  }

  fun findInteractTarget(): InteractTarget {
    val (ox, oy, oz) = eyePosition()
    GLMath.setLookDirection(lookDir, yawDeg, pitchDeg)
    val dx = lookDir[0]; val dy = lookDir[1]; val dz = lookDir[2]
    val reach = 2.85f

    var bestDist = reach
    var bestTarget: InteractTarget = InteractTarget.None

    // Priority 1: Visible collectible items (keys inside open drawers, notes, batteries, crowbar!)
    for (item in world.items) {
      if (!item.isVisible(world.drawersById)) continue
      val d = item.hitBox(world.drawersById).intersectsRay(ox, oy, oz, dx, dy, dz, bestDist)
      if (d > 0f && d < bestDist) {
        bestDist = d
        bestTarget = InteractTarget.Item(item)
      }
    }

    // Priority 2: Drawers (pull open / push closed!)
    for (dr in world.drawers) {
      val d = dr.hitBox().intersectsRay(ox, oy, oz, dx, dy, dz, bestDist)
      if (d > 0f && d < bestDist) {
        bestDist = d
        bestTarget = InteractTarget.Drawer(dr)
      }
    }

    // Priority 3: Doors
    for (door in world.doors) {
      val d = door.hitBox().intersectsRay(ox, oy, oz, dx, dy, dz, bestDist)
      if (d > 0f && d < bestDist) {
        bestDist = d
        bestTarget = InteractTarget.Door(door)
      }
    }

    // Priority 4: Electrical Breaker Panel
    val bd = world.breaker.hitBox().intersectsRay(ox, oy, oz, dx, dy, dz, bestDist)
    if (bd > 0f && bd < bestDist) {
      bestTarget = InteractTarget.Breaker
    }

    return bestTarget
  }
}
