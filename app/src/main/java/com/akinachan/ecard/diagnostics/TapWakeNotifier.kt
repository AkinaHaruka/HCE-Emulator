package com.akinachan.ecard.diagnostics

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.akinachan.ecard.R
import com.akinachan.ecard.data.AppPreferences
import com.akinachan.ecard.ui.MainActivity

/** Posts a standard notification when a tap arrives while the app is in the background. */
object TapWakeNotifier {
    private const val CHANNEL_ID = "hce_tap_notify_v1"
    private const val NOTIFICATION_ID = 2001

    private fun manager(context: Context): NotificationManager =
        context.getSystemService(NotificationManager::class.java)

    fun createChannel(context: Context) {
        manager(context).createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_tap_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_tap_desc)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
    }

    fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return manager(context).areNotificationsEnabled()
    }

    fun diagnosticSummary(context: Context): String {
        val app = context.applicationContext
        return "bgNotif=${AppPreferences.isBackgroundWakeEnabled(app)} notif=${canPostNotifications(app)}"
    }

    @SuppressLint("MissingPermission") // Checked by canPostNotifications(app).
    fun notifyBackgroundTap(context: Context) {
        val app = context.applicationContext
        if (!AppPreferences.isBackgroundWakeEnabled(app)) return
        if (!canPostNotifications(app)) return
        runCatching {
            createChannel(app)
            val intent = Intent(app, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                app,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = Notification.Builder(app, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_account_box)
                .setContentTitle(app.getString(R.string.notif_tap_title))
                .setContentText(app.getString(R.string.notif_tap_text))
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()
            manager(app).notify(NOTIFICATION_ID, notification)
        }
    }

    fun cancel(context: Context) {
        runCatching { manager(context.applicationContext).cancel(NOTIFICATION_ID) }
    }
}
