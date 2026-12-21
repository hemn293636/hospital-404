package com.example.game

import com.example.engine.AABB
import com.example.engine.TexId

class WorldBox(
  val x: Float, val y: Float, val z: Float,
  val sx: Float, val sy: Float, val sz: Float,
  val tex: TexId,
  val tintR: Float = 1f, val tintG: Float = 1f, val tintB: Float = 1f,
  val roughness: Float = 0.75f,
  val emissive: Float = 0f,
  val collide: Boolean = true,
  val uvScaleX: Float = 0.5f,
  val uvScaleY: Float = 0.5f,
  val uvScaleZ: Float = 0.5f,
) {
  val collider: AABB? = if (collide) {
    AABB(x - sx * 0.5f, y - sy * 0.5f, z - sz * 0.5f, x + sx * 0.5f, y + sy * 0.5f, z + sz * 0.5f)
  } else null
}

class WorldDrawer(
  val id: String,
  val nameKurdish: String,
  val baseX: Float, val baseY: Float, val baseZ: Float,
  val width: Float, val height: Float, val depth: Float,
  val outDirX: Float, val outDirZ: Float, // unit horizontal direction drawer pulls out
  val maxSlide: Float,
  val isMetal: Boolean,
  val isJammed: Boolean = false,
  var jammedRemaining: Boolean = isJammed,
  var isOpen: Boolean = false,
  var everOpened: Boolean = false,
  var slideProgress: Float = 0f,
) {
  fun currentCenter(): Triple<Float, Float, Float> {
    val d = slideProgress * maxSlide
    return Triple(baseX + outDirX * d, baseY, baseZ + outDirZ * d)
  }

  fun yawDeg(): Float = when {
    outDirZ > 0.5f -> 0f
    outDirZ < -0.5f -> 180f
    outDirX > 0.5f -> 90f
    else -> -90f
  }

  fun hitBox(): AABB {
    val (cx, cy, cz) = currentCenter()
    val halfX = if (kotlin.math.abs(outDirX) > 0.5f) depth * 0.55f else width * 0.55f
    val halfZ = if (kotlin.math.abs(outDirZ) > 0.5f) depth * 0.55f else width * 0.55f
    return AABB(cx - halfX, cy - height * 0.65f, cz - halfZ, cx + halfX, cy + height * 0.65f, cz + halfZ)
  }
}

class WorldDoor(
  val id: String,
  val nameKurdish: String,
  val hingeX: Float, val hingeZ: Float,
  val width: Float, val height: Float = 2.25f, val thickness: Float = 0.09f,
  val closedYawDeg: Float,
  val openSwingDeg: Float = 88f,
  val requiredKey: KeyId? = null,
  val isExitDoor: Boolean = false,
  var isUnlocked: Boolean = requiredKey == null,
  var isOpen: Boolean = false,
  var currentAngle: Float = 0f,
) {
  fun currentTotalYaw(): Float = closedYawDeg + currentAngle

  fun centerWorld(): Triple<Float, Float, Float> {
    val rad = Math.toRadians(currentTotalYaw().toDouble())
    val cx = hingeX + kotlin.math.cos(rad).toFloat() * width * 0.5f
    val cz = hingeZ - kotlin.math.sin(rad).toFloat() * width * 0.5f
    return Triple(cx, height * 0.5f, cz)
  }

  fun hitBox(): AABB {
    val (cx, _, cz) = centerWorld()
    val rad = Math.toRadians(currentTotalYaw().toDouble())
    val spanX = kotlin.math.abs(kotlin.math.cos(rad)).toFloat() * width * 0.5f + 0.16f
    val spanZ = kotlin.math.abs(kotlin.math.sin(rad)).toFloat() * width * 0.5f + 0.16f
    return AABB(cx - spanX, 0f, cz - spanZ, cx + spanX, height, cz + spanZ)
  }

  fun blocksPlayer(): Boolean = !isOpen || kotlin.math.abs(currentAngle) < 42f
}

class WorldItem(
  val id: String,
  val type: ItemType,
  val nameKurdish: String,
  val x: Float, val y: Float, val z: Float,
  val keyId: KeyId? = null,
  val note: NoteEntry? = null,
  val attachedDrawerId: String? = null,
  var collected: Boolean = false,
) {
  fun worldPosition(drawersById: Map<String, WorldDrawer>): Triple<Float, Float, Float> {
    val dr = attachedDrawerId?.let { drawersById[it] } ?: return Triple(x, y, z)
    val slide = dr.slideProgress * dr.maxSlide
    return Triple(x + dr.outDirX * slide, y, z + dr.outDirZ * slide)
  }

  fun isVisible(drawersById: Map<String, WorldDrawer>): Boolean {
    if (collected) return false
    val dr = attachedDrawerId?.let { drawersById[it] } ?: return true
    return dr.slideProgress > 0.18f
  }

  fun hitBox(drawersById: Map<String, WorldDrawer>): AABB {
    val (wx, wy, wz) = worldPosition(drawersById)
    return AABB(wx - 0.24f, wy - 0.22f, wz - 0.24f, wx + 0.24f, wy + 0.26f, wz + 0.24f)
  }
}

