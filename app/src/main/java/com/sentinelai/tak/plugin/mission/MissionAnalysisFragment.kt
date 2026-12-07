package com.sentinelai.tak.plugin.mission

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.sentinelai.tak.plugin.R
import com.sentinelai.tak.plugin.analysis.MissionContextBuilder
import com.sentinelai.tak.plugin.analysis.MissionTimeWindow
import com.sentinelai.tak.plugin.config.SentinelConfigRepository
import com.sentinelai.tak.plugin.context.DefaultTakContextProvider
import com.sentinelai.tak.plugin.context.MissionContextStore
import com.sentinelai.tak.plugin.context.MarkerContext
import com.sentinelai.tak.plugin.databinding.FragmentMissionAnalysisBinding
import com.sentinelai.tak.plugin.network.SentinelApiClient
import com.sentinelai.tak.plugin.network.SentinelApiErrorKind
import com.sentinelai.tak.plugin.network.SentinelApiException
import com.sentinelai.tak.plugin.network.dto.MissionAnalysisRequestDto
import com.sentinelai.tak.plugin.network.dto.MissionAnalysisResponseDto
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

class MissionAnalysisFragment : Fragment() {

    private var _binding: FragmentMissionAnalysisBinding? = null
    private val binding get() = _binding!!

    private val displayFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm z")

    private var startTime: ZonedDateTime = ZonedDateTime.now(ZoneOffset.UTC).minusHours(1)
    private var endTime: ZonedDateTime = ZonedDateTime.now(ZoneOffset.UTC)

    private val historyAdapter = MissionHistoryAdapter()
    private var historyItems: List<MissionHistoryItem> = emptyList()

    private val configRepository by lazy { SentinelConfigRepository(requireContext()) }
    private val apiClient by lazy { SentinelApiClient(configRepository) }
    private val takContextProvider by lazy { DefaultTakContextProvider() }
    private val missionContextBuilder by lazy { MissionContextBuilder(takContextProvider) }

    private var preselectedMarkers: List<MarkerContext> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentMissionAnalysisBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.historyList.adapter = historyAdapter

        binding.startTimeValue.setOnClickListener { selectDateTime(isStart = true) }
        binding.endTimeValue.setOnClickListener { selectDateTime(isStart = false) }
        binding.analyzeButton.setOnClickListener { submitAnalysis() }

        preselectedMarkers = MissionContextStore.getPreloadedMarkers()
        if (preselectedMarkers.isNotEmpty()) {
            binding.includeMarkersToggle.isChecked = true
            MissionContextStore.clearPreloadedMarkers()
        }

        updateTimeLabels()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun selectDateTime(isStart: Boolean) {
        val current = if (isStart) startTime else endTime
        val context = requireContext()

        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val pickedDate = current.withYear(year).withMonth(month + 1).withDayOfMonth(dayOfMonth)
                TimePickerDialog(
                    context,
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
        historyAdapter.submitList(historyItems) { _binding?.historyList?.scrollToPosition(0) }

        setLoading(true)
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val request = buildMissionAnalysisRequest(question)
                val response = apiClient.analyzeMission(request)
                updateHistoryItem(pendingItem, response = response)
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
        historyAdapter.submitList(updatedList) { _binding?.historyList?.scrollToPosition(0) }
    }

    private fun buildMissionAnalysisRequest(question: String): MissionAnalysisRequestDto {
        val includeNotes = binding.includeMissionNotesToggle.isChecked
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
            selectedMarkers = preselectedMarkers,
            source = "mission_analysis_panel",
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

    companion object {
        fun newInstance(): MissionAnalysisFragment = MissionAnalysisFragment()
    }
}
