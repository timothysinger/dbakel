package de.cologne.navigator.core.model

/** Kölner Stadtteile, wie sie in Haltestellennamen nach „Köln“ vorkommen (auch zusammengesetzte). */
private val DISTRICTS = setOf(
    "Altstadt-Nord", "Altstadt-Süd", "Neustadt-Nord", "Neustadt-Süd", "Deutz", "Bayenthal", "Marienburg",
    "Raderberg", "Raderthal", "Rodenkirchen", "Sürth", "Weiß", "Hahnwald", "Godorf", "Immendorf", "Meschenich",
    "Rondorf", "Hochkirchen", "Zollstock", "Lindenthal", "Braunsfeld", "Junkersdorf", "Klettenberg", "Lövenich",
    "Müngersdorf", "Marsdorf", "Sülz", "Weiden", "Widdersdorf", "Ehrenfeld", "Bickendorf", "Bocklemünd", "Mengenich",
    "Bocklemünd/Mengenich", "Neuehrenfeld", "Ossendorf", "Vogelsang", "Nippes", "Bilderstöckchen", "Longerich",
    "Mauenheim", "Niehl", "Riehl", "Weidenpesch", "Chorweiler", "Blumenberg", "Esch", "Auweiler", "Esch/Auweiler",
    "Fühlingen", "Heimersdorf", "Lindweiler", "Merkenich", "Feldkassel", "Pesch", "Roggendorf", "Thenhoven",
    "Roggendorf/Thenhoven", "Seeberg", "Volkhoven", "Weiler", "Volkhoven/Weiler", "Worringen", "Porz", "Eil",
    "Elsdorf", "Ensen", "Finkenberg", "Gremberghoven", "Grengel", "Langel", "Porz-Langel", "Libur", "Lind", "Poll",
    "Urbach", "Wahn", "Wahnheide", "Westhoven", "Zündorf", "Kalk", "Brück", "Höhenberg", "Humboldt", "Gremberg",
    "Humboldt/Gremberg", "Merheim", "Neubrück", "Ostheim", "Rath", "Heumar", "Rath/Heumar", "Vingst", "Höningen",
    "Mülheim", "Buchforst", "Buchheim", "Dellbrück", "Dünnwald", "Flittard", "Höhenhaus", "Holweide", "Stammheim",
)

/**
 * Auf diese Wörter folgend gehört der Stadtteil zum eigentlichen Namen („Ehrenfeld Bf“, „Weiden West“,
 * „Porz Markt“, „Wahn Kirche“) und bleibt stehen.
 */
private val KEEP_DISTRICT_BEFORE = setOf(
    "Bf", "Bf.", "Bahnhof", "Busbf", "Markt", "Post", "West", "Ost", "Nord", "Süd", "Mitte", "Zentrum", "Kirche",
    "Rathaus", "S-Bahn", "(S)", "Friedhof",
)

/**
 * Kürzerer Haltestellenname für Karten: „Köln“ fällt weg, der Stadtteil nur, wenn danach ein eigenständiger
 * Name folgt. „Köln Mülheim Wiener Platz“ → „Wiener Platz“, „Köln Neumarkt“ → „Neumarkt“,
 * „Köln Ehrenfeld Bf“ → „Ehrenfeld Bf“, „Köln Lövenich Bf Lövenich“ → „Bf Lövenich“.
 * Namen außerhalb Kölns bleiben unverändert.
 */
fun mapStopName(name: String): String {
    val rest = name.removePrefix("Köln ").takeIf { it != name }?.trim() ?: return name
    val district = DISTRICTS.filter { rest == it || rest.startsWith("$it ") }.maxByOrNull { it.length } ?: return rest
    val remainder = rest.removePrefix(district).trim()
    if (remainder.isEmpty()) return district
    val firstWord = remainder.substringBefore(' ')
    // Stadtteil steckt im Rest („Klettenberg Klettenbergpark“, „Riehl Seniorenzentrum Riehl“): Rest genügt
    val districtParts = district.split('/', '-')
    return when {
        districtParts.any { remainder.contains(it, ignoreCase = true) } -> remainder
        firstWord in KEEP_DISTRICT_BEFORE -> rest
        else -> remainder
    }
}
