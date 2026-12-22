package de.cologne.navigator.core.data

import de.cologne.navigator.core.model.AppSettings
import de.cologne.navigator.core.model.GeoPoint
import de.cologne.navigator.core.model.ThemeMode
import de.cologne.navigator.core.network.TransitousApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.Clock
import java.io.File

/** Liniendatei einer Region aus der App (Arbeitsverzeichnis der Tests ist das Modul). */
internal fun realRegion(id: String): String = File("../../app/src/main/assets/regions/$id.json").readText()

internal fun realIndex(): String = File("../../app/src/main/assets/regions/index.json").readText()

/** Quelle mit festen Texten: [regions] je Region-ID, Index nur mit diesen Regionen. */
internal class FakeLinesSource(private val regions: Map<String, String>, private val index: String? = null) : LinesSource {
    override fun index(): String = index ?: """{"regions":[${regions.keys.joinToString(",") { """{"id":"$it","name":"$it","land":"NW"}""" }}]}"""
    override fun region(id: String): String = regions[id] ?: error("Region $id fehlt")
}

internal class FakeSettings(initial: AppSettings = AppSettings()) : SettingsRepository {
    val state = MutableStateFlow(initial)
    override val settings = state
    override suspend fun setThemeMode(mode: ThemeMode) = Unit
    override suspend fun setMapLines(lineIds: Set<String>) { state.value = state.value.copy(mapLines = lineIds) }
    override suspend fun setReminderLeadMinutes(minutes: Int) = Unit
    override suspend fun setHome(point: GeoPoint?) = Unit
    override suspend fun setRegion(id: String) { state.value = state.value.copy(region = id, mapLines = null) }
    override suspend fun setPreciseShapes(region: String, enabled: Boolean) {
        val s = state.value
        state.value = s.copy(preciseShapeRegions = if (enabled) s.preciseShapeRegions + region else s.preciseShapeRegions - region)
    }
}

/** Repository für eine einzelne Region `vrs` mit dem Inhalt [regionJson]. */
internal fun lineRepository(
    regionJson: String,
    api: TransitousApi,
    shapes: LineShapeStore = InMemoryLineShapeStore(),
    clock: Clock = Clock.System,
    settings: SettingsRepository = FakeSettings(),
) = DefaultLineRepository(FakeLinesSource(mapOf("vrs" to regionJson)), api, settings, shapes, clock)
