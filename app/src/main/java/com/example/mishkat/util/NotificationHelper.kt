package com.example.mishkat.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.mishkat.MainActivity

object NotificationHelper {
    const val CHANNEL_ID = "mishkat_daily_hadith_channel"
    const val WIRD_CHANNEL_ID = "mishkat_wird_reminder_channel"
    const val EXTRA_HADITH_ID = "EXTRA_HADITH_ID"
    const val EXTRA_OPEN_TARGET = "EXTRA_OPEN_TARGET"
    const val TARGET_WIRD = "wird"
    const val WIRD_NOTIFICATION_ID = 2002
    private const val DAILY_NOTIFICATION_ID = 1001

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "حديث اليوم - مِشكاة"
            val descriptionText = "إشعارات يومية بالأحاديث النبوية الشريفة من تطبيق مِشكاة"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
                enableVibration(true)
                enableLights(true)
            }
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun showHadithNotification(
        context: Context,
        title: String,
        hadithText: String,
        narrator: String?,
        source: String?,
        hadithId: String? = null,
        notificationId: Int = DAILY_NOTIFICATION_ID
    ): Boolean {
        createNotificationChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_HADITH_ID, hadithId)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            (hadithId?.hashCode() ?: notificationId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val subtext = if (!narrator.isNullOrBlank()) "الراوي: $narrator" else (source ?: "مِشكاة")
        val bigText = buildString {
            append(hadithText)
            if (!narrator.isNullOrBlank()) {
                append("\n\nالراوي: ")
                append(narrator)
            }
            if (!source.isNullOrBlank()) {
                append(" · المصدر: ")
                append(source)
            }
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(hadithText)
            .setSubText(subtext)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)

        return try {
            if (!hasNotificationPermission(context)) return false
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun showWirdReminderNotification(
        context: Context,
        notificationId: Int = WIRD_NOTIFICATION_ID
    ): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                WIRD_CHANNEL_ID,
                "وِردك الحديثي - مِشكاة",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "تذكير يومي بقراءة وردك الحديثي من تطبيق مِشكاة"
                enableVibration(true)
                enableLights(true)
            }
            manager.createNotificationChannel(channel)
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TARGET, TARGET_WIRD)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = "وِردك الحديثي"
        val body = "حان وقت وردك اليومي من الأحاديث النبوية. لا تنسَ نصيبك اليوم من القراءة"

        val builder = NotificationCompat.Builder(context, WIRD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        return try {
            if (!hasNotificationPermission(context)) return false
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        } catch (_: SecurityException) {
            false
        }
    }
}
