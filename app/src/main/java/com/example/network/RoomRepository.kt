package com.example.network

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class RoomRepository(context: Context) {
  private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
    context.getString(R.string.firestore_database_id),
  )

  private val roomCodeChars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
  private val roomCodeRegex = Regex("^[A-Z0-9]{6}$")

  private fun currentUid(): String? = Firebase.auth.currentUser?.uid

  private fun sanitizeDisplayName(raw: String): String {
    val trimmed = raw.trim().take(24)
    return trimmed.ifEmpty { "یاریزان" }
  }

  fun normalizeRoomCode(raw: String): String =
    raw.trim().uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(6)

  private fun generateRoomCode(): String =
    buildString(6) {
      repeat(6) { append(roomCodeChars[Random.nextInt(roomCodeChars.length)]) }
    }

  suspend fun createRoom(displayName: String): Result<GameRoom> {
    val uid = currentUid() ?: return Result.failure(IllegalStateException("تکایە سەرەتا بچۆ ژوورەوە."))
    val safeName = sanitizeDisplayName(displayName)
    return try {
      var code = generateRoomCode()
      // Retry quickly if code happens to exist
      for (attempt in 0 until 4) {
        val snap = db.collection("rooms").document(code).get().await()
        if (!snap.exists()) break
        code = generateRoomCode()
      }
      val roomRef = db.collection("rooms").document(code)
      val roomMap = hashMapOf<String, Any>(
        "hostId" to uid,
        "roomCode" to code,
        "status" to "waiting",
        "memberUids" to listOf(uid),
        "unlockedDoors" to emptyList<String>(),
        "openedDrawers" to emptyList<String>(),
        "collectedKeys" to emptyList<String>(),
        "breakerOn" to false,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      roomRef.set(roomMap).await()

      val (hostX, hostZ) = computeLobbySpawn(0)
      val playerMap = hashMapOf<String, Any>(
        "userId" to uid,
        "displayName" to safeName,
        "x" to hostX.toDouble(),
        "y" to 0.0,
        "z" to hostZ.toDouble(),
        "yaw" to 0.0,
        "pitch" to 0.0,
        "flashOn" to true,
        "crouching" to false,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      roomRef.collection("players").document(uid).set(playerMap).await()

      Result.success(
        GameRoom(
          id = code,
          hostId = uid,
          roomCode = code,
          status = "waiting",
          memberUids = listOf(uid),
        ),
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      FirestoreErrorHandler.handleError(e, OperationType.CREATE, "rooms")
      Result.failure(e)
    }
  }

  suspend fun joinRoomByCode(rawCode: String, displayName: String): Result<GameRoom> {
    val uid = currentUid() ?: return Result.failure(IllegalStateException("تکایە سەرەتا بچۆ ژوورەوە."))
    val code = normalizeRoomCode(rawCode)
    if (!roomCodeRegex.matches(code)) {
      return Result.failure(IllegalArgumentException("کۆدی ژوور دەبێت ٦ پیت یان ژمارە بێت."))
    }
    val safeName = sanitizeDisplayName(displayName)
    val roomRef = db.collection("rooms").document(code)
    return try {
      val snap = roomRef.get().await()
      if (!snap.exists()) {
        return Result.failure(NoSuchElementException("ئەم ژوورە نەدۆزرایەوە، کۆدەکە بپشکنە."))
      }
      val room = snap.toGameRoom()
      val spawnIndex = if (room.memberUids.contains(uid)) room.memberUids.indexOf(uid) else room.memberUids.size
      if (!room.memberUids.contains(uid)) {
        if (room.memberUids.size >= MAX_ROOM_PLAYERS) {
          return Result.failure(IllegalStateException("ئەم ژوورە پڕ بووە (زۆرترین ١٥ یاریزان)."))
        }
        roomRef.update(
          mapOf(
            "memberUids" to FieldValue.arrayUnion(uid),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        ).await()
      }

      val (spawnX, spawnZ) = computeLobbySpawn(spawnIndex)
      val playerMap = hashMapOf<String, Any>(
        "userId" to uid,
        "displayName" to safeName,
        "x" to spawnX.toDouble(),
        "y" to 0.0,
        "z" to spawnZ.toDouble(),
        "yaw" to 0.0,
        "pitch" to 0.0,
        "flashOn" to true,
        "crouching" to false,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      roomRef.collection("players").document(uid).set(playerMap, SetOptions.merge()).await()

      val updatedMembers = if (room.memberUids.contains(uid)) room.memberUids else room.memberUids + uid
      Result.success(room.copy(memberUids = updatedMembers))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      FirestoreErrorHandler.handleError(e, OperationType.UPDATE, "rooms/$code")
      Result.failure(e)
    }
  }

  suspend fun startRoomGame(roomCode: String): Result<Unit> {
    val code = normalizeRoomCode(roomCode)
    return try {
      db.collection("rooms").document(code).update(
        mapOf(
          "status" to "playing",
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      FirestoreErrorHandler.handleError(e, OperationType.UPDATE, "rooms/$code")
      Result.failure(e)
    }
  }

  suspend fun leaveRoom(roomCode: String): Result<Unit> {
    val uid = currentUid() ?: return Result.success(Unit)
    val code = normalizeRoomCode(roomCode)
    if (!roomCodeRegex.matches(code)) return Result.success(Unit)
    val roomRef = db.collection("rooms").document(code)
    return try {
      runCatching { roomRef.collection("players").document(uid).delete().await() }
      val snap = runCatching { roomRef.get().await() }.getOrNull()
      val room = snap?.takeIf { it.exists() }?.toGameRoom()
      if (room != null && room.hostId == uid && room.memberUids.size <= 1) {
        runCatching { roomRef.delete().await() }
      } else {
        runCatching {
          roomRef.update(
            mapOf(
              "memberUids" to FieldValue.arrayRemove(uid),
              "updatedAt" to FieldValue.serverTimestamp(),
            ),
          ).await()
        }
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      FirestoreErrorHandler.handleError(e, OperationType.DELETE, "rooms/$code/players/$uid")
      Result.failure(e)
    }
  }

  suspend fun updatePlayerTransform(
    roomCode: String,
    displayName: String,
    x: Float,
    y: Float,
    z: Float,
    yaw: Float,
    pitch: Float,
    flashOn: Boolean,
    crouching: Boolean,
  ) {
    val uid = currentUid() ?: return
    val code = normalizeRoomCode(roomCode)
    if (!roomCodeRegex.matches(code)) return
    val safeName = sanitizeDisplayName(displayName)
    val safeX = if (x.isFinite()) x.coerceIn(-99f, 99f).toDouble() else 0.0
    val safeY = if (y.isFinite()) y.coerceIn(-19f, 49f).toDouble() else 0.0
    val safeZ = if (z.isFinite()) z.coerceIn(-99f, 99f).toDouble() else 9.2
    val safeYaw = if (yaw.isFinite()) yaw.coerceIn(-999f, 999f).toDouble() else 0.0
    val safePitch = if (pitch.isFinite()) pitch.coerceIn(-3.1f, 3.1f).toDouble() else 0.0

    val payload = hashMapOf<String, Any>(
      "userId" to uid,
      "displayName" to safeName,
      "x" to safeX,
      "y" to safeY,
      "z" to safeZ,
      "yaw" to safeYaw,
      "pitch" to safePitch,
      "flashOn" to flashOn,
      "crouching" to crouching,
      "updatedAt" to FieldValue.serverTimestamp(),
    )
    try {
      db.collection("rooms").document(code)
        .collection("players").document(uid)
        .set(payload)
        .await()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      FirestoreErrorHandler.handleError(e, OperationType.WRITE, "rooms/$code/players/$uid")
    }
  }

  suspend fun syncWorldEvent(
    roomCode: String,
    unlockedDoorId: String? = null,
    openedDrawerId: String? = null,
    collectedKeyId: String? = null,
    breakerOn: Boolean? = null,
    escaped: Boolean = false,
  ) {
    val code = normalizeRoomCode(roomCode)
    if (!roomCodeRegex.matches(code)) return
    val updates = hashMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
    if (unlockedDoorId != null) updates["unlockedDoors"] = FieldValue.arrayUnion(unlockedDoorId)
    if (openedDrawerId != null) updates["openedDrawers"] = FieldValue.arrayUnion(openedDrawerId)
    if (collectedKeyId != null) updates["collectedKeys"] = FieldValue.arrayUnion(collectedKeyId)
    if (breakerOn != null) updates["breakerOn"] = breakerOn
    if (escaped) updates["status"] = "escaped"
    if (updates.size <= 1) return

    try {
      db.collection("rooms").document(code).update(updates).await()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      FirestoreErrorHandler.handleError(e, OperationType.UPDATE, "rooms/$code")
    }
  }

  fun observeRoom(roomCode: String): Flow<GameRoom?> = callbackFlow {
    val code = normalizeRoomCode(roomCode)
    if (!roomCodeRegex.matches(code)) {
      trySend(null)
      close()
      return@callbackFlow
    }
    val reg = db.collection("rooms").document(code)
      .addSnapshotListener { snap, err ->
        if (err != null) {
          FirestoreErrorHandler.handleError(err, OperationType.GET, "rooms/$code")
          trySend(null)
          return@addSnapshotListener
        }
        if (snap != null && snap.exists()) {
          trySend(snap.toGameRoom())
        } else {
          trySend(null)
        }
      }
    awaitClose { reg.remove() }
  }

  fun observePlayers(roomCode: String): Flow<List<RoomPlayer>> = callbackFlow {
    val code = normalizeRoomCode(roomCode)
    if (!roomCodeRegex.matches(code)) {
      trySend(emptyList())
      close()
      return@callbackFlow
    }
    val reg = db.collection("rooms").document(code).collection("players")
      .addSnapshotListener { snap, err ->
        if (err != null) {
          FirestoreErrorHandler.handleError(err, OperationType.LIST, "rooms/$code/players")
          trySend(emptyList())
          return@addSnapshotListener
        }
        val list = snap?.documents?.mapNotNull { it.toRoomPlayer() }.orEmpty()
        trySend(list)
      }
    awaitClose { reg.remove() }
  }

  private fun DocumentSnapshot.toGameRoom(): GameRoom {
    val data = getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE).orEmpty()
    return GameRoom(
      id = id,
      hostId = (data["hostId"] as? String).orEmpty(),
      roomCode = (data["roomCode"] as? String) ?: id,
      status = (data["status"] as? String) ?: "waiting",
      memberUids = (data["memberUids"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
      unlockedDoors = (data["unlockedDoors"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
      openedDrawers = (data["openedDrawers"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
      collectedKeys = (data["collectedKeys"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
      breakerOn = (data["breakerOn"] as? Boolean) ?: false,
      createdAt = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
      updatedAt = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
    )
  }

  private fun DocumentSnapshot.toRoomPlayer(): RoomPlayer {
    val data = getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE).orEmpty()
    return RoomPlayer(
      id = id,
      userId = (data["userId"] as? String) ?: id,
      displayName = (data["displayName"] as? String).orEmpty().ifBlank { "یاریزان" },
      x = (data["x"] as? Number)?.toDouble() ?: 0.0,
      y = (data["y"] as? Number)?.toDouble() ?: 0.0,
      z = (data["z"] as? Number)?.toDouble() ?: 9.2,
      yaw = (data["yaw"] as? Number)?.toDouble() ?: 0.0,
      pitch = (data["pitch"] as? Number)?.toDouble() ?: 0.0,
      flashOn = (data["flashOn"] as? Boolean) ?: true,
      crouching = (data["crouching"] as? Boolean) ?: false,
      updatedAt = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
    )
  }
}
