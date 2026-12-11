package com.vm2st.giflex.data

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class RecentItem(val uri: String, val name: String, val lastOpened: Long)

/**
 * Работа с файлами: SAF-URI копируется в кэш приложения (нужен произвольный
 * доступ для быстрой перемотки), список недавних хранится в SharedPreferences.
 */
class GifRepository(private val context: Context) {

    private val resolver: ContentResolver get() = context.contentResolver
    private val prefs = context.getSharedPreferences("giflex", Context.MODE_PRIVATE)
    private val cacheDir = File(context.cacheDir, "giflex").apply { mkdirs() }

    suspend fun prepare(uri: Uri, onProgress: (Float?) -> Unit = {}): Pair<File, String> =
        withContext(Dispatchers.IO) {
            val name = displayName(uri) ?: "animation.gif"
            val dest = File(cacheDir, cacheKey(uri) + ".gif")
            if (dest.exists() && dest.length() > 0) {
                onProgress(1f)
                return@withContext dest to name
            }
            val total = sizeOf(uri)
            val tmp = File(cacheDir, dest.name + ".part")
            var copied = 0L
            resolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().buffered(1 shl 18).use { out ->
                    val buf = ByteArray(1 shl 18)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        copied += read
                        if (total > 0) onProgress((copied.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            } ?: throw IllegalStateException("Не удалось открыть файл")
            tmp.renameTo(dest)
            pruneCache(keep = dest)
            dest to name
        }

    fun addRecent(uri: Uri, name: String) {
        val items = recents().filterNot { it.uri == uri.toString() }.toMutableList()
        items.add(0, RecentItem(uri.toString(), name, System.currentTimeMillis()))
        val trimmed = items.take(12)
        val array = JSONArray()
        for (item in trimmed) {
            array.put(
                JSONObject()
                    .put("uri", item.uri)
                    .put("name", item.name)
                    .put("last", item.lastOpened)
            )
        }
        prefs.edit().putString("recents", array.toString()).apply()
    }

    fun removeRecent(uri: String) {
        val items = recents().filterNot { it.uri == uri }
        val array = JSONArray()
        for (item in items) {
            array.put(
                JSONObject()
                    .put("uri", item.uri)
                    .put("name", item.name)
                    .put("last", item.lastOpened)
            )
        }
        prefs.edit().putString("recents", array.toString()).apply()
    }

    fun recents(): List<RecentItem> {
        val raw = prefs.getString("recents", null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                RecentItem(
                    uri = obj.optString("uri"),
                    name = obj.optString("name"),
                    lastOpened = obj.optLong("last"),
                )
            }.filter { it.uri.isNotEmpty() }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun takePersistablePermission(uri: Uri) {
        if (uri.scheme != "content") return
        try {
            resolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: SecurityException) {
            // Провайдер не поддерживает persistable — обойдёмся без него.
        }
    }

    private fun displayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun sizeOf(uri: Uri): Long {
        if (uri.scheme == "file") return uri.path?.let { File(it).length() } ?: 0L
        return try {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
            } ?: 0L
        } catch (_: Throwable) {
            0L
        }
    }

    private fun cacheKey(uri: Uri): String {
        val digest = MessageDigest.getInstance("SHA-1")
        val bytes = digest.digest(uri.toString().toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun pruneCache(keep: File) {
        val files = cacheDir.listFiles()?.filter { it.name.endsWith(".gif") } ?: return
        if (files.size <= 8) return
        files.sortedBy { it.lastModified() }
            .filter { it.absolutePath != keep.absolutePath }
            .take(files.size - 8)
            .forEach { it.delete() }
    }
}
