package com.metallic.chiaki.session

import android.content.Context
import android.hardware.*
import android.os.Handler
import android.os.Looper
import android.view.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.OnLifecycleEvent
import com.metallic.chiaki.common.MappableInput
import com.metallic.chiaki.common.MappedAction
import com.metallic.chiaki.common.Preferences
import com.metallic.chiaki.lib.ControllerState
import kotlin.math.roundToInt

class StreamInput(val context: Context, val preferences: Preferences)
{
	companion object
	{
		// Fraction of the touchpad a mapped swipe travels across, and how it is animated
		private const val SWIPE_DISTANCE = 0.6f
		private const val SWIPE_STEPS = 8
		private const val SWIPE_STEP_MS = 16L
	}

	var controllerStateChangedCallback: ((ControllerState) -> Unit)? = null

	val controllerState: ControllerState get()
	{
		val controllerState = sensorControllerState or keyControllerState or motionControllerState

		val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
		@Suppress("DEPRECATION")
		when(windowManager.defaultDisplay.rotation)
		{
			Surface.ROTATION_90 -> {
				controllerState.accelX *= -1.0f
				controllerState.accelZ *= -1.0f
				controllerState.gyroX *= -1.0f
				controllerState.gyroZ *= -1.0f
				controllerState.orientX *= -1.0f
				controllerState.orientZ *= -1.0f
			}
			else -> {}
		}

		// prioritize motion controller's l2 and r2 over key
		// (some controllers send only key, others both but key earlier than full press)
		if(motionControllerState.l2State > 0U)
			controllerState.l2State = motionControllerState.l2State
		if(motionControllerState.r2State > 0U)
			controllerState.r2State = motionControllerState.r2State

		return controllerState or touchControllerState
	}

	private val sensorControllerState = ControllerState() // from Motion Sensors
	// from KeyEvents. Its touch ids start at 64 so they don't clash with on-screen touchpad touches.
	private val keyControllerState = ControllerState(touchIdNext = 64U)
	private val motionControllerState = ControllerState() // from MotionEvents
	var touchControllerState = ControllerState()
		set(value)
		{
			field = value
			controllerStateUpdated()
		}

	private val swapCrossMoon = preferences.swapCrossMoon

	private val sensorEventListener = object: SensorEventListener {
		override fun onSensorChanged(event: SensorEvent)
		{
			when(event.sensor.type)
			{
				Sensor.TYPE_ACCELEROMETER -> {
					sensorControllerState.accelX = event.values[1] / SensorManager.GRAVITY_EARTH
					sensorControllerState.accelY = event.values[2] / SensorManager.GRAVITY_EARTH
					sensorControllerState.accelZ = event.values[0] / SensorManager.GRAVITY_EARTH
				}
				Sensor.TYPE_GYROSCOPE -> {
					sensorControllerState.gyroX = event.values[1]
					sensorControllerState.gyroY = event.values[2]
					sensorControllerState.gyroZ = event.values[0]
				}
				Sensor.TYPE_ROTATION_VECTOR -> {
					val q = floatArrayOf(0f, 0f, 0f, 0f)
					SensorManager.getQuaternionFromVector(q, event.values)
					sensorControllerState.orientX = q[2]
					sensorControllerState.orientY = q[3]
					sensorControllerState.orientZ = q[1]
					sensorControllerState.orientW = q[0]
				}
				else -> return
			}
			controllerStateUpdated()
		}

		override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
	}

