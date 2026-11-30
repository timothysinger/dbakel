package de.cologne.navigator.core.map

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Höhe der Karte beim Öffnen. */
val MapInitialHeight = 260.dp

/** Mindestens so viel Karte bzw. Liste bleibt immer sichtbar. */
val SheetMinVisible = 120.dp

/** Stellungen der Liste über der Karte. */
enum class SheetPosition {
    /** Liste ganz oben, nur [SheetMinVisible] Karte sichtbar. */
    Expanded,

    /** Ausgangsstellung: Karte [MapInitialHeight] hoch. */
    Initial,

    /** Liste ganz unten, nur [SheetMinVisible] Liste sichtbar. */
    Collapsed,
}

/**
 * Karte mit einer Liste, die sich über die Karte schieben lässt.
 * - Beim Öffnen ist die Karte [MapInitialHeight] hoch und zeigt den ganzen Weg.
 * - Hochziehen: Liste über die Karte, bis nur noch [SheetMinVisible] Karte übrig ist; erst dann scrollt die Liste.
 * - Herunterziehen (Liste am Anfang): Karte wird größer, bis nur noch [SheetMinVisible] Liste übrig ist.
 * - Tippen auf die Karte bringt die Liste in die Ausgangsstellung, wenn die Karte gerade kleiner ist.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MapWithSheet(
    segments: List<MapSegment>,
    markers: List<MapMarker>,
    modifier: Modifier = Modifier,
    mapHeight: Dp = MapInitialHeight,
    minVisible: Dp = SheetMinVisible,
    listTestTag: String = "sheetList",
    content: LazyListScope.() -> Unit,
) {
    MapWithSheetLayout(segments, markers, modifier, mapHeight, minVisible) {
        LazyColumn(Modifier.fillMaxWidth().weight(1f).testTag(listTestTag), content = content)
    }
}

/**
 * Wie [MapWithSheet], aber mit beliebigem Inhalt unter dem Griff (z. B. ein Pager mit einer Liste je Seite).
 * Senkrechte Listen im Inhalt arbeiten mit dem Sheet zusammen wie bei [MapWithSheet].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MapWithSheetLayout(
    segments: List<MapSegment>,
    markers: List<MapMarker>,
    modifier: Modifier = Modifier,
    mapHeight: Dp = MapInitialHeight,
    minVisible: Dp = SheetMinVisible,
    sheetContent: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val state = remember {
        AnchoredDraggableState(
            initialValue = SheetPosition.Initial,
            positionalThreshold = { distance -> distance * 0.5f },
            velocityThreshold = { with(density) { 400.dp.toPx() } },
            snapAnimationSpec = spring(),
            decayAnimationSpec = exponentialDecay(),
        )
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val total = maxHeight
        val expandedTop = minVisible
        val initialTop = mapHeight.coerceIn(expandedTop, (total - minVisible).coerceAtLeast(expandedTop))
        val collapsedTop = (total - minVisible).coerceAtLeast(initialTop)
        val px = with(density) { Triple(expandedTop.toPx(), initialTop.toPx(), collapsedTop.toPx()) }

        LaunchedEffect(px) {
            state.updateAnchors(
                DraggableAnchors {
                    SheetPosition.Expanded at px.first
                    SheetPosition.Initial at px.second
                    SheetPosition.Collapsed at px.third
                },
            )
        }
        val nestedScroll = remember(state) { sheetNestedScroll(state) }

        // Karte füllt den Bereich hinter der Liste; der Weg wird in den oberen [initialTop] eingepasst
        var recenterRequests by remember { mutableIntStateOf(0) }
        RouteMap(
            segments = segments,
            markers = markers,
            modifier = Modifier.fillMaxSize(),
            obscuredBottom = total - initialTop,
            // „Karte zentrieren“ passt in den gerade sichtbaren Teil über der Liste ein
            currentObscuredBottom = {
                val offset = state.offset.takeUnless { it.isNaN() } ?: px.second
                with(density) { total - offset.toDp() }
            },
            recenterKey = recenterRequests.takeIf { it > 0 },
            onMapClick = {
                // Ist die Karte kleiner als in der Ausgangsstellung: Liste zurück und Karte neu zentrieren
                val offset = state.offset
                if (!offset.isNaN() && offset < px.second - 1f) {
                    scope.launch {
                        state.animateTo(SheetPosition.Initial)
                        recenterRequests++
                    }
                }
            },
        )

        Surface(
            modifier = Modifier
                .offset { IntOffset(0, (state.offset.takeUnless { it.isNaN() } ?: px.second).roundToInt()) }
                .fillMaxWidth()
                .height(total - expandedTop)
                .nestedScroll(nestedScroll)
                .anchoredDraggable(state, Orientation.Vertical),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            // Gleiche Farbe wie die Listeneinträge (ohne Tönung), damit Griff und Inhalt einheitlich sind
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp,
        ) {
            Column {
                DragHandle(
                    onClick = {
                        scope.launch {
                            state.animateTo(
                                if (state.currentValue == SheetPosition.Initial) SheetPosition.Expanded else SheetPosition.Initial,
                            )
                        }
                    },
                )
                sheetContent()
            }
        }
    }
}

/** Griff: Strich 40 × 5 dp mit mäßigem Abstand. Antippen wechselt zwischen Ausgangsstellung und oben. */
@Composable
private fun DragHandle(onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Liste verschieben" }
            .padding(top = 12.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 40.dp, height = 5.dp)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(2.5.dp)),
        )
    }
}

/**
 * Verteilt Wischgesten zwischen Liste und Sheet:
 * nach oben zuerst das Sheet, dann die Liste; nach unten zuerst die Liste (bis zum Anfang), dann das Sheet.
 */
@OptIn(ExperimentalFoundationApi::class)
private fun sheetNestedScroll(state: AnchoredDraggableState<SheetPosition>) = object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        val delta = available.y
        return if (delta < 0 && source == NestedScrollSource.UserInput) Offset(0f, state.dispatchRawDelta(delta)) else Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.UserInput) Offset(0f, state.dispatchRawDelta(available.y)) else Offset.Zero

    override suspend fun onPreFling(available: Velocity): Velocity {
        val v = available.y
        val offset = state.offset
        return if (v < 0 && !offset.isNaN() && offset > state.anchors.minAnchor()) {
            state.settle(v)
            available
        } else {
            Velocity.Zero
        }
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        state.settle(available.y)
        return available
    }
}
