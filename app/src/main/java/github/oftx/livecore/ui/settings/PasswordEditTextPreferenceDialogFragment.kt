package github.oftx.livecore.ui.settings

import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.preference.EditTextPreferenceDialogFragmentCompat
// Removed MaterialAlertDialogBuilder import as it's not needed in the signature
import github.oftx.livecore.R

class PasswordEditTextPreferenceDialogFragment : EditTextPreferenceDialogFragmentCompat() {

    private var isPasswordVisible = false
    private var editText: EditText? = null

    companion object {
        fun newInstance(key: String): PasswordEditTextPreferenceDialogFragment {
            val fragment = PasswordEditTextPreferenceDialogFragment()
            val args = Bundle(1).apply {
                putString(ARG_KEY, key)
            }
            fragment.arguments = args
            return fragment
        }
    }

    override fun onBindDialogView(view: View) {
        super.onBindDialogView(view)
        editText = view.findViewById(android.R.id.edit)
        // Set initial input type
        updateInputType()
    }

    // MODIFIED: Changed the parameter type to AlertDialog.Builder to correctly override the parent method.
    override fun onPrepareDialogBuilder(builder: AlertDialog.Builder) {
        super.onPrepareDialogBuilder(builder)
        // Add the neutral button for toggling visibility.
        // The click listener is set to null initially. We'll override it in onStart
        // to prevent the dialog from closing on every click.
        builder.setNeutralButton(R.string.settings_dialog_show_password, null)
    }

    override fun onStart() {
        super.onStart()
        // Now that the dialog is shown, we can get the button and override its listener.
        val neutralButton = (dialog as? AlertDialog)?.getButton(AlertDialog.BUTTON_NEUTRAL)
        neutralButton?.setOnClickListener {
            isPasswordVisible = !isPasswordVisible
            updateInputType()
            // Update the button's text based on the visibility state
            neutralButton.text = if (isPasswordVisible) {
                getString(R.string.settings_dialog_hide_password)
            } else {
                getString(R.string.settings_dialog_show_password)
            }
        }
    }

    private fun updateInputType() {
        editText?.let {
            val selectionStart = it.selectionStart
            val selectionEnd = it.selectionEnd

            it.inputType = if (isPasswordVisible) {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            } else {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            // Restore cursor position after changing input type
            it.setSelection(selectionStart, selectionEnd)
        }
    }
}