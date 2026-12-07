package com.bfalls.sentinelai

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sentinelai.tak.plugin.analysis.MissionContextBuilder
import com.sentinelai.tak.plugin.analysis.MissionTimeWindow
import com.sentinelai.tak.plugin.context.StandaloneTakContextProvider
import com.sentinelai.tak.plugin.mission.MissionDataSync
import com.sentinelai.tak.plugin.network.SentinelApiClient
import com.sentinelai.tak.plugin.network.dto.MissionAnalysisRequestDto
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.time.OffsetDateTime

@RunWith(AndroidJUnit4::class)
class MissionDataSyncInstrumentedTest {
    @Test
    fun readsMissionGuidAndIncludesDataSyncNotesOnlyWhenSelected() {
        val guid = "662da04c-8f2f-436f-8fef-42496655dbb8"
        val missionsPath = "/api/missions"
        val missionJson = """
            {"guid":"$guid","name":"Park Survey","description":"Check accessibility",
             "logs":[{"content":"North gate open"},{"content":"Sign posted"},{"content":null}]}
        """.trimIndent()
        val client = MissionDataSync { path ->
            when (path) {
                missionsPath -> """{"type":"Mission","data":[{"guid":"$guid","name":"Park Survey"}]}"""
                "$missionsPath/guid/$guid?logs=true", "$missionsPath/guid/$guid" ->
                    """{"type":"Mission","data":[$missionJson]}"""
                else -> error("Unexpected TAK Mission API request: $path")
            }
        }
        val selection = client.list().single()
        assertEquals(guid, selection.guid.toString())
        val time = OffsetDateTime.parse("2026-01-01T00:00:00Z")
        val builder = MissionContextBuilder(StandaloneTakContextProvider, { null })
        val adapter = SentinelApiClient.defaultMoshi().adapter(MissionAnalysisRequestDto::class.java)

        fun payload(includeNotes: Boolean): JSONObject {
            val mission = client.read(selection.guid, includeNotes)
            val request = builder.buildMissionAnalysisRequest(
                question = "Summarize the park survey",
                includeSelectedMarkers = false,
                includeMapExtent = false,
                includeMissionNotes = includeNotes,
                timeWindow = MissionTimeWindow(time, time.plusHours(1)),
                mission = mission,
            )
            return JSONObject(adapter.toJson(request))
        }

        val withNotes = payload(true)
        assertEquals(guid, withNotes.getString("mission_id"))
        assertEquals("Park Survey", withNotes.getJSONObject("mission_metadata").getString("mission_name"))
        assertEquals("Check accessibility\n\nNorth gate open\n\nSign posted", withNotes.getString("notes"))

        val withoutNotes = payload(false)
        assertEquals(guid, withoutNotes.getString("mission_id"))
        assertFalse(withoutNotes.has("notes"))

        val inaccessible = MissionDataSync { """{"type":"Mission","data":[{}]}""" }
        assertThrows(IOException::class.java) { inaccessible.read(selection.guid, true) }
    }
}
