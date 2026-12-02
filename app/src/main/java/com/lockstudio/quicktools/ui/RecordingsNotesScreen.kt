package com.lockstudio.quicktools.ui

import android.media.MediaPlayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lockstudio.quicktools.data.QuickNote
import com.lockstudio.quicktools.data.QuickToolsStateHolder
import com.lockstudio.quicktools.data.VoiceMemo
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RecordingsNotesScreen(
    memos: List<VoiceMemo>,
    notes: List<QuickNote>,
    isRecordingActive: Boolean,
    recordingElapsedMs: Long,
    onToggleRecord: () -> Unit,
    onDeleteMemo: (VoiceMemo) -> Unit,
    onSaveNote: (title: String, body: String, existingId: String?) -> Unit,
    onDeleteNote: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var noteTitle by remember { mutableStateOf("") }
    var noteBody by remember { mutableStateOf("") }
    var editingNoteId by remember { mutableStateOf<String?>(null) }

    var playingMemoId by remember { mutableStateOf<String?>(null) }
    var playbackProgress by remember { mutableFloatStateOf(0f) }
    val mediaPlayer = remember { MediaPlayer() }

    DisposableEffect(Unit) {
        onDispose {
            try {
                if (mediaPlayer.isPlaying) mediaPlayer.stop()
                mediaPlayer.release()
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(playingMemoId) {
        while (playingMemoId != null) {
            try {
                if (mediaPlayer.isPlaying && mediaPlayer.duration > 0) {
                    playbackProgress = mediaPlayer.currentPosition.toFloat() / mediaPlayer.duration.toFloat()
                }
            } catch (_: Exception) {
            }
            delay(150L)
        }
        playbackProgress = 0f
    }

    fun togglePlayMemo(memo: VoiceMemo) {
        if (playingMemoId == memo.id) {
            try {
                if (mediaPlayer.isPlaying) mediaPlayer.stop()
                mediaPlayer.reset()
            } catch (_: Exception) {
            }
            playingMemoId = null
            return
        }

        try {
            mediaPlayer.reset()
            mediaPlayer.setDataSource(memo.filePath)
            mediaPlayer.prepare()
            mediaPlayer.setOnCompletionListener {
                playingMemoId = null
                playbackProgress = 0f
            }
            mediaPlayer.start()
            playingMemoId = memo.id
        } catch (_: Exception) {
            playingMemoId = null
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Quick Note Composer
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = if (editingNoteId == null) "New Quick Note" else "Edit Quick Note",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = noteTitle,
                        onValueChange = { noteTitle = it },
                        label = { Text("Title (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = noteBody,
                        onValueChange = { noteBody = it },
                        label = { Text("Write a note...") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (noteBody.isNotBlank() || noteTitle.isNotBlank()) {
                                    onSaveNote(noteTitle, noteBody, editingNoteId)
                                    noteTitle = ""
                                    noteBody = ""
                                    editingNoteId = null
                                }
                            },
                            enabled = noteBody.isNotBlank() || noteTitle.isNotBlank()
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (editingNoteId == null) "Save Note" else "Update Note")
                        }
                        if (editingNoteId != null) {
                            OutlinedButton(
                                onClick = {
                                    editingNoteId = null
                                    noteTitle = ""
                                    noteBody = ""
                                }
                            ) {
                                Text("Cancel")
                            }
                        }
                    }
                }
            }
        }

        // Voice Memos Header + Quick Recorder Trigger
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Voice Memos (${memos.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (isRecordingActive) {
                        Text(
                            text = "Recording... ${QuickToolsStateHolder.formatElapsed(recordingElapsedMs)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                Button(onClick = onToggleRecord) {
                    Icon(
                        imageVector = if (isRecordingActive) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isRecordingActive) "Stop" else "Record Memo")
                }
            }
        }

        if (memos.isEmpty()) {
            item {
                Text(
                    text = "No voice memos yet. Tap Record on the lock screen bar or above.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(memos, key = { it.id }) { memo ->
                val isPlaying = playingMemoId == memo.id
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { togglePlayMemo(memo) }) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play"
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = memo.fileName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                val dateStr = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
                                    .format(Date(memo.createdAtMs))
                                Text(
                                    text = "$dateStr · ${QuickToolsStateHolder.formatElapsed(memo.durationMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (isPlaying) togglePlayMemo(memo)
                                    onDeleteMemo(memo)
                                }
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete memo")
                            }
                        }
                        if (isPlaying) {
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { playbackProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // Saved Quick Notes
        item {
            Text(
                text = "Saved Quick Notes (${notes.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (notes.isEmpty()) {
            item {
                Text(
                    text = "No quick notes saved yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(notes, key = { it.id }) { note ->
                Surface(
                    onClick = {
                        editingNoteId = note.id
                        noteTitle = note.title
                        noteBody = note.body
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = note.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = note.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDeleteNote(note.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete note")
                        }
                    }
                }
            }
        }
    }
}
