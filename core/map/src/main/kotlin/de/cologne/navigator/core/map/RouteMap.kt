package de.cologne.navigator.core.map

import de.cologne.navigator.core.ui.theme.card
import de.cologne.navigator.core.model.mapStopName
import de.cologne.navigator.core.model.GeoBounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.SmallFloatingActionButton
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.cologne.navigator.core.model.GeoPoint
import kotlinx.coroutines.delay
import org.maplibre.android.MapLibre
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import android.Manifest
import android.content.pm.PackageManager
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/** Ein Linienzug auf der Karte, z. B. ein Fahrtabschnitt in Linienfarbe. */
data class MapSegment(
    val points: List<GeoPoint>,
    /** ARGB */
    val color: Long,
    /** Gestrichelt und dünner, für Fußwege. */
    val dashed: Boolean = false,
    /** Blass, nur zur Orientierung (z. B. Stadtbahnnetz bei der Zielauswahl). */
    val faint: Boolean = false,
    /** Etwas zurückgenommen (dünner, leicht durchscheinend), z. B. auf der Linienkarte mit vielen Linien. */
    val muted: Boolean = false,
    /** Liniennummer, steht in einer kleinen Box in Linienfarbe auf der Linie (nicht bei Fußwegen und blassen Linien). */
    val label: String? = null,
    /** ARGB der Schrift in der Box; ohne Angabe weiß. */
    val labelTextColor: Long? = null,
)

/** Punkt auf der Karte, z. B. Haltestelle, Start oder Ziel. */
data class MapMarker(
    val point: GeoPoint,
    /** ARGB der Umrandung */
    val color: Long,
    /** Groß hervorgehoben. */
    val emphasized: Boolean = false,
    /** Klein und dezent, z. B. Zwischenhalte ohne Umstieg: erst beim Hineinzoomen sichtbar. */
    val subtle: Boolean = false,
    /** Name der Station. Bei normalen Haltestellen steht er immer daneben, bei dezenten erst bei starkem Zoom. */
    val name: String? = null,
    val kind: Kind = Kind.STOP,
    /** Immer sichtbar und beschriftet, aber klein wie ein Zwischenhalt (z. B. Endhalte auf der Linienkarte). */
    val compact: Boolean = false,
    /**
     * Name erst beim Hineinzoomen (wie bei Zwischenhalten), auch wenn der Punkt immer sichtbar ist.
     * Zusammen mit [subtle] noch etwas später, z. B. Bushalte in der Kartenauswahl.
     */
    val lateLabel: Boolean = false,
    /** Kennung für das Antippen (`onMarkerClick`); ohne Kennung ist der Punkt nicht antippbar. */
    val id: String? = null,
) {
    enum class Kind {
        STOP,
        /** Startpunkt der Verbindung, z. B. der aktuelle Standort. */
        ORIGIN,
        /** Ziel der Verbindung, als Pin. */
        DESTINATION,
    }
}

private const val MARKER_LAYER = "cn-markers"
private const val SUBTLE_MARKER_LAYER = "cn-markers-subtle"
private const val LINE_OBSTACLE_LAYER = "cn-obstacle-lines"
private const val LINE_BADGE_LAYER = "cn-line-badges"
private const val IMAGE_BADGE = "cn-badge"
private val LABEL_LAYERS = arrayOf("cn-label", "cn-label-subtle", "cn-label-late")

/** Ab dieser Zoomstufe erscheinen die Zwischenhalte, ab der zweiten auch ihre Namen. */
private const val SUBTLE_MIN_ZOOM = 10.5f
private const val SUBTLE_LABEL_MIN_ZOOM = 12f

/** Namen der Bushalte in der Kartenauswahl: etwas nach ihren Punkten (die ab Zoom 12 geladen werden). */
private const val LATE_LABEL_MIN_ZOOM = 12.7f

private const val IMAGE_PIN = "cn-pin"
private const val IMAGE_LINE_OBSTACLE = "cn-obstacle-line"
private const val IMAGE_STOP_OBSTACLE = "cn-obstacle-stop"

private const val LABEL_TEXT_SIZE_SP = 12f
/** Längere Namen werden nach etwa so vielen Zeichenbreiten umbrochen (MapLibre `text-max-width` in em). */
private const val LABEL_MAX_WIDTH_EM = 8f
private const val ORIGIN_COLOR = "#1A73E8"
private const val DESTINATION_COLOR = 0xFFE2001A.toInt()

/**
 * `false` in Tests: Die native Kartenbibliothek läuft nicht unter Robolectric,
 * statt der Karte erscheint ein Platzhalter.
 */
val LocalMapsEnabled = staticCompositionLocalOf { true }

private const val STYLE_URL = "https://tiles.openfreemap.org/styles/positron"
private const val SOURCE_LINES = "cn-lines"
private const val SOURCE_MARKERS = "cn-markers"