class WorldLight(
  val x: Float, val y: Float, val z: Float,
  val r: Float, val g: Float, val b: Float,
  val baseIntensity: Float,
  val flickerSpeed: Float = 0f,
  val isEmergency: Boolean = false,
  val requiresBreaker: Boolean = false,
)

class ApparitionEvent(
  val id: String,
  val triggerX: Float, val triggerZ: Float, val triggerRadius: Float,
  val spawnX: Float, val spawnZ: Float,
  val faceYawDeg: Float,
  val durationSec: Float = 2.1f,
  val driftsToward: Boolean = false,
  var triggered: Boolean = false,
  var activeTimer: Float = 0f,
  var isActive: Boolean = false,
)

class RoomZone(
  val name: String,
  val minX: Float, val maxX: Float,
  val minZ: Float, val maxZ: Float,
  var explored: Boolean = false,
)

class BreakerSwitch(
  val x: Float, val y: Float, val z: Float,
  var isOn: Boolean = false,
) {
  fun hitBox() = AABB(x - 0.35f, y - 0.45f, z - 0.35f, x + 0.35f, y + 0.45f, z + 0.35f)
}

/**
 * Sprawling 10-room abandoned survival horror hospital with 26 interactive sliding drawers,
 * 9 progressive swinging doors (8 Keys to escape!), jammed crowbar drawers, furniture,
 * flickering fluorescent lighting, electrical breaker, readable Kurdish notes, and 6 apparition scares.
 */
class HospitalWorld {
  val boxes = ArrayList<WorldBox>(220)
  val drawers = ArrayList<WorldDrawer>(32)
  val doors = ArrayList<WorldDoor>(12)
  val items = ArrayList<WorldItem>(32)
  val lights = ArrayList<WorldLight>(12)
  val apparitions = ArrayList<ApparitionEvent>(8)
  val rooms = ArrayList<RoomZone>(12)
  val drawersById = HashMap<String, WorldDrawer>()
  var breaker = BreakerSwitch(x = 9.4f, y = 1.4f, z = 2.7f)

  val wallHeight = 3.25f
  val exitX = 0f
  val exitZ = 11.8f

  init {
    buildLayout()
    drawers.forEach { drawersById[it.id] = it }
  }

