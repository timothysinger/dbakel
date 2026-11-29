package de.cologne.navigator.core.map

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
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
    /**
     * Name der Station. Bei normalen Haltestellen steht er immer daneben, bei dezenten erst bei starkem Zoom;
     * Antippen zeigt ihn zusätzlich kurz als Etikett.
     */
    val name: String? = null,
    val kind: Kind = Kind.STOP,
) {
    enum class Kind {
        STOP,
        /** Startpunkt der Verbindung, z. B. der aktuelle Standort. */
        ORIGIN,
        /** Ziel der Verbindung, als Pin. */
        DESTINATION,
    }
}

/** Kurz eingeblendeter Stationsname an einer Bildschirmposition (Pixel relativ zur Karte). */
private data class MarkerLabel(val name: String, val x: Float, val y: Float)

private const val LABEL_VISIBLE_MS = 2_500L
private const val MARKER_LAYER = "cn-markers"
private const val SUBTLE_MARKER_LAYER = "cn-markers-subtle"
private const val LINE_OBSTACLE_LAYER = "cn-obstacle-lines"

/** Ab dieser Zoomstufe erscheinen die Zwischenhalte, ab der zweiten auch ihre Namen. */
private const val SUBTLE_MIN_ZOOM = 11.5f
private const val SUBTLE_LABEL_MIN_ZOOM = 13f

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
                s.addImages(density.density)
                s.addLayers()
                map = m
                style = s
            }
        }
    }

    LaunchedEffect(style, segments, markers, avoidLines) {
        val s = style ?: return@LaunchedEffect
        s.getSourceAs<GeoJsonSource>(SOURCE_LINES)?.setGeoJson(segments.toFeatureCollection())
        s.getSourceAs<GeoJsonSource>(SOURCE_MARKERS)?.setGeoJson(markers.toFeatureCollection())
        s.getLayer(LINE_OBSTACLE_LAYER)?.setProperties(PropertyFactory.visibility(if (avoidLines) Property.VISIBLE else Property.NONE))
    }

    LaunchedEffect(style, fitKey ?: (segments to markers), obscuredPx) {
        style ?: return@LaunchedEffect
        val m = map ?: return@LaunchedEffect
        // Erst einpassen, wenn die Karte ihre endgültige Größe hat, sonst stimmt der Zoom nicht
        while (mapView.width == 0 || mapView.height == 0) delay(16)
        // Platz für die Namen am Rand lassen, damit sie beim ersten Anzeigen nicht abgeschnitten sind
        val labels = markers.filter { it.kind != MapMarker.Kind.ORIGIN && !it.subtle && it.name != null }.mapNotNull { it.name }
        val padding = labelPadding(labels, paddingPx, density.density * density.fontScale, mapView.width, mapView.height - obscuredPx)
        m.fitTo(segments.flatMap { it.points } + markers.map { it.point }, padding, obscuredPx)
    }
}

/** Name und Lage der Station unter dem Finger, falls dort eine ist. */
private fun MapLibreMap.markerNameAt(latLng: LatLng, tolerancePx: Float): Pair<String, LatLng>? {
    val p = projection.toScreenLocation(latLng)
    val box = RectF(p.x - tolerancePx, p.y - tolerancePx, p.x + tolerancePx, p.y + tolerancePx)
    val feature = queryRenderedFeatures(box, MARKER_LAYER, SUBTLE_MARKER_LAYER)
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
            PropertyFactory.circleRadius(Expression.switchCase(Expression.get("emphasized"), Expression.literal(7f), Expression.literal(4.5f))),
            PropertyFactory.circleStrokeColor(Expression.get("color")),
            PropertyFactory.circleStrokeWidth(Expression.switchCase(Expression.get("emphasized"), Expression.literal(3.5f), Expression.literal(2.5f))),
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
    addLayer(labelLayer("cn-label-subtle", Expression.all(isStop, subtle, Expression.has("name")), bold = false).apply { minZoom = SUBTLE_LABEL_MIN_ZOOM })
    addLayer(labelLayer("cn-label", Expression.all(isStop, notSubtle, Expression.has("name")), bold = true))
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
        }
    },
)

@JvmName("markersToFeatureCollection")
private fun List<MapMarker>.toFeatureCollection(): FeatureCollection = FeatureCollection.fromFeatures(
    withoutDuplicateNames().map { marker ->
        Feature.fromGeometry(Point.fromLngLat(marker.point.lon, marker.point.lat)).apply {
            addStringProperty("color", marker.color.toCssColor())
            addBooleanProperty("emphasized", marker.emphasized)
            addBooleanProperty("subtle", marker.subtle && !marker.emphasized)
            addStringProperty("kind", marker.kind.name)
            marker.name?.let { addStringProperty("name", it) }
        }
    }.sortedBy { if (it.getBooleanProperty("emphasized")) 2 else if (it.getBooleanProperty("subtle")) 0 else 1 },
)

/**
 * An einem Umstieg liegen Ankunft und Abfahrt meist mit gleichem Namen fast übereinander. Zwei gleiche Namen
 * würden sich gegenseitig verdrängen; beschriftet wird daher nur der erste (der Punkt bleibt).
 * Das Ziel hat Vorrang, dann normale Halte vor dezenten, damit ein Umstieg den Namen bekommt.
 */
internal fun List<MapMarker>.withoutDuplicateNames(): List<MapMarker> {
    val labeled = mutableListOf<MapMarker>()
    val keep = BooleanArray(size)
    // Ziel zuerst, dann normale Halte, dann dezente
    indices.sortedBy { i -> if (this[i].kind == MapMarker.Kind.DESTINATION) 0 else if (!this[i].subtle) 1 else 2 }.forEach { i ->
        val marker = this[i]
        val name = marker.name ?: return@forEach
        if (labeled.none { it.name == name && it.point.distanceTo(marker.point) < DUPLICATE_NAME_METERS }) {
            labeled += marker
            keep[i] = true
        }
    }
    return mapIndexed { i, m -> if (m.name != null && !keep[i]) m.copy(name = null) else m }
}

private const val DUPLICATE_NAME_METERS = 300.0

private fun MapLibreMap.fitTo(points: List<GeoPoint>, padding: Padding, obscuredBottomPx: Int) {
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
            moveCamera(
                CameraUpdateFactory.newLatLngBounds(
                    bounds, padding.horizontal, padding.vertical, padding.horizontal, padding.vertical + obscuredBottomPx,
                ),
            )
        }
    }
}
