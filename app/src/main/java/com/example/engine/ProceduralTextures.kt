package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.opengl.GLES30
import android.opengl.GLUtils
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class TexId {
  WALL_HOSPITAL,
  WALL_TILE_OR,
  WALL_MORGUE,
  FLOOR_CHECKER,
  FLOOR_CONCRETE,
  CEILING_TILE,
  WOOD_DARK,
  WOOD_DOOR,
  METAL_RUST,
  METAL_MORGUE,
  MATTRESS,
  BLOOD_WALL,
  SIGN_EXIT,
  PLAQUE_LARA,
  PLAQUE_WARD,
  PLAQUE_OR,
  PLAQUE_MORGUE,
  SKIN,
  SLEEVE,
  FLASHLIGHT_METAL,
  BRASS,
  PAPER_NOTE,
}

/**
 * Generates ultra-gritty, heavily bloodied, high-contrast procedural survival horror textures.
 * Optimized mipmaps + anisotropic filtering deliver razor-sharp close-ups under the flashlight with zero lag.
 */
object ProceduralTextures {

  private var anisoChecked = false
  private var maxAnisoValue = 1f
  @Volatile private var kurdishTypeface: android.graphics.Typeface? = null

  fun initTypeface(context: android.content.Context) {
    if (kurdishTypeface == null) {
      kurdishTypeface = runCatching {
        androidx.core.content.res.ResourcesCompat.getFont(context, com.example.R.font.vazirmatn)
      }.getOrNull() ?: android.graphics.Typeface.DEFAULT_BOLD
    }
  }

  private fun isClamped(id: TexId): Boolean =
    id == TexId.SIGN_EXIT || id == TexId.PAPER_NOTE ||
      id == TexId.PLAQUE_LARA || id == TexId.PLAQUE_WARD ||
      id == TexId.PLAQUE_OR || id == TexId.PLAQUE_MORGUE

  /** Creates tiny 1x1 fallback textures in <1ms so first frame completes instantly and avoids SurfaceSyncGroup timeout. */
  fun createPlaceholders(): Map<TexId, Int> {
    anisoChecked = false
    val map = HashMap<TexId, Int>(TexId.entries.size)
    val bmp = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    for (id in TexId.entries) {
      bmp.setPixel(0, 0, placeholderColor(id))
      val ids = IntArray(1)
      GLES30.glGenTextures(1, ids, 0)
      val texId = ids[0]
      GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
      val wrap = if (!isClamped(id)) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE
      GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
      GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
      GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
      GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
      GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
      GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
      map[id] = texId
    }
    bmp.recycle()
    return map
  }

  /** Generates full high-detail bloody horror textures on a background thread and pushes them into queue. */
  fun startAsyncGeneration(queue: java.util.concurrent.ConcurrentLinkedQueue<Pair<TexId, Bitmap>>) {
    Thread({
      // Priority order: walls, floors, doors, hands, flashlight, story plaques first!
      val order = listOf(
        TexId.WALL_HOSPITAL, TexId.BLOOD_WALL, TexId.FLOOR_CHECKER, TexId.CEILING_TILE,
        TexId.WOOD_DOOR, TexId.WOOD_DARK, TexId.FLASHLIGHT_METAL, TexId.SKIN, TexId.SLEEVE,
        TexId.PLAQUE_LARA, TexId.SIGN_EXIT, TexId.METAL_RUST, TexId.METAL_MORGUE,
        TexId.WALL_TILE_OR, TexId.WALL_MORGUE, TexId.PLAQUE_WARD, TexId.PLAQUE_OR,
        TexId.PLAQUE_MORGUE, TexId.FLOOR_CONCRETE, TexId.MATTRESS, TexId.BRASS, TexId.PAPER_NOTE,
      )
      for (id in order) {
        runCatching {
          val bmp = generate(id)
          queue.add(id to bmp)
        }
      }
    }, "Ward404-TexGen").apply {
      isDaemon = true
      start()
    }
  }

