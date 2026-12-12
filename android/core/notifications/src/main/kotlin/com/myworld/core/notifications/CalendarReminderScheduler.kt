package com.myworld.core.notifications

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.myworld.core.model.CalendarEvent
import com.myworld.core.model.VirtualDate
import com.myworld.core.model.VirtualDateStatus
import com.myworld.core.network.CalendarReminderPort
import com.myworld.core.network.MyWorldApiClient
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@HiltWorker
class CalendarReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_CALENDAR_ENABLED, true)) {
            return Result.success()
        }

        val quietStart = prefs.getString(KEY_QUIET_START, null)?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        val quietEnd = prefs.getString(KEY_QUIET_END, null)?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        if (quietStart != null && quietEnd != null && isWithinQuietHours(quietStart, quietEnd)) {
            return Result.success()
        }

        MyWorldNotificationChannels.ensureCreated(applicationContext)
        val hasPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        if (!hasPermission || !NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()) {
            return Result.success()
        }

        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        val channel = manager?.getNotificationChannel(MyWorldNotificationChannels.CALENDAR)
        if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) {
            return Result.success()
        }

        val entityId = inputData.getString(KEY_ENTITY_ID) ?: "calendar"
        val title = inputData.getString(KEY_TITLE) ?: "My World Reminder"
        val body = inputData.getString(KEY_BODY) ?: "You have a shared milestone or virtual date coming up."

        val launchIntent = applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_tab", "together")
        }
        val pendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                applicationContext,
                entityId.hashCode(),
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val notification = NotificationCompat.Builder(applicationContext, MyWorldNotificationChannels.CALENDAR)
            .setSmallIcon(R.drawable.ic_stat_myworld)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .apply {
                if (pendingIntent != null) setContentIntent(pendingIntent)
            }
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(entityId.hashCode(), notification)
        }
        return Result.success()
    }

    private fun isWithinQuietHours(start: LocalTime, end: LocalTime): Boolean {
        val now = LocalTime.now(ZoneId.systemDefault())
        return if (start <= end) {
            now >= start && now <= end
        } else {
            now >= start || now <= end
        }
    }

    companion object {
        const val TAG_CALENDAR_REMINDERS = "myworld_calendar_reminders"
        const val PREFS_NAME = "myworld_calendar_prefs"
        const val KEY_CALENDAR_ENABLED = "calendar_enabled"
        const val KEY_QUIET_START = "quiet_start"
        const val KEY_QUIET_END = "quiet_end"
        const val KEY_ENTITY_ID = "entity_id"
        const val KEY_TITLE = "title"
        const val KEY_BODY = "body"
    }
}

@Singleton
class WorkManagerCalendarReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apiClient: MyWorldApiClient,
) : CalendarReminderPort {

    override suspend fun syncReminders(events: List<CalendarEvent>, virtualDates: List<VirtualDate>) {
        val workManager = WorkManager.getInstance(context)
        workManager.cancelAllWorkByTag(CalendarReminderWorker.TAG_CALENDAR_REMINDERS)

        val calPref = runCatching {
            apiClient.getNotificationPreferences().firstOrNull { it.category == "CALENDAR" }
        }.getOrNull()

        if (calPref != null) {
            context.getSharedPreferences(CalendarReminderWorker.PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(CalendarReminderWorker.KEY_CALENDAR_ENABLED, calPref.enabled)
                .putString(CalendarReminderWorker.KEY_QUIET_START, calPref.quietHoursStart)
                .putString(CalendarReminderWorker.KEY_QUIET_END, calPref.quietHoursEnd)
                .apply()
            if (!calPref.enabled) return
        }

        val now = Instant.now()
        val zone = ZoneId.systemDefault()

        for (event in events) {
            val minutesBefore = event.reminderMinutesBefore ?: continue
            val targetInstant = computeEventTriggerInstant(event, zone) ?: continue
            val fireAt = targetInstant.minusSeconds(minutesBefore.toLong() * 60L)
            val delayMs = Duration.between(now, fireAt).toMillis()
            if (delayMs <= 5_000L) continue

            enqueueReminder(
                workManager = workManager,
                uniqueName = "cal_evt_${event.id}",
                entityId = event.id,
                delayMs = delayMs,
                title = "Love Calendar: ${event.title}",
                body = if (event.allDay) {
                    "Happening ${event.nextOccurrenceDate ?: event.localDate.orEmpty()}"
                } else {
                    "Upcoming milestone in $minutesBefore min"
                },
            )
        }

        for (date in virtualDates) {
            if (date.status != VirtualDateStatus.PLANNED) continue
            val scheduledAt = runCatching { Instant.parse(date.scheduledAtIso) }.getOrNull() ?: continue
            val fireAt = scheduledAt.minusSeconds(15L * 60L)
            val delayMs = Duration.between(now, fireAt).toMillis()
            if (delayMs <= 5_000L) continue

            enqueueReminder(
                workManager = workManager,
                uniqueName = "vdate_${date.id}",
                entityId = date.id,
                delayMs = delayMs,
                title = "Virtual Date Soon: ${date.title}",
                body = "${date.activityType.displayName} starts in 15 minutes",
            )
        }
    }

    override fun cancelAll() {
        WorkManager.getInstance(context).cancelAllWorkByTag(CalendarReminderWorker.TAG_CALENDAR_REMINDERS)
    }

    private fun enqueueReminder(
        workManager: WorkManager,
        uniqueName: String,
        entityId: String,
        delayMs: Long,
        title: String,
        body: String,
    ) {
        val request = OneTimeWorkRequestBuilder<CalendarReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .addTag(CalendarReminderWorker.TAG_CALENDAR_REMINDERS)
            .setInputData(
                workDataOf(
                    CalendarReminderWorker.KEY_ENTITY_ID to entityId,
                    CalendarReminderWorker.KEY_TITLE to title,
                    CalendarReminderWorker.KEY_BODY to body,
                ),
            )
            .build()

        workManager.enqueueUniqueWork(uniqueName, ExistingWorkPolicy.REPLACE, request)
    }

    private fun computeEventTriggerInstant(event: CalendarEvent, zone: ZoneId): Instant? {
        return if (event.allDay) {
            val dateStr = event.nextOccurrenceDate ?: event.localDate ?: return null
            val date = runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: return null
            date.atTime(LocalTime.of(9, 0)).atZone(zone).toInstant()
        } else {
            val iso = event.nextOccurrenceAtIso ?: event.startAtIso ?: return null
            runCatching { Instant.parse(iso) }.getOrNull()
        }
    }
}
