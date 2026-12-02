package com.lockstudio.quicktools.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockstudio.quicktools.data.ClockColorOption
import com.lockstudio.quicktools.data.ClockFontStyle
import com.lockstudio.quicktools.data.QuickToolsStateHolder
import com.lockstudio.quicktools.data.ServiceRuntimeState
import com.lockstudio.quicktools.data.UserPreferences
import com.lockstudio.quicktools.data.WallpaperPresets
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    prefs: UserPreferences,
    serviceState: ServiceRuntimeState,
    permissionSnapshot: PermissionStatusSnapshot,
    isApplyingWallpaper: Boolean,
    onRequestPermissions: () -> Unit,
    onSelectPreset: (String) -> Unit,
    onSelectCustomPhoto: (Uri) -> Unit,
    onApplyWallpaper: () -> Unit,
    onUpdateClockAppearance: (colorId: String, styleId: String, use24H: Boolean) -> Unit,
    onToggleLockBar: (Boolean) -> Unit,
    onToggleStopwatch: () -> Unit,
    onResetStopwatch: () -> Unit,
    onToggleRecord: () -> Unit,
    onOpenNotesShortcut: () -> Unit,
    onOpenCalculatorShortcut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onSelectCustomPhoto(uri)
        }
    }

    var currentTimeMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            currentTimeMs = System.currentTimeMillis()
            val delayToNextSecond = 1000L - (currentTimeMs % 1000L)
            delay(delayToNextSecond.coerceAtLeast(16L))
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            PermissionHelperBanner(
                snapshot = permissionSnapshot,
                onRequestMissingPermissions = onRequestPermissions
            )
        }

        // Live Lock Screen Preview Card
        item {
            LockScreenPreviewCard(
                prefs = prefs,
                serviceState = serviceState,
                currentTimeMs = currentTimeMs,
                onToggleStopwatch = onToggleStopwatch,
                onResetStopwatch = onResetStopwatch,
                onToggleRecord = onToggleRecord,
                onOpenNotesShortcut = onOpenNotesShortcut,
                onOpenCalculatorShortcut = onOpenCalculatorShortcut
            )
        }

        // Master Toggle: Persistent Media-Style Control Bar
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Enable Lock Screen Control Bar",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Pins persistent media-style stopwatch, recorder, notes & calc bar",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = prefs.lockBarEnabled || serviceState.isServiceRunning,
                        onCheckedChange = onToggleLockBar
                    )
                }
            }
        }

        // Wallpaper Picker Section
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Lock Screen Wallpaper",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        WallpaperPresets.builtIn.forEach { preset ->
                            val selected = prefs.customWallpaperUri == null && prefs.selectedPresetId == preset.id
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(64.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(preset.startComposeColor, preset.endComposeColor)
                                        )
                                    )
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.25f),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { onSelectPreset(preset.id) },
                                contentAlignment = Alignment.BottomStart
                            ) {
                                Text(
                                    text = preset.name.substringBefore(" "),
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(6.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pick Photo")
                        }

                        Button(
                            onClick = onApplyWallpaper,
                            enabled = !isApplyingWallpaper,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Wallpaper, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isApplyingWallpaper) "Applying..." else "Set Lock Screen Wallpaper")
                        }
                    }
                }
            }
        }

        // Clock Widget Style & Font Customizer
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Digital Clock Widget Style",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("24H", style = MaterialTheme.typography.labelMedium)
                            Spacer(modifier = Modifier.width(6.dp))
                            Switch(
                                checked = prefs.use24HourFormat,
                                onCheckedChange = { use24 ->
                                    onUpdateClockAppearance(prefs.clockColorId, prefs.clockStyleId, use24)
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ClockColorOption.entries.forEach { option ->
                            val isSelected = prefs.clockColorId == option.id
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(option.argb))
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        onUpdateClockAppearance(option.id, prefs.clockStyleId, prefs.use24HourFormat)
                                    }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClockFontStyle.entries.forEach { style ->
                            FilterChip(
                                selected = prefs.clockStyleId == style.id,
                                onClick = {
                                    onUpdateClockAppearance(prefs.clockColorId, style.id, prefs.use24HourFormat)
                                },
                                label = { Text(style.label.substringBefore(" ")) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LockScreenPreviewCard(
    prefs: UserPreferences,
    serviceState: ServiceRuntimeState,
    currentTimeMs: Long,
    onToggleStopwatch: () -> Unit,
    onResetStopwatch: () -> Unit,
    onToggleRecord: () -> Unit,
    onOpenNotesShortcut: () -> Unit,
    onOpenCalculatorShortcut: () -> Unit
) {
    val context = LocalContext.current
    val preset = WallpaperPresets.builtIn.firstOrNull { it.id == prefs.selectedPresetId }
        ?: WallpaperPresets.builtIn.first()

    val customBitmap = remember(prefs.customWallpaperUri) {
        val uriString = prefs.customWallpaperUri ?: return@remember null
        val path = Uri.parse(uriString).path ?: return@remember null
        val file = File(path)
        if (!file.exists()) return@remember null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = 2
            inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
    }

    val clockColor = Color(
        (ClockColorOption.entries.firstOrNull { it.id == prefs.clockColorId }
            ?: ClockColorOption.PURE_WHITE).argb
    )

    val clockFontFamily = when (
        ClockFontStyle.entries.firstOrNull { it.id == prefs.clockStyleId } ?: ClockFontStyle.MONO
    ) {
        ClockFontStyle.MONO -> FontFamily.Monospace
        ClockFontStyle.SANS -> FontFamily.SansSerif
        ClockFontStyle.SERIF -> FontFamily.Serif
    }

    val timePattern = if (prefs.use24HourFormat) "HH:mm:ss" else "hh:mm:ss a"
    val timeText = remember(currentTimeMs / 1000L, timePattern) {
        SimpleDateFormat(timePattern, Locale.getDefault()).format(Date(currentTimeMs))
    }
    val dateText = remember(currentTimeMs / 60_000L) {
        SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(Date(currentTimeMs))
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.68f)
            .clip(RoundedCornerShape(28.dp))
            .border(3.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(28.dp))
    ) {
        if (customBitmap != null) {
            Image(
                bitmap = customBitmap,
                contentDescription = "Selected lock screen wallpaper preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.5f))
                        )
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(preset.startComposeColor, preset.endComposeColor)
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Lock Icon + Live HH:mm:ss Clock Widget Preview
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = timeText,
                    style = TextStyle(
                        color = clockColor,
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = clockFontFamily,
                        fontFeatureSettings = "tnum"
                    )
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = dateText,
                    color = clockColor.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Persistent Media-Style Lock Screen Control Bar Preview
            if (prefs.lockBarEnabled || serviceState.isServiceRunning) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xD9111827),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = if (serviceState.isStopwatchRunning) {
                                "Stopwatch · ${QuickToolsStateHolder.formatElapsed(serviceState.stopwatchElapsedMs)}"
                            } else {
                                "Quick Tools · ${QuickToolsStateHolder.formatElapsed(serviceState.stopwatchElapsedMs)}"
                            },
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = if (serviceState.isRecording) {
                                "Recording... ${QuickToolsStateHolder.formatElapsed(serviceState.recordingElapsedMs)}"
                            } else {
                                "Media-style lock screen control bar"
                            },
                            color = if (serviceState.isRecording) Color(0xFFFCA5A5) else Color.White.copy(alpha = 0.72f),
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(onClick = onToggleStopwatch) {
                                Icon(
                                    imageVector = if (serviceState.isStopwatchRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Start or Pause Stopwatch",
                                    tint = Color.White
                                )
                            }
                            IconButton(onClick = onResetStopwatch) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Reset Stopwatch",
                                    tint = Color.White
                                )
                            }
                            IconButton(onClick = onToggleRecord) {
                                Icon(
                                    imageVector = if (serviceState.isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                    contentDescription = "Record Voice Memo",
                                    tint = if (serviceState.isRecording) Color(0xFFEF4444) else Color.White
                                )
                            }
                            IconButton(onClick = onOpenNotesShortcut) {
                                Icon(
                                    imageVector = Icons.Rounded.EditNote,
                                    contentDescription = "Quick Notes",
                                    tint = Color.White
                                )
                            }
                            IconButton(onClick = onOpenCalculatorShortcut) {
                                Icon(
                                    imageVector = Icons.Rounded.Calculate,
                                    contentDescription = "Calculator",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "Enable Lock Screen Control Bar below to preview controls",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.sp
                )
            }
        }
    }
}
