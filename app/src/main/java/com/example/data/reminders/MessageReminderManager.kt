package com.example.data.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.local.MessageReminderEntity
import com.example.data.local.RysalDatabase
import com.example.data.media.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Reliable, Play-Policy compliant message reminder scheduler.
 * Uses AlarmManager.setAndAllowWhileIdle (no SCHEDULE_EXACT_ALARM permission)
 * and reschedules pending reminders after device reboot, clock changes, or timezone shifts.
 */
object MessageReminderManager {
    const val ACTION_MESSAGE_REMINDER = "com.aistudio.rysal.ACTION_MESSAGE_REMINDER"
    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    private const val TAG = "RysalReminders"

    fun requestCodeFor(reminderId: String): Int = reminderId.hashCode() and 0x7FFFFFFF

    fun canDeliverNotifications(context: Context): Boolean =
        NotificationHelper.canDeliverNotifications(context)

    fun scheduleReminder(context: Context, reminder: MessageReminderEntity): Boolean {
        if (reminder.fired) return false
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_MESSAGE_REMINDER
            putExtra(EXTRA_REMINDER_ID, reminder.id)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            requestCodeFor(reminder.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerMs = reminder.triggerAtMs.coerceAtLeast(System.currentTimeMillis() + 5_000L)
        return try {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pending)
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Reminder scheduling blocked by OS: ${e.message}")
            false
        } catch (e: Exception) {
            Log.w(TAG, "Reminder scheduling failed: ${e.message}")
            false
        }
    }

    fun cancelReminder(context: Context, reminderId: String) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_MESSAGE_REMINDER
            putExtra(EXTRA_REMINDER_ID, reminderId)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            requestCodeFor(reminderId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        runCatching { alarmManager.cancel(pending) }
        runCatching { pending.cancel() }
    }

    suspend fun rescheduleAllActive(context: Context) {
        val dao = RysalDatabase.getInstance(context).cacheDao()
        val pending = runCatching { dao.getAllPendingReminders() }.getOrDefault(emptyList())
        val now = System.currentTimeMillis()
        for (item in pending) {
            if (item.triggerAtMs <= now) {
                // Past-due while device was off: deliver honestly now if allowed, then mark fired
                deliverAndMarkFired(context, item)
            } else {
                scheduleReminder(context, item)
            }
        }
    }

    internal suspend fun deliverAndMarkFired(context: Context, item: MessageReminderEntity) {
        val title = item.conversationTitle.ifBlank { "RYSAL" }
        val body = buildString {
            if (item.note.isNotBlank()) {
                append(item.note.trim())
                if (item.messageSnippet.isNotBlank()) append(" — ")
            }
            append(item.messageSnippet.take(120))
        }.ifBlank { "تذكير برسالة محفوظة" }
        NotificationHelper.showReminderNotification(
            context = context,
            title = "تذكير: $title",
            body = body,
            conversationId = item.conversationId,
            messageId = item.messageId,
            id = requestCodeFor(item.id)
        )
        runCatching {
            RysalDatabase.getInstance(context).cacheDao().markReminderFired(item.id)
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    MessageReminderManager.ACTION_MESSAGE_REMINDER -> {
                        val id = intent.getStringExtra(MessageReminderManager.EXTRA_REMINDER_ID) ?: return@launch
                        val dao = RysalDatabase.getInstance(context).cacheDao()
                        val item = dao.getReminder(id) ?: return@launch
                        if (!item.fired) {
                            MessageReminderManager.deliverAndMarkFired(context, item)
                        }
                    }
                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED -> {
                        MessageReminderManager.rescheduleAllActive(context)
                    }
                }
            } catch (e: Exception) {
                Log.w("RysalReminders", "Receiver error for $action: ${e.message}")
            } finally {
                pendingResult.finish()
            }
        }
    }
}
