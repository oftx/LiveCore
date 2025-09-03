package github.oftx.livecore.ui.settings

import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import androidx.preference.EditTextPreference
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
        // 【修改】分别绑定两个输入框
        bindRtmpUrlPreference()
        bindStreamKeyPreference()
    }

    override fun onDisplayPreferenceDialog(preference: Preference) {
        if (preference is PasswordEditTextPreference) {
            val dialogFragment = PasswordEditTextPreferenceDialogFragment.newInstance(preference.key)
            dialogFragment.setTargetFragment(this, 0)
            dialogFragment.show(parentFragmentManager, "androidx.preference.PreferenceFragment.DIALOG")
        } else {
            super.onDisplayPreferenceDialog(preference)
        }
    }

    // 【修改】处理服务器地址的逻辑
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
            if (text.isNullOrEmpty()) {
                getString(R.string.settings_url_summary_default)
            } else {
                text
            }
        }
    }

    // 【修改】处理推流密钥的逻辑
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
            if (text.isNullOrEmpty()) {
                getString(R.string.settings_stream_key_summary)
            } else {
                getString(R.string.settings_key_summary_hidden)
            }
        }
    }
}