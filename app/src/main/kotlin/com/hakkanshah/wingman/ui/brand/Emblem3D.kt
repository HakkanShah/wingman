package com.hakkanshah.wingman.ui.brand

import android.animation.ValueAnimator
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.hakkanshah.wingman.R
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Motion
import kotlin.math.abs

/** The mark as a thing you could pick up. It turns a little as the phone is tilted, and loses its colour while Wingman rests. */
@Composable
fun Emblem3D(awake: Boolean, modifier: Modifier = Modifier) {
    val tilt by rememberTilt()
    val life by animateFloatAsState(if (awake) 1f else 0f, tween(Motion.TRAVEL * 2, easing = Motion.level), label = "life")
    Image(
        painterResource(if (LocalWing.current.dark) R.drawable.w_night else R.drawable.w_day), null,
        modifier.graphicsLayer { rotationY = tilt.x; rotationX = tilt.y; cameraDistance = 14f * density; alpha = .45f + .55f * life },
        colorFilter = if (life == 1f) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(life) }),
    )
}

/** How the phone leans, in degrees to turn by. Listens only while the screen is in front, and not at all when animations are off. */
@Composable
private fun rememberTilt(): State<Offset> {
    val context = LocalContext.current
    val tilt = remember { mutableStateOf(Offset.Zero) }
    LifecycleResumeEffect(Unit) {
        val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val gravity = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY).takeIf { ValueAnimator.areAnimatorsEnabled() }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                // Held as people hold a phone, about 6 of the 9.8 pull along its length.
                val to = Offset((e.values[0] * 2.4f).coerceIn(-11f, 11f), ((e.values[1] - 6f) * 1.6f).coerceIn(-8f, 8f))
                val next = tilt.value + (to - tilt.value) * .12f
                // A phone on a table must not redraw anything.
                if (abs(next.x - tilt.value.x) + abs(next.y - tilt.value.y) > .03f) tilt.value = next
            }
            override fun onAccuracyChanged(s: Sensor, accuracy: Int) = Unit
        }
        if (gravity != null) sensors.registerListener(listener, gravity, SensorManager.SENSOR_DELAY_GAME)
        onPauseOrDispose { sensors.unregisterListener(listener) }
    }
    return tilt
}
