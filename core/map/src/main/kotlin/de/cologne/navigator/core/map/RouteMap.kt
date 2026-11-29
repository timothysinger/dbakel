package de.cologne.navigator.core.map

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.RectF
import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.layout.Layout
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
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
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
)

/** Punkt auf der Karte, z. B. Haltestelle, Start oder Ziel. */
data class MapMarker(
    val point: GeoPoint,
    /** ARGB der Umrandung */
    val color: Long,
    /** Groß, z. B. Start und Ziel. */
    val emphasized: Boolean = false,
    /** Klein und dezent, z. B. Zwischenhalte ohne Umstieg. */
    val subtle: Boolean = false,
    /** Name, der beim Antippen kurz erscheint. */
    val name: String? = null,
)

/** Kurz eingeblendeter Stationsname an einer Bildschirmposition (Pixel relativ zur Karte). */
private data class MarkerLabel(val name: String, val x: Float, val y: Float)

private const val LABEL_VISIBLE_MS = 2_500L
private const val MARKER_LAYER = "cn-markers"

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
    var label by remember { mutableStateOf<MarkerLabel?>(null) }
    val tapTolerancePx = with(density) { 14.dp.toPx() }

    Box(modifier) {
        AndroidView(factory = { mapView }, modifier = Modifier.matchParentSize().consumeAllPointerInput())
        label?.let { MarkerLabelBubble(it) }
    }
    LaunchedEffect(label) {
        if (label != null) {
            delay(LABEL_VISIBLE_MS)
            label = null
        }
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
            m.addOnMapClickListener { latLng ->
                val tapped = m.markerNameAt(latLng, tapTolerancePx)
                if (tapped != null) {
                    // Station angetippt: Namen zeigen, die Liste bleibt, wo sie ist
                    val p = m.projection.toScreenLocation(tapped.second)
                    label = MarkerLabel(tapped.first, p.x, p.y)
                } else {
                    label = null
                    currentOnClick()
                }
                true
            }
            // Beim Verschieben passt die Position des Namens nicht mehr
            m.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) label = null
            }
            m.setStyle(Style.Builder().fromUri(STYLE_URL)) { s ->
                s.addLayers()
                map = m
                style = s
            }
        }
    }

    LaunchedEffect(style, segments, markers, obscuredPx) {
        val s = style ?: return@LaunchedEffect
        val m = map ?: return@LaunchedEffect
        // Erst einpassen, wenn die Karte ihre endgültige Größe hat, sonst stimmt der Zoom nicht
        while (mapView.width == 0 || mapView.height == 0) delay(16)
        s.getSourceAs<GeoJsonSource>(SOURCE_LINES)?.setGeoJson(segments.toFeatureCollection())
        s.getSourceAs<GeoJsonSource>(SOURCE_MARKERS)?.setGeoJson(markers.toFeatureCollection())
        m.fitTo(segments.flatMap { it.points } + markers.map { it.point }, paddingPx, obscuredPx)
    }
}

/** Name und Lage der Station unter dem Finger, falls dort eine ist. */
private fun MapLibreMap.markerNameAt(latLng: LatLng, tolerancePx: Float): Pair<String, LatLng>? {
    val p = projection.toScreenLocation(latLng)
    val box = RectF(p.x - tolerancePx, p.y - tolerancePx, p.x + tolerancePx, p.y + tolerancePx)
    val feature = queryRenderedFeatures(box, MARKER_LAYER)
        .filter { it.hasNonNullValueForProperty("name") }
        .minByOrNull { f ->
            val pt = f.geometry() as? Point ?: return@minByOrNull Float.MAX_VALUE
            val s = projection.toScreenLocation(LatLng(pt.latitude(), pt.longitude()))
            (s.x - p.x) * (s.x - p.x) + (s.y - p.y) * (s.y - p.y)
        } ?: return null
    val point = feature.geometry() as? Point ?: return null
    return feature.getStringProperty("name") to LatLng(point.latitude(), point.longitude())
}

