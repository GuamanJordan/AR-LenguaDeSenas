package com.espe.arlenguadesenas.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
fun RecognitionOverlay(isHandDetected: Boolean, modifier: Modifier = Modifier) {
    val color = if (isHandDetected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    Canvas(modifier.fillMaxSize()) {
        val margin = 20.dp.toPx()
        val left = margin
        val right = size.width - margin
        val top = size.height * 0.21f
        val bottom = size.height * 0.84f
        val length = 26.dp.toPx()
        val radius = 10.dp.toPx()
        for ((corner, direction) in listOf(
            Offset(left, top) to Offset(1f, 1f),
            Offset(right, top) to Offset(-1f, 1f),
            Offset(left, bottom) to Offset(1f, -1f),
            Offset(right, bottom) to Offset(-1f, -1f)
        )) {
            val (x, y) = corner
            val (dx, dy) = direction
            val path = Path().apply {
                moveTo(x, y + dy * length)
                lineTo(x, y + dy * radius)
                quadraticBezierTo(x, y, x + dx * radius, y)
                lineTo(x + dx * length, y)
            }
            drawPath(path, color, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}
