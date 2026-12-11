package com.vm2st.giflex.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vm2st.giflex.ExportOptions
import com.vm2st.giflex.GifUiState
import com.vm2st.giflex.GifViewModel
import com.vm2st.giflex.editor.EditState
import com.vm2st.giflex.ui.components.GifPreview
import com.vm2st.giflex.ui.components.Glyph
import com.vm2st.giflex.ui.components.GlyphIcon
import com.vm2st.giflex.ui.components.PillButton
import com.vm2st.giflex.ui.components.PreviewBadge
import com.vm2st.giflex.ui.components.PrimaryPill
import com.vm2st.giflex.ui.components.SectionLabel
import com.vm2st.giflex.ui.components.ThumbCell
import com.vm2st.giflex.ui.theme.LocalGifPalette
import kotlin.math.roundToInt

@Composable
fun EditorScreen(ui: GifUiState, vm: GifViewModel) {
    val p = LocalGifPalette.current
    val edit = ui.edit ?: return
    var exportOpen by remember { mutableStateOf(false) }
    var moveOpen by remember { mutableStateOf(false) }

    val createDoc = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/gif")
    ) { uri ->
        if (uri != null) vm.startExport(uri)
    }

    if (edit.count == 0) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            GlyphIcon(Glyph.TRASH, p.textMuted, Modifier.size(44.dp))
            Spacer(Modifier.height(12.dp))
            Text(
                "Все кадры удалены",
                color = p.text,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                "Отмените действие или сбросьте монтаж",
                color = p.textMuted,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("Отменить", onClick = vm::editorUndo, glyph = Glyph.UNDO)
                PillButton("Сброс", onClick = vm::editorReset, glyph = Glyph.RESET)
            }
        }
        return
    }

    var scrub by remember { mutableFloatStateOf(edit.playhead.toFloat()) }
    var selection by remember { mutableStateOf(edit.selLo.toFloat()..edit.selHi.toFloat()) }
    var selecting by remember { mutableStateOf(false) }

    LaunchedEffect(edit.playhead) { scrub = edit.playhead.toFloat() }
    LaunchedEffect(edit.selLo, edit.selHi) {
        if (!selecting) selection = edit.selLo.toFloat()..edit.selHi.toFloat()
    }
    LaunchedEffect(edit.count) {
        scrub = scrub.coerceIn(0f, (edit.count - 1).toFloat())
        val a = selection.start.coerceIn(0f, (edit.count - 1).toFloat())
        val b = selection.endInclusive.coerceIn(0f, (edit.count - 1).toFloat())
        selection = minOf(a, b)..maxOf(a, b)
    }

    val positionMs = remember(edit.frames, edit.playhead) {
        var acc = 0L
        for (i in 0 until edit.playhead.coerceIn(0, edit.count)) acc += edit.frames[i].delayMs
        acc
    }
    val prefix = remember(edit.frames) {
        val arr = LongArray(edit.frames.size + 1)
        for (i in edit.frames.indices) arr[i + 1] = arr[i] + edit.frames[i].delayMs
        arr
    }
    val selectedMs = prefix[edit.selHi + 1] - prefix[edit.selLo]

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        GifPreview(
            bitmap = ui.bitmap,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            zoomable = false,
            onTap = vm::togglePlay,
        ) {
            PreviewBadge(
                text = "кадр ${edit.playhead + 1} / ${edit.count}",
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
            )
            if (edit.dirty) {
                PreviewBadge(
                    text = "изменено · ${formatDuration(edit.totalMs)}",
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                )
            }
            if (!ui.playing) {
                PreviewBadge(
                    text = "нажмите, чтобы проиграть монтаж",
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Позиция", color = p.textMuted, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.weight(1f))
            Text(
                "${formatClock(positionMs)} · кадр ${edit.playhead + 1} из ${edit.count}",
                color = p.textSecondary,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
        Slider(
            value = scrub.coerceIn(0f, (edit.count - 1).toFloat()),
            onValueChange = { scrub = it },
            onValueChangeFinished = { vm.editorSeek(scrub.roundToInt()) },
            valueRange = 0f..(edit.count - 1).coerceAtLeast(1).toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = p.primary,
                activeTrackColor = p.primary,
                inactiveTrackColor = p.surfaceHigh,
            ),
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Выделение", color = p.textMuted, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.width(8.dp))
            Text(
                "${edit.selLo + 1}–${edit.selHi + 1} · ${edit.selSize} кадр(ов) · ${formatSeconds(selectedMs)}",
                color = p.textSecondary,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            PillButton(
                "В позицию",
                onClick = { moveOpen = true },
                compact = true,
                glyph = Glyph.RIGHT,
            )
        }
        RangeSlider(
            value = selection,
            onValueChange = {
                selecting = true
                selection = it
                vm.editorSelect(it.start.roundToInt(), it.endInclusive.roundToInt())
            },
            onValueChangeFinished = {
                selecting = false
                vm.editorSelect(selection.start.roundToInt(), selection.endInclusive.roundToInt())
            },
            valueRange = 0f..(edit.count - 1).coerceAtLeast(1).toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = p.primary,
                activeTrackColor = p.primary,
                inactiveTrackColor = p.surfaceHigh,
            ),
        )

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ActionTile(Glyph.CHECK, "Оставить", Modifier.weight(1f)) { vm.editorTrim() }
            ActionTile(Glyph.TRASH, "Удалить", Modifier.weight(1f)) { vm.editorDelete() }
            ActionTile(Glyph.COPY, "Копия", Modifier.weight(1f)) { vm.editorCopy() }
            ActionTile(Glyph.CUT, "Вырезать", Modifier.weight(1f)) { vm.editorCut() }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ActionTile(
                Glyph.PASTE,
                "Вставить",
                Modifier.weight(1f),
                enabled = edit.clipboard.isNotEmpty(),
            ) { vm.editorPaste() }
            ActionTile(Glyph.PLUS, "Дубль", Modifier.weight(1f)) { vm.editorDuplicate() }
            ActionTile(
                Glyph.LEFT,
                "Влево",
                Modifier.weight(1f),
                enabled = edit.selLo > 0,
            ) { vm.editorMoveLeft() }
            ActionTile(
                Glyph.RIGHT,
                "Вправо",
                Modifier.weight(1f),
                enabled = edit.selHi < edit.count - 1,
            ) { vm.editorMoveRight() }
        }

        Spacer(Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Кадры")
            Spacer(Modifier.weight(1f))
            PillButton(
                "Отменить",
                onClick = vm::editorUndo,
                enabled = edit.undo.isNotEmpty(),
                glyph = Glyph.UNDO,
                compact = true,
            )
        }
        Spacer(Modifier.height(4.dp))
        LazyRow(
            Modifier
                .fillMaxWidth()
                .height(58.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(edit.count) { index ->
                val source = edit.frames[index].source
                var bmp by remember(source) { mutableStateOf<Bitmap?>(null) }
                LaunchedEffect(source) {
                    bmp = vm.thumbnailFor(source)
                }
                ThumbCell(
                    bitmap = bmp,
                    selected = index == edit.playhead,
                    onClick = { vm.editorSeek(index) },
                    modifier = Modifier
                        .width(54.dp)
                        .height(54.dp),
                    label = "${index + 1}",
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PillButton(
                "Сброс",
                onClick = vm::editorReset,
                enabled = edit.dirty || edit.undo.isNotEmpty(),
                glyph = Glyph.RESET,
            )
            PrimaryPill(
                "Сохранить GIF",
                onClick = { exportOpen = true },
                modifier = Modifier.weight(1f),
                glyph = Glyph.SAVE,
            )
        }

        Spacer(Modifier.height(10.dp))
    }

    if (moveOpen) {
        MoveToDialog(
            count = edit.count,
            initial = edit.selLo + 1,
            onDismiss = { moveOpen = false },
            onConfirm = { position ->
                moveOpen = false
                vm.editorMoveTo(position)
            },
        )
    }

    if (exportOpen) {
        ExportDialog(
            fileName = ui.fileName,
            initial = ExportOptions(),
            onDismiss = { exportOpen = false },
            onConfirm = { options ->
                exportOpen = false
                vm.requestExport(options)
                createDoc.launch(suggestedFileName(ui.fileName))
            },
        )
    }
}

@Composable
private fun MoveToDialog(
    count: Int,
    initial: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val p = LocalGifPalette.current
    var text by remember { mutableStateOf(initial.toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val value = text.trim().toIntOrNull()
                when {
                    value == null -> error = "Введите номер кадра"
                    value < 1 || value > count -> error = "Позиция от 1 до $count"
                    else -> {
                        error = null
                        onConfirm(value)
                    }
                }
            }) {
                Text("Перенести", color = p.primary, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = p.textMuted)
            }
        },
        title = { Text("Перенести кадры", color = p.text) },
        text = {
            Column {
                Text(
                    "Выделенные кадры встанут так, чтобы первый из них был на позиции N. " +
                        "Всего в монтаже $count кадров.",
                    color = p.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    singleLine = true,
                    placeholder = { Text("например 1", color = p.textMuted) },
                    textStyle = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.primary,
                        unfocusedBorderColor = p.outline,
                        focusedTextColor = p.text,
                        unfocusedTextColor = p.text,
                        cursorColor = p.primary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = p.danger, style = MaterialTheme.typography.labelLarge)
                }
            }
        },
        shape = RoundedCornerShape(24.dp),
        containerColor = p.surface,
    )
}

@Composable
private fun ActionTile(
    glyph: Glyph,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val p = LocalGifPalette.current
    Column(
        modifier = modifier
            .height(58.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (enabled) p.surface else p.surface.copy(alpha = 0.45f))
            .clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        GlyphIcon(
            glyph,
            if (enabled) p.textSecondary else p.textMuted.copy(alpha = 0.5f),
            Modifier.size(17.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            color = if (enabled) p.textSecondary else p.textMuted.copy(alpha = 0.5f),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            maxLines = 1,
        )
    }
}

fun suggestedFileName(name: String): String {
    val base = if (name.endsWith(".gif", ignoreCase = true)) name.dropLast(4) else name
    return if (base.isBlank()) "giflex_edited.gif" else "${base}_edited.gif"
}

/** Для превью в диалоге — небольшой подсчёт, чтобы не тянуть лишние данные. */
internal fun EditState.shortSummary(): String =
    "${count} кадров · ${formatDuration(totalMs)}"
