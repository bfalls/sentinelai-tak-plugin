package com.sentinelai.tak.plugin.mission

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.sentinelai.tak.plugin.config.SentinelConfigRepository
import com.sentinelai.tak.plugin.context.StandaloneTakContextProvider
import com.sentinelai.tak.plugin.databinding.FragmentMissionAnalysisBinding

class MissionAnalysisFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        FragmentMissionAnalysisBinding.inflate(inflater, container, false).root

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val context = requireContext()
        MissionAnalysisView(
            FragmentMissionAnalysisBinding.bind(view),
            context,
            context,
            viewLifecycleOwner.lifecycleScope,
            SentinelConfigRepository(context),
            StandaloneTakContextProvider,
            { null },
        )
    }

    companion object {
        fun newInstance() = MissionAnalysisFragment()
    }
}
