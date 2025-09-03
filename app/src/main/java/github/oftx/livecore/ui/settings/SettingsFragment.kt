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
        bindStreamUrlPreference()
    }

    override fun onDisplayPreferenceDialog(preference: Preference) {
        if (preference is PasswordEditTextPreference) {
            val dialogFragment = PasswordEditTextPreferenceDialogFragment.newInstance(preference.key)

            // MODIFIED: Removed the deprecated setTargetFragment call.
            // dialogFragment.setTargetFragment(this, 0)

            dialogFragment.show(parentFragmentManager, "androidx.preference.PreferenceFragment.DIALOG")
        } else {
            super.onDisplayPreferenceDialog(preference)
        }
    }

    private fun bindStreamUrlPreference() {
        val streamUrlPreference = findPreference<EditTextPreference>("stream_url") ?: return

        lifecycleScope.launch {
            streamUrlPreference.text = settingsRepository.streamUrlFlow.first()
        }

        streamUrlPreference.setOnPreferenceChangeListener { _, newValue ->
            lifecycleScope.launch {
                settingsRepository.updateStreamUrl(newValue as String)
            }
            true
        }

        streamUrlPreference.summaryProvider = Preference.SummaryProvider<EditTextPreference> { preference ->
            val text = preference.text
            if (text.isNullOrEmpty()) {
                getString(R.string.settings_stream_url_summary_default)
            } else {
                getString(R.string.settings_stream_url_summary_hidden)
            }
        }
    }
}