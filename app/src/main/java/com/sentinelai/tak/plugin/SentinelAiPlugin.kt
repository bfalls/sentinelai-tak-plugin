package com.sentinelai.tak.plugin

import android.app.AlertDialog
import android.content.Context
import android.graphics.drawable.Drawable
import com.atak.plugins.impl.PluginContextProvider
import com.atak.plugins.impl.PluginLayoutInflater
import com.atakmap.android.maps.MapView
import com.sentinelai.tak.plugin.config.SentinelConfigRepository
import com.sentinelai.tak.plugin.context.AtakTakContextProvider
import com.sentinelai.tak.plugin.databinding.ActivitySentinelSettingsBinding
import com.sentinelai.tak.plugin.databinding.FragmentMissionAnalysisBinding
import com.sentinelai.tak.plugin.location.CivTakLocationProvider
import com.sentinelai.tak.plugin.mission.MissionAnalysisView
import gov.tak.api.commons.graphics.Bitmap
import gov.tak.api.plugin.IPlugin
import gov.tak.api.plugin.IServiceController
import gov.tak.api.ui.IHostUIService
import gov.tak.api.ui.Pane
import gov.tak.api.ui.PaneBuilder
import gov.tak.api.ui.ToolbarItem
import gov.tak.api.ui.ToolbarItemAdapter
import gov.tak.platform.marshal.MarshalManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

class SentinelAiPlugin(services: IServiceController) : IPlugin {
    private val pluginContext = requireNotNull(
        services.getService(PluginContextProvider::class.java),
    ).pluginContext.apply { setTheme(R.style.Theme_SentinelAI) }
    private val hostUi = requireNotNull(services.getService(IHostUIService::class.java))
    private val toolbarItem = ToolbarItem.Builder(
        pluginContext.getString(R.string.app_name),
        MarshalManager.marshal(
            pluginContext.getDrawable(android.R.drawable.ic_menu_info_details),
            Drawable::class.java,
            Bitmap::class.java,
        ),
    ).setIdentifier(pluginContext.packageName)
        .setListener(object : ToolbarItemAdapter() {
            override fun onClick(item: ToolbarItem) = showAnalysis()
        })
        .build()

    private var takContext: AtakTakContextProvider? = null
    private var pane: Pane? = null
    private var paneScope: CoroutineScope? = null
    private var settingsDialog: AlertDialog? = null

    override fun onStart() {
        MapView.getMapView()?.let { takContext = AtakTakContextProvider(it) }
        hostUi.addToolbarItem(toolbarItem)
    }

    override fun onStop() {
        hostUi.removeToolbarItem(toolbarItem)
        settingsDialog?.dismiss()
        pane?.let(hostUi::closePane)
        paneScope?.cancel()
        pane = null
        paneScope = null
        takContext?.close()
        takContext = null
    }

    private fun showAnalysis() {
        if (pane?.let(hostUi::isPaneVisible) == true) return
        val mapView = MapView.getMapView() ?: return
        val currentContext = takContext ?: AtakTakContextProvider(mapView).also { takContext = it }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        paneScope?.cancel()
        paneScope = scope

        val binding = FragmentMissionAnalysisBinding.bind(
            PluginLayoutInflater.inflate(pluginContext, R.layout.fragment_mission_analysis),
        )
        val config = SentinelConfigRepository(mapView.context)
        MissionAnalysisView(
            binding, pluginContext, mapView.context, scope, config,
            currentContext, CivTakLocationProvider(),
            dataSyncServers = currentContext::dataSyncServers,
        ) { showSettings(mapView.context, config, scope) }
        val analysisPane = PaneBuilder(binding.root)
            .setMetaValue(Pane.RELATIVE_LOCATION, Pane.Location.Default)
            .setMetaValue(Pane.PREFERRED_WIDTH_RATIO, 0.5)
            .build()
        pane = analysisPane
        hostUi.showPane(analysisPane, object : IHostUIService.IPaneLifecycleListener {
            override fun onPaneVisible(visible: Boolean) = Unit

            override fun onPaneClose() {
                if (pane === analysisPane) {
                    settingsDialog?.dismiss()
                    scope.cancel()
                    pane = null
                    paneScope = null
                }
            }
        })
    }

    private fun showSettings(hostContext: Context, config: SentinelConfigRepository, scope: CoroutineScope) {
        val binding = ActivitySentinelSettingsBinding.bind(
            PluginLayoutInflater.inflate(pluginContext, R.layout.activity_sentinel_settings),
        )
        val dialog = AlertDialog.Builder(hostContext)
            .setTitle(pluginContext.getString(R.string.sentinel_settings_title))
            .setView(binding.root)
            .create()
        val dialogScope = CoroutineScope(
            SupervisorJob(scope.coroutineContext[Job]) + Dispatchers.Main.immediate,
        )
        SentinelSettingsForm(binding, pluginContext, config, dialogScope, dialog::dismiss)
        dialog.setOnDismissListener {
            dialogScope.cancel()
            settingsDialog = null
        }
        settingsDialog = dialog
        dialog.show()
    }
}
