package com.lockstudio.quicktools.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.util.DisplayMetrics
import androidx.compose.ui.graphics.Color
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

val Context.quickToolsDataStore by preferencesDataStore(name = "quick_tools_prefs")

data class GradientPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val startColor: Long,
    val endColor: Long
) {
    val startComposeColor: Color get() = Color(startColor)
    val endComposeColor: Color get() = Color(endColor)
}

enum class ClockFontStyle(val id: String, val label: String) {
    MONO("mono", "Monospace Tabular"),
    SANS("sans", "Geometric Sans"),
    SERIF("serif", "Editorial Serif")
}

enum class ClockColorOption(val id: String, val label: String, val argb: Int) {
    PURE_WHITE("white", "Pure White", 0xFFFFFFFF.toInt()),
    WARM_SAND("sand", "Warm Sand", 0xFFFDE68A.toInt()),
    ICE_BLUE("ice", "Ice Blue", 0xFFBAE6FD.toInt()),
    MINT_SAGE("mint", "Mint Sage", 0xFFA7F3D0.toInt())
}

data class VoiceMemo(
    val id: String,
    val fileName: String,
    val filePath: String,
    val createdAtMs: Long,
    val durationMs: Long
)

data class QuickNote(
    val id: String,
    val title: String,
    val body: String,
    val updatedAtMs: Long
)

data class ServiceRuntimeState(
    val isServiceRunning: Boolean = false,
    val isStopwatchRunning: Boolean = false,
    val stopwatchElapsedMs: Long = 0L,
    val isRecording: Boolean = false,
    val recordingElapsedMs: Long = 0L,
    val activeRecordingPath: String? = null,
    val lastError: String? = null
)

object QuickToolsStateHolder {
    private val _state = MutableStateFlow(ServiceRuntimeState())
    val state: StateFlow<ServiceRuntimeState> = _state.asStateFlow()

    fun update(transform: (ServiceRuntimeState) -> ServiceRuntimeState) {
        _state.update(transform)
    }

    fun formatElapsed(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }
}

object WallpaperPresets {
    val builtIn = listOf(
        GradientPreset(
            id = "obsidian_slate",
            name = "Obsidian Slate",
            subtitle = "Deep charcoal to midnight slate",
            startColor = 0xFF0F172A,
            endColor = 0xFF1E293B
        ),
        GradientPreset(
            id = "nordic_mist",
            name = "Nordic Mist",
            subtitle = "Cool fjord blue to graphite",
            startColor = 0xFF164E63,
            endColor = 0xFF0F172A
        ),
        GradientPreset(
            id = "indigo_dusk",
            name = "Indigo Dusk",
            subtitle = "Twilight indigo to deep plum",
            startColor = 0xFF1E1B4B,
            endColor = 0xFF312E81
        ),
        GradientPreset(
            id = "amber_horizon",
            name = "Amber Horizon",
            subtitle = "Warm bronze dusk to espresso",
            startColor = 0xFF78350F,
            endColor = 0xFF1C1917
        )
    )
}

data class UserPreferences(
    val selectedPresetId: String = "obsidian_slate",
    val customWallpaperUri: String? = null,
    val clockColorId: String = ClockColorOption.PURE_WHITE.id,
    val clockStyleId: String = ClockFontStyle.MONO.id,
    val use24HourFormat: Boolean = true,
    val lockBarEnabled: Boolean = false
)

class QuickToolsRepository(private val context: Context) {

    private object Keys {
        val PRESET_ID = stringPreferencesKey("selected_preset_id")
        val CUSTOM_URI = stringPreferencesKey("custom_wallpaper_uri")
        val CLOCK_COLOR = stringPreferencesKey("clock_color_id")
        val CLOCK_STYLE = stringPreferencesKey("clock_style_id")
        val USE_24H = booleanPreferencesKey("use_24_hour")
        val LOCK_BAR_ENABLED = booleanPreferencesKey("lock_bar_enabled")
        val WIDGET_VERSION = intPreferencesKey("widget_version")
    }

    val preferencesFlow: Flow<UserPreferences> = context.quickToolsDataStore.data.map { prefs ->
        UserPreferences(
            selectedPresetId = prefs[Keys.PRESET_ID] ?: "obsidian_slate",
            customWallpaperUri = prefs[Keys.CUSTOM_URI],
            clockColorId = prefs[Keys.CLOCK_COLOR] ?: ClockColorOption.PURE_WHITE.id,
            clockStyleId = prefs[Keys.CLOCK_STYLE] ?: ClockFontStyle.MONO.id,
            use24HourFormat = prefs[Keys.USE_24H] ?: true,
            lockBarEnabled = prefs[Keys.LOCK_BAR_ENABLED] ?: false
        )
    }

    suspend fun selectPreset(presetId: String) {
        context.quickToolsDataStore.edit { prefs ->
            prefs[Keys.PRESET_ID] = presetId
            prefs.remove(Keys.CUSTOM_URI)
        }
    }

    suspend fun selectCustomPhoto(uriString: String) {
        // Persist a downscaled local offline copy so WallpaperManager & previews never lose URI access
        withContext(Dispatchers.IO) {
            val savedFile = copyAndDownscaleImage(Uri.parse(uriString))
            context.quickToolsDataStore.edit { prefs ->
                if (savedFile != null) {
                    prefs[Keys.CUSTOM_URI] = Uri.fromFile(savedFile).toString()
                }
            }
        }
    }