@Composable
fun RouteMap(
    segments: List<MapSegment>,
    markers: List<MapMarker>,
    modifier: Modifier = Modifier,
    /** Bereich unten, der verdeckt ist (z. B. von einer Liste darüber); der Weg wird darüber eingepasst. */
    obscuredBottom: Dp = 0.dp,
    /** Einfaches Tippen auf die Karte (nicht beim Verschieben oder Zoomen). */
    onMapClick: () -> Unit = {},
    /**
     * Neu einpassen, wenn sich dieser Wert ändert; `null` = bei jeder Änderung von Linien und Punkten.
     * Die Linienkarte übergibt einen festen Wert, damit Ein- und Ausblenden den Ausschnitt nicht verändert.
     */
    fitKey: Any? = null,
    /** Namen weichen Linien aus; bei sehr vielen Linien (Linienkarte) aus, sonst wird die Karte träge. */
    avoidLines: Boolean = true,
    /** Statt auf alle Linien und Punkte nur auf diese Punkte einpassen (ein Punkt: Zoom 15, keiner: [defaultCenter]). */
    fitPoints: List<GeoPoint>? = null,
    /** Mitte der Karte, wenn es nichts einzupassen gibt (z. B. Mitte der gewählten Region); sonst Köln. */
    defaultCenter: GeoPoint? = null,
    /**
     * Antippen eines Halts (seine [MapMarker.id]); der nächste Halt in Fingerbreite zählt. Ohne Halt in der Nähe
     * gilt das Tippen als [onMapClick]. `null`: Halte sind nicht antippbar.
     */
    onMarkerClick: ((String) -> Unit)? = null,
    /**
     * Gerade verdeckter Bereich unten (z. B. aktuelle Höhe der Liste darüber), für „Karte zentrieren“.
     * Ohne Angabe gilt [obscuredBottom].
     */
    currentObscuredBottom: (() -> Dp)? = null,
    /** Ändert sich dieser Wert, wird die Karte neu zentriert (wie mit dem Knopf). */
    recenterKey: Any? = null,
    /** Lage des Knopfs „Karte zentrieren“. */
    recenterAlignment: Alignment = Alignment.TopEnd,
    /** Mitte der Karte, nachdem sie verschoben wurde (z. B. für einen festen Pin in der Mitte). */
    onCameraIdle: ((GeoPoint) -> Unit)? = null,
    /** Sichtbarer Ausschnitt und Zoomstufe, nachdem die Karte eingepasst bzw. bewegt wurde (zum Nachladen von Punkten). */
    onViewportChange: ((GeoBounds, Double) -> Unit)? = null,
) {
    if (!LocalMapsEnabled.current) {
        Box(
            modifier.background(MaterialTheme.colorScheme.surfaceVariant).testTag("mapPlaceholder").clickable(onClick = onMapClick),
            contentAlignment = Alignment.Center,
        ) { Text("Karte", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        return
    }

    val context = LocalContext.current
    val mapView = remember { createMapView(context) }
    MapViewLifecycle(mapView)

    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    val density = LocalDensity.current
    val paddingPx = with(density) { 48.dp.roundToPx() }
    val obscuredPx = with(density) { obscuredBottom.roundToPx() }
    val currentOnClick by rememberUpdatedState(onMapClick)
    val currentOnMarkerClick by rememberUpdatedState(onMarkerClick)
    val currentOnCameraIdle by rememberUpdatedState(onCameraIdle)
    val currentOnViewportChange by rememberUpdatedState(onViewportChange)
    var fitted by remember { mutableStateOf(false) }
    val tapTolerancePx = with(density) { 24.dp.toPx() }

    val currentObscured by rememberUpdatedState(currentObscuredBottom)
    // Gleiche Punkte wie beim ersten Einpassen, aber mit dem gerade sichtbaren Bereich der Karte
    val recenter: () -> Unit = {
        val m = map
        if (m != null && style != null && mapView.width > 0) {
            val obscured = with(density) { (currentObscured?.invoke() ?: obscuredBottom).roundToPx() }.coerceIn(0, mapView.height / 2 + mapView.height / 4)
            val padding = labelPadding(markers.labelNames(), paddingPx, density.density * density.fontScale, mapView.width, mapView.height - obscured)
            m.fitTo(fitPoints ?: (segments.flatMap { it.points } + markers.map { it.point }), padding, obscured, animate = true, fallback = defaultCenter)
        }
    }
    val currentRecenter by rememberUpdatedState(recenter)

    Box(modifier) {
        AndroidView(factory = { mapView }, modifier = Modifier.matchParentSize().consumeAllPointerInput())
        SmallFloatingActionButton(
            onClick = { currentRecenter() },
            modifier = Modifier.align(recenterAlignment).padding(12.dp).testTag("mapRecenter"),
            containerColor = MaterialTheme.colorScheme.card,
            contentColor = MaterialTheme.colorScheme.primary,
        ) {
            Icon(Icons.Default.CenterFocusStrong, contentDescription = "Karte zentrieren")
        }
    }
    LaunchedEffect(recenterKey) {
        if (recenterKey != null) currentRecenter()
    }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { m ->
            m.uiSettings.apply {
                // Ein Finger verschiebt, zwei Finger zoomen, Doppeltippen zoomt eine Stufe hinein
                isScrollGesturesEnabled = true
                isZoomGesturesEnabled = true
                isDoubleTapGesturesEnabled = true
                isQuickZoomGesturesEnabled = false // Doppeltippen + Ziehen mit einem Finger
                isRotateGesturesEnabled = false
                isTiltGesturesEnabled = false
            }
            m.addOnCameraIdleListener {
                m.cameraPosition.target?.let { t -> currentOnCameraIdle?.invoke(GeoPoint(t.latitude, t.longitude)) }
                // Vor dem ersten Einpassen zeigt die Karte kurz die ganze Welt
                if (fitted) currentOnViewportChange?.let(m::reportViewport)
            }
            m.addOnMapClickListener { latLng ->
                val markerClick = currentOnMarkerClick
                val id = if (markerClick != null) m.markerIdAt(latLng, tapTolerancePx) else null
                if (id != null) markerClick?.invoke(id) else currentOnClick()
                true
            }
            m.setStyle(Style.Builder().fromUri(STYLE_URL)) { s ->
                s.addImages(density.density)
                s.addLayers()
                map = m
                style = s
            }
        }
    }

    // Eigener Standort auf jeder Karte, sobald die App ihn abfragen darf (auch wenn das erst später erlaubt wird)
    var locationAllowed by remember { mutableStateOf(context.hasLocationPermission()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) locationAllowed = context.hasLocationPermission()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(style, locationAllowed) {
        val s = style ?: return@LaunchedEffect
        val m = map ?: return@LaunchedEffect
        if (locationAllowed) runCatching { m.showUserLocation(context, s) }
    }

    LaunchedEffect(style, segments, markers, avoidLines) {
        val s = style ?: return@LaunchedEffect
        s.addBadgeImages(segments, density.density)
        s.getSourceAs<GeoJsonSource>(SOURCE_LINES)?.setGeoJson(segments.toFeatureCollection())
        s.getSourceAs<GeoJsonSource>(SOURCE_MARKERS)?.setGeoJson(withContext(Dispatchers.Default) { markers.toFeatureCollection() })
        s.getLayer(LINE_OBSTACLE_LAYER)?.setProperties(PropertyFactory.visibility(if (avoidLines) Property.VISIBLE else Property.NONE))
    }

    LaunchedEffect(style, fitKey ?: (segments to markers), obscuredPx) {
        style ?: return@LaunchedEffect
        val m = map ?: return@LaunchedEffect
        // Erst einpassen, wenn die Karte ihre endgültige Größe hat, sonst stimmt der Zoom nicht
        while (mapView.width == 0 || mapView.height == 0) delay(16)
        if (fitted) {
            // Neuer Inhalt (z. B. andere Verbindung nach Wischen): in den gerade sichtbaren Teil einpassen,
            // also mit der aktuellen Höhe der Liste darüber, und sanft hinübergleiten
            currentRecenter()
            return@LaunchedEffect
        }
        fitted = true
        // Platz für die Namen am Rand lassen, damit sie beim ersten Anzeigen nicht abgeschnitten sind
        val padding = labelPadding(markers.labelNames(), paddingPx, density.density * density.fontScale, mapView.width, mapView.height - obscuredPx)
        m.fitTo(fitPoints ?: (segments.flatMap { it.points } + markers.map { it.point }), padding, obscuredPx, fallback = defaultCenter)
        currentOnViewportChange?.let(m::reportViewport)
    }
}

private fun MapLibreMap.reportViewport(report: (GeoBounds, Double) -> Unit) {
    val b = projection.visibleRegion.latLngBounds
    report(GeoBounds(b.latitudeSouth, b.longitudeWest, b.latitudeNorth, b.longitudeEast), cameraPosition.zoom)
}

private fun Context.hasLocationPermission(): Boolean =
    checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** Standortpunkt von MapLibre (mit Richtung und Genauigkeitskreis); die Karte folgt ihm nicht. */
@SuppressLint("MissingPermission")
private fun MapLibreMap.showUserLocation(context: Context, style: Style) {
    val component = locationComponent
    if (!component.isLocationComponentActivated) {
        component.activateLocationComponent(
            LocationComponentActivationOptions.builder(context, style).useDefaultLocationEngine(true).build(),
        )
    }
    component.isLocationComponentEnabled = true
    component.cameraMode = CameraMode.NONE
    component.renderMode = RenderMode.COMPASS
}

/** Namen, die immer neben ihrem Punkt stehen (für den Rand beim Einpassen), so wie die Karte sie zeigt. */
private fun List<MapMarker>.labelNames(): List<String> =
    filter { it.kind != MapMarker.Kind.ORIGIN && !it.subtle && !it.lateLabel && it.name != null }.mapNotNull { it.name?.let(::mapStopName) }

/**
 * Kennung des angetippten Halts: zuerst ein Name genau unter dem Finger,
 * sonst der nächste Punkt innerhalb von [tolerancePx].
 */
private fun MapLibreMap.markerIdAt(latLng: LatLng, tolerancePx: Float): String? {
    val p = projection.toScreenLocation(latLng)
    val labelBox = android.graphics.RectF(p.x - 4f, p.y - 4f, p.x + 4f, p.y + 4f)
    queryRenderedFeatures(labelBox, *LABEL_LAYERS)
        .firstOrNull { it.hasNonNullValueForProperty("id") }
        ?.let { return it.getStringProperty("id") }
    val box = android.graphics.RectF(p.x - tolerancePx, p.y - tolerancePx, p.x + tolerancePx, p.y + tolerancePx)
    return queryRenderedFeatures(box, MARKER_LAYER, SUBTLE_MARKER_LAYER)
        .filter { it.hasNonNullValueForProperty("id") }
        .minByOrNull { f ->
            val pt = f.geometry() as? Point ?: return@minByOrNull Float.MAX_VALUE
            val s = projection.toScreenLocation(LatLng(pt.latitude(), pt.longitude()))
            (s.x - p.x) * (s.x - p.x) + (s.y - p.y) * (s.y - p.y)
        }
        ?.getStringProperty("id")
}

@SuppressLint("ClickableViewAccessibility")
private fun createMapView(context: Context): MapView {
    MapLibre.getInstance(context)
    // TextureView statt SurfaceView: Die Karte blendet bei Seitenwechseln mit aus, statt kurz stehen zu bleiben
    val options = MapLibreMapOptions.createFromAttributes(context).textureMode(true)
    return MapView(context, options).also { view ->
        view.onCreate(null)
        // Umgebende scrollbare Elemente sollen Gesten auf der Karte nicht abfangen
        view.setOnTouchListener { v, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) v.parent?.requestDisallowInterceptTouchEvent(true)
            false
        }
    }
}

@Composable
private fun MapViewLifecycle(mapView: MapView) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onStop()
            mapView.onDestroy()
        }
    }
}

