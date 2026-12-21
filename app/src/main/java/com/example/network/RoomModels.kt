package com.example.network

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class GameRoom(
  @DocumentId val id: String = "",
  val hostId: String = "",
  val roomCode: String = "",
  val status: String = "waiting",
  val memberUids: List<String> = emptyList(),
  val unlockedDoors: List<String> = emptyList(),
  val openedDrawers: List<String> = emptyList(),
  val collectedKeys: List<String> = emptyList(),
  val breakerOn: Boolean = false,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RoomPlayer(
  @DocumentId val id: String = "",
  val userId: String = "",
  val displayName: String = "",
  val x: Double = 0.0,
  val y: Double = 0.0,
  val z: Double = 9.2,
  val yaw: Double = 0.0,
  val pitch: Double = 0.0,
  val flashOn: Boolean = true,
  val crouching: Boolean = false,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

const val MAX_ROOM_PLAYERS = 15

/**
 * Spacious 5x3 spawn grid inside the open main lobby floor (x in [-2.3, 2.3], z in [7.4, 10.0])
 * so up to 15 friends spawn cleanly side-by-side without overlapping walls or furniture.
 */
fun computeLobbySpawn(slotIndex: Int): Pair<Float, Float> {
  val safeSlot = slotIndex.coerceIn(0, MAX_ROOM_PLAYERS - 1)
  val col = safeSlot % 5
  val row = safeSlot / 5
  val x = (col - 2) * 1.15f
  val z = 7.4f + row * 1.3f
  return x to z
}