	private val motionLifecycleObserver = object: LifecycleObserver {
		@OnLifecycleEvent(Lifecycle.Event.ON_RESUME)
		fun onResume()
		{
			val samplingPeriodUs = 4000
			val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
			listOfNotNull(
				sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER),
				sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE),
				sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
			).forEach {
				sensorManager.registerListener(sensorEventListener, it, samplingPeriodUs)
			}
		}

		@OnLifecycleEvent(Lifecycle.Event.ON_PAUSE)
		fun onPause()
		{
			val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
			sensorManager.unregisterListener(sensorEventListener)
		}
	}

	fun observe(lifecycleOwner: LifecycleOwner)
	{
		if(preferences.motionEnabled)
			lifecycleOwner.lifecycle.addObserver(motionLifecycleObserver)
	}

	private fun controllerStateUpdated()
	{
		controllerStateChangedCallback?.let { it(controllerState) }
	}

	// Reverse mapping from Android key code to the mapped input, built once per session
	private val keyCodeToInput: Map<Int, MappableInput> = MappableInput.values()
		.mapNotNull { input -> preferences.getButtonMapping(input.key).takeIf { it >= 0 }?.let { it to input } }
		.toMap()

	private val mainHandler = Handler(Looper.getMainLooper())

	// Touchpad touches held down by a mapped key, keyed by that key's input
	private val keyTouches = mutableMapOf<MappableInput, UByte>()

	private fun touchpadPos(fraction: Float, size: UShort): UShort =
		(fraction * (size.toInt() - 1)).roundToInt().coerceIn(0, size.toInt() - 1).toUShort()

	private fun mappedButtonMask(mask: UInt): UInt =
		if(!swapCrossMoon)
			mask
		else when(mask)
		{
			ControllerState.BUTTON_CROSS -> ControllerState.BUTTON_MOON
			ControllerState.BUTTON_MOON -> ControllerState.BUTTON_CROSS
			ControllerState.BUTTON_BOX -> ControllerState.BUTTON_PYRAMID
			ControllerState.BUTTON_PYRAMID -> ControllerState.BUTTON_BOX
			else -> mask
		}

	private fun setKeyButton(mask: UInt, pressed: Boolean)
	{
		keyControllerState.buttons =
			if(pressed)
				keyControllerState.buttons or mask
			else
				keyControllerState.buttons and mask.inv()
	}

	private fun touchpadPress(input: MappableInput, action: MappedAction.TouchpadPress, pressed: Boolean)
	{
		if(pressed)
		{
			if(keyTouches.containsKey(input))
				return // key repeat
			val id = keyControllerState.startTouch(
				touchpadPos(action.x, ControllerState.TOUCHPAD_WIDTH),
				touchpadPos(action.y, ControllerState.TOUCHPAD_HEIGHT))
			if(id != null)
				keyTouches[input] = id
			setKeyButton(ControllerState.BUTTON_TOUCHPAD, true)
		}
		else
		{
			keyTouches.remove(input)?.let { keyControllerState.stopTouch(it) }
			// keep the click while another touchpad key is still held
			if(keyTouches.keys.none { it.action is MappedAction.TouchpadPress })
				setKeyButton(ControllerState.BUTTON_TOUCHPAD, false)
		}
	}

	private fun touchpadSwipe(input: MappableInput, action: MappedAction.TouchpadSwipe)
	{
		if(keyTouches.containsKey(input))
			return // swipe still running
		val fromX = 0.5f - action.dx * SWIPE_DISTANCE / 2.0f
		val fromY = 0.5f - action.dy * SWIPE_DISTANCE / 2.0f
		val id = keyControllerState.startTouch(
			touchpadPos(fromX, ControllerState.TOUCHPAD_WIDTH),
			touchpadPos(fromY, ControllerState.TOUCHPAD_HEIGHT)) ?: return
		keyTouches[input] = id
		for(step in 1..SWIPE_STEPS)
		{
			mainHandler.postDelayed({
				val t = step.toFloat() / SWIPE_STEPS
				keyControllerState.setTouchPos(id,
					touchpadPos(fromX + action.dx * SWIPE_DISTANCE * t, ControllerState.TOUCHPAD_WIDTH),
					touchpadPos(fromY + action.dy * SWIPE_DISTANCE * t, ControllerState.TOUCHPAD_HEIGHT))
				controllerStateUpdated()
			}, step * SWIPE_STEP_MS)
		}
		mainHandler.postDelayed({
			keyControllerState.stopTouch(id)
			keyTouches.remove(input)
			controllerStateUpdated()
		}, (SWIPE_STEPS + 1) * SWIPE_STEP_MS)
	}

	fun dispatchKeyEvent(event: KeyEvent): Boolean
	{
		//Log.i("StreamSession", "key event $event")
		if(event.action != KeyEvent.ACTION_DOWN && event.action != KeyEvent.ACTION_UP)
			return false

		val input = keyCodeToInput[event.keyCode] ?: return false
		val pressed = event.action == KeyEvent.ACTION_DOWN

		when(val action = input.action)
		{
			is MappedAction.Button -> setKeyButton(mappedButtonMask(action.mask), pressed)
			MappedAction.L2 -> keyControllerState.l2State = if(pressed) UByte.MAX_VALUE else 0U
			MappedAction.R2 -> keyControllerState.r2State = if(pressed) UByte.MAX_VALUE else 0U
			is MappedAction.TouchpadPress -> touchpadPress(input, action, pressed)
			is MappedAction.TouchpadSwipe -> if(pressed) touchpadSwipe(input, action)
		}

		controllerStateUpdated()
		return true
	}

	fun release()
	{
		mainHandler.removeCallbacksAndMessages(null)
	}

	fun onGenericMotionEvent(event: MotionEvent): Boolean
	{
		if(event.source and InputDevice.SOURCE_CLASS_JOYSTICK != InputDevice.SOURCE_CLASS_JOYSTICK)
			return false
		fun Float.signedAxis() = (this * Short.MAX_VALUE).toInt().toShort()
		fun Float.unsignedAxis() = (this * UByte.MAX_VALUE.toFloat()).toUInt().toUByte()
		motionControllerState.leftX = event.getAxisValue(MotionEvent.AXIS_X).signedAxis()
		motionControllerState.leftY = event.getAxisValue(MotionEvent.AXIS_Y).signedAxis()
		motionControllerState.rightX = event.getAxisValue(MotionEvent.AXIS_Z).signedAxis()
		motionControllerState.rightY = event.getAxisValue(MotionEvent.AXIS_RZ).signedAxis()
		motionControllerState.l2State = event.getAxisValue(MotionEvent.AXIS_LTRIGGER).unsignedAxis()
		motionControllerState.r2State = event.getAxisValue(MotionEvent.AXIS_RTRIGGER).unsignedAxis()
		motionControllerState.buttons = motionControllerState.buttons.let {
			val dpadX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
			val dpadY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
			val dpadButtons =
				(if(dpadX > 0.5f) ControllerState.BUTTON_DPAD_RIGHT else 0U) or
						(if(dpadX < -0.5f) ControllerState.BUTTON_DPAD_LEFT else 0U) or
						(if(dpadY > 0.5f) ControllerState.BUTTON_DPAD_DOWN else 0U) or
						(if(dpadY < -0.5f) ControllerState.BUTTON_DPAD_UP else 0U)
			it and (ControllerState.BUTTON_DPAD_RIGHT or
					ControllerState.BUTTON_DPAD_LEFT or
					ControllerState.BUTTON_DPAD_DOWN or
					ControllerState.BUTTON_DPAD_UP).inv() or
					dpadButtons
		}
		//Log.i("StreamSession", "motionEvent => $motionControllerState")
		controllerStateUpdated()
		return true
	}
}
