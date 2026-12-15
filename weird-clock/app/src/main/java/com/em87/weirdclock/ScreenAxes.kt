package com.em87.weirdclock

import android.hardware.SensorManager
import android.view.Surface
import android.view.View

/**
 * The phone's axes, as the screen has them.
 *
 * "Si inclino el móvil, se me van a la derecha… está usando el eje
 * equivocado del sensor de inclinación en el modo horizontal y se ha
 * perdido la paridad gravitatoria." The sensors give their readings in the
 * phone's own frame — x to the right of the phone held upright, y up it, z
 * out of the glass — whichever way the picture on it is turned. Everything
 * that fell, flowed or turned with them read x as the screen's right and y
 * as its up, which is only so upright: on its side the hands fell sideways,
 * the bubbles floated sideways and the sand ran along the glass.
 *
 * Turned by [Surface] rotation: a quarter turn the screen's right is the
 * phone's −y and its up the phone's x, and so on round — the mapping
 * Android's own samples use for the accelerometer, and for a rotation
 * matrix [SensorManager.remapCoordinateSystem] with the same axes.
 */
object ScreenAxes {

    /** The screen's right, of a vector the phone measured as ([x], [y]), the picture turned [rotation]. */
    fun right(rotation: Int, x: Float, y: Float): Float = when (rotation) {
        Surface.ROTATION_90 -> -y
        Surface.ROTATION_180 -> -x
        Surface.ROTATION_270 -> y
        else -> x
    }

    /** And the screen's up. */
    fun up(rotation: Int, x: Float, y: Float): Float = when (rotation) {
        Surface.ROTATION_90 -> x
        Surface.ROTATION_180 -> -y
        Surface.ROTATION_270 -> -x
        else -> y
    }

    /**
     * The rotation matrix [phone] — the phone's frame in the world's, as
     * [SensorManager.getRotationMatrixFromVector] gives it — as the
     * screen's frame, into [screen]: so that its bearing is the way the top
     * of the picture points, not the top of the phone.
     */
    fun remap(rotation: Int, phone: FloatArray, screen: FloatArray) {
        val (x, y) = when (rotation) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> {
                System.arraycopy(phone, 0, screen, 0, minOf(phone.size, screen.size))
                return
            }
        }
        SensorManager.remapCoordinateSystem(phone, x, y, screen)
    }

    /** Which way the picture on [view]'s display is turned, upright if it has none yet. */
    fun rotationOf(view: View): Int = view.display?.rotation ?: Surface.ROTATION_0
}
