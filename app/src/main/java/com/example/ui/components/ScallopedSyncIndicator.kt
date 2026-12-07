package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ScallopedSyncIndicator(modifier: Modifier = Modifier) {
  val infiniteTransition = rememberInfiniteTransition(label = "scalloped_sync")
  val rotation by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 2400, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "scalloped_rotation",
    )
  val badgeColor = MaterialTheme.colorScheme.primaryContainer
  val innerDotColor = MaterialTheme.colorScheme.onPrimaryContainer

  Box(
    modifier = modifier.size(40.dp).semantics { contentDescription = "Syncing" },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.size(30.dp)) {
      val radius = size.minDimension / 2f
      val center = this.center
      val lobes = 8
      val steps = 96
      val path = Path()
      for (i in 0 until steps) {
        val angle = (2.0 * PI * i) / steps
        val r = radius * (0.86f + 0.14f * cos(lobes * angle).toFloat())
        val x = center.x + r * cos(angle).toFloat()
        val y = center.y + r * sin(angle).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
      }
      path.close()
      rotate(degrees = rotation, pivot = center) {
        drawPath(path = path, color = badgeColor)
        drawCircle(
          color = innerDotColor.copy(alpha = 0.25f),
          radius = radius * 0.36f,
          center = center,
        )
        drawCircle(
          color = innerDotColor,
          radius = radius * 0.14f,
          center = center.copy(x = center.x + radius * 0.32f),
        )
      }
    }
  }
}
