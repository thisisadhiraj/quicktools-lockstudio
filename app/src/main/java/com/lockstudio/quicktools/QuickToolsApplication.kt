package com.lockstudio.quicktools

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class QuickToolsApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        createControlBarNotificationChannel()
    }

    private fun createControlBarNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID_QUICK_TOOLS,
                "Lock Screen Control Bar",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent media-style control bar for stopwatch, voice memos, notes, and calculator."
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID_QUICK_TOOLS = "quick_tools_lock_bar"
    }
}
