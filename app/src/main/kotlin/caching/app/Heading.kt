package caching.app

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlin.math.atan2

/** Which way the phone faces, in degrees clockwise from north, or null without a compass sensor. It works lying flat or held upright: the top edge and the back camera share the job. */
@Composable fun rememberHeading(): State<Float?> { val ctx = LocalContext.current; val out = remember { mutableStateOf<Float?>(null) }
    DisposableEffect(Unit) {
        val sensors = ctx.getSystemService(SensorManager::class.java); val compass = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR); val m = FloatArray(9)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { SensorManager.getRotationMatrixFromVector(m, e.values); out.value = facing(m) ?: out.value }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (compass != null) sensors.registerListener(listener, compass, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sensors.unregisterListener(listener) }
    }
    return out
}
/** [m] turns phone directions into east, north and up. */
fun facing(m: FloatArray): Float? { val east = m[1] - m[2]; val north = m[4] - m[5]
    return if (east * east + north * north < .01f) null else (Math.toDegrees(atan2(east, north).toDouble()).toFloat() + 360) % 360 }
