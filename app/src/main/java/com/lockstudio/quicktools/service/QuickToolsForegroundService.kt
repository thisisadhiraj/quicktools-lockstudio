package com.lockstudio.quicktools.service

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media.app.NotificationCompat.MediaStyle
import com.lockstudio.quicktools.MainActivity
import com.lockstudio.quicktools.QuickToolsApplication
import com.lockstudio.quicktools.R
import com.lockstudio.quicktools.data.QuickToolsRepository
import com.lockstudio.quicktools.data.QuickToolsStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class QuickToolsForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var mediaSession: MediaSessionCompat
    private lateinit var repository: QuickToolsRepository

    private var tickerJob: Job? = null
    private var mediaRecorder: MediaRecorder? = null

    private var stopwatchAccumulatedMs = 0L
    private var stopwatchLastStartElapsed = 0L
    private var isStopwatchRunning = false

    private var isRecording = false
    private var recordingStartElapsed = 0L
    private var currentRecordingFile: File? = null

    override fun onCreate() {
        super.onCreate()
        repository = QuickToolsRepository(applicationContext)
        mediaSession = MediaSessionCompat(this, "QuickToolsLockBarSession").apply {
            isActive = true
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    toggleStopwatch()
                }

                override fun onPause() {
                    toggleStopwatch()
                }

                override fun onSkipToPrevious() {
                    resetStopwatch()
                }

                override fun onSkipToNext() {
                    toggleVoiceRecording()
                }
            })
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_SERVICE -> {
                promoteToForeground(includeMicrophone = false)
                QuickToolsStateHolder.update { it.copy(isServiceRunning = true, lastError = null) }
            }
            ACTION_STOP_SERVICE -> {
                stopVoiceRecordingIfActive()
                stopTickerLoop()
                QuickToolsStateHolder.update {
                    it.copy(
                        isServiceRunning = false,
                        isStopwatchRunning = false,
                        isRecording = false
                    )
                }
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_STOPWATCH -> toggleStopwatch()
            ACTION_RESET_STOPWATCH -> resetStopwatch()
            ACTION_TOGGLE_RECORD -> toggleVoiceRecording()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopVoiceRecordingIfActive()
        stopTickerLoop()
        mediaSession.isActive = false
        mediaSession.release()
        serviceScope.cancel()
        QuickToolsStateHolder.update {
            it.copy(isServiceRunning = false, isStopwatchRunning = false, isRecording = false)
        }
        super.onDestroy()
    }

    private fun toggleStopwatch() {
        if (isStopwatchRunning) {
            stopwatchAccumulatedMs += SystemClock.elapsedRealtime() - stopwatchLastStartElapsed
            isStopwatchRunning = false
        } else {
            stopwatchLastStartElapsed = SystemClock.elapsedRealtime()
            isStopwatchRunning = true
        }
        syncStateAndNotification()
        ensureTickerState()
    }

    private fun resetStopwatch() {
        stopwatchAccumulatedMs = 0L
        stopwatchLastStartElapsed = SystemClock.elapsedRealtime()
        isStopwatchRunning = false
        syncStateAndNotification()
        ensureTickerState()
    }

    private fun toggleVoiceRecording() {
        if (isRecording) {
            stopVoiceRecordingIfActive()
            promoteToForeground(includeMicrophone = false)
            syncStateAndNotification()
            ensureTickerState()
            return
        }

        val hasMicPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasMicPermission) {
            QuickToolsStateHolder.update {
                it.copy(lastError = "Microphone permission required for lock screen recording.")
            }
            val openAppIntent = MainActivity.createShortcutIntent(this, MainActivity.TAB_DASHBOARD)
            startActivity(openAppIntent)
            return
        }

        try {
            promoteToForeground(includeMicrophone = true)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(repository.recordingsDir(), "memo_$stamp.m4a")

            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(128_000)
                setAudioSamplingRate(44_100)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }

            mediaRecorder = recorder
            currentRecordingFile = outFile
            recordingStartElapsed = SystemClock.elapsedRealtime()
            isRecording = true

            QuickToolsStateHolder.update {
                it.copy(
                    isRecording = true,
                    recordingElapsedMs = 0L,
                    activeRecordingPath = outFile.absolutePath,
                    lastError = null
                )
            }
            syncStateAndNotification()
            ensureTickerState()
        } catch (e: Exception) {
            stopVoiceRecordingIfActive()
            promoteToForeground(includeMicrophone = false)
            QuickToolsStateHolder.update {
                it.copy(lastError = "Unable to start recorder: ${e.localizedMessage ?: "Hardware busy"}")
            }
            syncStateAndNotification()
        }
    }

    private fun stopVoiceRecordingIfActive() {
        val recorder = mediaRecorder ?: return
        try {
            recorder.stop()
        } catch (_: Exception) {
            currentRecordingFile?.delete()
        } finally {
            try {
                recorder.reset()
                recorder.release()
            } catch (_: Exception) {
            }
            mediaRecorder = null
            isRecording = false
            currentRecordingFile = null
            QuickToolsStateHolder.update {
                it.copy(isRecording = false, recordingElapsedMs = 0L, activeRecordingPath = null)
            }
        }
    }

    private fun currentStopwatchMs(): Long {
        return if (isStopwatchRunning) {
            stopwatchAccumulatedMs + (SystemClock.elapsedRealtime() - stopwatchLastStartElapsed)
        } else {
            stopwatchAccumulatedMs
        }
    }

    private fun currentRecordingMs(): Long {
        return if (isRecording) {
            (SystemClock.elapsedRealtime() - recordingStartElapsed).coerceAtLeast(0L)
        } else {
            0L
        }
    }

    private fun ensureTickerState() {
        if (isStopwatchRunning || isRecording) {
            if (tickerJob?.isActive != true) {
                tickerJob = serviceScope.launch {
                    while (isActive && (isStopwatchRunning || isRecording)) {
                        delay(1000L)
                        syncStateAndNotification()
                    }
                }
            }
        } else {
            stopTickerLoop()
        }
    }

    private fun stopTickerLoop() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun promoteToForeground(includeMicrophone: Boolean) {
        val notification = buildNotification()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (includeMicrophone) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            }
        } else {
            0
        }

        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    private fun syncStateAndNotification() {
        val swMs = currentStopwatchMs()
        val recMs = currentRecordingMs()
        QuickToolsStateHolder.update {
            it.copy(
                isServiceRunning = true,
                isStopwatchRunning = isStopwatchRunning,
                stopwatchElapsedMs = swMs,
                isRecording = isRecording,
                recordingElapsedMs = recMs
            )
        }
        updateMediaSessionState(swMs)
        val hasNotifPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

        if (hasNotifPermission) {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, buildNotification())
        }
    }

    private fun updateMediaSessionState(elapsedMs: Long) {
        val formattedTime = QuickToolsStateHolder.formatElapsed(elapsedMs)
        val statusText = when {
            isRecording -> "Recording... ${QuickToolsStateHolder.formatElapsed(currentRecordingMs())}"
            isStopwatchRunning -> "Stopwatch Running"
            else -> "Quick Tools Ready"
        }

        val metadata = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, "Stopwatch $formattedTime")
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, statusText)
            .build()
        mediaSession.setMetadata(metadata)

        val playbackState = PlaybackStateCompat.Builder()
            .setActions(
                PlaybackStateCompat.ACTION_PLAY or
                    PlaybackStateCompat.ACTION_PAUSE or
                    PlaybackStateCompat.ACTION_PLAY_PAUSE or
                    PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                    PlaybackStateCompat.ACTION_SKIP_TO_NEXT
            )
            .setState(
                if (isStopwatchRunning || isRecording) {
                    PlaybackStateCompat.STATE_PLAYING
                } else {
                    PlaybackStateCompat.STATE_PAUSED
                },
                elapsedMs,
                1.0f
            )
            .build()
        mediaSession.setPlaybackState(playbackState)
    }

    private fun buildNotification(): Notification {
        val formattedStopwatch = QuickToolsStateHolder.formatElapsed(currentStopwatchMs())
        val title = if (isStopwatchRunning) {
            "Stopwatch · $formattedStopwatch"
        } else if (currentStopwatchMs() > 0L) {
            "Paused · $formattedStopwatch"
        } else {
            "Quick Tools · 00:00:00"
        }

        val contentText = when {
            isRecording -> "Recording... ${QuickToolsStateHolder.formatElapsed(currentRecordingMs())}"
            isStopwatchRunning -> "Tap controls for Reset, Record, Notes, or Calc"
            else -> "Lock screen controls active"
        }

        val toggleStopwatchPending = serviceActionPendingIntent(ACTION_TOGGLE_STOPWATCH, 101)
        val resetStopwatchPending = serviceActionPendingIntent(ACTION_RESET_STOPWATCH, 102)
        val toggleRecordPending = serviceActionPendingIntent(ACTION_TOGGLE_RECORD, 103)
        val openNotesPending = PendingIntent.getActivity(
            this,
            104,
            MainActivity.createShortcutIntent(this, MainActivity.TAB_NOTES),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openCalcPending = PendingIntent.getActivity(
            this,
            105,
            MainActivity.createShortcutIntent(this, MainActivity.TAB_CALCULATOR),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openDashboardPending = PendingIntent.getActivity(
            this,
            106,
            MainActivity.createShortcutIntent(this, MainActivity.TAB_DASHBOARD),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopwatchIcon = if (isStopwatchRunning) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }
        val stopwatchLabel = if (isStopwatchRunning) "Pause" else "Start"

        val recordIcon = if (isRecording) {
            android.R.drawable.ic_notification_clear_all
        } else {
            android.R.drawable.ic_btn_speak_now
        }
        val recordLabel = if (isRecording) "Stop Rec" else "Record"

        return NotificationCompat.Builder(this, QuickToolsApplication.CHANNEL_ID_QUICK_TOOLS)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(contentText)
            .setContentIntent(openDashboardPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            // 5 Interactive Lock Screen Controls
            .addAction(stopwatchIcon, stopwatchLabel, toggleStopwatchPending)
            .addAction(android.R.drawable.ic_menu_revert, "Reset", resetStopwatchPending)
            .addAction(recordIcon, recordLabel, toggleRecordPending)
            .addAction(android.R.drawable.ic_menu_edit, "Notes", openNotesPending)
            .addAction(android.R.drawable.ic_menu_sort_by_size, "Calc", openCalcPending)
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .build()
    }

    private fun serviceActionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, QuickToolsForegroundService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val NOTIFICATION_ID = 4096
        const val ACTION_START_SERVICE = "com.lockstudio.quicktools.START_SERVICE"
        const val ACTION_STOP_SERVICE = "com.lockstudio.quicktools.STOP_SERVICE"
        const val ACTION_TOGGLE_STOPWATCH = "com.lockstudio.quicktools.TOGGLE_STOPWATCH"
        const val ACTION_RESET_STOPWATCH = "com.lockstudio.quicktools.RESET_STOPWATCH"
        const val ACTION_TOGGLE_RECORD = "com.lockstudio.quicktools.TOGGLE_RECORD"

        fun start(context: Context) {
            val intent = Intent(context, QuickToolsForegroundService::class.java).apply {
                action = ACTION_START_SERVICE
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, QuickToolsForegroundService::class.java).apply {
                action = ACTION_STOP_SERVICE
            }
            context.startService(intent)
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, QuickToolsForegroundService::class.java).apply {
                this.action = action
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