  private fun buildLayout() {
    // --- Rooms for compass / minimap ---
    rooms.add(RoomZone("ڕاژەی سەرەکی", -8f, 8f, 4f, 12f, explored = true))
    rooms.add(RoomZone("ڕێڕەوی سەرەکی", -2.2f, 2.2f, -24.5f, 4f))
    rooms.add(RoomZone("بنکەی پەرستاران", -11.5f, -2.2f, -0.4f, 4.0f))
    rooms.add(RoomZone("ژووری کارەبا", 2.2f, 10f, 0f, 5.5f))
    rooms.add(RoomZone("ژووری نەخۆشان A", -13.5f, -2.2f, -8.5f, -0.6f))
    rooms.add(RoomZone("دەرمانخانە", 2.2f, 12f, -8.5f, -0.6f))
    rooms.add(RoomZone("ژووری نەشتەرگەری", -13.5f, -2.2f, -17f, -9f))
    rooms.add(RoomZone("تاقیگە", 2.2f, 12.5f, -17f, -9f))
    rooms.add(RoomZone("ساردخانەی مردووان", -13.5f, -2.2f, -25f, -17.6f))
    rooms.add(RoomZone("نووسینگەی بەڕێوەبەر", 2.2f, 12.5f, -25f, -17.6f))

    // --- Continuous Floors & Ceilings ---
    addFloor(-14f, 13f, -25.5f, 12.2f, TexId.FLOOR_CHECKER, roughness = 0.28f)
    addFloor(-14f, -2.2f, -25.5f, -17.4f, TexId.FLOOR_CONCRETE, roughness = 0.22f) // Morgue wet concrete
    addCeiling(-14f, 13f, -25.5f, 12.2f)

    // --- Outer Perimeter Walls ---
    addWallZ(-8f, 8f, 12f, TexId.WALL_HOSPITAL) // Lobby South (Exit wall)
    addWallZ(-14f, 13f, -25.2f, TexId.WALL_MORGUE) // Far North End Wall
    addWallX(-25.2f, 4f, -13.6f, TexId.WALL_HOSPITAL) // Far West Wing
    addWallX(4f, 12f, -8f, TexId.WALL_HOSPITAL) // Lobby West
    addWallX(-25.2f, 4f, 12.6f, TexId.WALL_HOSPITAL) // Far East Wing
    addWallX(4f, 12f, 8f, TexId.WALL_HOSPITAL) // Lobby East
    addWallZ(-8f, -2.2f, 4f, TexId.WALL_HOSPITAL) // Lobby/West divider (Wait: nurse station reaches 5.5 -> place divider at 5.5)
    addWallZ(2.2f, 8f, 5.6f, TexId.WALL_HOSPITAL)

    // --- Main Lobby Exit Doorway & Glowing EXIT Sign ---
    boxes.add(WorldBox(0f, 2.75f, 11.9f, 1.8f, 1.0f, 0.25f, TexId.WALL_HOSPITAL))
    // Glowing green EXIT sign above front door
    boxes.add(WorldBox(0f, 2.52f, 11.68f, 0.72f, 0.28f, 0.08f, TexId.SIGN_EXIT, emissive = 1.6f, collide = false))
    doors.add(
      WorldDoor(
        id = "door_exit", nameKurdish = "دەرگای سەرەکی دەرچوون",
        hingeX = -0.7f, hingeZ = 11.82f, width = 1.4f, closedYawDeg = 0f,
        requiredKey = KeyId.EXIT_MASTER, isExitDoor = true,
      ),
    )

    // --- Central Spine Corridor West Wall (X = -2.2) with 4 Doorways ---
    addCorridorWallWithDoor(x = -2.2f, zStart = -0.4f, zEnd = 4.0f, doorZ = 2.4f, tex = TexId.WALL_HOSPITAL) // Nurse Station
    addCorridorWallWithDoor(x = -2.2f, zStart = -8.6f, zEnd = -0.4f, doorZ = -4.5f, tex = TexId.WALL_HOSPITAL) // Ward A
    addCorridorWallWithDoor(x = -2.2f, zStart = -17.2f, zEnd = -8.6f, doorZ = -13.0f, tex = TexId.WALL_TILE_OR) // OR
    addCorridorWallWithDoor(x = -2.2f, zStart = -25.2f, zEnd = -17.2f, doorZ = -21.2f, tex = TexId.WALL_MORGUE) // Morgue

    // --- Central Spine Corridor East Wall (X = +2.2) with 4 Doorways ---
    addCorridorWallWithDoor(x = 2.2f, zStart = -0.4f, zEnd = 5.6f, doorZ = 2.7f, tex = TexId.WALL_HOSPITAL) // Breaker/Utility
    addCorridorWallWithDoor(x = 2.2f, zStart = -8.6f, zEnd = -0.4f, doorZ = -4.5f, tex = TexId.WALL_HOSPITAL) // Pharmacy
    addCorridorWallWithDoor(x = 2.2f, zStart = -17.2f, zEnd = -8.6f, doorZ = -13.0f, tex = TexId.WALL_TILE_OR) // Lab
    addCorridorWallWithDoor(x = 2.2f, zStart = -25.2f, zEnd = -17.2f, doorZ = -21.2f, tex = TexId.WALL_MORGUE) // Director

    // --- Horizontal Wing Partitions ---
    addWallZ(-13.6f, -2.2f, -0.4f, TexId.WALL_HOSPITAL)
    addWallZ(-13.6f, -2.2f, -8.6f, TexId.BLOOD_WALL) // Eerie blood accent near Ward A / OR
    addWallZ(-13.6f, -2.2f, -17.2f, TexId.WALL_MORGUE)
    addWallZ(2.2f, 12.6f, -0.4f, TexId.WALL_HOSPITAL)
    addWallZ(2.2f, 12.6f, -8.6f, TexId.WALL_HOSPITAL)
    addWallZ(2.2f, 12.6f, -17.2f, TexId.WALL_HOSPITAL)

    // --- Doors connecting Spine Corridor to Every Wing (Some OPEN, deep horror wings LOCKED!) ---
    doors.add(WorldDoor("door_nurse", "بنکەی پەرستاران", -2.2f, 3.1f, 1.4f, closedYawDeg = 90f, requiredKey = null)) // OPEN!
    doors.add(WorldDoor("door_ward_a", "ژووری نەخۆشان A", -2.2f, -3.8f, 1.4f, closedYawDeg = 90f, requiredKey = null)) // OPEN!
    doors.add(WorldDoor("door_or", "ژووری نەشتەرگەری", -2.2f, -12.3f, 1.4f, closedYawDeg = 90f, requiredKey = KeyId.OPERATING_ROOM))
    doors.add(WorldDoor("door_morgue", "ساردخانەی مردووان", -2.2f, -20.5f, 1.4f, closedYawDeg = 90f, requiredKey = KeyId.MORGUE))

    doors.add(WorldDoor("door_utility", "ژووری کارەبا", 2.2f, 3.4f, 1.4f, closedYawDeg = 90f, openSwingDeg = -88f, requiredKey = null)) // OPEN!
    doors.add(WorldDoor("door_pharmacy", "دەرمانخانە", 2.2f, -3.8f, 1.4f, closedYawDeg = 90f, openSwingDeg = -88f, requiredKey = null)) // OPEN!
    doors.add(WorldDoor("door_lab", "تاقیگە", 2.2f, -12.3f, 1.4f, closedYawDeg = 90f, openSwingDeg = -88f, requiredKey = KeyId.LAB))
    doors.add(WorldDoor("door_director", "نووسینگەی بەڕێوەبەر", 2.2f, -20.5f, 1.4f, closedYawDeg = 90f, openSwingDeg = -88f, requiredKey = KeyId.DIRECTOR))

    // --- IN-WORLD KURDISH STORY PLAQUES (تابلۆی چیرۆکی کوردی) ---
    // 1. Main Lobby story plaque mounted flush on wall at z=4.0f (faces +Z toward spawn)
    boxes.add(WorldBox(-4.8f, 1.72f, 4.15f, 1.95f, 1.1f, 0.06f, TexId.PLAQUE_LARA, emissive = 0.28f, collide = false))
    // 2. Ward A entrance plaque facing spine corridor
    boxes.add(WorldBox(-2.04f, 1.65f, -2.5f, 0.05f, 0.85f, 1.45f, TexId.PLAQUE_WARD, emissive = 0.24f, collide = false))
    // 3. Operating Room chilling plaque mounted flush on wall at z=-17.2f
    boxes.add(WorldBox(-7.8f, 1.75f, -17.04f, 1.8f, 1.0f, 0.06f, TexId.PLAQUE_OR, emissive = 0.28f, collide = false))
    // 4. Morgue story plaque above cold lockers
    boxes.add(WorldBox(-8.2f, 2.62f, -23.58f, 1.95f, 0.96f, 0.06f, TexId.PLAQUE_MORGUE, emissive = 0.30f, collide = false))

    // --- ROOM 1: MAIN LOBBY / RECEPTION ---
    // Reception desk on right side (faces -X / +Z toward player spawn at 0,9.2)
    addCabinetWithDrawers(
      idPrefix = "lobby_desk", label = "مێزی پێشوازی",
      cx = 4.5f, cz = 7.6f, w = 2.6f, h = 0.92f, d = 0.85f,
      drawerCount = 3, horizontal = true, outDirX = 0f, outDirZ = 1f, isMetal = false,
      tex = TexId.WOOD_DARK,
    )
    // Key 1 sits right inside middle reception drawer!
    addItemInDrawer("key_nurse", ItemType.KEY, KeyId.NURSE_STATION.titleKurdish, "lobby_desk_1", KeyId.NURSE_STATION)
    // Battery in left reception drawer
    addItemInDrawer("bat_lobby", ItemType.BATTERY, "پاتری لایت", "lobby_desk_0")
    // Intro Note glowing visibly on top of reception desk
    items.add(
      WorldItem(
        "note_intro", ItemType.NOTE, "تێبینی پێشوازی", 4.1f, 0.98f, 7.55f,
        note = NoteEntry(
          "note_intro",
          "چیرۆکی لارا — نەخۆشخانەی ٤٠٤",
          "ساڵی ٢٠١٧ کچێکی گەنج بە ناوی «لارا» بەهۆی نەخۆشییەکی نامۆوە هێنرایە ئەم نەخۆشخانەیە.\nشەوێک لە نهۆمی سێیەم دڵی وەستا، بەڵام پزیشکەکان نەیانویست خێزانەکەی بزانن — بۆیە بە نهێنی لە ژووری نەشتەرگەری تاقیکردنەوەیان لەسەر کرد.\nلەو شەوەوە دەرگاکان داخراون، بەشێک لە ژوورەکان کراوەن بەڵام نهێنییەکە لەناو ساردخانەی مردووانە.\nکلیلەکان بدۆزنەوە و ڕزگارتان بێت... لارا هێشتا لەناو تاریکییەکەدا دەگەڕێت!",
        ),
      ),
    )
    // Waiting benches left side of lobby
    addBench(-5.0f, 8.8f, 2.2f, 0.65f)
    addBench(-5.0f, 6.2f, 2.2f, 0.65f)
    // Blood splatter note on lobby pillar
    boxes.add(WorldBox(-2.2f, 1.6f, 4.0f, 0.55f, 3.25f, 0.55f, TexId.BLOOD_WALL))
    boxes.add(WorldBox(2.2f, 1.6f, 4.0f, 0.55f, 3.25f, 0.55f, TexId.WALL_HOSPITAL))

    // --- CORRIDOR PROPS (Wheeled Gurney, IV stand, overturned chair) ---
    addHospitalBed(-1.35f, -7.2f, vertical = true)
    addHospitalBed(1.42f, -15.6f, vertical = true)
    // Faint glowing spine corridor ceiling tubes
    addCeilingLight(0f, 3.16f, 7.8f, 0.85f, 0.92f, 0.88f, 2.4f, flicker = 1.6f)
    addCeilingLight(0f, 3.16f, 0.2f, 0.72f, 0.90f, 0.84f, 1.9f, flicker = 7.5f)
    addCeilingLight(0f, 3.16f, -9.0f, 0.78f, 0.86f, 0.82f, 1.4f, flicker = 12.0f, requiresBreaker = true)
    addCeilingLight(0f, 3.16f, -18.5f, 0.58f, 0.84f, 0.96f, 1.8f, flicker = 4.2f)

    // --- ROOM 2: NURSE STATION (West Front) ---
    addCabinetWithDrawers(
      idPrefix = "nurse_cab", label = "دۆڵابی پەرستاران",
      cx = -6.8f, cz = 1.2f, w = 2.4f, h = 1.0f, d = 0.78f,
      drawerCount = 3, horizontal = true, outDirX = 0f, outDirZ = 1f, isMetal = true,
      tex = TexId.METAL_RUST,
    )
    addItemInDrawer("key_ward_a", ItemType.KEY, KeyId.WARD_A.titleKurdish, "nurse_cab_2", KeyId.WARD_A)
    addItemInDrawer("bat_nurse", ItemType.BATTERY, "پاتری لایت", "nurse_cab_0")
    // Crowbar leaning on side table in Nurse Station!
    boxes.add(WorldBox(-10.2f, 0.42f, 2.6f, 0.8f, 0.84f, 1.4f, TexId.WOOD_DARK))
    items.add(WorldItem("item_crowbar", ItemType.CROWBAR, "میلە ئاسن", -10.1f, 0.90f, 2.6f))
    addCeilingLight(-6.6f, 3.16f, 2.2f, 0.82f, 0.92f, 0.86f, 2.0f, flicker = 2.8f)

    // --- ROOM 3: UTILITY / BREAKER ROOM (East Front — Unlocked!) ---
    // Breaker Box on east wall (indicator light rendered dynamically in HospitalRenderer)
    boxes.add(WorldBox(9.5f, 1.42f, 2.7f, 0.28f, 0.86f, 0.62f, TexId.METAL_RUST, emissive = 0.14f))
    addCabinetWithDrawers(
      idPrefix = "util_tool", label = "چەکمەجەی ئامراز",
      cx = 6.2f, cz = 0.55f, w = 1.9f, h = 0.96f, d = 0.72f,
      drawerCount = 2, horizontal = true, outDirX = 0f, outDirZ = 1f, isMetal = true,
      tex = TexId.METAL_RUST, jammedIndex = 1,
    )
    addItemInDrawer("med_util", ItemType.MEDKIT, "دەرمانی هێورکەرەوە", "util_tool_1")
    addItemInDrawer("bat_util", ItemType.BATTERY, "پاتری لایت", "util_tool_0")
    addCeilingLight(6.0f, 3.16f, 2.7f, 0.95f, 0.68f, 0.42f, 1.5f, flicker = 5.4f)

    // --- ROOM 4: PATIENT WARD A (West Mid) ---
    addHospitalBed(-11.2f, -6.4f, vertical = false)
    addHospitalBed(-11.2f, -2.8f, vertical = false)
    addHospitalBed(-6.6f, -6.4f, vertical = false)
    addNightstandWithDrawers("ward_ns1", "چەکمەجەی تەخت ١", -11.8f, -4.5f, 0f, 1f, false)
    addNightstandWithDrawers("ward_ns2", "چەکمەجەی تەخت ٢", -6.6f, -4.5f, 0f, -1f, false)
    addItemInDrawer("key_pharmacy", ItemType.KEY, KeyId.PHARMACY.titleKurdish, "ward_ns2_0", KeyId.PHARMACY)
    addItemInDrawer("med_ward", ItemType.MEDKIT, "دەرمانی هێورکەرەوە", "ward_ns1_1")
    items.add(
      WorldItem(
        "note_ward", ItemType.NOTE, "تێبینی نەخۆشی ٤٠٤", -9.5f, 0.65f, -6.2f,
        note = NoteEntry(
          "note_ward",
          "یادداشتی دوایین شەوی لارا",
          "«گوێم لە دەنگی پێی پزیشکەکانە لە دەرەوە... ڕووناکییەکانیان هەموو کوژاندەوە.\nئەگەر کەسێک ئەم کاغەزە دەخوێنێتەوە، من لێرە نەماوم... بەڵام سێبەرێکی تر بە ناوی منەوە لە ڕێڕەوەکەدا دەڕوات!\nمیلە ئاسنەکە لە بنکەی پەرستارانە بۆ شکاندنی چەکمەجە قورسەکان.»",
        ),
      ),
    )
    addCeilingLight(-8.2f, 3.16f, -4.5f, 0.72f, 0.86f, 0.80f, 1.6f, flicker = 8.4f, requiresBreaker = true)

    // --- ROOM 5: PHARMACY (East Mid) ---
    addCabinetWithDrawers(
      idPrefix = "pharm_cab", label = "دۆڵابی دەرمان",
      cx = 7.4f, cz = -7.6f, w = 3.2f, h = 1.05f, d = 0.78f,
      drawerCount = 4, horizontal = true, outDirX = 0f, outDirZ = 1f, isMetal = true,
      tex = TexId.METAL_MORGUE,
    )
    addItemInDrawer("key_lab", ItemType.KEY, KeyId.LAB.titleKurdish, "pharm_cab_2", KeyId.LAB)
    addItemInDrawer("med_pharm", ItemType.MEDKIT, "دەرمانی هێورکەرەوە", "pharm_cab_1")
    addItemInDrawer("bat_pharm", ItemType.BATTERY, "پاتری لایت", "pharm_cab_3")
    boxes.add(WorldBox(11.4f, 1.25f, -4.5f, 0.7f, 2.5f, 4.8f, TexId.METAL_MORGUE))

    // --- ROOM 6: DIAGNOSTIC LAB (East Deep) ---
    boxes.add(WorldBox(7.2f, 0.45f, -13.0f, 3.0f, 0.9f, 1.2f, TexId.METAL_MORGUE))
    addCabinetWithDrawers(
      idPrefix = "lab_cab", label = "چەکمەجەی تاقیگە",
      cx = 11.4f, cz = -13.0f, w = 2.8f, h = 0.98f, d = 0.78f,
      drawerCount = 3, horizontal = false, outDirX = -1f, outDirZ = 0f, isMetal = true,
      tex = TexId.METAL_MORGUE,
    )
    addItemInDrawer("key_or", ItemType.KEY, KeyId.OPERATING_ROOM.titleKurdish, "lab_cab_1", KeyId.OPERATING_ROOM)
    addItemInDrawer("bat_lab", ItemType.BATTERY, "پاتری لایت", "lab_cab_2")
    addCeilingLight(7.2f, 3.16f, -13.0f, 0.62f, 0.92f, 0.98f, 2.0f, flicker = 3.1f)

    // --- ROOM 7: OPERATING ROOM (West Deep) ---
    // Surgical table directly under cold dramatic overhead surgical lamp!
    boxes.add(WorldBox(-7.8f, 0.48f, -13.0f, 2.6f, 0.96f, 1.0f, TexId.METAL_MORGUE, roughness = 0.25f))
    boxes.add(WorldBox(-7.8f, 0.98f, -13.0f, 2.4f, 0.14f, 0.88f, TexId.MATTRESS))
    boxes.add(WorldBox(-7.8f, 2.68f, -13.0f, 1.1f, 0.14f, 1.1f, TexId.METAL_MORGUE, emissive = 1.1f, collide = false))
    addCabinetWithDrawers(
      idPrefix = "or_cab", label = "چەکمەجەی ئامێری نەشتەرگەری",
      cx = -12.4f, cz = -13.0f, w = 2.6f, h = 1.0f, d = 0.78f,
      drawerCount = 3, horizontal = false, outDirX = 1f, outDirZ = 0f, isMetal = true,
      tex = TexId.METAL_MORGUE,
    )
    addItemInDrawer("key_director", ItemType.KEY, KeyId.DIRECTOR.titleKurdish, "or_cab_0", KeyId.DIRECTOR)
    addItemInDrawer("med_or", ItemType.MEDKIT, "دەرمانی هێورکەرەوە", "or_cab_2")
    addCeilingLight(-7.8f, 2.60f, -13.0f, 0.82f, 0.96f, 1.0f, 3.2f, flicker = 6.2f)

    // --- ROOM 8: DIRECTOR'S OFFICE (East North) ---
    addCabinetWithDrawers(
      idPrefix = "dir_desk", label = "مێزی بەڕێوەبەر",
      cx = 7.4f, cz = -21.8f, w = 2.8f, h = 0.92f, d = 0.95f,
      drawerCount = 3, horizontal = true, outDirX = 0f, outDirZ = 1f, isMetal = false,
      tex = TexId.WOOD_DARK,
    )
    addItemInDrawer("key_morgue", ItemType.KEY, KeyId.MORGUE.titleKurdish, "dir_desk_2", KeyId.MORGUE)
    addItemInDrawer("bat_dir", ItemType.BATTERY, "پاتری لایت", "dir_desk_0")
    items.add(
      WorldItem(
        "note_dir", ItemType.NOTE, "بڕیاری بەڕێوەبەر", 7.2f, 0.98f, -21.7f,
        note = NoteEntry(
          "note_dir",
          "نامەی کۆتایی بەڕێوەبەر — نهێنی ٤٠٤",
          "ئێمە هەڵەمان کرد... لارا نەیدەویست بمرێت، و ئێستا چیتر ناتوانین ڕایبگرین!\nکلیلی سەرەکی دەرچوونمان لەناو چەکمەجەی ساردخانەی مردووان شاردەوە تا هیچ کەس نەتوانێت دەربچێت.\nئەگەر لەگەڵ هاوڕێکانت هاتوویت، جیا مەبنەوە — لە تاریکیدا تەنها یەک لایت بەس نییە!",
        ),
      ),
    )

    // --- ROOM 9: MORGUE / COLD STORAGE (West North — Final Master Key!) ---
    // Bank of 6 realistic long stainless-steel pull-out mortuary drawers!
    boxes.add(WorldBox(-8.2f, 1.15f, -24.3f, 5.4f, 2.3f, 1.35f, TexId.METAL_MORGUE, roughness = 0.30f))
    val mxs = listOf(-10.0f, -8.2f, -6.4f)
    val mys = listOf(0.58f, 1.36f)
    var mIdx = 0
    for (my in mys) {
      for (mx in mxs) {
        val dr = WorldDrawer(
          id = "morgue_d$mIdx",
          nameKurdish = "چەکمەجەی ساردخانە ${mIdx + 1}",
          baseX = mx, baseY = my, baseZ = -23.58f,
          width = 0.96f, height = 0.56f, depth = 1.12f,
          outDirX = 0f, outDirZ = 1f, maxSlide = 0.92f,
          isMetal = true,
        )
        drawers.add(dr)
        if (mIdx == 4) {
          addItemInDrawer("key_exit_master", ItemType.KEY, KeyId.EXIT_MASTER.titleKurdish, dr.id, KeyId.EXIT_MASTER)
        } else if (mIdx == 1) {
          addItemInDrawer("bat_morgue", ItemType.BATTERY, "پاتری لایت", dr.id)
        }
        mIdx++
      }
    }
    addCeilingLight(-8.2f, 3.16f, -21.2f, 0.42f, 0.78f, 0.95f, 2.5f, flicker = 3.8f)

    // --- 6 SCRIPTED APPARITION SCARE ZONES ---
    apparitions.add(
      ApparitionEvent("scare_corridor_1", 0f, 1.5f, 3.0f, 0f, -12.5f, 0f, durationSec = 2.3f),
    )
    apparitions.add(
      ApparitionEvent("scare_ward_a", -5.2f, -4.5f, 3.2f, -11.4f, -4.5f, 90f, durationSec = 1.9f, driftsToward = true),
    )
    apparitions.add(
      ApparitionEvent("scare_pharmacy", 5.2f, -4.5f, 3.0f, 10.6f, -7.0f, -90f, durationSec = 1.8f),
    )
    apparitions.add(
      ApparitionEvent("scare_or", -5.4f, -13.0f, 3.2f, -10.8f, -13.0f, 90f, durationSec = 2.2f, driftsToward = true),
    )
    apparitions.add(
      ApparitionEvent("scare_director", 5.8f, -21.2f, 3.0f, 10.8f, -23.0f, -120f, durationSec = 2.0f),
    )
    apparitions.add(
      ApparitionEvent("scare_morgue", -6.2f, -21.2f, 3.2f, -2.8f, -21.2f, -90f, durationSec = 2.5f, driftsToward = true),
    )
  }

