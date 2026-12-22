package com.example.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ExploreOff
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.ScreenRotationAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LocaleHelper
import com.example.data.QiblaCalculator
import com.example.ui.MainUiState
import com.example.ui.theme.LocalSalahThemeExtras
import java.text.NumberFormat
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun QiblaScreen(
    state: MainUiState,
    onRefreshLocation: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val extras = LocalSalahThemeExtras.current
    val locale = LocaleHelper.resolveLocale(state.settings.language)

    val sensorManager = remember {
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }
    val rotationSensor = remember { sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }
    val accelSensor = remember { sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
    val magSensor = remember { sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) }
    val hasCompassSensor = rotationSensor != null || (accelSensor != null && magSensor != null)

    var headingDeg by remember { mutableFloatStateOf(0f) }
    var hasHeadingReading by remember { mutableStateOf(false) }
    var lowAccuracy by remember { mutableStateOf(false) }

    DisposableEffect(sensorManager, hasCompassSensor) {
        if (sensorManager == null || !hasCompassSensor) {
            onDispose { }
        } else {
            val rotationMatrix = FloatArray(9)
            val remappedMatrix = FloatArray(9)
            val orientation = FloatArray(3)
            val gravity = FloatArray(3)
            val geomagnetic = FloatArray(3)
            var hasGravity = false
            var hasMagnetic = false

            fun displayRotation(): Int {
                val dm = context.getSystemService(DisplayManager::class.java)
                return dm?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
            }

            fun applyMatrixAndEmit(matrix: FloatArray) {
                val (axisX, axisY) = when (displayRotation()) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                val ok = SensorManager.remapCoordinateSystem(matrix, axisX, axisY, remappedMatrix)
                val targetMatrix = if (ok) remappedMatrix else matrix
                SensorManager.getOrientation(targetMatrix, orientation)
                val rawAzimuth = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0).toFloat()
                if (!hasHeadingReading) {
                    headingDeg = rawAzimuth
                    hasHeadingReading = true
                } else {
                    headingDeg = QiblaCalculator.smoothAngle(headingDeg, rawAzimuth, alpha = 0.14f)
                }
            }

            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    when (event.sensor.type) {
                        Sensor.TYPE_ROTATION_VECTOR -> {
                            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                            applyMatrixAndEmit(rotationMatrix)
                        }
                        Sensor.TYPE_ACCELEROMETER -> {
                            System.arraycopy(event.values, 0, gravity, 0, minOf(event.values.size, 3))
                            hasGravity = true
                            if (hasMagnetic && SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)) {
                                applyMatrixAndEmit(rotationMatrix)
                            }
                        }
                        Sensor.TYPE_MAGNETIC_FIELD -> {
                            System.arraycopy(event.values, 0, geomagnetic, 0, minOf(event.values.size, 3))
                            hasMagnetic = true
                            if (hasGravity && SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)) {
                                applyMatrixAndEmit(rotationMatrix)
                            }
                        }
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                    if (sensor?.type == Sensor.TYPE_MAGNETIC_FIELD ||
                        sensor?.type == Sensor.TYPE_ROTATION_VECTOR
                    ) {
                        lowAccuracy = accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW ||
                            accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE
                    }
                }
            }

            if (rotationSensor != null) {
                sensorManager.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_UI)
            } else {
                sensorManager.registerListener(listener, accelSensor, SensorManager.SENSOR_DELAY_UI)
                sensorManager.registerListener(listener, magSensor, SensorManager.SENSOR_DELAY_UI)
            }

            onDispose {
                sensorManager.unregisterListener(listener)
            }
        }
    }

    val lat = state.settings.latitude
    val lng = state.settings.longitude
    val qiblaBearing = remember(lat, lng) {
        if (lat != null && lng != null) QiblaCalculator.bearingDegrees(lat, lng) else null
    }
    val distanceKm = remember(lat, lng) {
        if (lat != null && lng != null) QiblaCalculator.distanceKm(lat, lng) else null
    }
    val isAligned = qiblaBearing != null && hasHeadingReading && hasCompassSensor &&
        QiblaCalculator.isAlignedToQibla(headingDeg, qiblaBearing, toleranceDeg = 3.0)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Subtle gradient header card
        Surface(
            shape = RoundedCornerShape(22.dp),
            shadowElevation = 3.dp,
            color = Color.Transparent,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(extras.headerGradient)
                    .padding(horizontal = 8.dp, vertical = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("qibla_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.qibla_title),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                        Text(
                            text = stringResource(R.string.qibla_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.88f),
                        )
                    }
                }
            }
        }

        if (qiblaBearing == null || distanceKm == null) {
            // Location needed state
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MyLocation,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.status_location_needed),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = onRefreshLocation,
                        enabled = !state.isRefreshingLocation,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                        ),
                    ) {
                        if (state.isRefreshingLocation) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(stringResource(R.string.status_refresh_location))
                    }
                }
            }
        } else {
            // Alignment confirmation badge (silent, visual only)
            if (isAligned) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("qibla_aligned_badge"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.qibla_aligned_message),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                    }
                }
            }

            // Compass dial card or missing sensor notice
            if (!hasCompassSensor) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("qibla_no_sensor_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ExploreOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Text(
                            text = stringResource(R.string.qibla_no_sensor),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (isAligned) 2.5.dp else 1.dp,
                        color = if (isAligned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    ),
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        QiblaCompassDial(
                            headingDeg = headingDeg,
                            qiblaBearingDeg = qiblaBearing.toFloat(),
                            isAligned = isAligned,
                            modifier = Modifier
                                .fillMaxWidth(0.86f)
                                .aspectRatio(1f),
                        )

                        if (isAligned) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = stringResource(R.string.qibla_aligned_message),
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Bearing & distance metrics row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shadowElevation = 2.dp,
                    modifier = Modifier.weight(1f),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.qibla_angle_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "${qiblaBearing.roundToInt()}°",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = extras.primaryDeep,
                        )
                    }
                }

                val kmFormatted = remember(distanceKm, locale) {
                    NumberFormat.getIntegerInstance(locale).format(distanceKm.roundToInt())
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shadowElevation = 2.dp,
                    modifier = Modifier.weight(1f),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.qibla_distance_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.qibla_distance_km, kmFormatted),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = extras.primaryDeep,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            // Low accuracy calibration hint
            if (hasCompassSensor && lowAccuracy) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("qibla_calibration_notice"),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ScreenRotationAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = stringResource(R.string.qibla_calibrate_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun QiblaCompassDial(
    headingDeg: Float,
    qiblaBearingDeg: Float,
    isAligned: Boolean,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val deep = LocalSalahThemeExtras.current.primaryDeep
    val outline = MaterialTheme.colorScheme.outline
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val container = MaterialTheme.colorScheme.primaryContainer
    val inactiveArrow = MaterialTheme.colorScheme.onSurfaceVariant

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = size.minDimension / 2f - 8.dp.toPx()

        // Outer soft ring background
        drawCircle(
            color = if (isAligned) container else surfaceVariant.copy(alpha = 0.65f),
            radius = radius,
            center = Offset(cx, cy),
        )
        drawCircle(
            color = if (isAligned) primary else outline,
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = if (isAligned) 4.dp.toPx() else 2.dp.toPx()),
        )

        // Subtle fixed top reference notch (phone front)
        drawLine(
            color = if (isAligned) primary else deep.copy(alpha = 0.45f),
            start = Offset(cx, cy - radius - 6.dp.toPx()),
            end = Offset(cx, cy - radius + 10.dp.toPx()),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round,
        )

        // Rotating compass dial ticks (rotates with phone)
        rotate(degrees = -headingDeg, pivot = Offset(cx, cy)) {
            for (deg in 0 until 360 step 15) {
                val rad = Math.toRadians(deg.toDouble())
                val isMajor = deg % 90 == 0
                val isMid = deg % 45 == 0
                val innerR = when {
                    isMajor -> radius - 18.dp.toPx()
                    isMid -> radius - 12.dp.toPx()
                    else -> radius - 7.dp.toPx()
                }
                val start = Offset(
                    cx + (innerR * sin(rad)).toFloat(),
                    cy - (innerR * cos(rad)).toFloat(),
                )
                val end = Offset(
                    cx + ((radius - 2.dp.toPx()) * sin(rad)).toFloat(),
                    cy - ((radius - 2.dp.toPx()) * cos(rad)).toFloat(),
                )
                drawLine(
                    color = when {
                        deg == 0 -> primary
                        isMajor -> deep.copy(alpha = 0.7f)
                        else -> outline
                    },
                    start = start,
                    end = end,
                    strokeWidth = if (isMajor) 3.dp.toPx() else 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            // Small North dot marker on the rotating ring
            drawCircle(
                color = primary,
                radius = 5.dp.toPx(),
                center = Offset(cx, cy - radius + 28.dp.toPx()),
            )
        }

        // Qibla arrow pointing toward the Kaaba
        val arrowAngle = qiblaBearingDeg - headingDeg
        rotate(degrees = arrowAngle, pivot = Offset(cx, cy)) {
            val arrowColor = if (isAligned) primary else inactiveArrow
            val tipY = cy - radius + 22.dp.toPx()
            val tailY = cy + radius * 0.42f
            val halfWidth = 14.dp.toPx()

            val headPath = Path().apply {
                moveTo(cx, tipY)
                lineTo(cx - halfWidth, cy - radius * 0.25f)
                lineTo(cx, cy - radius * 0.34f)
                lineTo(cx + halfWidth, cy - radius * 0.25f)
                close()
            }
            drawPath(path = headPath, color = arrowColor)

            // Main shaft
            drawLine(
                color = arrowColor,
                start = Offset(cx, cy - radius * 0.30f),
                end = Offset(cx, tailY),
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Opposite tail cap
            drawCircle(
                color = if (isAligned) primary.copy(alpha = 0.35f) else outline,
                radius = 5.dp.toPx(),
                center = Offset(cx, tailY),
            )
        }

        // Center hub when not showing checkmark overlay
        if (!isAligned) {
            drawCircle(
                color = deep,
                radius = 7.dp.toPx(),
                center = Offset(cx, cy),
            )
            drawCircle(
                color = Color.White,
                radius = 3.dp.toPx(),
                center = Offset(cx, cy),
            )
        }
    }
}
