// SPDX-License-Identifier: LicenseRef-AGPL-3.0-only-OpenSSL

package com.metallic.chiaki.common

import android.view.KeyEvent
import androidx.annotation.StringRes
import com.metallic.chiaki.R
import com.metallic.chiaki.lib.ControllerState

/**
 * What a mapped controller key does on the PlayStation side.
 */
sealed class MappedAction
{
	data class Button(val mask: UInt) : MappedAction()
	object L2 : MappedAction()
	object R2 : MappedAction()

	/**
	 * Put a finger on the touchpad at the given position (fractions of the touchpad size)
	 * and click it, for as long as the key is held. Games that only react to one side of the
	 * touchpad (e.g. GTA Vice City) read the finger position when the click happens.
	 */
	data class TouchpadPress(val x: Float, val y: Float) : MappedAction()

	/**
	 * Drag a finger across the touchpad in the given direction when the key is pressed.
	 * dx/dy are -1, 0 or 1.
	 */
	data class TouchpadSwipe(val dx: Int, val dy: Int) : MappedAction()
}

/**
 * Everything that a physical controller key can be mapped to in the controller mapping settings.
 * [key] is persisted in the preferences, so it must never change for existing entries.
 */
enum class MappableInput(
	val key: String,
	@StringRes val title: Int,
	val defaultKeyCode: Int,
	val action: MappedAction)
{
	CROSS("cross", R.string.preferences_button_cross_title, KeyEvent.KEYCODE_BUTTON_A, MappedAction.Button(ControllerState.BUTTON_CROSS)),
	MOON("moon", R.string.preferences_button_moon_title, KeyEvent.KEYCODE_BUTTON_B, MappedAction.Button(ControllerState.BUTTON_MOON)),
	BOX("box", R.string.preferences_button_box_title, KeyEvent.KEYCODE_BUTTON_X, MappedAction.Button(ControllerState.BUTTON_BOX)),
	PYRAMID("pyramid", R.string.preferences_button_pyramid_title, KeyEvent.KEYCODE_BUTTON_Y, MappedAction.Button(ControllerState.BUTTON_PYRAMID)),
	L1("l1", R.string.preferences_button_l1_title, KeyEvent.KEYCODE_BUTTON_L1, MappedAction.Button(ControllerState.BUTTON_L1)),
	R1("r1", R.string.preferences_button_r1_title, KeyEvent.KEYCODE_BUTTON_R1, MappedAction.Button(ControllerState.BUTTON_R1)),
	L2("l2", R.string.preferences_button_l2_title, KeyEvent.KEYCODE_BUTTON_L2, MappedAction.L2),
	R2("r2", R.string.preferences_button_r2_title, KeyEvent.KEYCODE_BUTTON_R2, MappedAction.R2),
	L3("l3", R.string.preferences_button_l3_title, KeyEvent.KEYCODE_BUTTON_THUMBL, MappedAction.Button(ControllerState.BUTTON_L3)),
	R3("r3", R.string.preferences_button_r3_title, KeyEvent.KEYCODE_BUTTON_THUMBR, MappedAction.Button(ControllerState.BUTTON_R3)),
	OPTIONS("options", R.string.preferences_button_options_title, KeyEvent.KEYCODE_BUTTON_START, MappedAction.Button(ControllerState.BUTTON_OPTIONS)),
	SHARE("share", R.string.preferences_button_share_title, KeyEvent.KEYCODE_BUTTON_SELECT, MappedAction.Button(ControllerState.BUTTON_SHARE)),
	PS("ps", R.string.preferences_button_ps_title, KeyEvent.KEYCODE_BUTTON_MODE, MappedAction.Button(ControllerState.BUTTON_PS)),

	TOUCHPAD("touchpad", R.string.preferences_button_touchpad_title, KeyEvent.KEYCODE_BUTTON_C, MappedAction.TouchpadPress(0.5f, 0.5f)),
	TOUCHPAD_LEFT("touchpad_left", R.string.preferences_button_touchpad_left_title, -1, MappedAction.TouchpadPress(0.1f, 0.5f)),
	TOUCHPAD_RIGHT("touchpad_right", R.string.preferences_button_touchpad_right_title, -1, MappedAction.TouchpadPress(0.9f, 0.5f)),
	TOUCHPAD_TOP("touchpad_top", R.string.preferences_button_touchpad_top_title, -1, MappedAction.TouchpadPress(0.5f, 0.1f)),
	TOUCHPAD_BOTTOM("touchpad_bottom", R.string.preferences_button_touchpad_bottom_title, -1, MappedAction.TouchpadPress(0.5f, 0.9f)),
	TOUCHPAD_SWIPE_UP("touchpad_swipe_up", R.string.preferences_button_touchpad_swipe_up_title, -1, MappedAction.TouchpadSwipe(0, -1)),
	TOUCHPAD_SWIPE_DOWN("touchpad_swipe_down", R.string.preferences_button_touchpad_swipe_down_title, -1, MappedAction.TouchpadSwipe(0, 1)),
	TOUCHPAD_SWIPE_LEFT("touchpad_swipe_left", R.string.preferences_button_touchpad_swipe_left_title, -1, MappedAction.TouchpadSwipe(-1, 0)),
	TOUCHPAD_SWIPE_RIGHT("touchpad_swipe_right", R.string.preferences_button_touchpad_swipe_right_title, -1, MappedAction.TouchpadSwipe(1, 0));

	val preferenceKey get() = "button_mapping_$key"

	companion object
	{
		fun fromKey(key: String) = values().firstOrNull { it.key == key }
	}
}
