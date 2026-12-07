package com.sentinelai.tak.plugin.mission

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.core.view.isVisible
import com.sentinelai.tak.plugin.R
import com.sentinelai.tak.plugin.analysis.MissionContextBuilder
import com.sentinelai.tak.plugin.analysis.MissionTimeWindow
import com.sentinelai.tak.plugin.config.SentinelConfigRepository
import com.sentinelai.tak.plugin.context.TakContextProvider
import com.sentinelai.tak.plugin.databinding.FragmentMissionAnalysisBinding
import com.sentinelai.tak.plugin.location.OwnshipLocationProvider
import com.sentinelai.tak.plugin.network.SentinelApiClient
import com.sentinelai.tak.plugin.network.SentinelApiErrorKind
import com.sentinelai.tak.plugin.network.SentinelApiException
import com.sentinelai.tak.plugin.network.dto.MissionAnalysisRequestDto
import com.sentinelai.tak.plugin.network.dto.MissionAnalysisResponseDto
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class MissionAnalysisView(
    private val binding: FragmentMissionAnalysisBinding,
    private val resourceContext: Context,
    private val dialogContext: Context,
    private val scope: CoroutineScope,
    config: SentinelConfigRepository,
    takContext: TakContextProvider,
    location: OwnshipLocationProvider,
    private val dataSyncServers: (() -> List<Pair<String, MissionDataSync>>)? = null,
    openSettings: (() -> Unit)? = null,
) {
    private val displayFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm z")
    private var startTime = ZonedDateTime.now(ZoneOffset.UTC).minusHours(1)
    private var endTime = ZonedDateTime.now(ZoneOffset.UTC)
    private val historyAdapter = MissionHistoryAdapter()
    private var historyItems: List<MissionHistoryItem> = emptyList()
    private val apiClient = SentinelApiClient(config)
    private val missionContextBuilder = MissionContextBuilder(takContext, location)
    private var dataSyncMission: Pair<MissionDataSync, DataSyncMission>? = null

    init {
        binding.historyList.adapter = historyAdapter
        binding.startTimeValue.setOnClickListener { selectDateTime(isStart = true) }
        binding.endTimeValue.setOnClickListener { selectDateTime(isStart = false) }
        binding.analyzeButton.setOnClickListener { submitAnalysis() }
        if (dataSyncServers != null) {
            binding.dataSyncButton.isVisible = true
            binding.dataSyncButton.setOnClickListener { selectMission() }
        }
        if (openSettings != null) {
            binding.hostSettingsButton.isVisible = true
            binding.hostSettingsButton.setOnClickListener { openSettings() }
            val selectedMarker = takContext.getSelectedMarkers().firstOrNull()
            if (selectedMarker != null) {
                binding.includeMarkersToggle.isChecked = true
                binding.selectedMarkerSummary.isVisible = true
                binding.selectedMarkerSummary.text = resourceContext.getString(
                    R.string.mission_analysis_selected_marker,
                    selectedMarker.title ?: selectedMarker.id,
                )
            }
        }
        updateTimeLabels()
    }

    private fun getString(id: Int): String = resourceContext.getString(id)

    private fun selectMission() {
        val servers = dataSyncServers?.invoke().orEmpty()
        when (servers.size) {
            0 -> {
                showDataSyncPicker(emptyList(), R.string.data_sync_no_server)
            }
            1 -> listMissions(servers.single().second)
            else -> {
                val dialog = AlertDialog.Builder(dialogContext)
                    .setTitle(getString(R.string.data_sync_select_server))
                    .setItems(servers.map { it.first }.toTypedArray()) { _, index ->
                        listMissions(servers[index].second)
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                if (dataSyncMission != null) {
                    dialog.setNeutralButton(getString(R.string.data_sync_clear)) { _, _ -> setDataSyncMission(null) }
                }
                showDialog(dialog)
            }
        }
    }

    private fun listMissions(client: MissionDataSync) {
        setLoading(true)
        scope.launch {
            try {
                val missions = withContext(Dispatchers.IO) { client.list() }
                showDataSyncPicker(missions.map { client to it })
            } catch (ex: CancellationException) {
                throw ex
            } catch (_: Exception) {
                showDataSyncPicker(emptyList(), R.string.data_sync_read_error)
            } finally {
                setLoading(false)
            }
        }
    }

    private fun showDataSyncPicker(
        missions: List<Pair<MissionDataSync, DataSyncMission>>,
        emptyMessage: Int = R.string.data_sync_no_missions,
    ) {
        if (missions.isEmpty() && dataSyncMission == null) {
            Toast.makeText(dialogContext, getString(emptyMessage), Toast.LENGTH_LONG).show()
            return
        }
        val dialog = AlertDialog.Builder(dialogContext)
            .setTitle(getString(R.string.data_sync_select_mission))
            .setNegativeButton(android.R.string.cancel, null)
        if (dataSyncMission != null) {
            dialog.setNeutralButton(getString(R.string.data_sync_clear)) { _, _ -> setDataSyncMission(null) }
        }
        if (missions.isNotEmpty()) {
            dialog.setItems(missions.map { it.second.name }.toTypedArray()) { _, index ->
                setDataSyncMission(missions[index])
            }
        } else {
            dialog.setMessage(getString(emptyMessage))
        }
        showDialog(dialog)
    }

    private fun showDialog(builder: AlertDialog.Builder) {
        val dialog = builder.show()
        val listener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = Unit
            override fun onViewDetachedFromWindow(view: View) = dialog.dismiss()
        }
        binding.root.addOnAttachStateChangeListener(listener)
        dialog.setOnDismissListener { binding.root.removeOnAttachStateChangeListener(listener) }
    }

    private fun setDataSyncMission(selection: Pair<MissionDataSync, DataSyncMission>?) {
        dataSyncMission = selection
        binding.dataSyncButton.text = selection?.second?.let {
            resourceContext.getString(R.string.data_sync_selected_mission, it.name)
        } ?: getString(R.string.data_sync_select_mission)
        binding.includeMissionNotesToggle.isChecked = false
        binding.includeMissionNotesToggle.isVisible = selection != null
    }


    private fun selectDateTime(isStart: Boolean) {
        val current = if (isStart) startTime else endTime

        DatePickerDialog(
            dialogContext,
            { _, year, month, dayOfMonth ->
                val pickedDate = current.withYear(year).withMonth(month + 1).withDayOfMonth(dayOfMonth)
                TimePickerDialog(
                    dialogContext,
                    { _, hourOfDay, minute ->
                        val pickedDateTime = pickedDate.withHour(hourOfDay).withMinute(minute)
                        if (isStart) {
                            startTime = pickedDateTime
                        } else {
                            endTime = pickedDateTime
                        }
                        ensureTimeWindowOrder()
                        updateTimeLabels()
                    },
                    current.hour,
                    current.minute,
                    true,
                ).show()
            },
            current.year,
            current.monthValue - 1,
            current.dayOfMonth,
        ).show()
    }

    private fun submitAnalysis() {
        val question = binding.questionInput.text?.toString()?.trim().orEmpty()
        if (question.isBlank()) {
            binding.questionInputLayout.error = getString(R.string.mission_analysis_error_missing_question)
            binding.errorMessage.isVisible = false
            return
        }

        binding.questionInputLayout.error = null
        binding.errorMessage.isVisible = false

        val pendingItem = MissionHistoryItem(
            question = question,
            timestamp = ZonedDateTime.now(ZoneOffset.UTC),
            response = null,
            error = null,
        )
        binding.questionInput.context.getSystemService(InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(binding.questionInput.windowToken, 0)
        binding.historyLabel.isVisible = true
        binding.historyList.isVisible = true
        historyItems = listOf(pendingItem) + historyItems
        historyAdapter.submitList(historyItems) { binding.historyList.scrollToPosition(0) }

        setLoading(true)
        scope.launch {
            try {
                val request = buildMissionAnalysisRequest(question)
                val response = apiClient.analyzeMission(request)
                updateHistoryItem(pendingItem, response = response)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                val errorMessage = readableError(ex)
                binding.errorMessage.text = errorMessage
                binding.errorMessage.isVisible = true
                updateHistoryItem(pendingItem, error = errorMessage)
            } finally {
                setLoading(false)
            }
        }
    }

    private fun updateHistoryItem(
        original: MissionHistoryItem,
        response: MissionAnalysisResponseDto? = null,
        error: String? = null,
    ) {
        val updatedList = historyItems.map { item ->
            if (item === original) {
                item.copy(response = response, error = error)
            } else {
                item
            }
        }
        historyItems = updatedList
        historyAdapter.submitList(updatedList) { binding.historyList.scrollToPosition(0) }
    }

    private suspend fun buildMissionAnalysisRequest(question: String): MissionAnalysisRequestDto {
        val includeNotes = binding.includeMissionNotesToggle.isChecked
        val mission = dataSyncMission?.let { (client, selection) ->
            try {
                withContext(Dispatchers.IO) { client.read(selection.guid, includeNotes) }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                throw IllegalStateException(getString(R.string.data_sync_read_error), ex)
            }
        }
        val includeMapExtent = binding.includeMapExtentToggle.isChecked
        ensureTimeWindowOrder()
        updateTimeLabels()

        val timeWindow = MissionTimeWindow(
            start = startTime.withZoneSameInstant(ZoneOffset.UTC).toOffsetDateTime(),
            end = endTime.withZoneSameInstant(ZoneOffset.UTC).toOffsetDateTime(),
        )

        return missionContextBuilder.buildMissionAnalysisRequest(
            question = question,
            includeSelectedMarkers = binding.includeMarkersToggle.isChecked,
            includeMapExtent = includeMapExtent,
            includeMissionNotes = includeNotes,
            timeWindow = timeWindow,
            source = "mission_analysis_panel",
            mission = mission,
        )
    }

    private fun ensureTimeWindowOrder() {
        if (startTime.isAfter(endTime)) {
            endTime = startTime.plusHours(1)
        }
    }

    private fun setLoading(isLoading: Boolean) {
        binding.loadingIndicator.isVisible = isLoading
        binding.analyzeButton.isEnabled = !isLoading
        binding.dataSyncButton.isEnabled = !isLoading
        binding.includeMissionNotesToggle.isEnabled = !isLoading
    }

    private fun updateTimeLabels() {
        binding.startTimeValue.text = displayFormatter.format(startTime)
        binding.endTimeValue.text = displayFormatter.format(endTime)
    }

    private fun readableError(ex: Exception): String {
        val genericFailure = getString(R.string.mission_analysis_status_failed)
        if (ex !is SentinelApiException) {
            return ex.localizedMessage ?: genericFailure
        }

        return when (ex.kind) {
            SentinelApiErrorKind.CONFIG -> getString(R.string.mission_analysis_error_config)
            SentinelApiErrorKind.NETWORK -> getString(R.string.mission_analysis_error_network)
            SentinelApiErrorKind.TIMEOUT -> getString(R.string.mission_analysis_error_timeout)
            SentinelApiErrorKind.BACKEND, SentinelApiErrorKind.PARSE ->
                getString(R.string.mission_analysis_error_backend)
            SentinelApiErrorKind.UNKNOWN -> ex.message ?: genericFailure
        }
    }

}
