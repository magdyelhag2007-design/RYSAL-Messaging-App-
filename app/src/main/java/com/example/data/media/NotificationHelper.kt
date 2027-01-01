package com.example.data.media

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object NotificationHelper {
    const val CHANNEL_MESSAGES = "rysal_messages"
    const val CHANNEL_REACTIONS = "rysal_reactions"
    const val CHANNEL_REPLIES = "rysal_replies"
    const val CHANNEL_FRIENDS = "rysal_friends"
    const val CHANNEL_STORIES = "rysal_stories"
    const val CHANNEL_CALLS = "rysal_calls"
    const val CHANNEL_REMINDERS = "rysal_reminders"
    private const val INCOMING_CALL_NOTIF_ID = 9001

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val channels = listOf(
                NotificationChannel(CHANNEL_MESSAGES, "رسائل RYSAL", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "إشعارات الرسائل الجديدة"
                    enableVibration(true)
                },
                NotificationChannel(CHANNEL_REPLIES, "الردود والاقتباسات", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "إشعارات عند الرد على رسائلك"
                    enableVibration(true)
                },
                NotificationChannel(CHANNEL_REACTIONS, "التفاعلات على الرسائل", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "إشعارات عند تفاعل الأصدقاء مع رسائلك"
                    enableVibration(false)
                },
                NotificationChannel(CHANNEL_FRIENDS, "طلبات الصداقة", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "إشعارات طلبات الصداقة والقبول"
                    enableVibration(true)
                },
                NotificationChannel(CHANNEL_REMINDERS, "تذكيرات الرسائل", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "تنبيهات التذكيرات المجدولة داخل محادثات RYSAL"
                    enableVibration(true)
                },
                NotificationChannel(CHANNEL_STORIES, "القصص الجديدة", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "إشعارات نشر القصص الجديدة"
                },
                NotificationChannel(CHANNEL_CALLS, "مكالمات RYSAL", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "إشعارات المكالمات الصوتية والمرئية الواردة"
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 700, 400, 700, 400)
                    setSound(
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                }
            )
            channels.forEach { nm.createNotificationChannel(it) }
        }
    }

    fun canDeliverNotifications(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        return canNotify(context)
    }

    private fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    private fun notifySimple(
        context: Context,
        channelId: String,
        title: String,
        body: String,
        id: Int,
        soundUri: Uri? = null
    ) {
        if (!canNotify(context)) return
        createChannels(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context, id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(
                if (channelId == CHANNEL_MESSAGES || channelId == CHANNEL_REPLIES || channelId == CHANNEL_REMINDERS) {
                    NotificationCompat.PRIORITY_HIGH
                } else {
                    NotificationCompat.PRIORITY_DEFAULT
                }
            )
            .setAutoCancel(true)
            .setContentIntent(pending)
        if (soundUri != null) {
            builder.setSound(soundUri)
            // Also play custom tone gently on O+ when user chose per-chat tone
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    RingtoneManager.getRingtone(context, soundUri)?.play()
                } catch (_: Exception) {
                }
            }
        }
        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun showMessageNotification(context: Context, sender: String, preview: String, id: Int, customToneUri: String? = null) {
        val uri = customToneUri?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
        notifySimple(context, CHANNEL_MESSAGES, sender, preview, id, uri)
    }

    fun showReplyNotification(context: Context, sender: String, preview: String, id: Int) {
        notifySimple(context, CHANNEL_REPLIES, "رد من $sender", preview, id)
    }

    fun showReactionNotification(context: Context, actorName: String, emoji: String, msgSnippet: String, id: Int) {
        notifySimple(context, CHANNEL_REACTIONS, "$actorName تفاعل بـ $emoji", msgSnippet.take(80), id)
    }

    fun showFriendRequestNotification(context: Context, fromName: String, id: Int) {
        notifySimple(context, CHANNEL_FRIENDS, "طلب صداقة جديد", "أرسل لك $fromName طلب صداقة", id)
    }

    fun showStoryNotification(context: Context, authorName: String, id: Int) {
        notifySimple(context, CHANNEL_STORIES, "قصة جديدة", "نشر $authorName قصة جديدة", id)
    }

    fun showReminderNotification(
        context: Context,
        title: String,
        body: String,
        conversationId: String,
        messageId: String,
        id: Int
    ) {
        if (!canDeliverNotifications(context)) return
        createChannels(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("extra_reminder_conv_id", conversationId)
            putExtra("extra_reminder_msg_id", messageId)
        }
        val pending = PendingIntent.getActivity(
            context, id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
        }
    }

    fun showIncomingCallNotification(context: Context, callerName: String, isVideo: Boolean) {
        if (!canNotify(context)) return
        createChannels(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(
            context, INCOMING_CALL_NOTIF_ID, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val subtitle = if (isVideo) "مكالمة فيديو واردة..." else "مكالمة صوتية واردة..."
        val notification = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(callerName.ifBlank { "RYSAL" })
            .setContentText(subtitle)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(pending)
            .setFullScreenIntent(pending, true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(INCOMING_CALL_NOTIF_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    fun cancelIncomingCallNotification(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(INCOMING_CALL_NOTIF_ID)
        } catch (_: Exception) {
        }
    }
}
