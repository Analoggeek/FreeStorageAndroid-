package io.analoggeek.freestorage.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import io.analoggeek.freestorage.model.SpeedSample
import io.analoggeek.freestorage.ui.theme.LocalFreeStoragePalette

@Composable
fun SparklineCanvas(
    samples: List<SpeedSample>,
    modifier: Modifier = Modifier,
    lineColor: Color = LocalFreeStoragePalette.current.secondary
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 4f || h <= 4f) return@Canvas

        val values = if (samples.size >= 2) {
            samples.map { it.speedBps.toFloat() }
        } else {
            listOf(0f, 0f, 0f, 0f)
        }

        val maxVal = (values.maxOrNull() ?: 0f).coerceAtLeast(1024f)
        val stepX = w / (values.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()

        values.forEachIndexed { idx, v ->
            val x = idx * stepX
            val normalized = (v / maxVal).coerceIn(0f, 1f)
            val y = h - (normalized * (h * 0.82f)) - (h * 0.09f)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent),
                startY = 0f,
                endY = h
            )
        )

        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(
                width = 2.4f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}
