package com.metallic.chiaki.common

import com.metallic.chiaki.lib.ControllerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MappableInputTest
{
	@Test
	fun keysAreUnique()
	{
		val keys = MappableInput.values().map { it.key }
		assertEquals(keys.size, keys.toSet().size)
	}

	@Test
	fun existingKeysAreKept()
	{
		// These are stored in users' preferences and must not be renamed
		listOf("cross", "moon", "box", "pyramid", "l1", "r1", "l2", "r2", "l3", "r3",
			"options", "share", "ps", "touchpad").forEach {
			assertEquals(it, MappableInput.fromKey(it)?.key)
		}
		assertNull(MappableInput.fromKey("does_not_exist"))
	}

	@Test
	fun touchpadSidesPressOppositeEnds()
	{
		val left = MappableInput.TOUCHPAD_LEFT.action as MappedAction.TouchpadPress
		val right = MappableInput.TOUCHPAD_RIGHT.action as MappedAction.TouchpadPress
		assertTrue(left.x < 0.5f)
		assertTrue(right.x > 0.5f)
	}

	@Test
	fun newTouchpadInputsAreUnmappedByDefault()
	{
		MappableInput.values()
			.filter { it.key.startsWith("touchpad_") }
			.forEach { assertEquals(-1, it.defaultKeyCode) }
		assertEquals(MappedAction.Button(ControllerState.BUTTON_CROSS), MappableInput.CROSS.action)
	}
}
