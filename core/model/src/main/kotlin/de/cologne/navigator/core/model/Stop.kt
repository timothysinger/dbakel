package de.cologne.navigator.core.model

/**
 * Eine Haltestelle.
 *
 * @property id Transitous-ID, z. B. `de-DELFI_de:05315:11111:1:11`
 */
data class Stop(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
)
