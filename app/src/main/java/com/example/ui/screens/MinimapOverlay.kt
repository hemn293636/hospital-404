package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.game.MinimapSnapshot
import com.example.ui.theme.BrassAmber
import com.example.ui.theme.ClinicalTeal
import com.example.ui.theme.MistBorder
import com.example.ui.theme.ObsidianBlack
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun MinimapOverlay(
  map: MinimapSnapshot,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .background(ObsidianBlack.copy(alpha = 0.80f), RoundedCornerShape(10.dp))
      .border(1.dp, MistBorder, RoundedCornerShape(10.dp))
      .padding(8.dp),
  ) {
    Text(
      text = "نەخشەی نەخۆشخانە",
      style = MaterialTheme.typography.labelSmall,
      color = BrassAmber,
      modifier = Modifier.padding(bottom = 4.dp),
    )
    Box(modifier = Modifier.size(132.dp)) {
      Canvas(modifier = Modifier.matchParentSize()) {
        val minX = -15f; val maxX = 14f
        val minZ = -26f; val maxZ = 13f
        val sx = size.width / (maxX - minX)
        val sz = size.height / (maxZ - minZ)

        for (r in map.rooms) {
          val x0 = (r.minX - minX) * sx
          val z0 = (r.minZ - minZ) * sz
          val rw = (r.maxX - r.minX) * sx
          val rh = (r.maxZ - r.minZ) * sz
          drawRect(
            color = if (r.explored) ClinicalTeal.copy(alpha = 0.36f) else Color.White.copy(alpha = 0.08f),
            topLeft = Offset(x0, z0),
            size = Size(rw, rh),
          )
          drawRect(
            color = if (r.explored) ClinicalTeal.copy(alpha = 0.72f) else MistBorder.copy(alpha = 0.55f),
            topLeft = Offset(x0, z0),
            size = Size(rw, rh),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.4f),
          )
        }

        // Front exit marker (green)
        val ex = (map.exitX - minX) * sx
        val ez = (map.exitZ - minZ) * sz
        drawCircle(color = Color(0xFF4AD670), radius = 4.5f, center = Offset(ex, ez))

        // Remote online teammates (teal dot)
        for (rp in map.remotePlayers) {
          val rx = (rp.x - minX) * sx
          val rz = (rp.z - minZ) * sz
          drawCircle(color = ClinicalTeal, radius = 4.0f, center = Offset(rx, rz))
        }

        // Player arrow
        val px = (map.playerX - minX) * sx
        val pz = (map.playerZ - minZ) * sz
        val yawRad = Math.toRadians(map.playerYaw.toDouble())
        val dx = sin(yawRad).toFloat() * 10f
        val dz = -cos(yawRad).toFloat() * 10f
        drawLine(color = BrassAmber, start = Offset(px, pz), end = Offset(px + dx, pz + dz), strokeWidth = 2.6f)
        drawCircle(color = BrassAmber, radius = 4.2f, center = Offset(px, pz))
      }
    }
  }
}
