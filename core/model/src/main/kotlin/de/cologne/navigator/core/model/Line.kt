package de.cologne.navigator.core.model

/**
 * Eine Linie, wie sie angezeigt wird.
 *
 * @property color Linienfarbe als ARGB, `null` wenn die Daten keine liefern
 */
@kotlinx.serialization.Serializable
data class Line(
    val name: String,
    val mode: TransportMode,
    val color: Long? = null,
    val textColor: Long? = null,
)
