package com.vm2st.giflex.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.navigationBarsPadding as navPadding
import com.vm2st.giflex.ExportOptions
import com.vm2st.giflex.ExportQuality
import com.vm2st.giflex.GifUiState
import com.vm2st.giflex.GifViewModel
import com.vm2st.giflex.data.RecentItem
import com.vm2st.giflex.ui.components.BrandTag
import com.vm2st.giflex.ui.components.Glyph
import com.vm2st.giflex.ui.components.GlyphIcon
import com.vm2st.giflex.ui.components.PillButton
import com.vm2st.giflex.ui.components.PrimaryPill
import com.vm2st.giflex.ui.components.SectionLabel
import com.vm2st.giflex.ui.theme.GiflexTheme
import com.vm2st.giflex.ui.theme.LocalGifPalette
import com.vm2st.giflex.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun GiflexApp(vm: GifViewModel) {
    val ui by vm.ui.collectAsState()
    GiflexTheme(ui.theme) {
        val p = LocalGifPalette.current
        val context = LocalContext.current
        val openLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) vm.open(uri)
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(p.background)
        ) {
            if (ui.info == null) {
                HomeScreen(
                    ui = ui,
                    onOpen = { openLauncher.launch(arrayOf("image/gif")) },
                    onOpenRecent = vm::openRecent,
                    onRemoveRecent = vm::removeRecent,
                )
            } else {
                MainScreen(
                    ui = ui,
                    vm = vm,
                    onOpen = { openLauncher.launch(arrayOf("image/gif")) },
                )
            }

            ui.loading?.let { LoadingOverlay(it, ui.loadProgress) }
            if (ui.exporting) {
                ExportOverlay(ui.exportProgress, onCancel = vm::cancelExport)
            }
            if (ui.showAbout) {
                AboutDialog(onDismiss = { vm.setShowAbout(false) })
            }
            ui.error?.let { message ->
                AlertDialog(
                    onDismissRequest = vm::clearError,
                    confirmButton = {
                        TextButton(onClick = vm::clearError) {
                            Text("Понятно", color = p.primary)
                        }
                    },
                    title = { Text("Ошибка", color = p.text) },
                    text = { Text(message, color = p.textSecondary) },
                    shape = RoundedCornerShape(24.dp),
                    containerColor = p.surface,
                )
            }
            ToastBar(ui.toast, vm::clearToast)

            LaunchedEffect(p.isDark) {
                val activity = context as? android.app.Activity ?: return@LaunchedEffect
                val controller = androidx.core.view.WindowCompat.getInsetsController(
                    activity.window,
                    activity.window.decorView,
                )
                controller.isAppearanceLightStatusBars = !p.isDark
                controller.isAppearanceLightNavigationBars = !p.isDark
            }
        }
    }
}

// ------------------------------------------------------------------ главный экран

