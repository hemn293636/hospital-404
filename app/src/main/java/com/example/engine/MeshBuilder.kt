package com.example.engine

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight indexed VAO/VBO GPU mesh wrapper.
 * Vertex layout: pos(3) + normal(3) + uv(2) = 8 floats (32 bytes stride).
 */
class GpuMesh(
  val vao: Int,
  val vbo: Int,
  val ibo: Int,
  val indexCount: Int,
) {
  fun draw() {
    GLES30.glBindVertexArray(vao)
    GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
  }

  fun release() {
    GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
    GLES30.glDeleteBuffers(2, intArrayOf(vbo, ibo), 0)
  }
}

class MeshBuilder {
  private val verts = ArrayList<Float>(512)
  private val indices = ArrayList<Int>(256)

  fun addQuad(
    x0: Float, y0: Float, z0: Float,
    x1: Float, y1: Float, z1: Float,
    x2: Float, y2: Float, z2: Float,
    x3: Float, y3: Float, z3: Float,
    nx: Float, ny: Float, nz: Float,
    u0: Float = 0f, v0: Float = 0f,
    u1: Float = 1f, v1: Float = 1f,
  ) {
    val base = verts.size / 8
    pushVert(x0, y0, z0, nx, ny, nz, u0, v1)
    pushVert(x1, y1, z1, nx, ny, nz, u1, v1)
    pushVert(x2, y2, z2, nx, ny, nz, u1, v0)
    pushVert(x3, y3, z3, nx, ny, nz, u0, v0)
    indices.add(base); indices.add(base + 1); indices.add(base + 2)
    indices.add(base); indices.add(base + 2); indices.add(base + 3)
  }