    suspend fun updateClockAppearance(colorId: String, styleId: String, use24Hour: Boolean) {
        context.quickToolsDataStore.edit { prefs ->
            prefs[Keys.CLOCK_COLOR] = colorId
            prefs[Keys.CLOCK_STYLE] = styleId
            prefs[Keys.USE_24H] = use24Hour
            prefs[Keys.WIDGET_VERSION] = (prefs[Keys.WIDGET_VERSION] ?: 0) + 1
        }
    }

    suspend fun setLockBarEnabled(enabled: Boolean) {
        context.quickToolsDataStore.edit { prefs ->
            prefs[Keys.LOCK_BAR_ENABLED] = enabled
        }
    }

    fun recordingsDir(): File {
        val dir = File(context.filesDir, "recordings")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun loadVoiceMemos(): List<VoiceMemo> {
        val dir = recordingsDir()
        val files = dir.listFiles { file ->
            file.isFile && file.extension.equals("m4a", ignoreCase = true)
        } ?: return emptyList()

        return files
            .sortedByDescending { it.lastModified() }
            .map { file ->
                val retriever = android.media.MediaMetadataRetriever()
                val duration = try {
                    retriever.setDataSource(file.absolutePath)
                    retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                } catch (_: Exception) {
                    0L
                } finally {
                    try {
                        retriever.release()
                    } catch (_: Exception) {
                    }
                }
                VoiceMemo(
                    id = file.nameWithoutExtension,
                    fileName = file.name,
                    filePath = file.absolutePath,
                    createdAtMs = file.lastModified(),
                    durationMs = duration
                )
            }
    }

    fun deleteVoiceMemo(filePath: String): Boolean {
        val target = File(filePath)
        return target.exists() && target.delete()
    }

    private fun notesFile(): File = File(context.filesDir, "quick_notes.json")

    fun loadNotes(): List<QuickNote> {
        val file = notesFile()
        if (!file.exists()) return emptyList()
        return try {
            val raw = file.readText()
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        QuickNote(
                            id = obj.getString("id"),
                            title = obj.getString("title"),
                            body = obj.getString("body"),
                            updatedAtMs = obj.getLong("updatedAtMs")
                        )
                    )
                }
            }.sortedByDescending { it.updatedAtMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveNote(title: String, body: String, existingId: String? = null): List<QuickNote> {
        val current = loadNotes().toMutableList()
        val now = System.currentTimeMillis()
        val noteId = existingId ?: UUID.randomUUID().toString()
        val cleanTitle = title.trim().ifEmpty {
            SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(now))
        }
        val cleanBody = body.trim()
        val updatedNote = QuickNote(noteId, cleanTitle, cleanBody, now)

        val index = current.indexOfFirst { it.id == noteId }
        if (index >= 0) {
            current[index] = updatedNote
        } else {
            current.add(0, updatedNote)
        }
        persistNotes(current)
        return current.sortedByDescending { it.updatedAtMs }
    }

    fun deleteNote(noteId: String): List<QuickNote> {
        val updated = loadNotes().filterNot { it.id == noteId }
        persistNotes(updated)
        return updated
    }

    private fun persistNotes(notes: List<QuickNote>) {
        val array = JSONArray()
        notes.forEach { note ->
            array.put(
                JSONObject().apply {
                    put("id", note.id)
                    put("title", note.title)
                    put("body", note.body)
                    put("updatedAtMs", note.updatedAtMs)
                }
            )
        }
        notesFile().writeText(array.toString())
    }

    /**
     * Memory-safe bitmap loader bounded to device display dimensions to prevent OOM on low-RAM devices.
     */
    fun buildWallpaperBitmap(prefs: UserPreferences): Bitmap? {
        val metrics: DisplayMetrics = context.resources.displayMetrics
        val targetWidth = metrics.widthPixels.coerceAtMost(1440).coerceAtLeast(720)
        val targetHeight = metrics.heightPixels.coerceAtMost(3120).coerceAtLeast(1280)

        val customUri = prefs.customWallpaperUri
        if (!customUri.isNullOrBlank()) {
            val file = Uri.parse(customUri).path?.let { File(it) }
            if (file != null && file.exists()) {
                val options = BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                BitmapFactory.decodeFile(file.absolutePath, options)
                options.inSampleSize = calculateInSampleSize(options, targetWidth, targetHeight)
                options.inJustDecodeBounds = false
                options.inPreferredConfig = Bitmap.Config.RGB_565
                return BitmapFactory.decodeFile(file.absolutePath, options)
            }
        }

        val preset = WallpaperPresets.builtIn.firstOrNull { it.id == prefs.selectedPresetId }
            ?: WallpaperPresets.builtIn.first()

        val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                targetWidth * 0.35f,
                targetHeight.toFloat(),
                intArrayOf(preset.startColor.toInt(), preset.endColor.toInt()),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, targetWidth.toFloat(), targetHeight.toFloat(), paint)
        return bitmap
    }

    private fun copyAndDownscaleImage(sourceUri: Uri): File? {
        return try {
            val metrics = context.resources.displayMetrics
            val maxW = metrics.widthPixels.coerceAtMost(1440)
            val maxH = metrics.heightPixels.coerceAtMost(3120)

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(boundsOpts, maxW, maxH)
                inPreferredConfig = Bitmap.Config.RGB_565
            }

            val decoded = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val outFile = File(context.filesDir, "active_lock_wallpaper.jpg")
            outFile.outputStream().use { out ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            decoded.recycle()
            outFile
        } catch (_: Exception) {
            null
        }
    }

    private fun calculateInSampleSize(
        options: BitmapFactory.Options,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        val (height, width) = options.outHeight to options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
