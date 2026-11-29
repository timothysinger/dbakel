package de.cologne.navigator.core.map

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Höhe der Karte beim Öffnen. */
val MapInitialHeight = 260.dp

/** So viel Karte bleibt sichtbar, wenn die Liste ganz hochgezogen ist. */
val MapMinVisibleHeight = 120.dp

/**
 * Karte mit einer Liste, die von unten über die Karte gezogen werden kann.
 * - Beim Öffnen ist die Karte ganz zu sehen ([MapInitialHeight]), darunter beginnt die Liste.
 * - Hochziehen schiebt die Liste über die Karte, bis nur noch [MapMinVisibleHeight] Karte übrig ist;
 *   erst dann scrollt die Liste selbst.
 * - Tippen auf die Karte bringt die Liste in den Ausgangszustand zurück.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapWithSheet(
    segments: List<MapSegment>,
    markers: List<MapMarker>,
    modifier: Modifier = Modifier,
    mapHeight: Dp = MapInitialHeight,
    minVisibleMap: Dp = MapMinVisibleHeight,
    listTestTag: String = "sheetList",
    content: LazyListScope.() -> Unit,
) {
    val sheetState = rememberStandardBottomSheetState(initialValue = SheetValue.PartiallyExpanded, skipHiddenState = true)
    val scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = sheetState)
    val scope = rememberCoroutineScope()

    BoxWithConstraints(modifier.fillMaxSize()) {
        val total = maxHeight
        // Ausgangszustand: Liste beginnt unter der Karte
        val peek = (total - mapHeight).coerceAtLeast(120.dp)
        // Ganz hochgezogen: Liste endet [minVisibleMap] unter dem oberen Rand
        val expandedHeight = (total - minVisibleMap).coerceAtLeast(peek)

        BottomSheetScaffold(
            scaffoldState = scaffoldState,
            sheetPeekHeight = peek,
            sheetDragHandle = { BottomSheetDefaults.DragHandle() },
            sheetShadowElevation = 8.dp,
            sheetContent = {
                LazyColumn(
                    Modifier.fillMaxWidth().height(expandedHeight - DRAG_HANDLE_HEIGHT).testTag(listTestTag),
                    content = content,
                )
            },
        ) { _ ->
            // Die Karte liegt hinter der Liste; das Innen-Padding (Höhe der Liste) gilt hier bewusst nicht.
            RouteMap(
                segments = segments,
                markers = markers,
                // Karte so groß wie der Bereich, der höchstens frei wird; der Weg wird über der Liste eingepasst
                modifier = Modifier.fillMaxWidth().height(expandedHeight - peek + mapHeight),
                obscuredBottom = expandedHeight - peek,
                onMapClick = { scope.launch { sheetState.partialExpand() } },
            )
        }
    }
}

/** Platz für den Griff oben in der Liste (Material: 4 dp Strich + 2 × 22 dp Abstand). */
private val DRAG_HANDLE_HEIGHT = 48.dp
