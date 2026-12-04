package de.cologne.navigator.feature.journey

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Tram
import androidx.compose.ui.graphics.vector.ImageVector
import de.cologne.navigator.core.model.Place

internal val Place.icon: ImageVector
    get() = when (kind) {
        Place.Kind.STOP -> Icons.Default.Tram
        // Umriss, damit Adressen nicht wie der eigene Ort „Home“ aussehen
        Place.Kind.ADDRESS -> Icons.Outlined.Home
        Place.Kind.POI -> Icons.Default.Place
        Place.Kind.CURRENT_LOCATION -> Icons.Default.MyLocation
        Place.Kind.HOME -> Icons.Default.Home
    }

/** Kurzer Name ohne „Köln “ am Anfang, z. B. für Vorschläge beim Speichern. */
internal val Place.shortName: String
    get() = name.removePrefix("Köln ").trim()
