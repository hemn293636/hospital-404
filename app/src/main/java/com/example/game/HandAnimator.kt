package com.example.game

import com.example.engine.GLMath
import kotlin.math.cos
import kotlin.math.sin

enum class HandAction {
  NONE,
  PULL_DRAWER,
  PUSH_DOOR,
  GRAB_ITEM,
  UNLOCK_KEY,
  PRY_CROWBAR,
  USE_MEDKIT,
  TOGGLE_FLASH,
  SCARE_RECOIL,
}

data class HandPose(
  var x: Float = 0f,
  var y: Float = 0f,
  var z: Float = 0f,
  var rotX: Float = 0f, // pitch deg
  var rotY: Float = 0f, // yaw deg
  var rotZ: Float = 0f, // roll deg
  var fingerCurl: Float = 0.65f,
  var thumbPress: Float = 0f,
)

/**
 * Drives realistic articulated first-person Left and Right arms/hands in view-space.
 * Syncs with walking figure-8 bob, sprinting pump, crouching brace, jump/land inertia,
 * look-lag sway, and physical drawer pulling, door pushing, flashlight thumb clicking,
 * key twisting, crowbar prying, and apparition scare recoil.
 */
class HandAnimator {
  val right = HandPose()
  val left = HandPose()

  private var time = 0f
  private var action = HandAction.NONE
  private var actionTimer = 0f
  private var actionDuration = 0.5f

  // Smooth inertia state (look-lag)
  private var lagYaw = 0f
  private var lagPitch = 0f
  private var crouchBlend = 0f
  private var sprintBlend = 0f
  private var moveBlend = 0f
  private var landRecoil = 0f
  private var slotSwapDip = 0f
  private var lastSlot = HandSlot.FLASHLIGHT

  fun triggerAction(newAction: HandAction, duration: Float = 0.52f) {
    action = newAction
    actionTimer = 0f
    actionDuration = duration.coerceAtLeast(0.18f)
  }

  fun onLand(impact: Float) {
    landRecoil = (landRecoil + impact * 0.085f).coerceAtMost(0.11f)
  }

