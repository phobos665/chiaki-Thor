// SPDX-License-Identifier: LicenseRef-AGPL-3.0-only-OpenSSL

package com.metallic.chiaki.settings

import android.content.res.Resources
import android.os.Bundle
import android.view.KeyEvent
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.ViewModelProvider
import androidx.preference.*
import com.metallic.chiaki.R
import com.metallic.chiaki.common.MappableInput
import com.metallic.chiaki.common.Preferences
import com.metallic.chiaki.common.ext.viewModelFactory
import com.metallic.chiaki.common.getDatabase

class SettingsControllerMappingFragment : PreferenceFragmentCompat(), TitleFragment
{
	private var currentMappingPreference: Preference? = null
	private var mappingDialog: AlertDialog? = null
	private var conflictDialog: AlertDialog? = null

	override fun getTitle(resources: Resources) = resources.getString(R.string.preferences_controller_mapping_title)

	override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?)
	{
		val context = context ?: return
		val viewModel = ViewModelProvider(this, viewModelFactory { SettingsViewModel(getDatabase(context), Preferences(context)) })
			.get(SettingsViewModel::class.java)

		setPreferencesFromResource(R.xml.preferences_controller_mapping, rootKey)

		// Setup button mapping preferences
		MappableInput.values().forEach { setupButtonMapping(it, viewModel.preferences) }

		// Reset to defaults preference
		preferenceScreen.findPreference<Preference>("reset_mappings")?.setOnPreferenceClickListener {
			resetMappingsToDefault(viewModel.preferences)
			true
		}
	}

	private fun setupButtonMapping(input: MappableInput, preferences: Preferences)
	{
		preferenceScreen.findPreference<Preference>(input.preferenceKey)?.apply {
			// Load current mapping
			summary = getKeyCodeName(preferences.getButtonMapping(input.key))

			setOnPreferenceClickListener { pref ->
				currentMappingPreference = pref
				showMappingDialog(input.key, input.title, preferences)
				true
			}
		}
	}

	private fun isInputAlreadyBound(keyCode: Int, excludeButtonKey: String, preferences: Preferences): String? =
		MappableInput.values()
			.map { it.key }
			.firstOrNull { buttonKey ->
				buttonKey != excludeButtonKey && preferences.getButtonMapping(buttonKey) == keyCode
			}

	private fun getButtonNameForKey(buttonKey: String): String =
		MappableInput.fromKey(buttonKey)?.let { getString(it.title) } ?: buttonKey

	private fun updateButtonPreferenceSummary(buttonKey: String, preferences: Preferences)
	{
		val prefKey = "button_mapping_$buttonKey"
		preferenceScreen.findPreference<Preference>(prefKey)?.apply {
			summary = getKeyCodeName(preferences.getButtonMapping(buttonKey))
		}
	}

	private fun showDuplicateKeyConfirmation(
		newButtonKey: String,
		keyCode: Int,
		existingButtonKey: String,
		preferences: Preferences
	)
	{
		val existingButtonName = getButtonNameForKey(existingButtonKey)
		val newButtonName = getButtonNameForKey(newButtonKey)
		val keyName = getKeyCodeName(keyCode)

		conflictDialog?.dismiss()
		conflictDialog = AlertDialog.Builder(requireContext())
			.setTitle(R.string.preferences_button_mapping_conflict_title)
			.setMessage(getString(R.string.preferences_button_mapping_conflict_message, keyName, existingButtonName, newButtonName))
			.setPositiveButton(R.string.action_confirm) { _, _ ->
				// Clear the old mapping
				preferences.clearButtonMapping(existingButtonKey)
				updateButtonPreferenceSummary(existingButtonKey, preferences)
				
				// Set the new mapping
				preferences.saveButtonMapping(newButtonKey, keyCode)
				currentMappingPreference?.summary = getKeyCodeName(keyCode)
			}
			.setNegativeButton(R.string.action_cancel, null)
			.create()
		conflictDialog?.show()
	}


	private fun showMappingDialog(buttonKey: String, titleRes: Int, preferences: Preferences)
	{
		mappingDialog?.dismiss()
		val builder = AlertDialog.Builder(requireContext())
			.setTitle(getString(R.string.preferences_button_mapping_dialog_title, getString(titleRes)))
			.setMessage(R.string.preferences_button_mapping_dialog_message)
			.setNegativeButton(R.string.action_cancel) { dialog, _ ->
				dialog.dismiss()
				mappingDialog = null
			}
			.setNeutralButton(R.string.preferences_button_mapping_clear) { dialog, _ ->
				// Clear mapping
				preferences.clearButtonMapping(buttonKey)
				currentMappingPreference?.summary = getString(R.string.preferences_button_mapping_none)
				dialog.dismiss()
				mappingDialog = null
			}
			.setOnKeyListener { dialog, keyCode, event ->
				if (event.action == KeyEvent.ACTION_DOWN && keyCode != KeyEvent.KEYCODE_BACK)
				{
					// Check if this key is already mapped to another button
					val alreadyBoundInput = isInputAlreadyBound(keyCode, buttonKey, preferences)
					if (alreadyBoundInput != null)
					{
						// Show confirmation dialog
						showDuplicateKeyConfirmation(buttonKey, keyCode, alreadyBoundInput, preferences)
						dialog.dismiss()
						mappingDialog = null
					}
					else
					{
						preferences.saveButtonMapping(buttonKey, keyCode)
						currentMappingPreference?.summary = getKeyCodeName(keyCode)
						dialog.dismiss()
						mappingDialog = null
					}
					true
				}
				else
				{
					false
				}
			}

		mappingDialog = builder.create()
		mappingDialog?.show()
	}

	private fun getKeyCodeName(keyCode: Int): String
	{
		return when (keyCode)
		{
			KeyEvent.KEYCODE_BUTTON_A -> "A"
			KeyEvent.KEYCODE_BUTTON_B -> "B"
			KeyEvent.KEYCODE_BUTTON_X -> "X"
			KeyEvent.KEYCODE_BUTTON_Y -> "Y"
			KeyEvent.KEYCODE_BUTTON_L1 -> "L1"
			KeyEvent.KEYCODE_BUTTON_R1 -> "R1"
			KeyEvent.KEYCODE_BUTTON_L2 -> "L2"
			KeyEvent.KEYCODE_BUTTON_R2 -> "R2"
			KeyEvent.KEYCODE_BUTTON_THUMBL -> "L3"
			KeyEvent.KEYCODE_BUTTON_THUMBR -> "R3"
			KeyEvent.KEYCODE_BUTTON_SELECT -> "Select"
			KeyEvent.KEYCODE_BUTTON_START -> "Start"
			KeyEvent.KEYCODE_BUTTON_MODE -> "Mode"
			KeyEvent.KEYCODE_BUTTON_C -> "C"
			KeyEvent.KEYCODE_DPAD_UP -> "D-Pad Up"
			KeyEvent.KEYCODE_DPAD_DOWN -> "D-Pad Down"
			KeyEvent.KEYCODE_DPAD_LEFT -> "D-Pad Left"
			KeyEvent.KEYCODE_DPAD_RIGHT -> "D-Pad Right"
			-1 -> getString(R.string.preferences_button_mapping_none)
			else -> KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_").replace('_', ' ')
		}
	}

	private fun resetMappingsToDefault(preferences: Preferences)
	{
		AlertDialog.Builder(requireContext())
			.setTitle(R.string.preferences_reset_mappings_confirm_title)
			.setMessage(R.string.preferences_reset_mappings_confirm_message)
			.setPositiveButton(R.string.action_reset) { _, _ ->
				preferences.resetButtonMappingsToDefault()
				// Refresh all preference summaries
				MappableInput.values().forEach { updateButtonPreferenceSummary(it.key, preferences) }
			}
			.setNegativeButton(R.string.action_cancel, null)
			.show()
	}

	override fun onDestroyView()
	{
		mappingDialog?.dismiss()
		mappingDialog = null
		conflictDialog?.dismiss()
		conflictDialog = null
		super.onDestroyView()
	}
}
