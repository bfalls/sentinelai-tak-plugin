package com.sentinelai.tak.plugin

import android.content.Context
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.sentinelai.tak.plugin.config.SentinelConfig
import com.sentinelai.tak.plugin.config.SentinelConfigRepository
import com.sentinelai.tak.plugin.databinding.ActivitySentinelSettingsBinding
import com.sentinelai.tak.plugin.network.SentinelApiClient
import com.sentinelai.tak.plugin.network.SentinelApiErrorKind
import com.sentinelai.tak.plugin.network.SentinelApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal class SentinelSettingsForm(
    private val binding: ActivitySentinelSettingsBinding,
    private val context: Context,
    private val repository: SentinelConfigRepository,
    private val scope: CoroutineScope,
    private val close: () -> Unit,
) {
    private val apiClient = SentinelApiClient(repository)

    init {
        populateFields(repository.load())
        binding.saveButton.setOnClickListener { saveSettings() }
        binding.cancelButton.setOnClickListener { close() }
        binding.testConnectionButton.setOnClickListener { testConnection() }
    }

    private fun getString(id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun populateFields(config: SentinelConfig) {
        binding.backendUrlInput.setText(config.backendUrl)
        binding.apiKeyInput.setText(config.apiKey)
        binding.timeoutInput.setText(config.requestTimeoutSeconds.toString())
        binding.debugSwitch.isChecked = config.debugLoggingEnabled
    }

    private fun saveSettings() {
        val config = buildConfigFromInputs() ?: return

        repository.save(config)
        Toast.makeText(context, R.string.sentinel_settings_saved, Toast.LENGTH_SHORT).show()
        close()
    }

    private fun buildConfigFromInputs(): SentinelConfig? {
        val backendUrl = binding.backendUrlInput.text?.toString()?.trim().orEmpty()
        val apiKey = binding.apiKeyInput.text?.toString()?.trim().orEmpty()
        val timeoutInput = binding.timeoutInput.text?.toString()?.trim().orEmpty()
        val debugEnabled = binding.debugSwitch.isChecked

        val timeout = timeoutInput.toIntOrNull()
        if (timeout == null || timeout <= 0) {
            Toast.makeText(context, R.string.sentinel_timeout_validation_error, Toast.LENGTH_SHORT).show()
            return null
        }

        return SentinelConfig(
            backendUrl = backendUrl,
            apiKey = apiKey,
            requestTimeoutSeconds = timeout,
            debugLoggingEnabled = debugEnabled,
        )
    }

    private fun testConnection() {
        val config = buildConfigFromInputs()
        if (config == null) {
            binding.testConnectionProgress.isVisible = false
            binding.testConnectionButton.isEnabled = true
            binding.testConnectionStatus.text = getString(
                R.string.sentinel_test_connection_failure,
                getString(R.string.sentinel_timeout_validation_error),
            )
            return
        }

        binding.testConnectionProgress.isVisible = true
        binding.testConnectionButton.isEnabled = false
        binding.testConnectionStatus.text = getString(R.string.sentinel_testing_connection)
        binding.testConnectionStatus.setTextColor(
            ContextCompat.getColor(context, android.R.color.darker_gray),
        )

        scope.launch {
            try {
                apiClient.healthCheck(config)
                binding.testConnectionStatus.text = getString(R.string.sentinel_test_connection_success)
                binding.testConnectionStatus.setTextColor(
                    ContextCompat.getColor(context, android.R.color.holo_green_dark),
                )
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                val message = readableHealthError(ex)
                binding.testConnectionStatus.text = getString(
                    R.string.sentinel_test_connection_failure,
                    message,
                )
                binding.testConnectionStatus.setTextColor(
                    ContextCompat.getColor(context, android.R.color.holo_red_dark),
                )
            } finally {
                binding.testConnectionProgress.isVisible = false
                binding.testConnectionButton.isEnabled = true
            }
        }
    }

    private fun readableHealthError(ex: Exception): String {
        if (ex !is SentinelApiException) {
            return ex.localizedMessage ?: getString(R.string.mission_analysis_status_failed)
        }

        return when (ex.kind) {
            SentinelApiErrorKind.CONFIG -> getString(R.string.mission_analysis_error_config)
            SentinelApiErrorKind.NETWORK -> getString(R.string.mission_analysis_error_network)
            SentinelApiErrorKind.TIMEOUT -> getString(R.string.mission_analysis_error_timeout)
            SentinelApiErrorKind.BACKEND, SentinelApiErrorKind.PARSE ->
                getString(R.string.mission_analysis_error_backend)
            SentinelApiErrorKind.UNKNOWN -> ex.message ?: getString(R.string.mission_analysis_status_failed)
        }
    }
}
