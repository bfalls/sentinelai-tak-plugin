package com.sentinelai.tak.plugin.context

import com.atakmap.android.maps.MapEvent
import com.atakmap.android.maps.MapEventDispatcher
import com.atakmap.android.maps.MapView
import com.atakmap.android.maps.PointMapItem
import com.atakmap.comms.TAKServerListener
import com.atakmap.comms.http.TakHttpClient
import com.sentinelai.tak.plugin.mission.MissionDataSync
import java.io.IOException

/** Reads the current view and the point the user last selected in ATAK. */
class AtakTakContextProvider(private val mapView: MapView) : TakContextProvider, AutoCloseable {
    private var selectedUid: String? = null
    private val dispatcher = mapView.mapEventDispatcher
    private val selectionListener = MapEventDispatcher.MapEventDispatchListener { event ->
        val item = event.item as? PointMapItem
        selectedUid = item?.uid?.takeUnless { it == mapView.selfMarker?.uid }
    }

    init {
        dispatcher.addMapEventListener(MapEvent.ITEM_CLICK, selectionListener)
        dispatcher.addMapEventListener(MapEvent.MAP_CLICK, selectionListener)
    }

    override fun getMapView(): MapViewContext? {
        val center = mapView.centerPoint?.get()?.takeIf { it.isValid } ?: return null
        val bounds = mapView.bounds
        return MapViewContext(
            centerLatitude = center.latitude,
            centerLongitude = center.longitude,
            northEastLatitude = bounds?.north?.takeIf(Double::isFinite),
            northEastLongitude = bounds?.east?.takeIf(Double::isFinite),
            southWestLatitude = bounds?.south?.takeIf(Double::isFinite),
            southWestLongitude = bounds?.west?.takeIf(Double::isFinite),
        )
    }

    override fun getSelectedMarkers(): List<MarkerContext> {
        val uid = selectedUid ?: return emptyList()
        val marker = mapView.rootGroup.deepFindUID(uid) as? PointMapItem ?: return emptyList()
        val point = marker.point?.takeIf { it.isValid } ?: return emptyList()
        return listOf(
            MarkerContext(
                id = marker.uid,
                title = marker.title,
                description = marker.getMetaString("remarks", null)?.takeIf { it.isNotBlank() },
                latitude = point.latitude,
                longitude = point.longitude,
                metadata = mapOf("cot_type" to marker.type),
            ),
        )
    }

    internal fun dataSyncServers(): List<Pair<String, MissionDataSync>> =
        TAKServerListener.getInstance()?.connectedServers.orEmpty().mapNotNull { server ->
            val url = server.getURL(false)?.takeIf { it.startsWith("https://") }
                ?: return@mapNotNull null
            val connectString = server.connectString
            val label = server.description?.takeIf { it.isNotBlank() } ?: url
            label to MissionDataSync { path ->
                val connected = TAKServerListener.getInstance()?.connectedServers.orEmpty()
                if (connected.none { it.connectString == connectString }) {
                    throw IOException("TAK server is disconnected")
                }
                val client = TakHttpClient.GetHttpClient(url, connectString)
                try {
                    client.get(client.getUrl(path), null, "application/json")
                } finally {
                    client.shutdown()
                }
            }
        }

    override fun close() {
        dispatcher.removeMapEventListener(MapEvent.ITEM_CLICK, selectionListener)
        dispatcher.removeMapEventListener(MapEvent.MAP_CLICK, selectionListener)
    }
}
