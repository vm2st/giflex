package com.vm2st.giflex

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vm2st.giflex.core.GifExporter
import com.vm2st.giflex.core.GifInfo
import com.vm2st.giflex.core.GifParser
import com.vm2st.giflex.core.GifRenderer
import com.vm2st.giflex.core.GifSource
import com.vm2st.giflex.core.GifTimeline
import com.vm2st.giflex.core.ThumbnailProvider
import com.vm2st.giflex.data.GifRepository
import com.vm2st.giflex.data.RecentItem
import com.vm2st.giflex.editor.EditFrame
import com.vm2st.giflex.editor.EditState
import com.vm2st.giflex.ui.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

enum class ExportQuality(val label: String, val detail: String, val maxDimension: Int) {
    ORIGINAL("Оригинал", "как в исходнике", 0),
    FHD("1080p", "чётко и компактно", 1080),
    HD("720p", "баланс размера и качества", 720),
    SD("480p", "маленький файл", 480),
}

data class ExportOptions(
    val quality: ExportQuality = ExportQuality.HD,
    val loop: Boolean = true,
)

data class GifUiState(
    val theme: ThemeMode = ThemeMode.DARK,
    val page: Int = 0,
    val recents: List<RecentItem> = emptyList(),
    val fileName: String = "",
    val fileSize: Long = 0L,
    val info: GifInfo? = null,
    val timeline: GifTimeline? = null,
    val bitmap: Bitmap? = null,
    val currentFrame: Int = 0,
    val currentIndex: Int = 0,
    val playing: Boolean = false,
    val speed: Float = 1f,
    val loop: Boolean = true,
    val seeking: Boolean = false,
    val seekProgress: Float? = null,
    val loading: String? = null,
    val loadProgress: Float? = null,
    val error: String? = null,
    val toast: String? = null,
    val stripThumbs: List<Bitmap?> = emptyList(),
    val edit: EditState? = null,
    val exporting: Boolean = false,
    val exportProgress: Float = 0f,
    val pendingExport: ExportOptions? = null,
    val showAbout: Boolean = false,
) {
    val frameCount: Int get() = info?.frameCount ?: 0
    val durationMs: Long get() = timeline?.durationMs ?: 0L
    val currentTimeMs: Long get() = timeline?.timeOfFrame(currentFrame) ?: 0L
}

class GifViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = GifRepository(app)
    private val prefs = app.getSharedPreferences("giflex", android.content.Context.MODE_PRIVATE)

    private val _ui = MutableStateFlow(
        GifUiState(
            theme = ThemeMode.fromName(prefs.getString("theme", null)),
            recents = repository.recents(),
        )
    )
    val ui = _ui.asStateFlow()

    private var file: File? = null
    private var renderer: GifRenderer? = null
    private var thumbnails: ThumbnailProvider? = null

    private var loadJob: Job? = null
    private var playJob: Job? = null
    private var seekJob: Job? = null
    private var stripJob: Job? = null
    private var exportJob: Job? = null

    // ---------------------------------------------------------------- открытие

    fun open(uri: Uri) {
        repository.takePersistablePermission(uri)
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            playJob?.cancelAndJoin()
            seekJob?.cancelAndJoin()
            stripJob?.cancel()
            closeMedia()
            _ui.update {
                it.copy(
                    loading = "Готовим файл…",
                    loadProgress = 0f,
                    error = null,
                    info = null,
                    timeline = null,
                    bitmap = null,
                    edit = null,
                    page = 0,
                    playing = false,
                    seeking = false,
                    stripThumbs = emptyList(),
                    fileName = "",
                    fileSize = 0L,
                    currentFrame = 0,
                    currentIndex = 0,
                )
            }
            try {
                val prepared = repository.prepare(uri) { p ->
                    if (p != null) _ui.update { s -> s.copy(loadProgress = p) }
                }
                val (newFile, name) = prepared
                _ui.update { it.copy(loading = "Читаем структуру GIF…", loadProgress = null) }

                val info = withContext(Dispatchers.Default) { GifParser.parse(newFile) }
                _ui.update { it.copy(loading = "Готовим полотно…") }
                val newRenderer = withContext(Dispatchers.Default) {
                    GifRenderer(
                        info = info,
                        source = GifSource(newFile),
                        maxDimension = 720,
                        checkpointBudgetBytes = 32L * 1024 * 1024,
                    )
                }
                val first = withContext(Dispatchers.Default) { newRenderer.renderFrameCopy(0) }
                val newThumbs = withContext(Dispatchers.Default) { ThumbnailProvider(newFile, info) }

                file = newFile
                renderer = newRenderer
                thumbnails = newThumbs

                _ui.update {
                    it.copy(
                        info = info,
                        timeline = GifTimeline(info),
                        bitmap = first,
                        fileName = name,
                        fileSize = newFile.length(),
                        currentFrame = 0,
                        currentIndex = 0,
                        loading = null,
                        loadProgress = null,
                        stripThumbs = List(STRIP_COUNT) { null },
                    )
                }
                repository.addRecent(uri, name)
                _ui.update { it.copy(recents = repository.recents()) }
                generateStrip(info)
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                closeMedia()
                _ui.update {
                    it.copy(
                        loading = null,
                        loadProgress = null,
                        error = t.message?.takeIf { m -> m.isNotBlank() }
                            ?: "Не удалось открыть GIF",
                    )
                }
            }
        }
    }

    fun openRecent(item: RecentItem) {
        open(Uri.parse(item.uri))
    }

    fun removeRecent(item: RecentItem) {
        repository.removeRecent(item.uri)
        _ui.update { it.copy(recents = repository.recents()) }
    }

    private fun closeMedia() {
        renderer?.close()
        renderer = null
        thumbnails?.close()
        thumbnails = null
        file = null
    }

    private fun generateStrip(info: GifInfo) {
        stripJob?.cancel()
        stripJob = viewModelScope.launch(Dispatchers.Default) {
            for (k in 0 until STRIP_COUNT) {
                if (!isActive) break
                val frame = if (info.frameCount <= 1) 0
                else ((info.frameCount - 1).toLong() * k / (STRIP_COUNT - 1)).toInt()
                val bmp = try {
                    thumbnails?.get(frame)
                } catch (_: Throwable) {
                    null
                } ?: continue
                _ui.update { st ->
                    val list = st.stripThumbs.toMutableList()
                    if (k < list.size) list[k] = bmp
                    st.copy(stripThumbs = list)
                }
            }
        }
    }

    // ------------------------------------------------------------- навигация

    fun setPage(page: Int) {
        val st = _ui.value
        if (st.page == page) return
        stopPlayback()
        if (page == 1) {
            val info = st.info ?: return
            val edit = st.edit ?: EditState.fromDelays(
                info.frames.map { it.delayMs },
                st.currentFrame,
            )
            _ui.update { it.copy(page = 1, edit = edit) }
            if (edit.count > 0) {
                seekEditorInternal(edit.playhead)
            }
        } else {
            _ui.update { it.copy(page = 0) }
            seekViewerInternal(st.currentFrame)
        }
    }

    fun seekViewer(frame: Int) {
        seekViewerInternal(frame)
    }

    fun step(delta: Int) {
        val st = _ui.value
        if (st.info == null) return
        if (st.page == 1) {
            val edit = st.edit ?: return
            if (edit.count == 0) return
            seekEditorInternal((st.currentIndex + delta).coerceIn(0, edit.count - 1))
        } else {
            seekViewerInternal((st.currentFrame + delta).coerceIn(0, st.frameCount - 1))
        }
    }

    private fun seekViewerInternal(frame: Int) {
        val st = _ui.value
        val info = st.info ?: return
        val src = frame.coerceIn(0, info.frameCount - 1)
        launchSeek(src, src)
    }

    private fun seekEditorInternal(index: Int) {
        val st = _ui.value
        val edit = st.edit ?: return
        if (edit.count == 0) return
        val idx = index.coerceIn(0, edit.count - 1)
        if (st.edit?.playhead != idx) {
            _ui.update { it.copy(edit = it.edit?.setPlayhead(idx)) }
        }
        launchSeek(edit.frames[idx].source, idx)
    }

    private fun launchSeek(src: Int, orderIndex: Int) {
        val wasPlaying = _ui.value.playing
        playJob?.cancel()
        playJob = null
        seekJob?.cancel()
        _ui.update {
            it.copy(
                playing = false,
                seeking = true,
                seekProgress = null,
                currentFrame = src,
                currentIndex = orderIndex,
            )
        }
        seekJob = viewModelScope.launch(Dispatchers.Default) {
            val r = renderer
            if (r == null) {
                _ui.update { it.copy(seeking = false) }
                return@launch
            }
            val bmp = try {
                r.renderFrameCopy(src) { done, total ->
                    // Отменённая перемотка не должна дочитывать сотни кадров.
                    if (!isActive) throw CancellationException("seek cancelled")
                    if (total > 24 && done % 4 == 0) {
                        _ui.update { s ->
                            s.copy(seekProgress = (done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Throwable) {
                null
            }
            if (!isActive) return@launch
            _ui.update {
                it.copy(
                    bitmap = bmp ?: it.bitmap,
                    currentFrame = src,
                    currentIndex = orderIndex,
                    seeking = false,
                    seekProgress = null,
                )
            }
            if (wasPlaying) startPlayback()
        }
    }

    // ----------------------------------------------------------- воспроизведение

    fun togglePlay() {
        if (_ui.value.playing) stopPlayback() else startPlayback()
    }

    fun startPlayback() {
        val st = _ui.value
        val info = st.info ?: return
        val order: List<Int> = if (st.page == 1) {
            st.edit?.frames?.map { it.source } ?: emptyList()
        } else {
            (0 until info.frameCount).toList()
        }
        if (order.isEmpty()) return
        playJob?.cancel()
        _ui.update { it.copy(playing = true) }
        val start = if (st.page == 1) (st.edit?.playhead ?: 0) else st.currentIndex
        playJob = viewModelScope.launch(Dispatchers.Default) {
            val r = renderer ?: return@launch
            var i = start.coerceIn(0, order.size - 1)
            while (isActive) {
                if (i >= order.size) {
                    if (_ui.value.loop) i = 0 else break
                }
                val src = order[i]
                val t0 = SystemClock.elapsedRealtime()
                val bmp = try {
                    r.renderFrame(src)
                } catch (c: CancellationException) {
                    throw c
                } catch (_: Throwable) {
                    break
                } ?: break
                val decode = SystemClock.elapsedRealtime() - t0
                if (!isActive) break
                _ui.update { s ->
                    s.copy(
                        bitmap = bmp,
                        currentFrame = src,
                        currentIndex = i,
                        edit = if (s.page == 1) s.edit?.copy(playhead = i) else s.edit,
                    )
                }
                val baseDelay = delayAt(i)
                val speed = _ui.value.speed.coerceAtLeast(0.05f)
                val budget = (baseDelay / speed).toLong().coerceAtLeast(8L)
                val wait = budget - decode
                if (wait > 0) delay(wait)
                i++
            }
            _ui.update { it.copy(playing = false) }
        }
    }

    fun stopPlayback() {
        playJob?.cancel()
        playJob = null
        _ui.update { it.copy(playing = false) }
    }

    private fun delayAt(orderIndex: Int): Int {
        val st = _ui.value
        return if (st.page == 1) {
            st.edit?.frames?.getOrNull(orderIndex)?.delayMs ?: 100
        } else {
            st.info?.frames?.getOrNull(orderIndex)?.delayMs ?: 100
        }
    }

    fun setSpeed(speed: Float) {
        _ui.update { it.copy(speed = speed) }
    }

    fun toggleLoop() {
        _ui.update { it.copy(loop = !it.loop) }
    }

    // ------------------------------------------------------------ переход по времени

    /** Возвращает текст ошибки или null при успехе. */
    fun jump(text: String, byFrame: Boolean): String? {
        val st = _ui.value
        val info = st.info ?: return "Файл не открыт"
        val timeline = st.timeline ?: return "Файл ещё не готов"
        val raw = text.trim().replace(',', '.')
        if (raw.isEmpty()) return "Введите значение"

        if (byFrame) {
            val number = raw.toIntOrNull() ?: return "Введите номер кадра"
            if (number < 1 || number > info.frameCount) {
                return "Кадр от 1 до ${info.frameCount}"
            }
            if (st.page == 1) {
                val edit = st.edit ?: return "Редактор не готов"
                val idx = edit.frames.indexOfFirst { it.source >= number - 1 }
                seekEditorInternal(if (idx >= 0) idx else edit.count - 1)
            } else {
                seekViewerInternal(number - 1)
            }
            return null
        }

        val parts = raw.split(':')
        if (parts.size > 3) return "Формат: чч:мм:сс.мс"
        var seconds = 0.0
        for (part in parts) {
            val value = part.toDoubleOrNull() ?: return "Не удалось разобрать время"
            if (value < 0) return "Время не может быть отрицательным"
            seconds = seconds * 60 + value
        }
        val ms = (seconds * 1000).toLong()
        val clamped = ms.coerceIn(0, timeline.durationMs)

        if (st.page == 1) {
            val edit = st.edit ?: return "Редактор не готов"
            if (edit.count == 0) return "Нет кадров"
            var acc = 0L
            var bestIndex = 0
            var bestDiff = Long.MAX_VALUE
            for (i in edit.frames.indices) {
                val diff = abs(acc - clamped)
                if (diff < bestDiff) {
                    bestDiff = diff
                    bestIndex = i
                }
                acc += edit.frames[i].delayMs
            }
            seekEditorInternal(bestIndex)
        } else {
            seekViewerInternal(timeline.frameAtTime(clamped))
        }
        return null
    }

    // ---------------------------------------------------------------- монтаж

    fun editorSelect(lo: Int, hi: Int) {
        val edit = _ui.value.edit ?: return
        _ui.update { it.copy(edit = edit.select(lo, hi)) }
    }

    fun editorSeek(index: Int) {
        if (_ui.value.page != 1) return
        seekEditorInternal(index)
    }

    fun editorTrim() {
        val edit = _ui.value.edit ?: return
        applyEdit(edit.keepSelection())
        toast("Оставлено ${edit.selSize} кадр(ов)")
    }

    fun editorDelete() {
        val edit = _ui.value.edit ?: return
        val n = edit.selSize
        applyEdit(edit.deleteSelection())
        toast("Удалено $n кадр(ов)")
    }

    fun editorCopy() {
        val edit = _ui.value.edit ?: return
        _ui.update { it.copy(edit = edit.copySelection()) }
        toast("Скопировано ${edit.selSize} кадр(ов)")
    }

    fun editorCut() {
        val edit = _ui.value.edit ?: return
        val n = edit.selSize
        val cut = edit.cutSelection()
        applyEdit(cut)
        toast("Вырезано $n кадр(ов)")
    }

    fun editorPaste() {
        val edit = _ui.value.edit ?: return
        if (edit.clipboard.isEmpty()) {
            toast("Буфер пуст")
            return
        }
        applyEdit(edit.paste())
        toast("Вставлено ${edit.clipboard.size} кадр(ов)")
    }

    fun editorDuplicate() {
        val edit = _ui.value.edit ?: return
        applyEdit(edit.duplicateSelection())
    }

    fun editorMoveLeft() {
        val edit = _ui.value.edit ?: return
        val moved = edit.moveLeft()
        if (moved !== edit) {
            applyEdit(moved)
            toast("Сдвинуто влево")
        }
    }

    fun editorMoveRight() {
        val edit = _ui.value.edit ?: return
        val moved = edit.moveRight()
        if (moved !== edit) {
            applyEdit(moved)
            toast("Сдвинуто вправо")
        }
    }

    /** Перенести выделенные кадры на позицию [position] (1-based, как в интерфейсе). */
    fun editorMoveTo(position: Int) {
        val edit = _ui.value.edit ?: return
        val moved = edit.moveSelectionTo(position - 1)
        if (moved !== edit) {
            applyEdit(moved)
            toast("Перенесено на позицию ${moved.selLo + 1}")
        } else {
            toast("Кадры уже на этой позиции")
        }
    }

    fun editorUndo() {
        val edit = _ui.value.edit ?: return
        val undone = edit.undoLast()
        if (undone !== edit) applyEdit(undone)
    }

    fun editorReset() {
        val st = _ui.value
        val info = st.info ?: return
        val fresh = EditState.fromDelays(info.frames.map { it.delayMs }, st.currentFrame)
        applyEdit(fresh, resetDirty = true)
        toast("Изменения сброшены")
    }

    private fun applyEdit(edit: EditState, resetDirty: Boolean = false) {
        stopPlayback()
        val playhead = edit.playhead.coerceIn(0, (edit.count - 1).coerceAtLeast(0))
        val frame = if (edit.count > 0) edit.frames[playhead].source else 0
        _ui.update {
            it.copy(
                edit = if (resetDirty) edit.copy(dirty = false) else edit,
                currentFrame = frame,
                currentIndex = playhead,
                bitmap = if (edit.count == 0) null else it.bitmap,
            )
        }
        if (edit.count > 0) {
            seekEditorInternal(playhead)
        }
    }

    suspend fun thumbnailFor(frame: Int): Bitmap? = try {
        thumbnails?.get(frame)
    } catch (_: Throwable) {
        null
    }

    // --------------------------------------------------------------- экспорт

    fun requestExport(options: ExportOptions) {
        if (_ui.value.info == null) return
        _ui.update { it.copy(pendingExport = options) }
    }

    fun cancelPendingExport() {
        _ui.update { it.copy(pendingExport = null) }
    }

    fun startExport(uri: Uri) {
        val st = _ui.value
        val info = st.info ?: return
        val source = file ?: return
        val options = st.pendingExport ?: ExportOptions()

        // Если пользователь что-то наредактировал — экспортируем именно монтаж.
        // Пустой монтаж (все кадры удалены) не подменяется исходником.
        val frames: List<EditFrame> = st.edit?.frames
            ?: (0 until info.frameCount).map { EditFrame(it, info.frames[it].delayMs) }
        if (frames.isEmpty()) {
            toast("Нечего сохранять")
            return
        }

        exportJob?.cancel()
        exportJob = viewModelScope.launch(Dispatchers.Default) {
            _ui.update { it.copy(exporting = true, exportProgress = 0f, pendingExport = null) }
            try {
                val resolver = getApplication<Application>().contentResolver
                val stream = resolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Не удалось открыть файл для записи")
                val ok = stream.buffered(1 shl 20).use { out ->
                    GifExporter.export(
                        file = source,
                        info = info,
                        sourceFrames = frames.map { it.source },
                        delaysMs = frames.map { it.delayMs },
                        maxDimension = options.quality.maxDimension,
                        loopCount = if (options.loop) 0 else 1,
                        output = out,
                        onProgress = { p -> _ui.update { s -> s.copy(exportProgress = p) } },
                        isCancelled = { !isActive },
                    )
                }
                _ui.update {
                    it.copy(
                        exporting = false,
                        exportProgress = 0f,
                        toast = if (ok) "GIF сохранён" else null,
                    )
                }
            } catch (c: CancellationException) {
                _ui.update { it.copy(exporting = false, exportProgress = 0f, toast = "Экспорт отменён") }
                throw c
            } catch (t: Throwable) {
                _ui.update {
                    it.copy(
                        exporting = false,
                        exportProgress = 0f,
                        error = "Не удалось сохранить: ${t.message ?: "ошибка"}",
                    )
                }
            }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
    }

    // ------------------------------------------------------------------ прочее

    fun setTheme(mode: ThemeMode) {
        prefs.edit().putString("theme", mode.name).apply()
        _ui.update { it.copy(theme = mode) }
    }

    fun clearToast() {
        _ui.update { it.copy(toast = null) }
    }

    fun clearError() {
        _ui.update { it.copy(error = null) }
    }

    fun setShowAbout(show: Boolean) {
        _ui.update { it.copy(showAbout = show) }
    }

    fun toast(text: String) {
        _ui.update { it.copy(toast = text) }
    }

    override fun onCleared() {
        loadJob?.cancel()
        playJob?.cancel()
        seekJob?.cancel()
        stripJob?.cancel()
        exportJob?.cancel()
        closeMedia()
        super.onCleared()
    }

    companion object {
        const val STRIP_COUNT = 24
    }
}
