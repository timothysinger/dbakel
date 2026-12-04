package de.cologne.navigator.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/** Wecker von „Meine Fahrten“; nach Neustart des Geräts oder einem App-Update die Wecker neu stellen. */
class TripReminderReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface ReminderEntryPoint {
        fun scheduler(): TripReminderScheduler
    }

    override fun onReceive(context: Context, intent: Intent) {
        val scheduler = EntryPointAccessors.fromApplication(context.applicationContext, ReminderEntryPoint::class.java).scheduler()
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                // Live-Daten laden dauert; das System lässt einem Empfänger nicht beliebig Zeit
                withTimeoutOrNull(25.seconds) { runCatching { scheduler.run() } }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_RUN = "de.cologne.navigator.action.TRIP_REMINDERS"
    }
}
