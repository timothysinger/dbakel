package de.cologne.navigator.core.model

/** Verkehrsmittel, wie sie in der App unterschieden werden. */
@kotlinx.serialization.Serializable
enum class TransportMode {
    /** U-Bahn: Linien mit „U“ im Namen (Einordnung siehe [urbanRailMode]). */
    SUBWAY,

    /** Stadtbahn ohne „U“ im Namen (Köln/Bonn, Hannover, Bielefeld). */
    LIGHT_RAIL,

    /** Straßenbahn. In [JourneyOptions] steht sie für alle drei, siehe dort. */
    TRAM,
    BUS,
    SUBURBAN,
    REGIONAL,
    LONG_DISTANCE,
    WALK,
    OTHER,
    ;

    /** U-Bahn, Stadtbahn oder Straßenbahn. */
    val isUrbanRail: Boolean get() = this == SUBWAY || this == LIGHT_RAIL || this == TRAM
}
