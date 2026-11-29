package de.cologne.navigator.core.map

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
    val emphasized: Boolean = false,
)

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

    AndroidView(factory = { mapView }, modifier = modifier.consumeAllPointerInput())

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
            m.addOnMapClickListener {
                currentOnClick()
                false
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
        while (mapView.width == 0 || mapView.height == 0) kotlinx.coroutines.delay(16)
        s.getSourceAs<GeoJsonSource>(SOURCE_LINES)?.setGeoJson(segments.toFeatureCollection())
        s.getSourceAs<GeoJsonSource>(SOURCE_MARKERS)?.setGeoJson(markers.toFeatureCollection())
        m.fitTo(segments.flatMap { it.points } + markers.map { it.point }, paddingPx, obscuredPx)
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
    addLayer(
        CircleLayer("cn-markers", SOURCE_MARKERS).withProperties(
            PropertyFactory.circleColor("#FFFFFF"),
            PropertyFactory.circleRadius(Expression.switchCase(Expression.get("emphasized"), Expression.literal(7f), Expression.literal(4.5f))),
            PropertyFactory.circleStrokeColor(Expression.get("color")),
            PropertyFactory.circleStrokeWidth(Expression.switchCase(Expression.get("emphasized"), Expression.literal(3.5f), Expression.literal(2.5f))),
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
        }
    },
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
