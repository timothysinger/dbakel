package de.cologne.navigator.core.ui.component

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsRailway
import androidx.compose.material.icons.filled.DirectionsSubway
import androidx.compose.material.icons.filled.Subway
import androidx.compose.material.icons.filled.Train
import androidx.compose.material.icons.filled.Tram
import androidx.compose.material.icons.filled.TripOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import de.cologne.navigator.core.model.TransportMode

val TransportMode.icon: ImageVector
    get() = when (this) {
        TransportMode.SUBWAY -> Icons.Default.Subway
        TransportMode.LIGHT_RAIL, TransportMode.TRAM -> Icons.Default.Tram
        TransportMode.BUS -> Icons.Default.DirectionsBus
        TransportMode.SUBURBAN -> Icons.Default.DirectionsSubway
        TransportMode.REGIONAL -> Icons.Default.DirectionsRailway
        TransportMode.LONG_DISTANCE -> Icons.Default.Train
        TransportMode.WALK -> Icons.AutoMirrored.Filled.DirectionsWalk
        TransportMode.OTHER -> Icons.Default.TripOrigin
    }

val TransportMode.label: String
    get() = when (this) {
        TransportMode.SUBWAY -> "U-Bahn"
        TransportMode.LIGHT_RAIL -> "Stadtbahn"
        TransportMode.TRAM -> "Straßenbahn"
        TransportMode.BUS -> "Bus"
        TransportMode.SUBURBAN -> "S-Bahn"
        TransportMode.REGIONAL -> "Regionalzug"
        TransportMode.LONG_DISTANCE -> "Fernverkehr"
        TransportMode.WALK -> "Fußweg"
        TransportMode.OTHER -> "Sonstige"
    }
