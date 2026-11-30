package de.cologne.navigator.core.model

import kotlinx.serialization.Serializable

/** Start, Ziel und Optionen ohne Zeit: das, was eine gespeicherte Suche ausmacht. */
@Serializable
data class Route(
    val from: Place,
    val to: Place,
    val options: JourneyOptions = JourneyOptions(),
) {
    /** Suche ab jetzt. */
    fun toQuery() = JourneyQuery(from = from, to = to, options = options)

    /** Start oder Ziel ist „Aktueller Standort“ und muss vor der Suche ermittelt werden. */
    val needsLocation: Boolean
        get() = from.kind == Place.Kind.CURRENT_LOCATION || to.kind == Place.Kind.CURRENT_LOCATION

    /** Ersetzt „Aktueller Standort“ durch [point]. */
    fun withCurrentLocation(point: GeoPoint): Route {
        fun Place.resolved() = if (kind == Place.Kind.CURRENT_LOCATION) Place.currentLocation(point) else this
        return copy(from = from.resolved(), to = to.resolved())
    }
}

data class SavedSearch(
    val id: Long,
    val name: String,
    val route: Route,
)