  fun addBox(
    cx: Float, cy: Float, cz: Float,
    sx: Float, sy: Float, sz: Float,
    uvScaleX: Float = 1f,
    uvScaleY: Float = 1f,
    uvScaleZ: Float = 1f,
    skipTop: Boolean = false,
    skipBottom: Boolean = false,
  ) {
    val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
    val x0 = cx - hx; val x1 = cx + hx
    val y0 = cy - hy; val y1 = cy + hy
    val z0 = cz - hz; val z1 = cz + hz

    // Front (+Z)
    addQuad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0f, 0f, 1f, 0f, 0f, sx * uvScaleX, sy * uvScaleY)
    // Back (-Z)
    addQuad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0f, 0f, -1f, 0f, 0f, sx * uvScaleX, sy * uvScaleY)
    // Left (-X)
    addQuad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1f, 0f, 0f, 0f, 0f, sz * uvScaleZ, sy * uvScaleY)
    // Right (+X)
    addQuad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1f, 0f, 0f, 0f, 0f, sz * uvScaleZ, sy * uvScaleY)
    // Top (+Y)
    if (!skipTop) {
      addQuad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0f, 1f, 0f, 0f, 0f, sx * uvScaleX, sz * uvScaleZ)
    }
    // Bottom (-Y)
    if (!skipBottom) {
      addQuad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0f, -1f, 0f, 0f, 0f, sx * uvScaleX, sz * uvScaleZ)
    }
  }

  /** Creates an open-top hollow drawer tray so players can look right inside and grab keys! */
  fun addHollowDrawerTray(w: Float, h: Float, d: Float, thick: Float = 0.025f) {
    // Bottom slab
    addBox(0f, -h * 0.5f + thick * 0.5f, 0f, w, thick, d)
    // Front face (+Z) slightly thicker
    addBox(0f, 0f, d * 0.5f - thick * 0.6f, w + 0.02f, h + 0.01f, thick * 1.4f)
    // Back face (-Z)
    addBox(0f, 0f, -d * 0.5f + thick * 0.5f, w, h, thick)
    // Left side
    addBox(-w * 0.5f + thick * 0.5f, 0f, 0f, thick, h, d)
    // Right side
    addBox(w * 0.5f - thick * 0.5f, 0f, 0f, thick, h, d)
    // Brass/metal handle bar on front face
    addBox(0f, 0.0f, d * 0.5f + 0.032f, minOf(w * 0.42f, 0.18f), 0.028f, 0.026f)
  }

  fun addCylinder(
    cx: Float, cy: Float, cz: Float,
    radiusTop: Float, radiusBottom: Float,
    height: Float,
    segments: Int = 14,
    alongZ: Boolean = false,
  ) {
    val half = height * 0.5f
    val baseIdx = verts.size / 8
    for (i in 0..segments) {
      val t = i.toFloat() / segments.toFloat()
      val ang = t * Math.PI.toFloat() * 2f
      val ca = cos(ang); val sa = sin(ang)
      if (alongZ) {
        pushVert(cx + ca * radiusBottom, cy + sa * radiusBottom, cz - half, ca, sa, 0f, t, 0f)
        pushVert(cx + ca * radiusTop, cy + sa * radiusTop, cz + half, ca, sa, 0f, t, 1f)
      } else {
        pushVert(cx + ca * radiusBottom, cy - half, cz + sa * radiusBottom, ca, 0f, sa, t, 0f)
        pushVert(cx + ca * radiusTop, cy + half, cz + sa * radiusTop, ca, 0f, sa, t, 1f)
      }
    }
    for (i in 0 until segments) {
      val a = baseIdx + i * 2
      indices.add(a); indices.add(a + 2); indices.add(a + 1)
      indices.add(a + 1); indices.add(a + 2); indices.add(a + 3)
    }
    // End caps
    val topCenter = verts.size / 8
    if (alongZ) {
      pushVert(cx, cy, cz + half, 0f, 0f, 1f, 0.5f, 0.5f)
      for (i in 0..segments) {
        val a = (i.toFloat() / segments) * Math.PI.toFloat() * 2f
        pushVert(cx + cos(a) * radiusTop, cy + sin(a) * radiusTop, cz + half, 0f, 0f, 1f, 0.5f + cos(a) * 0.5f, 0.5f + sin(a) * 0.5f)
      }
      for (i in 0 until segments) {
        indices.add(topCenter); indices.add(topCenter + 1 + i); indices.add(topCenter + 2 + i)
      }
      val botCenter = verts.size / 8
      pushVert(cx, cy, cz - half, 0f, 0f, -1f, 0.5f, 0.5f)
      for (i in 0..segments) {
        val a = (i.toFloat() / segments) * Math.PI.toFloat() * 2f
        pushVert(cx + cos(a) * radiusBottom, cy + sin(a) * radiusBottom, cz - half, 0f, 0f, -1f, 0.5f + cos(a) * 0.5f, 0.5f + sin(a) * 0.5f)
      }
      for (i in 0 until segments) {
        indices.add(botCenter); indices.add(botCenter + 2 + i); indices.add(botCenter + 1 + i)
      }
    } else {
      pushVert(cx, cy + half, cz, 0f, 1f, 0f, 0.5f, 0.5f)
      for (i in 0..segments) {
        val a = (i.toFloat() / segments) * Math.PI.toFloat() * 2f
        pushVert(cx + cos(a) * radiusTop, cy + half, cz + sin(a) * radiusTop, 0f, 1f, 0f, 0.5f + cos(a) * 0.5f, 0.5f + sin(a) * 0.5f)
      }
      for (i in 0 until segments) {
        indices.add(topCenter); indices.add(topCenter + 2 + i); indices.add(topCenter + 1 + i)
      }
    }
  }

  /**
   * Smooth outward-facing ellipsoid with analytical normals for organic human forms
   * (cranium, cheeks, shoulders, joints, hands, contoured torso caps).
   */
  fun addEllipsoid(
    cx: Float, cy: Float, cz: Float,
    rx: Float, ry: Float, rz: Float,
    latSegs: Int = 10,
    lonSegs: Int = 14,
  ) {
    val base = verts.size / 8
    for (j in 0..latSegs) {
      val v = j.toFloat() / latSegs.toFloat()
      val phi = (v - 0.5f) * Math.PI.toFloat()
      val cosPhi = cos(phi)
      val sinPhi = sin(phi)
      for (i in 0..lonSegs) {
        val u = i.toFloat() / lonSegs.toFloat()
        val theta = u * Math.PI.toFloat() * 2f
        val nxRaw = sin(theta) * cosPhi
        val nyRaw = sinPhi
        val nzRaw = cos(theta) * cosPhi
        val x = cx + nxRaw * rx
        val y = cy + nyRaw * ry
        val z = cz + nzRaw * rz
        // Ellipsoid normal scaled by inverse squared radii
        val gx = nxRaw / maxOf(rx, 0.001f)
        val gy = nyRaw / maxOf(ry, 0.001f)
        val gz = nzRaw / maxOf(rz, 0.001f)
        val invLen = 1f / kotlin.math.sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(0.0001f)
        pushVert(x, y, z, gx * invLen, gy * invLen, gz * invLen, u, 1f - v)
      }
    }
    val stride = lonSegs + 1
    for (j in 0 until latSegs) {
      for (i in 0 until lonSegs) {
        val a = base + j * stride + i
        val b = a + 1
        val c = a + stride + 1
        val d = a + stride
        indices.add(a); indices.add(b); indices.add(c)
        indices.add(a); indices.add(c); indices.add(d)
      }
    }
  }

  /**
   * Rotates a (y, rx, rz) elliptical cross-section profile around the Y axis to sculpt
   * realistic anatomical torsos, heads, necks, waists, thighs, and calves.
   */
  fun addSculptedLathe(
    cx: Float, cy: Float, cz: Float,
    rings: List<Triple<Float, Float, Float>>, // (yOffset, radiusX, radiusZ)
    segments: Int = 14,
  ) {
    if (rings.size < 2) return
    val base = verts.size / 8
    val ringCount = rings.size
    for (j in 0 until ringCount) {
      val (yOff, rx, rz) = rings[j]
      val prev = rings[(j - 1).coerceAtLeast(0)]
      val next = rings[(j + 1).coerceAtMost(ringCount - 1)]
      val dy = (next.first - prev.first).coerceAtLeast(0.001f)
      val dr = ((next.second + next.third) - (prev.second + prev.third)) * 0.5f
      val slopeY = -dr / dy
      val v = j.toFloat() / (ringCount - 1).toFloat()
      for (i in 0..segments) {
        val u = i.toFloat() / segments.toFloat()
        val theta = u * Math.PI.toFloat() * 2f
        val st = sin(theta)
        val ct = cos(theta)
        val x = cx + st * rx
        val y = cy + yOff
        val z = cz + ct * rz
        val nx = st
        val ny = slopeY
        val nz = ct
        val invLen = 1f / kotlin.math.sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
        pushVert(x, y, z, nx * invLen, ny * invLen, nz * invLen, u, 1f - v)
      }
    }
    val stride = segments + 1
    for (j in 0 until ringCount - 1) {
      for (i in 0 until segments) {
        val a = base + j * stride + i
        val b = a + 1
        val c = a + stride + 1
        val d = a + stride
        indices.add(a); indices.add(b); indices.add(c)
        indices.add(a); indices.add(c); indices.add(d)
      }
    }
  }

  private fun pushVert(
    x: Float, y: Float, z: Float,
    nx: Float, ny: Float, nz: Float,
    u: Float, v: Float,
  ) {
    verts.add(x); verts.add(y); verts.add(z)
    verts.add(nx); verts.add(ny); verts.add(nz)
    verts.add(u); verts.add(v)
  }

  fun build(): GpuMesh {
    val vArr = FloatArray(verts.size)
    for (i in verts.indices) vArr[i] = verts[i]
    val iArr = IntArray(indices.size)
    for (i in indices.indices) iArr[i] = indices[i]

    val vBuf = ByteBuffer.allocateDirect(vArr.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    vBuf.put(vArr).position(0)
    val iBuf = ByteBuffer.allocateDirect(iArr.size * 4).order(ByteOrder.nativeOrder()).asIntBuffer()
    iBuf.put(iArr).position(0)

    val vaoIds = IntArray(1)
    GLES30.glGenVertexArrays(1, vaoIds, 0)
    val vao = vaoIds[0]
    val bufIds = IntArray(2)
    GLES30.glGenBuffers(2, bufIds, 0)
    val vbo = bufIds[0]
    val ibo = bufIds[1]

    GLES30.glBindVertexArray(vao)
    GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
    GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vArr.size * 4, vBuf, GLES30.GL_STATIC_DRAW)

    GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
    GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, iArr.size * 4, iBuf, GLES30.GL_STATIC_DRAW)

    val stride = 8 * 4
    GLES30.glEnableVertexAttribArray(0)
    GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
    GLES30.glEnableVertexAttribArray(1)
    GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
    GLES30.glEnableVertexAttribArray(2)
    GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)
    GLES30.glBindVertexArray(0)

    return GpuMesh(vao, vbo, ibo, iArr.size)
  }

  companion object {
    fun unitBox(): GpuMesh {
      val mb = MeshBuilder()
      mb.addBox(0f, 0f, 0f, 1f, 1f, 1f)
      return mb.build()
    }

    fun unitCylinder(alongZ: Boolean = false, segments: Int = 14): GpuMesh {
      val mb = MeshBuilder()
      mb.addCylinder(0f, 0f, 0f, 0.5f, 0.5f, 1f, segments, alongZ)
      return mb.build()
    }

    fun apparitionFigure(): GpuMesh {
      val mb = MeshBuilder()
      // Tall, terrifying twisted hospital monster silhouette (2.25m tall)
      mb.addCylinder(0f, 0.52f, 0f, 0.16f, 0.42f, 1.05f, 10, false) // tattered lower shroud
      // Jagged spinal column / hunched gaunt ribcage torso
      mb.addBox(0f, 1.24f, 0.04f, 0.34f, 0.62f, 0.18f)
      mb.addBox(0f, 1.12f, 0.11f, 0.28f, 0.055f, 0.08f) // rib 1
      mb.addBox(0f, 1.24f, 0.12f, 0.32f, 0.055f, 0.08f) // rib 2
      mb.addBox(0f, 1.36f, 0.11f, 0.30f, 0.055f, 0.08f) // rib 3
      mb.addBox(0f, 1.56f, 0.07f, 0.56f, 0.14f, 0.18f) // jagged bony wide shoulders
      // Hunched crooked neck & elongated screaming skull tilted forward
      mb.addCylinder(0f, 1.72f, 0.11f, 0.06f, 0.08f, 0.24f, 8, false)
      mb.addBox(0f, 1.94f, 0.16f, 0.22f, 0.32f, 0.24f)
      // Unnaturally long reaching arms ending in three-pronged razor claws!
      for (side in listOf(-1f, 1f)) {
        val ax = 0.32f * side
        mb.addCylinder(ax, 1.18f, 0.16f, 0.055f, 0.036f, 0.88f, 8, false)
        // Forearms bent toward viewer
        mb.addBox(ax, 0.78f, 0.32f, 0.06f, 0.06f, 0.42f)
        // Three long claws per hand
        for (c in -1..1) {
          mb.addBox(ax + c * 0.026f, 0.75f, 0.58f, 0.015f, 0.015f, 0.22f)
        }
      }
      // Subtle horned / spiked hair silhouette crest
      mb.addBox(-0.10f, 2.13f, 0.14f, 0.045f, 0.16f, 0.045f)
      mb.addBox(0.10f, 2.13f, 0.14f, 0.045f, 0.16f, 0.045f)
      return mb.build()
    }

    /** Anatomically sculpted human head with contoured jawline, ears, nose bridge, and smooth cranium. */
    fun humanHead(): GpuMesh {
      val mb = MeshBuilder()
      // Sculpted neck base tapering smoothly into jawline
      mb.addSculptedLathe(
        0f, 0f, 0f,
        listOf(
          Triple(0.00f, 0.058f, 0.056f),
          Triple(0.06f, 0.052f, 0.052f),
          Triple(0.09f, 0.064f, 0.072f), // jawline underside
          Triple(0.13f, 0.081f, 0.095f), // lower cheeks / jaw
          Triple(0.19f, 0.092f, 0.104f), // cheekbones
          Triple(0.25f, 0.095f, 0.106f), // brow / temples
          Triple(0.30f, 0.080f, 0.092f), // upper forehead
          Triple(0.33f, 0.036f, 0.042f), // crown taper
          Triple(0.34f, 0.002f, 0.002f), // closed top
        ),
        segments = 16,
      )
      // Subtle sculpted chin projection
      mb.addEllipsoid(0f, 0.108f, 0.072f, 0.036f, 0.026f, 0.028f, 6, 10)
      // Natural nose bridge + tip
      mb.addEllipsoid(0f, 0.175f, 0.102f, 0.017f, 0.030f, 0.024f, 6, 8)
      mb.addEllipsoid(0f, 0.158f, 0.114f, 0.019f, 0.013f, 0.016f, 5, 8)
      // Left & right ears
      mb.addEllipsoid(-0.095f, 0.188f, -0.004f, 0.014f, 0.032f, 0.022f, 6, 8)
      mb.addEllipsoid(0.095f, 0.188f, -0.004f, 0.014f, 0.032f, 0.022f, 6, 8)
      return mb.build()
    }

    /** 3 distinct realistic hair silhouettes (0=short crop, 1=parted fuller, 2=shoulder length). */
    fun humanHair(style: Int): GpuMesh {
      val mb = MeshBuilder()
      when (style % 3) {
        0 -> {
          // Short clean tapered hair cap
          mb.addEllipsoid(0f, 0.258f, -0.012f, 0.099f, 0.088f, 0.110f, 8, 14)
          mb.addEllipsoid(0f, 0.230f, -0.056f, 0.092f, 0.068f, 0.062f, 6, 12)
          mb.addEllipsoid(0f, 0.285f, 0.048f, 0.072f, 0.038f, 0.048f, 6, 10)
        }
        1 -> {
          // Fuller wavy hair with side sweeps
          mb.addEllipsoid(0f, 0.264f, -0.014f, 0.106f, 0.096f, 0.118f, 8, 14)
          mb.addEllipsoid(-0.074f, 0.228f, 0.022f, 0.042f, 0.066f, 0.056f, 6, 10)
          mb.addEllipsoid(0.074f, 0.228f, 0.022f, 0.042f, 0.066f, 0.056f, 6, 10)
          mb.addEllipsoid(0f, 0.224f, -0.066f, 0.098f, 0.084f, 0.068f, 6, 12)
          mb.addEllipsoid(0.024f, 0.302f, 0.042f, 0.068f, 0.036f, 0.058f, 6, 10)
        }
        else -> {
          // Longer swept hair / back length silhouette
          mb.addEllipsoid(0f, 0.262f, -0.016f, 0.108f, 0.096f, 0.116f, 8, 14)
          mb.addEllipsoid(-0.084f, 0.190f, -0.018f, 0.038f, 0.118f, 0.072f, 7, 10)
          mb.addEllipsoid(0.084f, 0.190f, -0.018f, 0.038f, 0.118f, 0.072f, 7, 10)
          mb.addEllipsoid(0f, 0.145f, -0.084f, 0.102f, 0.165f, 0.058f, 8, 12)
        }
      }
      return mb.build()
    }

    /** Sculpted human upper body (jacket/shirt torso with broad rounded shoulders, chest, waist, and collar). */
    fun humanTorso(): GpuMesh {
      val mb = MeshBuilder()
      mb.addSculptedLathe(
        0f, 0f, 0f,
        listOf(
          Triple(0.00f, 0.168f, 0.108f), // hem around waist
          Triple(0.09f, 0.156f, 0.104f), // natural waist taper
          Triple(0.24f, 0.178f, 0.118f), // lower ribcage
          Triple(0.38f, 0.206f, 0.132f), // full chest
          Triple(0.49f, 0.228f, 0.118f), // broad shoulders
          Triple(0.55f, 0.180f, 0.092f), // trapezius slope
          Triple(0.58f, 0.082f, 0.076f), // collar rim
          Triple(0.59f, 0.002f, 0.002f),
        ),
        segments = 16,
      )
      // Soft rounded deltoid shoulder caps
      mb.addEllipsoid(-0.208f, 0.478f, 0f, 0.068f, 0.072f, 0.070f, 7, 10)
      mb.addEllipsoid(0.208f, 0.478f, 0f, 0.068f, 0.072f, 0.070f, 7, 10)
      // Jacket collar fold
      mb.addEllipsoid(0f, 0.562f, -0.01f, 0.088f, 0.030f, 0.082f, 6, 12)
      return mb.build()
    }

    /** Natural pelvis/hip block connecting waist smoothly into left & right thighs. */
    fun humanPelvis(): GpuMesh {
      val mb = MeshBuilder()
      mb.addSculptedLathe(
        0f, 0f, 0f,
        listOf(
          Triple(0.00f, 0.145f, 0.098f),
          Triple(0.06f, 0.174f, 0.118f),
          Triple(0.14f, 0.178f, 0.116f),
          Triple(0.18f, 0.164f, 0.106f),
          Triple(0.19f, 0.002f, 0.002f),
        ),
        segments = 14,
      )
      return mb.build()
    }

    /**
     * Unit tapered organic limb pivoting at origin (0,0,0) and hanging DOWN -Y to y = -1.0.
     * Reused for upper arms, forearms, thighs, and calves with smooth elbow/knee joint caps!
     */
    fun humanLimb(): GpuMesh {
      val mb = MeshBuilder()
      // Rounded joint cap at pivot origin
      mb.addEllipsoid(0f, 0f, 0f, 0.070f, 0.068f, 0.070f, 6, 10)
      // Organic muscular tapered shaft
      mb.addSculptedLathe(
        0f, 0f, 0f,
        listOf(
          Triple(-1.00f, 0.044f, 0.046f),
          Triple(-0.82f, 0.050f, 0.052f),
          Triple(-0.48f, 0.064f, 0.066f),
          Triple(-0.18f, 0.072f, 0.072f),
          Triple(0.00f, 0.068f, 0.068f),
        ),
        segments = 12,
      )
      mb.addEllipsoid(0f, -1.00f, 0f, 0.046f, 0.046f, 0.048f, 6, 10)
      return mb.build()
    }

    /** Sculpted human hand (palm + thumb silhouette). */
    fun humanHand(): GpuMesh {
      val mb = MeshBuilder()
      mb.addEllipsoid(0f, -0.042f, 0.004f, 0.036f, 0.056f, 0.022f, 6, 10)
      mb.addEllipsoid(-0.028f, -0.030f, 0.020f, 0.014f, 0.026f, 0.014f, 5, 8)
      return mb.build()
    }

    /** Contoured boot/shoe extending forward along +Z with heel & rounded toe. */
    fun humanShoe(): GpuMesh {
      val mb = MeshBuilder()
      mb.addEllipsoid(0f, 0.044f, 0.045f, 0.056f, 0.046f, 0.125f, 6, 10)
      mb.addEllipsoid(0f, 0.032f, 0.122f, 0.052f, 0.032f, 0.056f, 5, 10) // rounded toe
      mb.addBox(0f, 0.014f, 0.042f, 0.104f, 0.026f, 0.238f) // flat sole contact
      return mb.build()
    }

    /** Translucent tactical flashlight beam cone extending forward along +Z. */
    fun humanBeamCone(): GpuMesh {
      val mb = MeshBuilder()
      val segs = 14
      val len = 5.2f
      val rNear = 0.045f
      val rFar = 0.88f
      val base = mb.verts.size / 8
      for (i in 0..segs) {
        val t = i.toFloat() / segs.toFloat()
        val a = t * Math.PI.toFloat() * 2f
        val ca = cos(a); val sa = sin(a)
        mb.pushVert(ca * rNear, sa * rNear, 0f, ca, sa, 0.2f, t, 0f)
        mb.pushVert(ca * rFar, sa * rFar, len, ca, sa, 0.2f, t, 1f)
      }
      for (i in 0 until segs) {
        val idx = base + i * 2
        mb.indices.add(idx); mb.indices.add(idx + 1); mb.indices.add(idx + 2)
        mb.indices.add(idx + 1); mb.indices.add(idx + 3); mb.indices.add(idx + 2)
      }
      return mb.build()
    }

    fun hollowDrawer(w: Float, h: Float, d: Float): GpuMesh {
      val mb = MeshBuilder()
      mb.addHollowDrawerTray(w, h, d)
      return mb.build()
    }
  }
}