  private fun addFloor(x0: Float, x1: Float, z0: Float, z1: Float, tex: TexId, roughness: Float) {
    val sx = x1 - x0; val sz = z1 - z0
    boxes.add(
      WorldBox(
        (x0 + x1) * 0.5f, -0.05f, (z0 + z1) * 0.5f,
        sx, 0.10f, sz, tex, roughness = roughness, collide = false, uvScaleX = 0.5f, uvScaleZ = 0.5f,
      ),
    )
  }

  private fun addCeiling(x0: Float, x1: Float, z0: Float, z1: Float) {
    val sx = x1 - x0; val sz = z1 - z0
    boxes.add(
      WorldBox(
        (x0 + x1) * 0.5f, wallHeight + 0.05f, (z0 + z1) * 0.5f,
        sx, 0.10f, sz, TexId.CEILING_TILE, roughness = 0.92f, collide = false, uvScaleX = 0.45f, uvScaleZ = 0.45f,
      ),
    )
  }

  private fun addWallZ(x0: Float, x1: Float, z: Float, tex: TexId) {
    val sx = x1 - x0
    boxes.add(
      WorldBox(
        (x0 + x1) * 0.5f, wallHeight * 0.5f, z,
        sx, wallHeight, 0.24f, tex, roughness = 0.85f, uvScaleX = 0.35f, uvScaleY = 0.32f,
      ),
    )
  }

