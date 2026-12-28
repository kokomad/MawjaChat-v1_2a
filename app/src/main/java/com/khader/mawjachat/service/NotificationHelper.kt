package com.khader.mawjachat.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.khader.mawjachat.R
import com.khader.mawjachat.model.WaveMessagePacket
import com.khader.mawjachat.ui.ChatActivity

object NotificationHelper {
    const val CH_MESSAGES = "mawja_messages"
    const val CH_CONNECTION = "mawja_connection"

    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_MESSAGES, "الرسائل الجديدة", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_CONNECTION, "حالة الاتصال", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun idFor(name: String) = name.trim().lowercase().hashCode()

    private fun openChat(ctx: Context, sender: String, receiver: String, code: String): PendingIntent {
        val i = Intent(ctx, ChatActivity::class.java).apply {
            putExtra("SENDER_NAME", sender)
            putExtra("RECEIVER_NAME", receiver)
            putExtra("SHARED_CODE", code)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(ctx, 1, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun notifyIncoming(ctx: Context, p: WaveMessagePacket, sender: String, receiver: String, code: String) {
        ensureChannels(ctx)
        val nm = NotificationManagerCompat.from(ctx)
        if (!nm.areNotificationsEnabled()) return
        val n = NotificationCompat.Builder(ctx, CH_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_wave)
            .setContentTitle("رسالة موجية جديدة")
            .setContentText("من: ${p.senderName}")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(openChat(ctx, sender, receiver, code))
            .build()
        try {
            nm.notify(idFor(p.senderName), n)
        } catch (_: SecurityException) {
        }
    }

    fun cancelFor(ctx: Context, peerName: String) {
        NotificationManagerCompat.from(ctx).cancel(idFor(peerName))
    }

    fun connectionNotification(ctx: Context, sender: String, receiver: String, code: String) =
        NotificationCompat.Builder(ctx, CH_CONNECTION)
            .setSmallIcon(R.drawable.ic_stat_wave)
            .setContentTitle("موجة شات متصل")
            .setContentText("بانتظار الرسائل الواردة")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openChat(ctx, sender, receiver, code))
            .addAction(
                0, "قطع الاتصال",
                PendingIntent.getService(
                    ctx, 2,
                    Intent(ctx, ConnectionService::class.java).setAction(ConnectionService.ACTION_STOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()
}