/** Kleines Etikett mit dem Stationsnamen über dem Punkt, mit Pfeil nach unten auf die Station. */
@Composable
private fun MarkerLabelBubble(label: MarkerLabel) {
    val density = LocalDensity.current
    val gap = with(density) { 6.dp.roundToPx() }
    val arrowW = with(density) { 12.dp.toPx() }
    val arrowH = with(density) { 6.dp.toPx() }
    val bubbleColor = MaterialTheme.colorScheme.inverseSurface
    Layout(
        content = {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = bubbleColor,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shadowElevation = 4.dp,
            ) {
                Text(
                    label.name,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            Canvas(Modifier.size(12.dp, 6.dp)) {
                val path = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(arrowW, 0f)
                    lineTo(arrowW / 2f, arrowH)
                    close()
                }
                drawPath(path, bubbleColor)
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val bubble = measurables[0].measure(loose)
        val arrow = measurables[1].measure(loose)
        layout(constraints.maxWidth, constraints.maxHeight) {
            val arrowY = (label.y - arrow.height - gap).toInt()
            val arrowX = (label.x - arrow.width / 2f).toInt()
            val x = (label.x - bubble.width / 2f).toInt().coerceIn(0, (constraints.maxWidth - bubble.width).coerceAtLeast(0))
            // Pfeil überlappt den Rand der Blase um 1 px, damit keine Lücke entsteht
            val y = (arrowY - bubble.height + 1).coerceAtLeast(0)
            bubble.place(x, y)
            arrow.place(arrowX, arrowY)
        }
    }
}

@SuppressLint("ClickableViewAccessibility")
private fun createMapView(context: Context): MapView {
    MapLibre.getInstance(context)
    return MapView(context).also { view ->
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
            PropertyFactory.lineWidth(8f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )
    addLayer(
        LineLayer("cn-transit", SOURCE_LINES).withFilter(Expression.eq(Expression.get("dashed"), false)).withProperties(
            PropertyFactory.lineColor(Expression.get("color")),
            PropertyFactory.lineWidth(5f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )
    // Drei Stufen: groß (Start/Ziel), normal (Umstiege), dezent (Zwischenhalte)
    addLayer(
        CircleLayer(MARKER_LAYER, SOURCE_MARKERS).withProperties(
            PropertyFactory.circleColor("#FFFFFF"),
            PropertyFactory.circleRadius(
                Expression.switchCase(
                    Expression.get("emphasized"), Expression.literal(7f),
                    Expression.get("subtle"), Expression.literal(2.5f),
                    Expression.literal(4.5f),
                ),
            ),
            PropertyFactory.circleStrokeColor(Expression.get("color")),
            PropertyFactory.circleStrokeWidth(
                Expression.switchCase(
                    Expression.get("emphasized"), Expression.literal(3.5f),
                    Expression.get("subtle"), Expression.literal(1.5f),
                    Expression.literal(2.5f),
                ),
            ),
            PropertyFactory.circleStrokeOpacity(Expression.switchCase(Expression.get("subtle"), Expression.literal(0.75f), Expression.literal(1f))),
        ),
    )
}

private fun Long.toCssColor() = "#%06X".format(this and 0xFFFFFF)

private fun List<MapSegment>.toFeatureCollection(): FeatureCollection = FeatureCollection.fromFeatures(
    filter { it.points.size >= 2 }.map { seg ->
        Feature.fromGeometry(LineString.fromLngLats(seg.points.map { Point.fromLngLat(it.lon, it.lat) })).apply {
            addStringProperty("color", seg.color.toCssColor())
            addBooleanProperty("dashed", seg.dashed)
        }
    },
)

@JvmName("markersToFeatureCollection")
private fun List<MapMarker>.toFeatureCollection(): FeatureCollection = FeatureCollection.fromFeatures(
    map { marker ->
        Feature.fromGeometry(Point.fromLngLat(marker.point.lon, marker.point.lat)).apply {
            addStringProperty("color", marker.color.toCssColor())
            addBooleanProperty("emphasized", marker.emphasized)
            addBooleanProperty("subtle", marker.subtle && !marker.emphasized)
            marker.name?.let { addStringProperty("name", it) }
        }
    }.sortedBy { if (it.getBooleanProperty("emphasized")) 2 else if (it.getBooleanProperty("subtle")) 0 else 1 },
)

private fun MapLibreMap.fitTo(points: List<GeoPoint>, paddingPx: Int, obscuredBottomPx: Int) {
    when {
        points.isEmpty() -> moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(GeoPoint.COLOGNE_CENTER.lat, GeoPoint.COLOGNE_CENTER.lon), 11.0))
        points.distinct().size == 1 -> {
            val cam = org.maplibre.android.camera.CameraPosition.Builder()
                .target(LatLng(points[0].lat, points[0].lon)).zoom(15.0)
                .padding(0.0, 0.0, 0.0, obscuredBottomPx.toDouble()).build()
            moveCamera(CameraUpdateFactory.newCameraPosition(cam))
        }
        else -> {
            val bounds = LatLngBounds.Builder().includes(points.map { LatLng(it.lat, it.lon) }).build()
            // Alle Punkte in den sichtbaren Bereich über dem verdeckten Teil einpassen
            moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, paddingPx, paddingPx, paddingPx, paddingPx + obscuredBottomPx))
        }
    }
}
