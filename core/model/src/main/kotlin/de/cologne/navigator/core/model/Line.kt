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
) {
    /**
     * Schlüssel aus Verkehrsmittel und Name, z. B. `TRAM:18` oder `BUS:136`. U-, Stadt- und Straßenbahnen tragen alle
     * `TRAM`: Der Schlüssel steckt in gespeicherten Einstellungen und Streckenverläufen und soll sich nicht ändern,
     * wenn eine Linie anders eingeordnet wird.
     */
    val key: String get() = "${if (mode.isUrbanRail) TransportMode.TRAM else mode}:$name"
}
