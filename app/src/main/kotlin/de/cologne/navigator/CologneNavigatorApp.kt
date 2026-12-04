package de.cologne.navigator

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import de.cologne.navigator.core.data.SettingsRepository
import de.cologne.navigator.core.data.tracking.TrackedJourneyRepository
import de.cologne.navigator.reminders.TripReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class CologneNavigatorApp : Application() {

    @Inject lateinit var tracked: TrackedJourneyRepository
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var reminders: TripReminderScheduler

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // Erinnerungen neu planen, sobald Fahrten hinzukommen oder wegfallen oder sich die Vorlaufzeit ändert
        scope.launch {
            combine(tracked.observe(), settings.settings) { trips, s -> trips.map { it.id }.toSet() to s.reminderLeadMinutes }
                .distinctUntilChanged()
                .collect { runCatching { reminders.run() } }
        }
    }
}
