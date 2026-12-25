package com.myspace.games

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** بعد إعادة التشغيل: إذا الشاشة بعدها متغيرة ينبّه المستخدم. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED || !Restore.screenChanged(context)) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel("boot", "استرجاع الشاشة", NotificationManager.IMPORTANCE_HIGH)
        )
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        manager.notify(
            2,
            Notification.Builder(context, "boot")
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("أبعاد الشاشة بعدها متغيرة")
                .setContentText("شغّل Shizuku ثم افتح التطبيق حتى ترجع")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
        )
    }
}
