package com.sentinelai.tak.plugin.mission

import org.json.JSONObject
import java.io.IOException
import java.util.UUID

data class DataSyncMission(val guid: UUID, val name: String, val notes: String? = null)

/** Read-only TAK Server Mission API. */
internal class MissionDataSync(private val get: (String) -> String) {
    fun list(): List<DataSyncMission> {
        val data = JSONObject(get(MISSIONS)).getJSONArray("data")
        return (0 until data.length()).mapNotNull { index ->
            val mission = data.getJSONObject(index)
            val name = mission.text("name") ?: return@mapNotNull null
            val guid = mission.text("guid") ?: return@mapNotNull null
            DataSyncMission(UUID.fromString(guid), name)
        }.sortedBy { it.name }
    }

    fun read(guid: UUID, includeNotes: Boolean): DataSyncMission {
        val path = "$MISSIONS/guid/$guid" + if (includeNotes) "?logs=true" else ""
        val data = JSONObject(get(path)).getJSONArray("data")
        val mission = data.optJSONObject(0) ?: throw IOException("TAK mission is unavailable")
        val name = mission.text("name")
        if (name == null || !guid.toString().equals(mission.text("guid"), ignoreCase = true)) {
            throw IOException("TAK mission is unavailable")
        }

        val notes = if (includeNotes) {
            buildList {
                mission.text("description")?.let(::add)
                val logs = mission.optJSONArray("logs")
                if (logs != null) {
                    for (index in 0 until logs.length()) {
                        logs.getJSONObject(index).text("content")?.let(::add)
                    }
                }
            }.joinToString("\n\n").takeIf { it.isNotBlank() }
        } else {
            null
        }
        return DataSyncMission(guid, name, notes)
    }

    private fun JSONObject.text(key: String): String? =
        (opt(key) as? String)?.trim()?.takeIf { it.isNotEmpty() }

    private companion object {
        // The ATAK HTTP client adds the configured HTTPS port and /Marti.
        const val MISSIONS = "/api/missions"
    }
}