  /** Uploads a completed background Bitmap into its existing GL texture handle and recycles the Bitmap. */
  fun uploadIntoExisting(texId: Int, bmp: Bitmap, id: TexId) {
    if (bmp.isRecycled) return
    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
    val wrap = if (!isClamped(id)) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
    GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
    GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
    GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
    if (!anisoChecked) {
      anisoChecked = true
      val ext = GLES30.glGetString(GLES30.GL_EXTENSIONS) ?: ""
      if (ext.contains("GL_EXT_texture_filter_anisotropic")) {
        val maxAniso = FloatArray(1)
        GLES30.glGetFloatv(0x84FF, maxAniso, 0)
        maxAnisoValue = min(8f, max(1f, maxAniso[0]))
      }
    }
    if (maxAnisoValue > 1f) {
      GLES30.glTexParameterf(GLES30.GL_TEXTURE_2D, 0x84FE, maxAnisoValue)
    }
    bmp.recycle()
  }

  private fun placeholderColor(id: TexId): Int = when (id) {
    TexId.WALL_HOSPITAL -> Color.rgb(66, 72, 60)
    TexId.BLOOD_WALL -> Color.rgb(72, 26, 24)
    TexId.WALL_TILE_OR -> Color.rgb(92, 114, 108)
    TexId.WALL_MORGUE -> Color.rgb(68, 82, 90)
    TexId.FLOOR_CHECKER -> Color.rgb(52, 54, 52)
    TexId.FLOOR_CONCRETE -> Color.rgb(42, 46, 48)
    TexId.CEILING_TILE -> Color.rgb(44, 46, 44)
    TexId.WOOD_DARK -> Color.rgb(58, 38, 26)
    TexId.WOOD_DOOR -> Color.rgb(68, 46, 32)
    TexId.METAL_RUST -> Color.rgb(78, 72, 68)
    TexId.METAL_MORGUE -> Color.rgb(112, 120, 128)
    TexId.MATTRESS -> Color.rgb(108, 104, 92)
    TexId.SIGN_EXIT -> Color.rgb(148, 28, 28)
    TexId.PLAQUE_LARA -> Color.rgb(42, 18, 18)
    TexId.PLAQUE_WARD -> Color.rgb(32, 34, 30)
    TexId.PLAQUE_OR -> Color.rgb(44, 16, 16)
    TexId.PLAQUE_MORGUE -> Color.rgb(24, 34, 40)
    TexId.SKIN -> Color.rgb(176, 136, 112)
    TexId.SLEEVE -> Color.rgb(28, 34, 40)
    TexId.FLASHLIGHT_METAL -> Color.rgb(48, 52, 56)
    TexId.BRASS -> Color.rgb(198, 152, 64)
    TexId.PAPER_NOTE -> Color.rgb(196, 184, 154)
  }

  private fun generate(id: TexId): Bitmap = when (id) {
    TexId.WALL_HOSPITAL -> makeHospitalWall(512, heavyBlood = false)
    TexId.BLOOD_WALL -> makeHospitalWall(512, heavyBlood = true)
    TexId.WALL_TILE_OR -> makeCeramicTileWall(512, 118, 144, 136, 32, bloodStains = 10)
    TexId.WALL_MORGUE -> makeCeramicTileWall(512, 86, 102, 112, 22, bloodStains = 7)
    TexId.FLOOR_CHECKER -> makeCheckerFloor(512)
    TexId.FLOOR_CONCRETE -> makeConcreteFloor(512)
    TexId.CEILING_TILE -> makeCeilingTile(512)
    TexId.WOOD_DARK -> makeWood(256, 62, 42, 28, panelDoor = false)
    TexId.WOOD_DOOR -> makeWood(256, 76, 52, 36, panelDoor = true)
    TexId.METAL_RUST -> makeBrushedMetal(256, 82, 86, 84, rustAmount = 0.65f, blood = true)
    TexId.METAL_MORGUE -> makeBrushedMetal(256, 128, 138, 146, rustAmount = 0.25f, blood = true)
    TexId.MATTRESS -> makeMattress(256)
    TexId.SIGN_EXIT -> makeExitSign(320, 112)
    TexId.PLAQUE_LARA -> makeKurdishPlaque(
      title = "چیرۆکی نەخۆشخانەی ٤٠٤",
      lines = listOf(
        "لارا — تەمەن ١٩ ساڵ",
        "شەوی بارانی لە ژووری ٤٠٤ گیانی لەدەستدا...",
        "ئەگەر دەنگی گریانی بیستت، سەیری دواوە مەکە!",
      ),
      accent = Color.rgb(186, 46, 42),
    )
    TexId.PLAQUE_WARD -> makeKurdishPlaque(
      title = "بەشی نەخۆشان A",
      lines = listOf(
        "ئەم دەرگایە کراوەتەوە",
        "ئاگاداربە: چەکمەجەکان کلیل و",
        "دەرمانی هێورکەرەوەیان تێدایە.",
      ),
      accent = Color.rgb(198, 152, 64),
    )
    TexId.PLAQUE_OR -> makeKurdishPlaque(
      title = "ژووری نەشتەرگەری",
      lines = listOf(
        "تاقیکردنەوەی نهێنی لێرە ئەنجامدرا...",
        "خوێنی لارا هێشتا لەسەر",
        "مێزی نەشتەرگەری وشک نەبووەتەوە.",
      ),
      accent = Color.rgb(196, 36, 32),
    )
    TexId.PLAQUE_MORGUE -> makeKurdishPlaque(
      title = "ساردخانەی مردووان",
      lines = listOf(
        "کلیلی سەرەکی دەرچوون",
        "لەناو چەکمەجە ساردەکان شاردراوەتەوە",
        "ڕوحی لارا لێرە چاوەڕێیە...",
      ),
      accent = Color.rgb(92, 168, 186),
    )
    TexId.SKIN -> makeSkin(128)
    TexId.SLEEVE -> makeFabricSleeve(128)
    TexId.FLASHLIGHT_METAL -> makeKnurledMetal(256)
    TexId.BRASS -> makeBrushedMetal(128, 198, 152, 64, rustAmount = 0.14f, blood = false)
    TexId.PAPER_NOTE -> makeNotePaper(128)
  }

