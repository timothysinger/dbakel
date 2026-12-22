package de.cologne.navigator.reminders

import android.Manifest
import android.app.AlarmManager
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
import dagger.hilt.android.qualifiers.ApplicationContext
import de.cologne.navigator.MainActivity
import de.cologne.navigator.R
import de.cologne.navigator.core.data.tracking.TripNotice
import de.cologne.navigator.core.data.tracking.TripReminderEngine
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Führt [TripReminderEngine] aus, zeigt die fälligen Benachrichtigungen und stellt den Wecker für den nächsten
 * Durchlauf. Aufgerufen beim App-Start, wenn sich „Meine Fahrten“ oder die Vorlaufzeit ändern, vom Wecker selbst
 * und nach einem Neustart des Geräts.
 */
@Singleton
class TripReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val engine: TripReminderEngine,
) {
    suspend fun run() {
        val result = engine.run()
        result.notices.forEach(::show)
        schedule(result.nextRun?.toEpochMilliseconds())
    }

    private fun schedule(atMillis: Long?) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, TripReminderReceiver::class.java).setAction(TripReminderReceiver.ACTION_RUN),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (atMillis == null) {
            alarms.cancel(intent)
            return
        }
        // Genau und auch im Energiesparmodus; ohne Erlaubnis für genaue Wecker (Android 12) ungefähr
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, intent)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, intent)
        }
    }

    private fun show(notice: TripNotice) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannel()
        val reminder = notice.reminder
        val open = PendingIntent.getActivity(
            context,
            notice.journeyId.hashCode(),
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_JOURNEY_ID, notice.journeyId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.ic_launcher_background))
            .setContentTitle(reminder.title)
            .setContentText(reminder.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (reminder.warning) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        // Erinnerungen einer Fahrt ersetzen einander (nur der aktuelle Schritt bleibt stehen), Warnungen bleiben einzeln
        val id = if (reminder.warning) (notice.journeyId + reminder.key).hashCode() else notice.journeyId.hashCode()
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(CHANNEL_ID, "Meine Fahrten", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Erinnerungen zum Losgehen, Umsteigen und Aussteigen, Warnungen bei Ausfällen"
        }
        manager.createNotificationChannel(channel)
    }

    private companion object {
        const val CHANNEL_ID = "my_trips"
    }
}