  fun update(
    dt: Float,
    moveSpeedRatio: Float,
    isSprinting: Boolean,
    isCrouching: Boolean,
    isGrounded: Boolean,
    verticalVel: Float,
    turnDeltaYaw: Float,
    turnDeltaPitch: Float,
    walkPhase: Float,
    slot: HandSlot,
    flashlightOn: Boolean,
  ) {
    time += dt

    if (slot != lastSlot) {
      slotSwapDip = 0.24f
      lastSlot = slot
    }
    slotSwapDip = GLMath.expDamp(slotSwapDip, 0f, 11f, dt)
    landRecoil = GLMath.expDamp(landRecoil, 0f, 9f, dt)

    moveBlend = GLMath.expDamp(moveBlend, moveSpeedRatio.coerceIn(0f, 1f), 9f, dt)
    sprintBlend = GLMath.expDamp(sprintBlend, if (isSprinting) 1f else 0f, 8f, dt)
    crouchBlend = GLMath.expDamp(crouchBlend, if (isCrouching) 1f else 0f, 8f, dt)

    // Look inertia lag: hands slightly trail rapid camera turns for heavy physical weight
    lagYaw = GLMath.expDamp(lagYaw, GLMath.clamp(-turnDeltaYaw * 0.012f, -0.06f, 0.06f), 12f, dt)
    lagPitch = GLMath.expDamp(lagPitch, GLMath.clamp(-turnDeltaPitch * 0.010f, -0.05f, 0.05f), 12f, dt)

    // Base breathing motion
    val breathY = sin(time * 1.9f) * 0.008f
    val breathX = cos(time * 0.95f) * 0.004f

    // Rhythmic walk figure-8 bob + energetic sprint arm pump
    val walkBobX = sin(walkPhase) * (0.016f * moveBlend + 0.032f * sprintBlend)
    val walkBobY = kotlin.math.abs(cos(walkPhase)) * (0.018f * moveBlend + 0.036f * sprintBlend)
    val airTilt = if (!isGrounded) GLMath.clamp(-verticalVel * 3.0f, -14f, 14f) else 0f
    val airY = if (!isGrounded) GLMath.clamp(-verticalVel * 0.012f, -0.045f, 0.045f) else 0f

    // --- RIGHT HAND (holds flashlight / key / crowbar / medkit / note) ---
    var rx = 0.27f + breathX + walkBobX + lagYaw - crouchBlend * 0.04f - sprintBlend * 0.05f
    var ry = -0.25f + breathY - walkBobY + lagPitch - crouchBlend * 0.055f - landRecoil - slotSwapDip + airY
    var rz = -0.44f + sprintBlend * 0.06f + crouchBlend * 0.03f
    var rRotX = -3f + airTilt - landRecoil * 140f - sprintBlend * 14f
    var rRotY = -6f + lagYaw * 160f + sprintBlend * 18f
    var rRotZ = -4f + sin(walkPhase) * (3.5f * moveBlend + 8f * sprintBlend)
    var rCurl = if (slot == HandSlot.NOTE) 0.35f else 0.78f
    var rThumb = if (flashlightOn) 0.15f else 0f

    // --- LEFT HAND (resting / balancing / pumping / realistic interaction hand!) ---
    // Enters view dynamically during sprint, crouch brace, jumping, and all interactions
    var lx = -0.29f - breathX - walkBobX * 1.1f + lagYaw * 0.8f
    var ly = -0.48f + sprintBlend * 0.20f + crouchBlend * 0.11f + (if (!isGrounded) 0.10f else 0f) +
      walkBobY * 0.9f + breathY - landRecoil * 0.8f + airY
    var lz = -0.42f + sprintBlend * 0.04f
    var lRotX = 14f + airTilt * 1.1f - sprintBlend * 22f
    var lRotY = 12f + lagYaw * 120f
    var lRotZ = 8f - sin(walkPhase) * (4f * moveBlend + 9f * sprintBlend)
    var lCurl = 0.42f + sprintBlend * 0.38f

    // Active interaction animation choreography
    if (action != HandAction.NONE) {
      actionTimer += dt
      val p = (actionTimer / actionDuration).coerceIn(0f, 1f)
      when (action) {
        HandAction.PULL_DRAWER -> {
          // Reach out -> grab handle -> curl fingers -> pull backward realistically -> release
          val reach = when {
            p < 0.32f -> GLMath.smoothStep(p / 0.32f)
            p < 0.78f -> 1f - GLMath.smoothStep((p - 0.32f) / 0.46f) * 0.82f
            else -> 0.18f * (1f - GLMath.smoothStep((p - 0.78f) / 0.22f))
          }
          val lift = sin(p * Math.PI).toFloat()
          lx = GLMath.lerp(lx, -0.06f, lift * 0.85f)
          ly = GLMath.lerp(ly, -0.17f, lift * 0.92f)
          lz = GLMath.lerp(lz, -0.68f, reach)
          lRotX = GLMath.lerp(lRotX, -18f, lift)
          lRotY = GLMath.lerp(lRotY, 2f, lift)
          lCurl = if (p in 0.26f..0.76f) 0.96f else 0.30f
          // Slight stabilizing dip on right flashlight hand to focus beam onto drawer interior!
          ry += sin(p * Math.PI).toFloat() * 0.02f
          rRotX -= sin(p * Math.PI).toFloat() * 8f
        }
        HandAction.PUSH_DOOR -> {
          // Left palm presses forward against door handle, twists wrist down, pushes out
          val push = sin(p * Math.PI).toFloat()
          lx = GLMath.lerp(lx, -0.04f, push * 0.82f)
          ly = GLMath.lerp(ly, -0.14f, push * 0.90f)
          lz = GLMath.lerp(lz, -0.72f, push)
          lRotX = GLMath.lerp(lRotX, -6f, push)
          lRotZ = GLMath.lerp(lRotZ, -22f * push, push) // twist handle!
          lCurl = 0.22f
        }
        HandAction.GRAB_ITEM -> {
          // Quick forward dart, open palm closing onto item, pull back toward chest
          val grab = sin(p * Math.PI).toFloat()
          lx = GLMath.lerp(lx, -0.02f, grab * 0.9f)
          ly = GLMath.lerp(ly, -0.18f, grab * 0.95f)
          lz = GLMath.lerp(lz, -0.66f, grab)
          lRotX = GLMath.lerp(lRotX, -12f, grab)
          lCurl = if (p > 0.45f) 0.95f else 0.15f
        }
        HandAction.UNLOCK_KEY -> {
          // Right hand moves brass key straight into lock and twists 90 degrees!
          val thrust = sin(p * Math.PI).toFloat()
          rx = GLMath.lerp(rx, 0.03f, thrust * 0.88f)
          ry = GLMath.lerp(ry, -0.12f, thrust * 0.85f)
          rz = GLMath.lerp(rz, -0.64f, thrust)
          val twist = if (p in 0.35f..0.75f) sin(((p - 0.35f) / 0.40f) * Math.PI).toFloat() * 88f else 0f
          rRotZ += twist
          rCurl = 0.85f
        }
        HandAction.PRY_CROWBAR -> {
          // Heavy windup back -> violent pry swing forward
          val swing = if (p < 0.35f) -GLMath.smoothStep(p / 0.35f) else sin(((p - 0.35f) / 0.65f) * Math.PI).toFloat() * 1.4f
          ry += swing * 0.07f
          rz -= swing * 0.16f
          rRotX += swing * -38f
          rRotZ += swing * 18f
        }
        HandAction.USE_MEDKIT -> {
          // Raise bottle toward camera to calm nerves & restore health
          val lift = sin(p * Math.PI).toFloat()
          rx = GLMath.lerp(rx, 0.08f, lift * 0.8f)
          ry = GLMath.lerp(ry, -0.06f, lift * 0.9f)
          rz = GLMath.lerp(rz, -0.32f, lift * 0.6f)
          rRotX += lift * 42f
        }
        HandAction.TOGGLE_FLASH -> {
          // Thumb visibly presses flashlight side switch + subtle click dip
          val tap = sin(p * Math.PI).toFloat()
          rThumb = tap
          ry -= tap * 0.015f
          rRotX -= tap * 6f
        }
        HandAction.SCARE_RECOIL -> {
          // Both hands jerk back/up defensively during apparition shock!
          val jerk = sin(p * Math.PI).toFloat()
          rx += jerk * 0.06f
          ry += jerk * 0.08f
          rz += jerk * 0.08f
          rRotX += jerk * 22f
          lx = GLMath.lerp(lx, -0.18f, jerk * 0.85f)
          ly = GLMath.lerp(ly, -0.14f, jerk * 0.95f)
          lz = GLMath.lerp(lz, -0.34f, jerk * 0.6f)
          lRotX -= jerk * 26f
          lCurl = 0.15f
        }
        HandAction.NONE -> {}
      }
      if (actionTimer >= actionDuration) {
        action = HandAction.NONE
      }
    }

    right.x = rx; right.y = ry; right.z = rz
    right.rotX = rRotX; right.rotY = rRotY; right.rotZ = rRotZ
    right.fingerCurl = rCurl; right.thumbPress = rThumb

    left.x = lx; left.y = ly; left.z = lz
    left.rotX = lRotX; left.rotY = lRotY; left.rotZ = lRotZ
    left.fingerCurl = lCurl; left.thumbPress = 0f
  }
}
