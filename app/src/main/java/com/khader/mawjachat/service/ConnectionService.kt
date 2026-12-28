package com.khader.mawjachat.service

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.khader.mawjachat.data.Prefs
import com.khader.mawjachat.network.ChatSession

/** Foreground service that keeps the chat connection alive so notifications arrive in the background. */
class ConnectionService : Service() {

    companion object {
        const val ACTION_STOP = "com.khader.mawjachat.STOP"
        private const val NOTIF_ID = 4242
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            ChatSession.shutdown(applicationContext)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        NotificationHelper.ensureChannels(this)
        val saved = Prefs.savedSession(this)
        val s = if (ChatSession.isActive) ChatSession.sender else saved?.sender
        val r = if (ChatSession.isActive) ChatSession.receiver else saved?.receiver
        val c = if (ChatSession.isActive) ChatSession.code else saved?.code
        if (s == null || r == null || c == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = NotificationHelper.connectionNotification(this, s, r, c)
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING)
            } else {
                startForeground(NOTIF_ID, notification)
            }
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!ChatSession.isActive) ChatSession.start(applicationContext, s, r, c)
        return START_STICKY
    }
}