@Composable
private fun HomeScreen(
    ui: GifUiState,
    onOpen: () -> Unit,
    onOpenRecent: (RecentItem) -> Unit,
    onRemoveRecent: (RecentItem) -> Unit,
) {
    val p = LocalGifPalette.current
    val context = LocalContext.current

    LazyColumn(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item { Spacer(Modifier.height(26.dp)) }
        item { BrandMark(92.dp) }
        item { Spacer(Modifier.height(18.dp)) }
        item {
            Text(
                "GIFlex",
                color = p.text,
                style = MaterialTheme.typography.displayLarge,
            )
        }
        item {
            Text(
                "длинные GIF без лагов",
                color = p.textSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        item { Spacer(Modifier.height(10.dp)) }
        item { BrandTag() }
        item { Spacer(Modifier.height(30.dp)) }
        item {
            PrimaryPill(
                "Открыть GIF",
                onClick = onOpen,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                glyph = Glyph.FOLDER,
            )
        }
        item { Spacer(Modifier.height(12.dp)) }
        item {
            Text(
                "просмотр · перемотка · монтаж кадров",
                color = p.textMuted,
                style = MaterialTheme.typography.labelSmall,
            )
        }

        if (ui.recents.isNotEmpty()) {
            item { Spacer(Modifier.height(30.dp)) }
            item {
                SectionLabel(
                    "Недавние",
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                )
            }
            items(ui.recents, key = { it.uri }) { recent ->
                RecentCard(
                    item = recent,
                    onClick = { onOpenRecent(recent) },
                    onRemove = { onRemoveRecent(recent) },
                )
                Spacer(Modifier.height(7.dp))
            }
        }

        item { Spacer(Modifier.height(34.dp)) }
        item {
            Text(
                "vm2 studios · t.me/vm2_studios",
                color = p.textMuted,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.clickable { openTelegram(context) },
            )
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun RecentCard(item: RecentItem, onClick: () -> Unit, onRemove: () -> Unit) {
    val p = LocalGifPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(p.surface)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(p.primarySoft),
            contentAlignment = Alignment.Center,
        ) {
            GlyphIcon(Glyph.IMAGE, p.primary, Modifier.size(20.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.name,
                color = p.text,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "открыть заново",
                color = p.textMuted,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            GlyphIcon(Glyph.CLOSE, p.textMuted, Modifier.size(15.dp))
        }
    }
}

@Composable
private fun BrandMark(size: Dp) {
    val p = LocalGifPalette.current
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawRoundRect(
            color = p.primary,
            topLeft = Offset(w * 0.04f, h * 0.16f),
            size = Size(w * 0.92f, h * 0.68f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
        )
        // перфорация
        val holeW = w * 0.055f
        val holeH = h * 0.075f
        for (i in 0 until 3) {
            val y = h * (0.25f + i * 0.2f)
            drawRoundRect(
                color = p.onPrimary.copy(alpha = 0.55f),
                topLeft = Offset(w * 0.1f, y),
                size = Size(holeW, holeH),
                cornerRadius = CornerRadius(w * 0.02f, w * 0.02f),
            )
            drawRoundRect(
                color = p.onPrimary.copy(alpha = 0.55f),
                topLeft = Offset(w * 0.845f, y),
                size = Size(holeW, holeH),
                cornerRadius = CornerRadius(w * 0.02f, w * 0.02f),
            )
        }
        val path = Path()
        path.moveTo(w * 0.4f, h * 0.36f)
        path.lineTo(w * 0.68f, h * 0.5f)
        path.lineTo(w * 0.4f, h * 0.64f)
        path.close()
        drawPath(path, p.onPrimary)
    }
}

// --------------------------------------------------------------------- основной

@Composable
private fun MainScreen(
    ui: GifUiState,
    vm: GifViewModel,
    onOpen: () -> Unit,
) {
    val p = LocalGifPalette.current
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navPadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "GIFlex",
                        color = p.text,
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Spacer(Modifier.width(8.dp))
                    BrandTag()
                }
                Text(
                    ui.fileName,
                    color = p.textMuted,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = "Меню",
                        tint = p.textSecondary,
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = p.surface,
                    shape = RoundedCornerShape(18.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    mode.label,
                                    color = if (ui.theme == mode) p.primary else p.text,
                                )
                            },
                            onClick = {
                                vm.setTheme(mode)
                                menuOpen = false
                            },
                            trailingIcon = {
                                if (ui.theme == mode) {
                                    GlyphIcon(Glyph.CHECK, p.primary, Modifier.size(16.dp))
                                }
                            },
                        )
                    }
                    HorizontalDivider(color = p.outline.copy(alpha = 0.6f))
                    DropdownMenuItem(
                        text = { Text("Открыть другой GIF", color = p.text) },
                        onClick = {
                            menuOpen = false
                            onOpen()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("О приложении", color = p.text) },
                        onClick = {
                            menuOpen = false
                            vm.setShowAbout(true)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Telegram · @vm2_studios", color = p.text) },
                        onClick = {
                            menuOpen = false
                            openTelegram(context)
                        },
                    )
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PillButton(
                "Просмотр",
                onClick = { vm.setPage(0) },
                selected = ui.page == 0,
                modifier = Modifier.weight(1f),
                glyph = Glyph.PLAY,
            )
            PillButton(
                "Монтаж",
                onClick = { vm.setPage(1) },
                selected = ui.page == 1,
                modifier = Modifier.weight(1f),
                glyph = Glyph.CUT,
            )
        }

        if (ui.page == 0) {
            ViewerScreen(ui, vm)
        } else {
            EditorScreen(ui, vm)
        }
    }
}

// ----------------------------------------------------------------------- диалоги

@Composable
fun JumpDialog(
    frameCount: Int,
    defaultValue: String,
    onDismiss: () -> Unit,
    onConfirm: (String, Boolean) -> String?,
) {
    val p = LocalGifPalette.current
    var text by remember { mutableStateOf(defaultValue) }
    var byFrame by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                error = onConfirm(text, byFrame)
            }) {
                Text("Перейти", color = p.primary, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = p.textMuted)
            }
        },
        title = { Text("К кадру или времени", color = p.text) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(
                        "Время",
                        onClick = {
                            byFrame = false
                            error = null
                        },
                        selected = !byFrame,
                        modifier = Modifier.weight(1f),
                    )
                    PillButton(
                        "Кадр",
                        onClick = {
                            byFrame = true
                            error = null
                        },
                        selected = byFrame,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    singleLine = true,
                    placeholder = {
                        Text(
                            if (byFrame) "например 1500" else "например 1:12.5",
                            color = p.textMuted,
                        )
                    },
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
                Spacer(Modifier.height(8.dp))
                Text(
                    if (byFrame) "Всего кадров: $frameCount"
                    else "Форматы: мм:сс.мс, чч:мм:сс.мс или просто секунды\nМожно прыгнуть даже на час вперёд",
                    color = p.textMuted,
                    style = MaterialTheme.typography.labelSmall,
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
fun ExportDialog(
    fileName: String,
    initial: ExportOptions,
    onDismiss: () -> Unit,
    onConfirm: (ExportOptions) -> Unit,
) {
    val p = LocalGifPalette.current
    var quality by remember { mutableStateOf(initial.quality) }
    var loop by remember { mutableStateOf(initial.loop) }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onConfirm(ExportOptions(quality, loop)) }) {
                Text("Сохранить", color = p.primary, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = p.textMuted)
            }
        },
        title = { Text("Экспорт GIF", color = p.text) },
        text = {
            Column {
                Text(
                    suggestedFileName(fileName),
                    color = p.textMuted,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(12.dp))
                Text("Качество", color = p.textSecondary, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(6.dp))
                ExportQuality.entries.forEach { q ->
                    PillButton(
                        "${q.label} · ${q.detail}",
                        onClick = { quality = q },
                        selected = quality == q,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(5.dp))
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Зацикливание", color = p.textSecondary, style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.weight(1f))
                    PillButton(
                        if (loop) "Бесконечно" else "Один раз",
                        onClick = { loop = !loop },
                        selected = loop,
                        compact = true,
                    )
                }
            }
        },
        shape = RoundedCornerShape(24.dp),
        containerColor = p.surface,
    )
}

