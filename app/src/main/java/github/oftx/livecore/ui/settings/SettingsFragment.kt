package github.oftx.livecore.ui.settings

import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import github.oftx.livecore.R
import github.oftx.livecore.data.preferences.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SettingsFragment : PreferenceFragmentCompat() {

    private lateinit var settingsRepository: SettingsRepository

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.settings_preferences, rootKey)
        settingsRepository = SettingsRepository(requireContext())

        bindRtmpUrlPreference()
        bindStreamKeyPreference()
        bindVideoResolutionPreference()
        bindVideoBitratePreference()
        bindAudioBitratePreference()
    }

    override fun onDisplayPreferenceDialog(preference: Preference) {
        if (preference is PasswordEditTextPreference) {
            val dialogFragment = PasswordEditTextPreferenceDialogFragment.newInstance(preference.key)
            // 【修复】移除已废弃的 setTargetFragment 调用
            dialogFragment.show(parentFragmentManager, "androidx.preference.PreferenceFragment.DIALOG")
        } else {
            super.onDisplayPreferenceDialog(preference)
        }
    }

    private fun bindRtmpUrlPreference() {
        val rtmpUrlPreference = findPreference<EditTextPreference>("rtmp_url") ?: return
        lifecycleScope.launch {
            rtmpUrlPreference.text = settingsRepository.rtmpUrlFlow.first()
        }
        rtmpUrlPreference.setOnPreferenceChangeListener { _, newValue ->
            lifecycleScope.launch {
                settingsRepository.updateRtmpUrl(newValue as String)
            }
            true
        }
        rtmpUrlPreference.summaryProvider = Preference.SummaryProvider<EditTextPreference> { preference ->
            val text = preference.text
            if (text.isNullOrEmpty()) getString(R.string.settings_url_summary_default) else text
        }
    }

    private fun bindStreamKeyPreference() {
        val streamKeyPreference = findPreference<EditTextPreference>("stream_key") ?: return
        lifecycleScope.launch {
            streamKeyPreference.text = settingsRepository.streamKeyFlow.first()
        }
        streamKeyPreference.setOnPreferenceChangeListener { _, newValue ->
            lifecycleScope.launch {
                settingsRepository.updateStreamKey(newValue as String)
            }
            true
        }
        streamKeyPreference.summaryProvider = Preference.SummaryProvider<EditTextPreference> { preference ->
            val text = preference.text
            if (text.isNullOrEmpty()) getString(R.string.settings_stream_key_summary) else getString(R.string.settings_key_summary_hidden)
        }
    }

    private fun bindVideoResolutionPreference() {
        findPreference<ListPreference>("video_resolution")?.setOnPreferenceChangeListener { _, newValue ->
            lifecycleScope.launch {
                settingsRepository.updateVideoResolution(newValue as String)
            }
            true
        }
    }

    private fun bindVideoBitratePreference() {
        findPreference<ListPreference>("video_bitrate")?.setOnPreferenceChangeListener { _, newValue ->
            lifecycleScope.launch {
                settingsRepository.updateVideoBitrate(newValue as String)
            }
            true
        }
    }

    private fun bindAudioBitratePreference() {
        findPreference<ListPreference>("audio_bitrate")?.setOnPreferenceChangeListener { _, newValue ->
            lifecycleScope.launch {
                settingsRepository.updateAudioBitrate(newValue as String)
            }
            true
        }
    }
}