  private fun addWallX(z0: Float, z1: Float, x: Float, tex: TexId) {
    val sz = z1 - z0
    boxes.add(
      WorldBox(
        x, wallHeight * 0.5f, (z0 + z1) * 0.5f,
        0.24f, wallHeight, sz, tex, roughness = 0.85f, uvScaleZ = 0.35f, uvScaleY = 0.32f,
      ),
    )
  }

  private fun addCorridorWallWithDoor(x: Float, zStart: Float, zEnd: Float, doorZ: Float, tex: TexId) {
    val halfDoor = 0.72f
    if (doorZ - halfDoor > zStart) {
      addWallX(zStart, doorZ - halfDoor, x, tex)
    }
    if (zEnd > doorZ + halfDoor) {
      addWallX(doorZ + halfDoor, zEnd, x, tex)
    }
    // Transom header above doorway
    boxes.add(WorldBox(x, 2.75f, doorZ, 0.26f, 1.0f, halfDoor * 2f, tex, roughness = 0.85f))
    // Dark metal door jambs
    boxes.add(WorldBox(x, 1.15f, doorZ - halfDoor, 0.30f, 2.3f, 0.08f, TexId.METAL_RUST))
    boxes.add(WorldBox(x, 1.15f, doorZ + halfDoor, 0.30f, 2.3f, 0.08f, TexId.METAL_RUST))
  }

