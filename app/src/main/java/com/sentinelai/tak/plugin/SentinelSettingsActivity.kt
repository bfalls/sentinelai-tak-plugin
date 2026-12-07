package com.sentinelai.tak.plugin

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.sentinelai.tak.plugin.config.SentinelConfigRepository
import com.sentinelai.tak.plugin.databinding.ActivitySentinelSettingsBinding

class SentinelSettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivitySentinelSettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = getString(R.string.sentinel_settings_title)
        SentinelSettingsForm(binding, this, SentinelConfigRepository(this), lifecycleScope, ::finish)
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}