/**
 * Verbraucht alle Berührungen auf der Karte, nachdem die Karte sie bekommen hat.
 * So scrollt eine umgebende Liste nicht mit, wenn man die Karte mit einem Finger verschiebt.
 * Der Modifier liegt außen um die AndroidView: In der Main-Phase erhält die Karte das Ereignis zuerst.
 */
private fun Modifier.consumeAllPointerInput() = pointerInput(Unit) {
    awaitEachGesture {
        do {
            val event = awaitPointerEvent(PointerEventPass.Main)
            event.changes.forEach { it.consume() }
        } while (event.changes.any { it.pressed })
    }
}

private fun Style.addLayers() {
    addSource(GeoJsonSource(SOURCE_LINES))
    addSource(GeoJsonSource(SOURCE_MARKERS))
    // Fußwege unten, gestrichelt
    addLayer(
        LineLayer("cn-walk", SOURCE_LINES).withFilter(Expression.eq(Expression.get("dashed"), true)).withProperties(
            PropertyFactory.lineColor(Expression.get("color")),
            PropertyFactory.lineWidth(3.5f),
            PropertyFactory.lineDasharray(arrayOf(1f, 1.5f)),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
        ),
    )
    // Weißer Rand unter den Fahrten, damit helle Linienfarben auf der Karte sichtbar bleiben
    addLayer(
        LineLayer("cn-transit-casing", SOURCE_LINES).withFilter(Expression.eq(Expression.get("dashed"), false)).withProperties(
            PropertyFactory.lineColor("#FFFFFF"),
            PropertyFactory.lineWidth(Expression.switchCase(Expression.get("muted"), Expression.literal(5.5f), Expression.literal(8f))),
            PropertyFactory.lineOpacity(
                Expression.switchCase(
                    Expression.get("faint"), Expression.literal(0f),
                    Expression.get("muted"), Expression.literal(0.6f),
                    Expression.literal(1f),
                ),
            ),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )
    addLayer(
        LineLayer("cn-transit", SOURCE_LINES).withFilter(Expression.eq(Expression.get("dashed"), false)).withProperties(
            PropertyFactory.lineColor(Expression.get("color")),
            PropertyFactory.lineWidth(
                Expression.switchCase(
                    Expression.get("faint"), Expression.literal(3f),
                    Expression.get("muted"), Expression.literal(3.5f),
                    Expression.literal(5f),
                ),
            ),
            PropertyFactory.lineOpacity(
                Expression.switchCase(
                    Expression.get("faint"), Expression.literal(0.35f),
                    Expression.get("muted"), Expression.literal(0.7f),
                    Expression.literal(1f),
                ),
            ),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )
    val isStop = Expression.eq(Expression.get("kind"), MapMarker.Kind.STOP.name)
    val subtle = Expression.eq(Expression.get("subtle"), true)
    val notSubtle = Expression.eq(Expression.get("subtle"), false)
    // Zwischenhalte: klein und dezent, erst beim Hineinzoomen
    addLayer(
        CircleLayer(SUBTLE_MARKER_LAYER, SOURCE_MARKERS).withFilter(Expression.all(isStop, subtle)).withProperties(
            PropertyFactory.circleColor("#FFFFFF"),
            PropertyFactory.circleRadius(2.5f),
            PropertyFactory.circleStrokeColor(Expression.get("color")),
            PropertyFactory.circleStrokeWidth(1.5f),
            PropertyFactory.circleStrokeOpacity(0.75f),
        ).apply { minZoom = SUBTLE_MIN_ZOOM },
    )
    // Ein- und Ausstiege bzw. Anfang und Ende einer Linie
    addLayer(
        CircleLayer(MARKER_LAYER, SOURCE_MARKERS).withFilter(Expression.all(isStop, notSubtle)).withProperties(
            PropertyFactory.circleColor("#FFFFFF"),
            PropertyFactory.circleRadius(
                Expression.switchCase(
                    Expression.get("emphasized"), Expression.literal(7f),
                    Expression.get("compact"), Expression.literal(2.5f),
                    Expression.literal(4.5f),
                ),
            ),
            PropertyFactory.circleStrokeColor(Expression.get("color")),
            PropertyFactory.circleStrokeWidth(
                Expression.switchCase(
                    Expression.get("emphasized"), Expression.literal(3.5f),
                    Expression.get("compact"), Expression.literal(1.5f),
                    Expression.literal(2.5f),
                ),
            ),
        ),
    )
    // Startpunkt (z. B. aktueller Standort): blauer Punkt mit weißem Rand
    addLayer(
        CircleLayer("cn-origin", SOURCE_MARKERS).withFilter(Expression.eq(Expression.get("kind"), MapMarker.Kind.ORIGIN.name)).withProperties(
            PropertyFactory.circleColor(ORIGIN_COLOR),
            PropertyFactory.circleRadius(7f),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
            PropertyFactory.circleStrokeWidth(3f),
        ),
    )
    // Namen nur als Text mit weißem Rand (Halo); sie weichen aus, statt Linien, Punkte oder andere Namen zu verdecken
    val lateLabel = Expression.eq(Expression.get("lateLabel"), true)
    val notLateLabel = Expression.eq(Expression.get("lateLabel"), false)
    addLayer(
        labelLayer("cn-label-late", Expression.all(isStop, subtle, lateLabel, Expression.has("name")), bold = false)
            .apply { minZoom = LATE_LABEL_MIN_ZOOM },
    )
    val eitherLate = Expression.any(Expression.all(subtle, notLateLabel), Expression.all(notSubtle, lateLabel))
    addLayer(
        labelLayer("cn-label-subtle", Expression.all(isStop, eitherLate, Expression.has("name")), bold = false)
            .apply { minZoom = SUBTLE_LABEL_MIN_ZOOM },
    )
    addLayer(labelLayer("cn-label", Expression.all(isStop, notSubtle, notLateLabel, Expression.has("name")), bold = true))
    // Name des Ziels: über den anderen Namen, damit er zuerst Platz bekommt; neben oder unter dem Pin, nie darüber
    addLayer(
        labelLayer(
            "cn-label-destination",
            Expression.all(Expression.eq(Expression.get("kind"), MapMarker.Kind.DESTINATION.name), Expression.has("name")),
            bold = true,
            anchors = arrayOf(
                Property.TEXT_ANCHOR_LEFT, Property.TEXT_ANCHOR_RIGHT, Property.TEXT_ANCHOR_TOP,
                Property.TEXT_ANCHOR_TOP_LEFT, Property.TEXT_ANCHOR_TOP_RIGHT,
            ),
            radialOffset = 1.4f,
        ),
    )
    // Ziel als Pin
    addLayer(
        SymbolLayer("cn-destination", SOURCE_MARKERS).withFilter(Expression.eq(Expression.get("kind"), MapMarker.Kind.DESTINATION.name)).withProperties(
            PropertyFactory.iconImage(IMAGE_PIN),
            PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(false),
        ),
    )
    // Unsichtbare Hindernisse auf Linien und Punkten. MapLibre setzt Beschriftungen von oben nach unten;
    // diese Ebenen liegen ganz oben und belegen daher zuerst den Platz, die Namen müssen ausweichen.
    addLayer(
        SymbolLayer(LINE_OBSTACLE_LAYER, SOURCE_LINES).withProperties(
            PropertyFactory.symbolPlacement(Property.SYMBOL_PLACEMENT_LINE),
            PropertyFactory.symbolSpacing(6f),
            PropertyFactory.iconImage(IMAGE_LINE_OBSTACLE),
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(false),
            PropertyFactory.iconPadding(0f),
        ),
    )
    // Liniennummern in kleinen Boxen auf den Linien. Liegt über den Linien-Hindernissen (sonst fände sie keinen Platz)
    // und unter den Punkt-Hindernissen: steht also nie auf einem Halt; die Namen darunter weichen den Boxen aus.
    addLayer(
        SymbolLayer(LINE_BADGE_LAYER, SOURCE_LINES).withFilter(Expression.has("label")).withProperties(
            PropertyFactory.symbolPlacement(Property.SYMBOL_PLACEMENT_LINE),
            PropertyFactory.symbolSpacing(220f),
            PropertyFactory.symbolAvoidEdges(true),
            // Fertig gezeichnetes Bild je Linie (Box mit Nummer), siehe addBadgeImages
            PropertyFactory.iconImage(Expression.get("badge")),
            PropertyFactory.iconPadding(2f),
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_VIEWPORT),
            PropertyFactory.iconAllowOverlap(false),
            PropertyFactory.iconIgnorePlacement(false),
        ),
    )
    addLayer(
        SymbolLayer("cn-obstacle-stops", SOURCE_MARKERS).withFilter(Expression.any(Expression.neq(Expression.get("kind"), MapMarker.Kind.STOP.name), notSubtle)).withProperties(
            PropertyFactory.iconImage(IMAGE_STOP_OBSTACLE),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(false),
            PropertyFactory.iconPadding(0f),
        ),
    )
    addLayer(
        SymbolLayer("cn-obstacle-subtle", SOURCE_MARKERS).withFilter(Expression.all(isStop, subtle)).withProperties(
            PropertyFactory.iconImage(IMAGE_STOP_OBSTACLE),
            PropertyFactory.iconSize(0.6f),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(false),
            PropertyFactory.iconPadding(0f),
        ).apply { minZoom = SUBTLE_MIN_ZOOM },
    )
}

/** Stationsnamen neben dem Punkt; die Lage (rechts, links, oben, unten …) wählt MapLibre so, dass nichts verdeckt wird. */
private val ALL_ANCHORS = arrayOf(
    Property.TEXT_ANCHOR_LEFT, Property.TEXT_ANCHOR_RIGHT, Property.TEXT_ANCHOR_TOP, Property.TEXT_ANCHOR_BOTTOM,
    Property.TEXT_ANCHOR_TOP_LEFT, Property.TEXT_ANCHOR_TOP_RIGHT, Property.TEXT_ANCHOR_BOTTOM_LEFT, Property.TEXT_ANCHOR_BOTTOM_RIGHT,
)

private fun labelLayer(
    id: String,
    filter: Expression,
    bold: Boolean,
    anchors: Array<String> = ALL_ANCHORS,
    radialOffset: Float = 0.7f,
) = SymbolLayer(id, SOURCE_MARKERS).withFilter(filter).withProperties(
    PropertyFactory.textField(Expression.get("name")),
    PropertyFactory.textFont(arrayOf(if (bold) "Noto Sans Bold" else "Noto Sans Regular")),
    PropertyFactory.textSize(if (bold) LABEL_TEXT_SIZE_SP else LABEL_TEXT_SIZE_SP - 1f),
    PropertyFactory.textColor(if (bold) "#202124" else "#3C4043"),
    PropertyFactory.textHaloColor("#FFFFFF"),
    PropertyFactory.textHaloWidth(1.8f),
    PropertyFactory.textHaloBlur(0.3f),
    PropertyFactory.textMaxWidth(LABEL_MAX_WIDTH_EM),
    PropertyFactory.textVariableAnchor(anchors),
    PropertyFactory.textRadialOffset(radialOffset),
    PropertyFactory.textJustify(Property.TEXT_JUSTIFY_AUTO),
    PropertyFactory.textPadding(0f),
    PropertyFactory.textAllowOverlap(false),
    PropertyFactory.textIgnorePlacement(false),
)

/** Ziel-Pin und unsichtbare Hindernisse für die Beschriftung. */
private fun Style.addImages(density: Float) {
    addImage(IMAGE_PIN, pinBitmap(density))
    // Knapp so breit wie die Linie mit Rand bzw. wie der Punkt: Namen dürfen dicht heran, aber nicht darüber
    addImage(IMAGE_LINE_OBSTACLE, blankBitmap((7 * density).toInt()))
    addImage(IMAGE_STOP_OBSTACLE, blankBitmap((12 * density).toInt()))
}

/** Bildname der Box für eine Linie (Nummer und Farben). */
private fun MapSegment.badgeId(): String = "$IMAGE_BADGE:$label:${color.toCssColor()}:${(labelTextColor ?: 0xFFFFFFFFL).toCssColor()}"

/** Boxen der Liniennummern als fertige Bilder; jede nur einmal. */
private fun Style.addBadgeImages(segments: List<MapSegment>, density: Float) {
    segments.filter { it.label != null && !it.dashed && !it.faint }.distinctBy { it.badgeId() }.forEach { seg ->
        val id = seg.badgeId()
        if (getImage(id) == null) addImage(id, badgeBitmap(seg.label!!, seg.color, seg.labelTextColor ?: 0xFFFFFFFFL, density))
    }
}

/** Kleine Box: abgerundetes Rechteck in der Linienfarbe mit dünnem weißem Rand, Nummer fett in der Mitte. */
private fun badgeBitmap(label: String, color: Long, textColor: Long, density: Float): Bitmap {
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        this.color = textColor.toInt() or 0xFF000000.toInt()
        textSize = 10f * density
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        textAlign = android.graphics.Paint.Align.CENTER
    }
    val border = 1f * density
    val textWidth = paint.measureText(label)
    val height = 15f * density
    val width = maxOf(textWidth + 8f * density, height)
    val bitmap = Bitmap.createBitmap((width + 2 * border).toInt() + 1, (height + 2 * border).toInt() + 1, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val radius = 3.5f * density
    val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    fill.color = android.graphics.Color.WHITE
    canvas.drawRoundRect(android.graphics.RectF(0f, 0f, width + 2 * border, height + 2 * border), radius + border, radius + border, fill)
    fill.color = color.toInt() or 0xFF000000.toInt()
    canvas.drawRoundRect(android.graphics.RectF(border, border, width + border, height + border), radius, radius, fill)
    val baseline = border + height / 2 - (paint.descent() + paint.ascent()) / 2
    canvas.drawText(label, border + width / 2, baseline, paint)
    return bitmap
}

/** Fast durchsichtig: MapLibre braucht ein Bild, damit das Hindernis Platz belegt. */
private fun blankBitmap(sizePx: Int): Bitmap =
    Bitmap.createBitmap(sizePx.coerceAtLeast(1), sizePx.coerceAtLeast(1), Bitmap.Config.ARGB_8888).apply {
        eraseColor(android.graphics.Color.argb(1, 255, 255, 255))
    }

/** Roter Pin mit weißem Punkt und weißem Rand, Spitze unten. */
private fun pinBitmap(density: Float): Bitmap {
    val w = (26 * density).toInt()
    val h = (36 * density).toInt()
    val stroke = 2 * density
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val r = w / 2f - stroke
    val cx = w / 2f
    val cy = r + stroke
    val circle = android.graphics.Path().apply { addCircle(cx, cy, r, android.graphics.Path.Direction.CW) }
    val tip = android.graphics.Path().apply {
        moveTo(cx - r * 0.75f, cy + r * 0.6f)
        lineTo(cx, h - stroke)
        lineTo(cx + r * 0.75f, cy + r * 0.6f)
        close()
    }
    circle.op(tip, android.graphics.Path.Op.UNION)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    paint.style = android.graphics.Paint.Style.FILL
    paint.color = DESTINATION_COLOR
    canvas.drawPath(circle, paint)
    paint.style = android.graphics.Paint.Style.STROKE
    paint.strokeWidth = stroke
    paint.color = android.graphics.Color.WHITE
    canvas.drawPath(circle, paint)
    paint.style = android.graphics.Paint.Style.FILL
    canvas.drawCircle(cx, cy, r * 0.38f, paint)
    return bitmap
}

/**
 * Rand für das erste Einpassen: so viel, dass die Namen am Rand Platz haben (höchstens ein gutes Viertel der Karte,
 * damit der Weg selbst groß genug bleibt).
 */
private fun labelPadding(labels: List<String>, basePx: Int, scaledDensity: Float, widthPx: Int, heightPx: Int): Padding {
    if (labels.isEmpty()) return Padding(basePx, basePx)
    val charPx = LABEL_TEXT_SIZE_SP * 0.6f * scaledDensity
    val longest = labels.maxOf { it.length }
    val labelWidth = minOf(longest * charPx, LABEL_MAX_WIDTH_EM * LABEL_TEXT_SIZE_SP * scaledDensity)
    val lines = if (longest * charPx > labelWidth) 2 else 1
    val labelHeight = lines * LABEL_TEXT_SIZE_SP * 1.3f * scaledDensity
    val horizontal = (labelWidth + 8 * scaledDensity).toInt().coerceIn(basePx, (widthPx * 0.28f).toInt().coerceAtLeast(basePx))
    val vertical = (basePx + labelHeight).toInt().coerceAtMost((heightPx * 0.25f).toInt().coerceAtLeast(basePx))
    return Padding(horizontal, vertical)
}

private data class Padding(val horizontal: Int, val vertical: Int)

private fun Long.toCssColor() = "#%06X".format(this and 0xFFFFFF)

private fun List<MapSegment>.toFeatureCollection(): FeatureCollection = FeatureCollection.fromFeatures(
    filter { it.points.size >= 2 }.map { seg ->
        Feature.fromGeometry(LineString.fromLngLats(seg.points.map { Point.fromLngLat(it.lon, it.lat) })).apply {
            addStringProperty("color", seg.color.toCssColor())
            addBooleanProperty("dashed", seg.dashed)
            addBooleanProperty("faint", seg.faint)
            addBooleanProperty("muted", seg.muted)
            if (seg.label != null && !seg.dashed && !seg.faint) {
                addStringProperty("label", seg.label)
                addStringProperty("badge", seg.badgeId())
            }
        }
    },
)

@JvmName("markersToFeatureCollection")
private fun List<MapMarker>.toFeatureCollection(): FeatureCollection = FeatureCollection.fromFeatures(
    withoutDuplicateNames().map { marker ->
        Feature.fromGeometry(Point.fromLngLat(marker.point.lon, marker.point.lat)).apply {
            marker.id?.let { addStringProperty("id", it) }
            addBooleanProperty("lateLabel", marker.lateLabel && !marker.emphasized)
            addStringProperty("color", marker.color.toCssColor())
            addBooleanProperty("emphasized", marker.emphasized)
            addBooleanProperty("subtle", marker.subtle && !marker.emphasized)
            addStringProperty("kind", marker.kind.name)
            addBooleanProperty("compact", marker.compact)
            // Auf der Karte kürzer: ohne „Köln“ und ohne Stadtteil, wo der Rest für sich steht
            marker.name?.let { addStringProperty("name", mapStopName(it)) }
        }
    }.sortedBy { if (it.getBooleanProperty("emphasized")) 2 else if (it.getBooleanProperty("subtle")) 0 else 1 },
)

/**
 * An einem Umstieg liegen Ankunft und Abfahrt meist mit gleichem Namen fast übereinander. Zwei gleiche Namen
 * würden sich gegenseitig verdrängen; beschriftet wird daher nur der erste (der Punkt bleibt).
 * Das Ziel hat Vorrang, dann normale Halte vor dezenten, damit ein Umstieg den Namen bekommt.
 */
internal fun List<MapMarker>.withoutDuplicateNames(): List<MapMarker> {
    val labeled = HashMap<String, MutableList<MapMarker>>()
    val keep = BooleanArray(size)
    // Ziel zuerst, dann normale Halte, dann dezente
    indices.sortedBy { i -> if (this[i].kind == MapMarker.Kind.DESTINATION) 0 else if (!this[i].subtle) 1 else 2 }.forEach { i ->
        val marker = this[i]
        val name = marker.name ?: return@forEach
        val sameName = labeled.getOrPut(name) { mutableListOf() }
        if (sameName.none { it.point.distanceTo(marker.point) < DUPLICATE_NAME_METERS }) {
            sameName += marker
            keep[i] = true
        }
    }
    return mapIndexed { i, m -> if (m.name != null && !keep[i]) m.copy(name = null) else m }
}

private const val DUPLICATE_NAME_METERS = 300.0

private fun MapLibreMap.fitTo(
    points: List<GeoPoint>,
    padding: Padding,
    obscuredBottomPx: Int,
    animate: Boolean = false,
    fallback: GeoPoint? = null,
) {
    fun move(update: org.maplibre.android.camera.CameraUpdate) = if (animate) animateCamera(update, 400) else moveCamera(update)
    val center = fallback ?: GeoPoint.COLOGNE_CENTER
    when {
        points.isEmpty() -> move(CameraUpdateFactory.newLatLngZoom(LatLng(center.lat, center.lon), 11.0))
        points.distinct().size == 1 -> {
            val cam = org.maplibre.android.camera.CameraPosition.Builder()
                .target(LatLng(points[0].lat, points[0].lon)).zoom(15.0)
                .padding(0.0, 0.0, 0.0, obscuredBottomPx.toDouble()).build()
            move(CameraUpdateFactory.newCameraPosition(cam))
        }
        else -> {
            val bounds = LatLngBounds.Builder().includes(points.map { LatLng(it.lat, it.lon) }).build()
            // Alle Punkte in den sichtbaren Bereich über dem verdeckten Teil einpassen
            move(
                CameraUpdateFactory.newLatLngBounds(
                    bounds, padding.horizontal, padding.vertical, padding.horizontal, padding.vertical + obscuredBottomPx,
                ),
            )
        }
    }
}
