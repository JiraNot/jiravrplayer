package com.jira.vrplayer

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import kotlin.math.*

class HeadTracker(context: Context, private val rotation: () -> Int) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor = manager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        ?: manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private var reference: FloatArray? = null
    private val raw = FloatArray(9)
    private val latest = FloatArray(9)
    private var hasSample = false
    private var lastSampleNs = 0L
    private var lastRotation = -1
    @Volatile var pose = Pose(); private set
    val available get() = sensor != null
    fun start() { sensor?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) } }
    fun stop() { manager.unregisterListener(this); hasSample = false; lastSampleNs = 0L }
    fun recenter() {
        reference = if (hasSample) latest.copyOf() else null
        pose = Pose()
        lastSampleNs = 0L
    }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    override fun onSensorChanged(event: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(raw, event.values)
        val displayRotation = rotation()
        if (displayRotation != lastRotation) {
            lastRotation = displayRotation
            reference = null
            lastSampleNs = 0L
        }
        val axes = when (displayRotation) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
        }
        SensorManager.remapCoordinateSystem(raw, axes.first, axes.second, latest)
        hasSample = true
        val r = latest
        val base = reference ?: r.copyOf().also { reference = it }
        // Forward camera vector is -Z in the recentered display coordinate frame.
        val x = -(base[0]*r[2] + base[3]*r[5] + base[6]*r[8])
        val y = -(base[1]*r[2] + base[4]*r[5] + base[7]*r[8])
        val z = base[2]*r[2] + base[5]*r[5] + base[8]*r[8]
        val yaw = Math.toDegrees(atan2(x,z).toDouble()).toFloat()
        val pitch = Math.toDegrees(atan2(y,sqrt(x*x+z*z)).toDouble()).toFloat()
        val weight = if (lastSampleNs == 0L) 1f else 1f - exp(-(event.timestamp - lastSampleNs) / 32_000_000f)
        lastSampleNs = event.timestamp
        val filteredYaw = GazeMenuState.angleDelta(pose.yaw + GazeMenuState.angleDelta(yaw, pose.yaw) * weight, 0f)
        pose = Pose(filteredYaw, pose.pitch + (pitch - pose.pitch) * weight)
    }
}