  private fun drawBloodSplatter(c: Canvas, rng: Random, cx: Float, cy: Float, radius: Float, drips: Int) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = RadialGradient(
      cx, cy, radius,
      intArrayOf(Color.argb(238, 72, 4, 4), Color.argb(192, 98, 9, 9), Color.TRANSPARENT),
      floatArrayOf(0f, 0.48f, 1f),
      Shader.TileMode.CLAMP,
    )
    c.drawCircle(cx, cy, radius, p)
    p.shader = null
    // Droplet sprays
    for (s in 0 until 24) {
      val ang = rng.nextFloat() * 6.28f
      val dist = radius * (0.35f + rng.nextFloat() * 1.15f)
      val r = 2f + rng.nextFloat() * 9f
      p.color = Color.argb(170 + rng.nextInt(70), 68 + rng.nextInt(42), 5, 5)
      c.drawCircle(cx + kotlin.math.cos(ang) * dist, cy + kotlin.math.sin(ang) * dist, r, p)
    }
    // Dripping trails running down gravity
    for (d in 0 until drips) {
      val dx = cx + (rng.nextFloat() - 0.5f) * radius * 1.6f
      val dh = 36f + rng.nextFloat() * 210f
      val w = 2.5f + rng.nextFloat() * 7.5f
      p.color = Color.argb(195 + rng.nextInt(55), 74, 6, 6)
      c.drawRect(dx, cy, dx + w, min(512f, cy + dh), p)
      c.drawCircle(dx + w * 0.5f, min(510f, cy + dh), w * 0.9f, p)
    }
  }

  private fun drawBloodyHandprint(c: Canvas, x: Float, y: Float, scale: Float, drag: Boolean) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = Color.argb(215, 88, 6, 6)
    // Palm smear
    c.drawOval(x - 16f * scale, y - 18f * scale, x + 16f * scale, y + 20f * scale, p)
    // Dragged fingers
    val dragLen = if (drag) 86f * scale else 26f * scale
    for (f in -2..2) {
      val fx = x + f * 7.2f * scale
      val fy = y - (18f + (if (f == 0) 8f else if (kotlin.math.abs(f) == 1) 4f else 0f)) * scale
      p.strokeWidth = 5.2f * scale
      p.strokeCap = Paint.Cap.ROUND
      c.drawLine(fx, fy, fx + f * 2f * scale, fy + dragLen, p)
    }
  }

  private fun makeHospitalWall(size: Int, heavyBlood: Boolean): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val rng = Random(if (heavyBlood) 666 else 313)

    // Decayed damp plaster upper wall
    val upperPaint = Paint().apply {
      shader = LinearGradient(
        0f, 0f, 0f, size * 0.56f,
        Color.rgb(92, 96, 82),
        Color.rgb(66, 72, 60),
        Shader.TileMode.CLAMP,
      )
    }
    c.drawRect(0f, 0f, size.toFloat(), size * 0.56f, upperPaint)

    // Moldy dark hospital green-gray lower wainscoting
    val lowerPaint = Paint().apply {
      shader = LinearGradient(
        0f, size * 0.56f, 0f, size.toFloat(),
        Color.rgb(46, 62, 54),
        Color.rgb(20, 26, 22),
        Shader.TileMode.CLAMP,
      )
    }
    c.drawRect(0f, size * 0.56f, size.toFloat(), size.toFloat(), lowerPaint)

    // Chair rail molding & baseboard grime
    val rail = Paint().apply { color = Color.rgb(28, 30, 26) }
    c.drawRect(0f, size * 0.55f, size.toFloat(), size * 0.588f, rail)
    c.drawRect(0f, size * 0.90f, size.toFloat(), size.toFloat(), Paint().apply { color = Color.rgb(14, 16, 14) })

    // Heavy damp black mold & peeling patches
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    for (i in 0 until 75) {
      val x = rng.nextFloat() * size
      val h = rng.nextFloat() * size * 0.85f
      val w = 4f + rng.nextFloat() * 24f
      p.color = Color.argb(38 + rng.nextInt(48), 16, 18, 14)
      c.drawRect(x, rng.nextFloat() * size * 0.35f, x + w, h, p)
    }
    for (i in 0 until 80) {
      val x = rng.nextFloat() * size
      val y = rng.nextFloat() * size
      p.color = if (rng.nextBoolean()) Color.argb(55 + rng.nextInt(45), 32, 34, 28)
      else Color.argb(28 + rng.nextInt(32), 118, 114, 98)
      c.drawOval(x - 18f, y - 12f, x + 22f, y + 16f, p)
    }

    // Jagged deep wall cracks
    p.style = Paint.Style.STROKE
    p.strokeWidth = 2.0f
    p.color = Color.argb(170, 14, 14, 12)
    for (i in 0 until 26) {
      var x = rng.nextFloat() * size
      var y = rng.nextFloat() * size
      for (seg in 0 until 9) {
        val nx = x + (rng.nextFloat() - 0.5f) * 38f
        val ny = y + rng.nextFloat() * 28f
        c.drawLine(x, y, nx, ny, p)
        x = nx; y = ny
      }
    }

    p.style = Paint.Style.FILL
    if (heavyBlood) {
      // Intense horror blood-drenched wall + dragging handprints!
      drawBloodSplatter(c, rng, size * 0.38f, size * 0.34f, 110f, drips = 18)
      drawBloodSplatter(c, rng, size * 0.72f, size * 0.52f, 84f, drips = 14)
      drawBloodyHandprint(c, size * 0.24f, size * 0.44f, 1.4f, drag = true)
      drawBloodyHandprint(c, size * 0.62f, size * 0.38f, 1.2f, drag = true)
      drawBloodyHandprint(c, size * 0.80f, size * 0.62f, 1.1f, drag = false)
    } else {
      // Subtle unsettling dried splatters & stray bloody palm drag on EVERY hospital wall
      drawBloodSplatter(c, rng, size * 0.28f, size * 0.66f, 52f, drips = 7)
      drawBloodyHandprint(c, size * 0.76f, size * 0.48f, 1.0f, drag = true)
      // Scratch marks near bottom
      p.style = Paint.Style.STROKE
      p.strokeWidth = 3f
      p.color = Color.argb(165, 62, 6, 6)
      for (k in 0 until 4) {
        val sx = size * 0.12f + k * 9f
        c.drawLine(sx, size * 0.42f, sx + 12f, size * 0.62f, p)
      }
    }
    return bmp
  }

  private fun makeCeramicTileWall(
    size: Int, tintR: Int, tintG: Int, tintB: Int, groutDark: Int, bloodStains: Int,
  ): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val rng = Random(tintR * 31 + tintB + bloodStains)
    c.drawColor(Color.rgb(groutDark, groutDark + 2, groutDark + 3))
    val cells = 8
    val step = size / cells
    val p = Paint()
    for (gy in 0 until cells) {
      for (gx in 0 until cells) {
        val jitter = rng.nextInt(-22, 22)
        val r = (tintR + jitter).coerceIn(14, 210)
        val g = (tintG + jitter).coerceIn(14, 210)
        val b = (tintB + jitter).coerceIn(14, 210)
        val x = gx * step + 3f
        val y = gy * step + 3f
        p.shader = LinearGradient(
          x, y, x, y + step - 6f,
          Color.rgb(r, g, b),
          Color.rgb((r * 0.72f).toInt(), (g * 0.72f).toInt(), (b * 0.75f).toInt()),
          Shader.TileMode.CLAMP,
        )
        c.drawRect(x, y, x + step - 6f, y + step - 6f, p)
        if (rng.nextFloat() < 0.45f) {
          p.shader = null
          p.color = Color.argb(55 + rng.nextInt(70), 22, 24, 18)
          c.drawCircle(x + rng.nextFloat() * step, y + rng.nextFloat() * step, 14f + rng.nextFloat() * 20f, p)
        }
      }
    }
    p.shader = null
    for (b in 0 until bloodStains) {
      drawBloodSplatter(c, rng, rng.nextFloat() * size, rng.nextFloat() * size * 0.85f, 34f + rng.nextFloat() * 48f, drips = 6)
    }
    drawBloodyHandprint(c, size * 0.52f, size * 0.48f, 1.3f, drag = true)
    return bmp
  }

  private fun makeCheckerFloor(size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val rng = Random(404)
    val cells = 4
    val step = size / cells
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    for (gy in 0 until cells) {
      for (gx in 0 until cells) {
        val light = (gx + gy) % 2 == 0
        val baseR = if (light) 118 else 32
        val baseG = if (light) 118 else 36
        val baseB = if (light) 108 else 36
        val j = rng.nextInt(-14, 14)
        p.color = Color.rgb(baseR + j, baseG + j, baseB + j)
        c.drawRect(gx * step + 2f, gy * step + 2f, (gx + 1) * step - 2f, (gy + 1) * step - 2f, p)

        // Heavy scuff marks, dragged gurney tracks & dark grime
        for (s in 0 until 12) {
          p.color = Color.argb(38 + rng.nextInt(38), 16, 16, 14)
          val sx = gx * step + rng.nextFloat() * step
          val sy = gy * step + rng.nextFloat() * step
          c.drawOval(sx - 24f, sy - 6f, sx + 24f, sy + 6f, p)
        }
      }
    }
    // Deep cracked grout lines
    p.color = Color.rgb(14, 16, 14)
    p.strokeWidth = 5f
    for (i in 0..cells) {
      val pos = i * step.toFloat()
      c.drawLine(pos, 0f, pos, size.toFloat(), p)
      c.drawLine(0f, pos, size.toFloat(), pos, p)
    }
    // Pooled dark glossy blood puddle glistening under flashlight beam!
    drawBloodSplatter(c, rng, size * 0.62f, size * 0.44f, 92f, drips = 3)
    drawBloodSplatter(c, rng, size * 0.24f, size * 0.78f, 48f, drips = 2)
    return bmp
  }

  private fun makeConcreteFloor(size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val rng = Random(808)
    c.drawColor(Color.rgb(46, 50, 52))
    val p = Paint()
    for (i in 0 until 200) {
      val v = 24 + rng.nextInt(46)
      p.color = Color.argb(44 + rng.nextInt(45), v, v + 2, v + 4)
      c.drawCircle(rng.nextFloat() * size, rng.nextFloat() * size, 12f + rng.nextFloat() * 44f, p)
    }
    drawBloodSplatter(c, rng, size * 0.46f, size * 0.56f, 88f, drips = 4)
    p.color = Color.rgb(16, 18, 20)
    p.strokeWidth = 5f
    c.drawLine(0f, size / 2f, size.toFloat(), size / 2f, p)
    c.drawLine(size / 2f, 0f, size / 2f, size.toFloat(), p)
    return bmp
  }

  private fun makeCeilingTile(size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val rng = Random(909)
    c.drawColor(Color.rgb(24, 28, 26))
    val cells = 4
    val step = size / cells
    val p = Paint()
    for (gy in 0 until cells) {
      for (gx in 0 until cells) {
        val tint = rng.nextInt(-12, 12)
        p.color = Color.rgb(74 + tint, 78 + tint, 70 + tint)
        c.drawRect(gx * step + 4f, gy * step + 4f, (gx + 1) * step - 4f, (gy + 1) * step - 4f, p)
        if (rng.nextFloat() < 0.48f) {
          p.color = Color.argb(95, 36, 28, 18)
          c.drawCircle(gx * step + step * 0.5f, gy * step + step * 0.5f, step * 0.35f, p)
        }
      }
    }
    return bmp
  }

  private fun makeWood(size: Int, r: Int, g: Int, b: Int, panelDoor: Boolean): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val rng = Random(r * 17 + g)
    c.drawColor(Color.rgb(r, g, b))
    val p = Paint()
    for (y in 0 until size step 2) {
      val wave = sin(y * 0.08).toFloat() * 8f + rng.nextInt(-7, 7)
      p.color = Color.rgb(
        (r + wave).toInt().coerceIn(8, 200),
        (g + wave * 0.8f).toInt().coerceIn(6, 180),
        (b + wave * 0.6f).toInt().coerceIn(6, 160),
      )
      c.drawRect(0f, y.toFloat(), size.toFloat(), (y + 2).toFloat(), p)
    }
    if (panelDoor) {
      p.style = Paint.Style.STROKE
      p.strokeWidth = 6f
      p.color = Color.argb(170, 14, 10, 8)
      c.drawRect(24f, 118f, size - 24f, size - 20f, p)
      // Cracked dark observation window with bloody palm mark!
      p.style = Paint.Style.FILL
      p.color = Color.rgb(28, 38, 36)
      c.drawRect(52f, 22f, size - 52f, 92f, p)
      drawBloodyHandprint(c, size * 0.5f, 64f, 0.72f, drag = true)
      p.style = Paint.Style.STROKE
      p.strokeWidth = 4f
      p.color = Color.rgb(18, 14, 12)
      c.drawRect(52f, 22f, size - 52f, 92f, p)
    }
    // Scratch claw marks & blood near bottom/handles
    drawBloodyHandprint(c, size * 0.72f, size * 0.58f, 0.65f, drag = true)
    return bmp
  }

  private fun makeBrushedMetal(size: Int, r: Int, g: Int, b: Int, rustAmount: Float, blood: Boolean): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val rng = Random(r + g * 5 + (rustAmount * 100).toInt())
    c.drawColor(Color.rgb(r, g, b))
    val p = Paint()
    for (y in 0 until size step 2) {
      val j = rng.nextInt(-16, 16)
      p.color = Color.rgb(
        (r + j).coerceIn(10, 220),
        (g + j).coerceIn(10, 220),
        (b + j).coerceIn(10, 220),
      )
      c.drawLine(0f, y.toFloat(), size.toFloat(), y.toFloat(), p)
    }
    val rustCount = (rustAmount * 58).toInt()
    for (i in 0 until rustCount) {
      p.color = Color.argb(65 + rng.nextInt(100), 96 + rng.nextInt(32), 38 + rng.nextInt(20), 18)
      c.drawCircle(rng.nextFloat() * size, rng.nextFloat() * size, 6f + rng.nextFloat() * 26f, p)
    }
    if (blood) {
      drawBloodSplatter(c, rng, size * 0.65f, size * 0.35f, 34f, drips = 6)
    }
    p.style = Paint.Style.STROKE
    p.strokeWidth = 4f
    p.color = Color.argb(145, 16, 18, 18)
    c.drawRect(2f, 2f, size - 2f, size - 2f, p)
    return bmp
  }

  private fun makeMattress(size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val rng = Random(515)
    c.drawColor(Color.rgb(122, 118, 106))
    val p = Paint()
    p.color = Color.argb(62, 82, 92, 96)
    for (x in 0 until size step 14) {
      c.drawRect(x.toFloat(), 0f, (x + 4).toFloat(), size.toFloat(), p)
    }
    for (i in 0 until 24) {
      p.color = Color.argb(55 + rng.nextInt(65), 86, 62, 34)
      c.drawCircle(rng.nextFloat() * size, rng.nextFloat() * size, 12f + rng.nextFloat() * 34f, p)
    }
    drawBloodSplatter(c, rng, size * 0.50f, size * 0.45f, 64f, drips = 5)
    return bmp
  }

  private fun makeExitSign(w: Int, h: Int): Bitmap {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(Color.rgb(16, 12, 12))
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = Color.rgb(208, 42, 42)
    p.style = Paint.Style.STROKE
    p.strokeWidth = 6f
    c.drawRect(6f, 6f, w - 6f, h - 6f, p)
    p.style = Paint.Style.FILL
    p.typeface = kurdishTypeface ?: android.graphics.Typeface.DEFAULT_BOLD
    p.textSize = 48f
    p.textAlign = Paint.Align.CENTER
    p.isFakeBoldText = true
    c.drawText("دەرچوون", w * 0.5f, h * 0.67f, p)
    return bmp
  }

  private fun makeKurdishPlaque(title: String, lines: List<String>, accent: Int): Bitmap {
    val w = 640
    val h = 360
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val rng = Random(title.hashCode())
    // Weathered dark iron / hospital slate background
    c.drawColor(Color.rgb(20, 22, 24))
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    for (i in 0 until 26) {
      p.color = Color.argb(30 + rng.nextInt(32), 42, 34, 30)
      c.drawCircle(rng.nextFloat() * w, rng.nextFloat() * h, 14f + rng.nextFloat() * 44f, p)
    }
    // Dripping crimson smear on corner for horror feel
    p.color = Color.argb(155, 86, 10, 10)
    c.drawCircle(w * 0.14f, h * 0.12f, 34f, p)
    c.drawRect(w * 0.12f, h * 0.12f, w * 0.135f, h * 0.52f, p)

    // Brass / crimson frame border
    p.style = Paint.Style.STROKE
    p.strokeWidth = 8f
    p.color = accent
    c.drawRect(14f, 14f, w - 14f, h - 14f, p)
    p.strokeWidth = 2f
    p.color = Color.argb(130, 210, 198, 178)
    c.drawRect(26f, 26f, w - 26f, h - 26f, p)

    // Native Skia/HarfBuzz RTL Kurdish Sorani text rendering
    p.style = Paint.Style.FILL
    p.typeface = kurdishTypeface ?: android.graphics.Typeface.DEFAULT_BOLD
    p.textAlign = Paint.Align.CENTER
    p.color = accent
    p.textSize = 44f
    p.isFakeBoldText = true
    c.drawText(title, w * 0.5f, 92f, p)

    // Divider line
    p.strokeWidth = 3f
    p.color = accent
    c.drawLine(80f, 114f, w - 80f, 114f, p)

    // Story body lines
    p.color = Color.rgb(232, 224, 206)
    p.textSize = 31f
    p.isFakeBoldText = false
    lines.forEachIndexed { idx, line ->
      c.drawText(line, w * 0.5f, 178f + idx * 54f, p)
    }
    return bmp
  }

  private fun makeSkin(size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val rng = Random(321)
    c.drawColor(Color.rgb(176, 136, 112))
    val p = Paint()
    for (i in 0 until 90) {
      p.color = Color.argb(24, 132 + rng.nextInt(40), 90 + rng.nextInt(28), 72 + rng.nextInt(24))
      c.drawCircle(rng.nextFloat() * size, rng.nextFloat() * size, 4f + rng.nextFloat() * 14f, p)
    }
    p.color = Color.argb(42, 92, 58, 44)
    p.strokeWidth = 2f
    for (k in 0 until 5) {
      val y = size * (0.2f + k * 0.14f)
      c.drawLine(0f, y, size.toFloat(), y, p)
    }
    return bmp
  }

  private fun makeFabricSleeve(size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(Color.rgb(28, 34, 40))
    val p = Paint()
    for (y in 0 until size step 4) {
      p.color = if ((y / 4) % 2 == 0) Color.rgb(34, 42, 48) else Color.rgb(22, 28, 34)
      c.drawLine(0f, y.toFloat(), size.toFloat(), y.toFloat(), p)
    }
    return bmp
  }

  private fun makeKnurledMetal(size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(Color.rgb(48, 52, 56))
    val p = Paint()
    p.strokeWidth = 2f
    p.color = Color.rgb(86, 92, 98)
    var i = -size
    while (i < size * 2) {
      c.drawLine(i.toFloat(), 0f, (i + size).toFloat(), size.toFloat(), p)
      c.drawLine((i + size).toFloat(), 0f, i.toFloat(), size.toFloat(), p)
      i += 10
    }
    return bmp
  }

  private fun makeNotePaper(size: Int): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(Color.rgb(200, 188, 158))
    val p = Paint()
    p.color = Color.argb(140, 52, 42, 34)
    p.strokeWidth = 2f
    for (row in 1 until 10) {
      val y = row * (size / 11f)
      c.drawLine(14f, y, size - 18f - (row % 3) * 14f, y, p)
    }
    p.color = Color.argb(115, 110, 12, 12)
    c.drawCircle(size * 0.78f, size * 0.76f, 20f, p)
    return bmp
  }
}
