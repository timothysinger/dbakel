package de.cologne.navigator.core.model

/** Verkehrsmittel, wie sie in der App unterschieden werden. */
@kotlinx.serialization.Serializable
enum class TransportMode {
    TRAM,
    BUS,
    SUBURBAN,
    REGIONAL,
    LONG_DISTANCE,
    WALK,
    OTHER,
}
