package com.localsend.tv.ui.settings

import android.os.Bundle
import android.widget.*
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.localsend.tv.databinding.ActivitySettingsBinding
import com.localsend.tv.util.DeviceIdentityManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class SettingsActivity : FragmentActivity() {

    @Inject lateinit var identityManager: DeviceIdentityManager

    private lateinit var binding: ActivitySettingsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupUI()
    }

    private fun setupUI() {
        binding.etAlias.setText(identityManager.alias)
        binding.tvFingerprint.text = identityManager.fingerprint.take(24) + "..."
        binding.tvDeviceIp.text = identityManager.localIp ?: "Unknown"
        binding.tvSavePath.text = identityManager.savePath

        binding.btnSaveAlias.apply {
            isFocusable = true
            setOnClickListener {
                val newAlias = binding.etAlias.text.toString().trim()
                if (newAlias.isNotEmpty()) {
                    lifecycleScope.launch {
                        identityManager.updateAlias(newAlias)
                        Toast.makeText(this@SettingsActivity, "Alias saved: $newAlias", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        binding.btnBack.apply {
            isFocusable = true
            setOnClickListener { finish() }
            requestFocus()
        }
    }
}
