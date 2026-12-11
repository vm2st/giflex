package com.vm2st.giflex.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp

enum class Glyph {
    PLAY, PAUSE, PREV, NEXT, COPY, CUT, PASTE, TRASH, LEFT, RIGHT,
    SAVE, CLOCK, CHECK, PLUS, UNDO, FOLDER, CLOSE, LOOP, RESET, IMAGE,
}

/** Лёгкие рисованные иконки — без зависимости от material-icons-extended. */
@Composable
fun GlyphIcon(
    glyph: Glyph,
    tint: Color,
    modifier: Modifier = Modifier.size(20.dp),
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = (w * 0.085f).coerceAtLeast(1.3f)
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path()

        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(tint, Offset(w * x1, h * y1), Offset(w * x2, h * y2), sw, StrokeCap.Round)
        }

        fun roundRect(x: Float, y: Float, ww: Float, hh: Float, r: Float, fill: Boolean) {
            val radius = CornerRadius(w * r, w * r)
            if (fill) {
                drawRoundRect(tint, topLeft = Offset(w * x, h * y), size = Size(w * ww, h * hh), cornerRadius = radius)
            } else {
                drawRoundRect(
                    tint,
                    topLeft = Offset(w * x + sw / 2, h * y + sw / 2),
                    size = Size(w * ww - sw, h * hh - sw),
                    cornerRadius = radius,
                    style = stroke,
                )
            }
        }

        when (glyph) {
            Glyph.PLAY -> {
                path.moveTo(w * 0.33f, h * 0.22f)
                path.lineTo(w * 0.81f, h * 0.5f)
                path.lineTo(w * 0.33f, h * 0.78f)
                path.close()
                drawPath(path, tint)
            }

            Glyph.PAUSE -> {
                roundRect(0.3f, 0.22f, 0.14f, 0.56f, 0.05f, true)
                roundRect(0.56f, 0.22f, 0.14f, 0.56f, 0.05f, true)
            }

            Glyph.PREV -> {
                roundRect(0.22f, 0.22f, 0.1f, 0.56f, 0.04f, true)
                path.moveTo(w * 0.8f, h * 0.22f)
                path.lineTo(w * 0.38f, h * 0.5f)
                path.lineTo(w * 0.8f, h * 0.78f)
                path.close()
                drawPath(path, tint)
            }

            Glyph.NEXT -> {
                roundRect(0.68f, 0.22f, 0.1f, 0.56f, 0.04f, true)
                path.moveTo(w * 0.2f, h * 0.22f)
                path.lineTo(w * 0.62f, h * 0.5f)
                path.lineTo(w * 0.2f, h * 0.78f)
                path.close()
                drawPath(path, tint)
            }

            Glyph.COPY -> {
                roundRect(0.12f, 0.1f, 0.54f, 0.54f, 0.1f, false)
                roundRect(0.34f, 0.34f, 0.54f, 0.54f, 0.1f, false)
            }

            Glyph.CUT -> {
                drawCircle(tint, w * 0.1f, Offset(w * 0.3f, h * 0.78f), style = stroke)
                drawCircle(tint, w * 0.1f, Offset(w * 0.7f, h * 0.78f), style = stroke)
                line(0.22f, 0.18f, 0.62f, 0.66f)
                line(0.78f, 0.18f, 0.38f, 0.66f)
            }

            Glyph.PASTE -> {
                roundRect(0.22f, 0.14f, 0.56f, 0.72f, 0.1f, false)
                roundRect(0.37f, 0.06f, 0.26f, 0.16f, 0.06f, true)
            }

            Glyph.TRASH -> {
                line(0.18f, 0.26f, 0.82f, 0.26f)
                roundRect(0.36f, 0.14f, 0.28f, 0.12f, 0.04f, false)
                path.moveTo(w * 0.27f, h * 0.32f)
                path.lineTo(w * 0.33f, h * 0.86f)
                path.lineTo(w * 0.67f, h * 0.86f)
                path.lineTo(w * 0.73f, h * 0.32f)
                drawPath(path, tint, style = stroke)
                line(0.44f, 0.44f, 0.45f, 0.72f)
                line(0.56f, 0.44f, 0.55f, 0.72f)
            }

            Glyph.LEFT -> {
                line(0.78f, 0.5f, 0.24f, 0.5f)
                line(0.44f, 0.28f, 0.22f, 0.5f)
                line(0.44f, 0.72f, 0.22f, 0.5f)
            }

            Glyph.RIGHT -> {
                line(0.22f, 0.5f, 0.76f, 0.5f)
                line(0.56f, 0.28f, 0.78f, 0.5f)
                line(0.56f, 0.72f, 0.78f, 0.5f)
            }

            Glyph.SAVE -> {
                line(0.5f, 0.14f, 0.5f, 0.62f)
                line(0.31f, 0.44f, 0.5f, 0.64f)
                line(0.69f, 0.44f, 0.5f, 0.64f)
                line(0.2f, 0.84f, 0.8f, 0.84f)
            }

            Glyph.CLOCK -> {
                drawCircle(tint, w * 0.34f, Offset(w * 0.5f, h * 0.5f), style = stroke)
                line(0.5f, 0.5f, 0.5f, 0.28f)
                line(0.5f, 0.5f, 0.66f, 0.58f)
            }

            Glyph.CHECK -> {
                line(0.18f, 0.52f, 0.41f, 0.75f)
                line(0.41f, 0.75f, 0.82f, 0.27f)
            }

            Glyph.PLUS -> {
                line(0.5f, 0.18f, 0.5f, 0.82f)
                line(0.18f, 0.5f, 0.82f, 0.5f)
            }

            Glyph.UNDO -> {
                drawArc(
                    color = tint,
                    startAngle = 20f,
                    sweepAngle = 285f,
                    useCenter = false,
                    topLeft = Offset(w * 0.18f, h * 0.18f),
                    size = Size(w * 0.64f, h * 0.64f),
                    style = stroke,
                )
                line(0.18f, 0.2f, 0.18f, 0.46f)
                line(0.18f, 0.46f, 0.42f, 0.46f)
            }

            Glyph.FOLDER -> {
                path.moveTo(w * 0.14f, h * 0.3f)
                path.lineTo(w * 0.4f, h * 0.3f)
                path.lineTo(w * 0.48f, h * 0.2f)
                path.lineTo(w * 0.86f, h * 0.2f)
                path.lineTo(w * 0.86f, h * 0.8f)
                path.lineTo(w * 0.14f, h * 0.8f)
                path.close()
                drawPath(path, tint, style = stroke)
            }

            Glyph.CLOSE -> {
                line(0.24f, 0.24f, 0.76f, 0.76f)
                line(0.76f, 0.24f, 0.24f, 0.76f)
            }

            Glyph.LOOP -> {
                drawRoundRect(
                    tint,
                    topLeft = Offset(w * 0.15f, h * 0.3f),
                    size = Size(w * 0.64f, h * 0.4f),
                    cornerRadius = CornerRadius(w * 0.2f, w * 0.2f),
                    style = stroke,
                )
                path.moveTo(w * 0.78f, h * 0.36f)
                path.lineTo(w * 0.9f, h * 0.5f)
                path.lineTo(w * 0.78f, h * 0.64f)
                path.close()
                drawPath(path, tint)
            }

            Glyph.RESET -> {
                rotate(degrees = 40f, pivot = Offset(w / 2, h / 2)) {
                    drawArc(
                        color = tint,
                        startAngle = 140f,
                        sweepAngle = 270f,
                        useCenter = false,
                        topLeft = Offset(w * 0.18f, h * 0.18f),
                        size = Size(w * 0.64f, h * 0.64f),
                        style = stroke,
                    )
                }
                path.moveTo(w * 0.66f, h * 0.12f)
                path.lineTo(w * 0.9f, h * 0.22f)
                path.lineTo(w * 0.7f, h * 0.38f)
                path.close()
                drawPath(path, tint)
            }

            Glyph.IMAGE -> {
                roundRect(0.12f, 0.18f, 0.76f, 0.64f, 0.1f, false)
                drawCircle(tint, w * 0.07f, Offset(w * 0.34f, h * 0.38f))
                path.moveTo(w * 0.2f, h * 0.72f)
                path.lineTo(w * 0.42f, h * 0.48f)
                path.lineTo(w * 0.58f, h * 0.66f)
                path.lineTo(w * 0.68f, h * 0.56f)
                path.lineTo(w * 0.82f, h * 0.72f)
                drawPath(path, tint, style = stroke)
            }
        }
    }
}