  private fun addCeilingLight(
    x: Float, y: Float, z: Float,
    r: Float, g: Float, b: Float,
    intensity: Float, flicker: Float,
    requiresBreaker: Boolean = false,
  ) {
    boxes.add(WorldBox(x, y, z, 0.16f, 0.07f, 1.25f, TexId.METAL_MORGUE, emissive = 0f, collide = false))
    lights.add(WorldLight(x, y - 0.15f, z, r, g, b, intensity, flickerSpeed = flicker, requiresBreaker = requiresBreaker))
  }

  private fun addHospitalBed(cx: Float, cz: Float, vertical: Boolean) {
    val sx = if (vertical) 0.92f else 2.05f
    val sz = if (vertical) 2.05f else 0.92f
    boxes.add(WorldBox(cx, 0.42f, cz, sx, 0.12f, sz, TexId.METAL_RUST))
    boxes.add(WorldBox(cx, 0.56f, cz, sx - 0.08f, 0.18f, sz - 0.08f, TexId.MATTRESS, roughness = 0.95f))
    // Four bed legs
    val lx = sx * 0.44f; val lz = sz * 0.44f
    boxes.add(WorldBox(cx - lx, 0.21f, cz - lz, 0.07f, 0.42f, 0.07f, TexId.METAL_RUST))
    boxes.add(WorldBox(cx + lx, 0.21f, cz - lz, 0.07f, 0.42f, 0.07f, TexId.METAL_RUST))
    boxes.add(WorldBox(cx - lx, 0.21f, cz + lz, 0.07f, 0.42f, 0.07f, TexId.METAL_RUST))
    boxes.add(WorldBox(cx + lx, 0.21f, cz + lz, 0.07f, 0.42f, 0.07f, TexId.METAL_RUST))
    // Headboard
    if (vertical) {
      boxes.add(WorldBox(cx, 0.78f, cz - sz * 0.48f, sx, 0.65f, 0.07f, TexId.METAL_RUST))
    } else {
      boxes.add(WorldBox(cx - sx * 0.48f, 0.78f, cz, 0.07f, 0.65f, sz, TexId.METAL_RUST))
    }
  }

