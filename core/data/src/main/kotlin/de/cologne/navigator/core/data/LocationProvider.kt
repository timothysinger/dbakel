package de.cologne.navigator.core.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dagger.hilt.android.qualifiers.ApplicationContext
import de.cologne.navigator.core.model.GeoPoint
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

interface LocationProvider {
    fun hasPermission(): Boolean

    /** Aktueller Standort, `null` ohne Berechtigung oder wenn keiner ermittelt werden kann. */
    suspend fun currentLocation(): GeoPoint?
}

internal class FusedLocationProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : LocationProvider {

    private val client by lazy { LocationServices.getFusedLocationProviderClient(context) }

    override fun hasPermission(): Boolean = listOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    ).any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    @SuppressLint("MissingPermission")
    override suspend fun currentLocation(): GeoPoint? {
        if (!hasPermission()) return null
        return runCatching {
            val cancellation = CancellationTokenSource()
            val location = client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cancellation.token)
                .await(cancellation)
                ?: client.lastLocation.await()
            location?.let { GeoPoint(it.latitude, it.longitude) }
        }.getOrNull()
    }
}
