package com.example.engine

import android.opengl.Matrix
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class AABB(
  val minX: Float,
  val minY: Float,
  val minZ: Float,
  val maxX: Float,
  val maxY: Float,
  val maxZ: Float,
) {
  fun containsXZ(x: Float, z: Float, radius: Float = 0f): Boolean {
    return x + radius > minX && x - radius < maxX && z + radius > minZ && z - radius < maxZ
  }

  fun intersectsRay(
    ox: Float, oy: Float, oz: Float,
    dx: Float, dy: Float, dz: Float,
    maxDist: Float,
  ): Float {
    var tMin = 0f
    var tMax = maxDist

    if (abs(dx) < 1e-6f) {
      if (ox < minX || ox > maxX) return -1f
    } else {
      var t1 = (minX - ox) / dx
      var t2 = (maxX - ox) / dx
      if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
      if (t1 > tMin) tMin = t1
      if (t2 < tMax) tMax = t2
      if (tMin > tMax) return -1f
    }

    if (abs(dy) < 1e-6f) {
      if (oy < minY || oy > maxY) return -1f
    } else {
      var t1 = (minY - oy) / dy
      var t2 = (maxY - oy) / dy
      if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
      if (t1 > tMin) tMin = t1
      if (t2 < tMax) tMax = t2
      if (tMin > tMax) return -1f
    }

    if (abs(dz) < 1e-6f) {
      if (oz < minZ || oz > maxZ) return -1f
    } else {
      var t1 = (minZ - oz) / dz
      var t2 = (maxZ - oz) / dz
      if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
      if (t1 > tMin) tMin = t1
      if (t2 < tMax) tMax = t2
      if (tMin > tMax) return -1f
    }

    return if (tMin >= 0f && tMin <= maxDist) tMin else -1f
  }
}

object GLMath {
  fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

  fun clamp(v: Float, lo: Float, hi: Float): Float = when {
    v < lo -> lo
    v > hi -> hi
    else -> v
  }

  fun smoothStep(t: Float): Float {
    val c = clamp(t, 0f, 1f)
    return c * c * (3f - 2f * c)
  }

  fun expDamp(current: Float, target: Float, lambda: Float, dt: Float): Float {
    return lerp(current, target, 1f - kotlin.math.exp((-lambda * dt).toDouble()).toFloat())
  }

  fun setLookDirection(outDir: FloatArray, yawDeg: Float, pitchDeg: Float) {
    val yaw = Math.toRadians(yawDeg.toDouble())
    val pitch = Math.toRadians(pitchDeg.toDouble())
    val cosP = cos(pitch).toFloat()
    outDir[0] = (sin(yaw) * cosP).toFloat()
    outDir[1] = sin(pitch).toFloat()
    outDir[2] = (-cos(yaw) * cosP).toFloat()
    val len = sqrt(outDir[0] * outDir[0] + outDir[1] * outDir[1] + outDir[2] * outDir[2])
    if (len > 1e-6f) {
      outDir[0] /= len
      outDir[1] /= len
      outDir[2] /= len
    }
  }

  fun setViewMatrix(
    outView: FloatArray,
    ex: Float, ey: Float, ez: Float,
    yawDeg: Float, pitchDeg: Float, rollDeg: Float,
  ) {
    val dir = FloatArray(3)
    setLookDirection(dir, yawDeg, pitchDeg)
    val rollRad = Math.toRadians(rollDeg.toDouble())
    val upX = sin(rollRad).toFloat()
    val upY = cos(rollRad).toFloat()
    // Tilt up vector roughly perpendicular to forward roll
    val rightX = cos(Math.toRadians(yawDeg.toDouble())).toFloat()
    val rightZ = sin(Math.toRadians(yawDeg.toDouble())).toFloat()
    Matrix.setLookAtM(
      outView, 0,
      ex, ey, ez,
      ex + dir[0], ey + dir[1], ez + dir[2],
      rightX * upX, upY, rightZ * upX,
    )
  }
}