  private fun addBench(cx: Float, cz: Float, sx: Float, sz: Float) {
    boxes.add(WorldBox(cx, 0.46f, cz, sx, 0.09f, sz, TexId.WOOD_DARK))
    boxes.add(WorldBox(cx, 0.78f, cz - sz * 0.42f, sx, 0.55f, 0.08f, TexId.WOOD_DARK))
    boxes.add(WorldBox(cx - sx * 0.42f, 0.22f, cz, 0.09f, 0.44f, sz * 0.85f, TexId.METAL_RUST))
    boxes.add(WorldBox(cx + sx * 0.42f, 0.22f, cz, 0.09f, 0.44f, sz * 0.85f, TexId.METAL_RUST))
  }

  private fun addCabinetWithDrawers(
    idPrefix: String,
    label: String,
    cx: Float, cz: Float,
    w: Float, h: Float, d: Float,
    drawerCount: Int,
    horizontal: Boolean,
    outDirX: Float, outDirZ: Float,
    isMetal: Boolean,
    tex: TexId,
    jammedIndex: Int = -1,
  ) {
    // Solid body frame slightly recessed behind drawers
    val bodyW = if (horizontal) w else d
    val bodyD = if (horizontal) d else w
    boxes.add(WorldBox(cx, h * 0.5f, cz, bodyW, h, bodyD, tex, roughness = if (isMetal) 0.4f else 0.78f))

    val span = w / drawerCount
    for (i in 0 until drawerCount) {
      val offset = -w * 0.5f + span * (i + 0.5f)
      val dx = if (horizontal) cx + offset else cx + outDirX * (d * 0.5f - 0.14f)
      val dz = if (horizontal) cz + outDirZ * (d * 0.5f - 0.14f) else cz + offset
      val dr = WorldDrawer(
        id = "${idPrefix}_$i",
        nameKurdish = "$label ${i + 1}",
        baseX = dx, baseY = h * 0.64f, baseZ = dz,
        width = span * 0.84f, height = 0.22f, depth = 0.44f,
        outDirX = outDirX, outDirZ = outDirZ, maxSlide = 0.36f,
        isMetal = isMetal,
        isJammed = i == jammedIndex,
      )
      drawers.add(dr)
    }
  }

