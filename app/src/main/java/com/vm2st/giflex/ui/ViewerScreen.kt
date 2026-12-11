package com.vm2st.giflex.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import com.vm2st.giflex.GifUiState
import com.vm2st.giflex.GifViewModel
import com.vm2st.giflex.ui.components.CircleGlyphButton
import com.vm2st.giflex.ui.components.GifPreview
import com.vm2st.giflex.ui.components.Glyph
import com.vm2st.giflex.ui.components.GlyphIcon
import com.vm2st.giflex.ui.components.MetaChip
import com.vm2st.giflex.ui.components.PillButton
import com.vm2st.giflex.ui.components.PreviewBadge
import com.vm2st.giflex.ui.theme.LocalGifPalette
import kotlin.math.roundToInt

@Composable
fun ViewerScreen(ui: GifUiState, vm: GifViewModel) {
    val p = LocalGifPalette.current
    val info = ui.info ?: return
    var jumpOpen by remember { mutableStateOf(false) }

    var scrub by remember { mutableFloatStateOf(ui.currentFrame.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    val maxIndex = (ui.frameCount - 1).coerceAtLeast(1)

    LaunchedEffect(ui.currentFrame, ui.frameCount) {
        if (!dragging) scrub = ui.currentFrame.toFloat()
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetaChip("${info.width}×${info.height}", "размер")
            MetaChip("${info.frameCount}", "кадров")
            MetaChip(formatDuration(ui.durationMs), "длительность")
            MetaChip(formatBytes(ui.fileSize), "файл")
        }

        Spacer(Modifier.height(10.dp))

        GifPreview(
            bitmap = ui.bitmap,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            zoomable = true,
            onTap = vm::togglePlay,
        ) {
            PreviewBadge(
                text = "кадр ${ui.currentFrame + 1} / ${info.frameCount}",
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
            )
            if (ui.speed != 1f) {
                PreviewBadge(
                    text = "${ui.speed}×",
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                )
            }
            if (ui.seeking) {
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(50))
                        .background(p.surface.copy(alpha = 0.9f))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(Glyph.CLOCK, p.textSecondary, Modifier.size(15.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            ui.seekProgress?.let { "Перематываем ${(it * 100).roundToInt()}%" }
                                ?: "Перематываем…",
                            color = p.text,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            } else if (!ui.playing) {
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(p.primary.copy(alpha = 0.78f))
                        .clickable { vm.togglePlay() },
                    contentAlignment = Alignment.Center,
                ) {
                    GlyphIcon(Glyph.PLAY, p.onPrimary, Modifier.size(26.dp))
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Таймлайн
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(p.surface)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            val shownFrame = (if (dragging) scrub.roundToInt() else ui.currentFrame)
                .coerceIn(0, (ui.frameCount - 1).coerceAtLeast(0))
            val shownTime = ui.timeline?.timeOfFrame(shownFrame) ?: 0L
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    formatClock(shownTime),
                    color = p.text,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    letterSpacing = (-0.5).sp,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "кадр ${shownFrame + 1} / ${ui.frameCount}",
                    color = p.textMuted,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
            Row(
                Modifier.padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    -60_000L to "−1 мин",
                    -10_000L to "−10 с",
                    10_000L to "+10 с",
                    60_000L to "+1 мин",
                ).forEach { (delta, label) ->
                    PillButton(
                        text = label,
                        onClick = {
                            val target = (shownTime + delta).coerceIn(0L, ui.durationMs.coerceAtLeast(0L))
                            ui.timeline?.let { vm.seekViewer(it.frameAtTime(target)) }
                        },
                        compact = true,
                    )
                }
            }
            Slider(
                value = scrub.coerceIn(0f, maxIndex.toFloat()),
                onValueChange = {
                    dragging = true
                    scrub = it
                },
                onValueChangeFinished = {
                    dragging = false
                    vm.seekViewer(scrub.roundToInt())
                },
                valueRange = 0f..maxIndex.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = p.primary,
                    activeTrackColor = p.primary,
                    inactiveTrackColor = p.surfaceHigh,
                ),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(RoundedCornerShape(10.dp)),
                horizontalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                val cells = ui.stripThumbs.ifEmpty { List(GifViewModel.STRIP_COUNT) { null } }
                val currentCell = if (ui.frameCount <= 1) 0 else
                    (ui.currentFrame.toLong() * (cells.size - 1) / (ui.frameCount - 1)).toInt()
                cells.forEachIndexed { index, bmp ->
                    val frame = if (ui.frameCount <= 1) 0
                    else ((ui.frameCount - 1).toLong() * index / (cells.size - 1)).toInt()
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(if (index == currentCell) p.primarySoft else p.surfaceHigh)
                            .clickable { vm.seekViewer(frame) },
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        if (index == currentCell) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(p.primary.copy(alpha = 0.18f)),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleGlyphButton(
                glyph = Glyph.CLOCK,
                onClick = { jumpOpen = true },
                size = 46.dp,
            )
            Spacer(Modifier.weight(1f))
            CircleGlyphButton(
                glyph = Glyph.PREV,
                onClick = { vm.step(-1) },
                size = 54.dp,
                enabled = ui.currentFrame > 0,
            )
            Spacer(Modifier.width(16.dp))
            Box(
                Modifier
                    .size(70.dp)
                    .clip(CircleShape)
                    .background(p.primary)
                    .clickable { vm.togglePlay() },
                contentAlignment = Alignment.Center,
            ) {
                GlyphIcon(
                    if (ui.playing) Glyph.PAUSE else Glyph.PLAY,
                    p.onPrimary,
                    Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.width(16.dp))
            CircleGlyphButton(
                glyph = Glyph.NEXT,
                onClick = { vm.step(1) },
                size = 54.dp,
                enabled = ui.currentFrame < ui.frameCount - 1,
            )
            Spacer(Modifier.weight(1f))
            CircleGlyphButton(
                glyph = Glyph.LOOP,
                onClick = vm::toggleLoop,
                size = 46.dp,
                selected = ui.loop,
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Скорость",
                color = p.textMuted,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(end = 2.dp),
            )
            listOf(0.25f, 0.5f, 1f, 2f, 4f).forEach { speed ->
                PillButton(
                    text = prettySpeed(speed),
                    onClick = { vm.setSpeed(speed) },
                    selected = ui.speed == speed,
                    compact = true,
                )
            }
        }

        Spacer(Modifier.height(10.dp))
    }

    if (jumpOpen) {
        JumpDialog(
            frameCount = ui.frameCount,
            defaultValue = "${ui.currentFrame + 1}",
            onDismiss = { jumpOpen = false },
            onConfirm = { text, byFrame ->
                val error = vm.jump(text, byFrame)
                if (error == null) {
                    jumpOpen = false
                    null
                } else {
                    error
                }
            },
        )
    }
}

private fun prettySpeed(speed: Float): String = when (speed) {
    0.25f -> "0.25×"
    0.5f -> "0.5×"
    1f -> "1×"
    2f -> "2×"
    4f -> "4×"
    else -> "${speed}×"
}
