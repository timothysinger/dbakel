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
}

data class SavedSearch(
    val id: Long,
    val name: String,
    val route: Route,
)
