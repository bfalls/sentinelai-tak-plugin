package com.sentinelai.tak.plugin.context

/**
 * Simplified map view details that can be sourced from CivTAK/ATAK APIs. The
 * extent fields are optional so hosts can fill in as much fidelity as they
 * support.
 */
data class MapViewContext(
    val centerLatitude: Double,
    val centerLongitude: Double,
    val northEastLatitude: Double? = null,
    val northEastLongitude: Double? = null,
    val southWestLatitude: Double? = null,
    val southWestLongitude: Double? = null,
    val description: String? = null,
)

interface TakContextProvider {
    fun getMapView(): MapViewContext?
    fun getSelectedMarkers(): List<MarkerContext>
}

/** The standalone activity has no ATAK map or mission context. */
object StandaloneTakContextProvider : TakContextProvider {
    override fun getMapView(): MapViewContext? = null
    override fun getSelectedMarkers(): List<MarkerContext> = emptyList()
}