  private fun addNightstandWithDrawers(
    idPrefix: String, label: String,
    cx: Float, cz: Float,
    outDirX: Float, outDirZ: Float,
    isMetal: Boolean,
  ) {
    boxes.add(WorldBox(cx, 0.38f, cz, 0.58f, 0.76f, 0.52f, TexId.WOOD_DARK))
    for (i in 0 until 2) {
      val dy = if (i == 0) 0.56f else 0.28f
      drawers.add(
        WorldDrawer(
          id = "${idPrefix}_$i",
          nameKurdish = if (i == 0) "$label (سەرەوە)" else "$label (خوارەوە)",
          baseX = cx + outDirX * 0.11f, baseY = dy, baseZ = cz + outDirZ * 0.11f,
          width = 0.46f, height = 0.19f, depth = 0.38f,
          outDirX = outDirX, outDirZ = outDirZ, maxSlide = 0.32f,
          isMetal = isMetal,
        ),
      )
    }
  }

  private fun addItemInDrawer(
    id: String, type: ItemType, nameKurdish: String, drawerId: String, keyId: KeyId? = null,
  ) {
    val dr = drawers.first { it.id == drawerId }
    items.add(
      WorldItem(
        id = id, type = type, nameKurdish = nameKurdish,
        x = dr.baseX, y = dr.baseY - 0.03f, z = dr.baseZ,
        keyId = keyId, attachedDrawerId = drawerId,
      ),
    )
  }

  fun roomNameAt(x: Float, z: Float): String {
    for (r in rooms) {
      if (x >= r.minX && x <= r.maxX && z >= r.minZ && z <= r.maxZ) {
        r.explored = true
        return r.name
      }
    }
    return "ڕێڕەوی سەرەکی"
  }
}