@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    val p = LocalGifPalette.current
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть", color = p.primary)
            }
        },
        title = { Text("GIFlex 1.0", color = p.text) },
        text = {
            Column {
                BrandTag()
                Spacer(Modifier.height(12.dp))
                Text(
                    "Просмотр и монтаж очень длинных GIF. Кадры читаются потоково, " +
                        "перемотка идёт через чекпоинты, поэтому память не растёт от длины файла.",
                    color = p.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "vm2 studios · t.me/vm2_studios",
                    color = p.primary,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clickable { openTelegram(context) },
                )
            }
        },
        shape = RoundedCornerShape(24.dp),
        containerColor = p.surface,
    )
}

// ---------------------------------------------------------------------- оверлеи

@Composable
private fun LoadingOverlay(title: String, progress: Float?) {
    val p = LocalGifPalette.current
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(28.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(p.surface)
                .padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator(color = p.primary, strokeWidth = 3.dp)
            Spacer(Modifier.height(14.dp))
            Text(title, color = p.text, style = MaterialTheme.typography.titleMedium)
            if (progress != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "${(progress * 100).roundToInt()}%",
                    color = p.textMuted,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun ExportOverlay(progress: Float, onCancel: () -> Unit) {
    val p = LocalGifPalette.current
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(28.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(p.surface)
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Собираем GIF", color = p.text, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(14.dp))
            LinearProgressIndicator(
                progress = { progress },
                color = p.primary,
                trackColor = p.surfaceHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "${(progress * 100).roundToInt()}% · каждый кадр квантуется и сжимается заново",
                color = p.textMuted,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onCancel) {
                Text("Отменить", color = p.danger)
            }
        }
    }
}

@Composable
private fun ToastBar(text: String?, onClear: () -> Unit) {
    val p = LocalGifPalette.current
    if (text == null) return
    LaunchedEffect(text) {
        delay(2400)
        onClear()
    }
    Box(
        Modifier
            .fillMaxSize()
            .padding(bottom = 84.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            color = p.surfaceHigh,
            shape = RoundedCornerShape(50),
            tonalElevation = 6.dp,
        ) {
            Text(
                text,
                color = p.text,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }
}

private fun openTelegram(context: Context) {
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/vm2_studios"))
        )
    } catch (_: Throwable) {
        // нет браузера — молча игнорируем
    }
}
