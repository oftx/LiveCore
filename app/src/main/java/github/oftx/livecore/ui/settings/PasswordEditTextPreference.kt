package github.oftx.livecore.ui.settings

import android.content.Context
import android.util.AttributeSet
import androidx.preference.EditTextPreference

/**
 * A custom EditTextPreference that exists to trigger our custom dialog fragment.
 */
class PasswordEditTextPreference(context: Context, attrs: AttributeSet?) :
    EditTextPreference(context, attrs)