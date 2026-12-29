package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.DeviceEntity
import com.example.data.model.DeviceStatus
import com.example.data.model.LocationPointEntity
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.SkyInfo
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.max
import kotlin.math.min

/**
 * Interactive dark-navy tactical vector map that works fully offline with no API key required.
 * Projects real latitude/longitude coordinates, supports pan and pinch zoom, accuracy circles,
 * animated live beacon pulse, and optional route polyline playback.
 */
@Composable
fun InteractiveTacticalMap(
    focusLatitude: Double,
    focusLongitude: Double,
    devices: List<DeviceEntity> = emptyList(),
    selectedDeviceId: String? = null,
    historyPoints: List<LocationPointEntity> = emptyList(),
    selectedHistoryPointId: Long? = null,
    accuracyMeters: Float = 15f,
    showControls: Boolean = true,
    showScaleBadge: Boolean = true,
    interactive: Boolean = true,
    hasCoordinates: Boolean = true,
    modifier: Modifier = Modifier,
) {
    var zoom by remember { mutableFloatStateOf(1.15f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    val pulseTransition = rememberInfiniteTransition(label = "radar_pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_progress",
    )

    // Choose center anchor from focus coordinates
    val centerLat = focusLatitude
    val centerLng = focusLongitude

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF07162B))
            .border(1.dp, NavyOutline.copy(alpha = 0.8f), RoundedCornerShape(22.dp))
            .then(
                if (interactive) {
                    Modifier.pointerInput(Unit) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            val newZoom = (zoom * gestureZoom).coerceIn(0.65f, 3.2f)
                            zoom = newZoom
                            panOffset = Offset(
                                x = (panOffset.x + pan.x).coerceIn(-360f, 360f),
                                y = (panOffset.y + pan.y).coerceIn(-360f, 360f),
                            )
                        }
                    }
                } else {
                    Modifier
                }
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f + panOffset.x
            val cy = h / 2f + panOffset.y

            // 1. Stylized waterfront bay / landmass tint
            drawRect(color = Color(0xFF07162B))
            drawBayAndParks(cx, cy, zoom)

            // 2. City street grid and diagonal boulevard (Market St inspired)
            drawStreetGrid(w, h, cx, cy, zoom)

            // Helper converting real lat/lng to map coordinates
            val metersPerDegreeLat = 111_000.0
            val metersPerDegreeLng = 88_000.0
            val pxPerMeter = (min(w, h) / 2600f) * zoom

            fun project(lat: Double, lng: Double): Offset {
                val dxMeters = (lng - centerLng) * metersPerDegreeLng
                val dyMeters = (centerLat - lat) * metersPerDegreeLat
                return Offset(
                    x = cx + (dxMeters * pxPerMeter).toFloat(),
                    y = cy + (dyMeters * pxPerMeter).toFloat(),
                )
            }

            // 3. History route polyline & numbered pins
            if (historyPoints.isNotEmpty()) {
                val ordered = historyPoints.sortedBy { it.timestampMillis }
                val path = Path()
                ordered.forEachIndexed { idx, pt ->
                    val p = project(pt.latitude, pt.longitude)
                    if (idx == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                drawPath(
                    path = path,
                    color = SkyInfo.copy(alpha = 0.25f),
                    style = Stroke(width = 10f, cap = StrokeCap.Round),
                )
                drawPath(
                    path = path,
                    color = EmeraldBright.copy(alpha = 0.85f),
                    style = Stroke(
                        width = 4f,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)),
                    ),
                )

                ordered.forEachIndexed { idx, pt ->
                    val p = project(pt.latitude, pt.longitude)
                    val isSelected = pt.id == selectedHistoryPointId ||
                        (selectedHistoryPointId == null && idx == ordered.lastIndex)
                    if (isSelected) {
                        drawCircle(
                            color = EmeraldBright.copy(alpha = 0.20f + 0.12f * (1f - pulse)),
                            radius = (26f + 22f * pulse) * zoom.coerceAtLeast(0.9f),
                            center = p,
                        )
                    }
                    drawCircle(
                        color = if (isSelected) EmeraldBright else Color(0xFF0E2949),
                        radius = if (isSelected) 12f else 8f,
                        center = p,
                    )
                    drawCircle(
                        color = if (isSelected) Color(0xFF032118) else EmeraldBright,
                        radius = if (isSelected) 12f else 8f,
                        center = p,
                        style = Stroke(width = 2.5f),
                    )
                }
            }

            // 4. Device markers (including accuracy radius & live sonar pulse)
            if (hasCoordinates && devices.isNotEmpty()) {
                devices.forEach { device ->
                    val p = project(device.latitude, device.longitude)
                    val isSelected = device.id == selectedDeviceId
                    val pinColor = statusPinColor(device.status)

                    if (isSelected) {
                        val accRadius = (accuracyMeters * pxPerMeter * 1.4f).coerceIn(28f, 110f)
                        drawCircle(
                            color = pinColor.copy(alpha = 0.10f),
                            radius = accRadius,
                            center = p,
                        )
                        drawCircle(
                            color = pinColor.copy(alpha = 0.38f),
                            radius = accRadius,
                            center = p,
                            style = Stroke(width = 1.6f),
                        )

                        if (device.status != DeviceStatus.OFFLINE) {
                            drawCircle(
                                color = pinColor.copy(alpha = (1f - pulse) * 0.48f),
                                radius = 18f + pulse * 64f,
                                center = p,
                                style = Stroke(width = 3f),
                            )
                        }
                    }

                    // Pin shadow halo
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.45f),
                        radius = if (isSelected) 16f else 11f,
                        center = p.copy(y = p.y + 3f),
                    )
                    drawCircle(
                        color = pinColor,
                        radius = if (isSelected) 14f else 10f,
                        center = p,
                    )
                    drawCircle(
                        color = Color.White,
                        radius = if (isSelected) 6f else 4f,
                        center = p,
                    )
                }
            } else if (hasCoordinates && historyPoints.isEmpty()) {
                // Single focus pin (e.g., Last Known Location snapshot)
                val p = project(focusLatitude, focusLongitude)
                val accRadius = (accuracyMeters * pxPerMeter * 1.6f).coerceIn(34f, 100f)
                drawCircle(
                    color = AmberWarning.copy(alpha = 0.11f),
                    radius = accRadius,
                    center = p,
                )
                drawCircle(
                    color = AmberWarning.copy(alpha = 0.45f),
                    radius = accRadius,
                    center = p,
                    style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
                )
                drawCircle(
                    color = AmberWarning,
                    radius = 13f,
                    center = p,
                )
                drawCircle(
                    color = Color.White,
                    radius = 5f,
                    center = p,
                )
            }
        }

        // Empty state overlay when awaiting first real GPS fix
        if (!hasCoordinates && historyPoints.isEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(NavyCard.copy(alpha = 0.90f))
                    .border(1.dp, NavyOutline, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "No GPS Fix Recorded Yet",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                )
                Text(
                    text = "Tap Ping Device to read live GPS coordinates",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }

        // Top-left scale & coordinates badge
        if (showScaleBadge) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(NavyCard.copy(alpha = 0.88f))
                    .border(1.dp, NavyOutline.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (hasCoordinates && accuracyMeters > 0f) "±${accuracyMeters.toInt()}m" else "GPS: --",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hasCoordinates && accuracyMeters > 0f) EmeraldBright else AmberWarning,
                )
                Text(
                    text = String.format("%.1fx", zoom),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
            }
        }

        // Right-side map zoom & recenter controls
        if (showControls) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = NavyCard.copy(alpha = 0.92f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NavyOutline),
                ) {
                    IconButton(
                        onClick = { zoom = (zoom + 0.35f).coerceAtMost(3.2f) },
                        modifier = Modifier.testTag("map_zoom_in"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Zoom in map",
                            tint = TextPrimary,
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = NavyCard.copy(alpha = 0.92f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NavyOutline),
                ) {
                    IconButton(
                        onClick = { zoom = (zoom - 0.35f).coerceAtLeast(0.65f) },
                        modifier = Modifier.testTag("map_zoom_out"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Remove,
                            contentDescription = "Zoom out map",
                            tint = TextPrimary,
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = EmeraldPrimary.copy(alpha = 0.22f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldBright.copy(alpha = 0.55f)),
                ) {
                    IconButton(
                        onClick = {
                            zoom = 1.15f
                            panOffset = Offset.Zero
                        },
                        modifier = Modifier.testTag("map_recenter"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CenterFocusStrong,
                            contentDescription = "Recenter map",
                            tint = EmeraldBright,
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawBayAndParks(cx: Float, cy: Float, zoom: Float) {
    // Stylized city blocks
    val blockColor = Color(0xFF0C203B)
    val parkColor = Color(0xFF0A2E2E)
    val unit = 54f * zoom

    val blocks = listOf(
        Triple(-4.5f, -3.2f, Pair(2.1f, 1.3f)),
        Triple(-1.8f, -2.5f, Pair(1.8f, 1.2f)),
        Triple(1.1f, -3.4f, Pair(2.3f, 1.5f)),
        Triple(-3.8f, 0.9f, Pair(2.0f, 1.6f)),
        Triple(0.8f, 1.2f, Pair(2.4f, 1.4f)),
        Triple(-1.2f, 2.4f, Pair(1.6f, 1.1f)),
    )
    blocks.forEach { (bx, by, dim) ->
        drawRoundRect(
            color = blockColor,
            topLeft = Offset(cx + bx * unit, cy + by * unit),
            size = Size(dim.first * unit, dim.second * unit),
            cornerRadius = CornerRadius(10f, 10f),
        )
    }

    // Subtle green park spaces
    drawRoundRect(
        color = parkColor,
        topLeft = Offset(cx - 2.6f * unit, cy - 0.8f * unit),
        size = Size(1.35f * unit, 0.95f * unit),
        cornerRadius = CornerRadius(14f, 14f),
    )
    drawRoundRect(
        color = parkColor,
        topLeft = Offset(cx + 1.4f * unit, cy - 1.1f * unit),
        size = Size(1.4f * unit, 1.1f * unit),
        cornerRadius = CornerRadius(14f, 14f),
    )

    // Subtle radar arcs anchored near center
    val arcColor = EmeraldBright.copy(alpha = 0.08f)
    listOf(1.6f, 3.0f, 4.4f).forEach { mult ->
        drawCircle(
            color = arcColor,
            radius = max(40f, mult * unit * 0.9f),
            center = Offset(cx, cy),
            style = Stroke(width = 1.2f),
        )
    }
}

private fun DrawScope.drawStreetGrid(
    w: Float,
    h: Float,
    cx: Float,
    cy: Float,
    zoom: Float,
) {
    val spacing = (58f * zoom).coerceIn(28f, 140f)
    val minorStreet = Color(0xFF132C4E)
    val majorStreet = Color(0xFF1A3C66)

    // Vertical lines
    var x = (cx % spacing)
    var colIdx = 0
    while (x <= w) {
        drawLine(
            color = if (colIdx % 3 == 0) majorStreet else minorStreet,
            start = Offset(x, 0f),
            end = Offset(x, h),
            strokeWidth = if (colIdx % 3 == 0) 2.2f else 1f,
        )
        x += spacing
        colIdx++
    }

    // Horizontal lines
    var y = (cy % spacing)
    var rowIdx = 0
    while (y <= h) {
        drawLine(
            color = if (rowIdx % 3 == 0) majorStreet else minorStreet,
            start = Offset(0f, y),
            end = Offset(w, y),
            strokeWidth = if (rowIdx % 3 == 0) 2.2f else 1f,
        )
        y += spacing
        rowIdx++
    }

    // Signature diagonal main avenue (gives authentic map feel)
    drawLine(
        color = Color(0xFF214A78),
        start = Offset(cx - w * 0.65f, cy + h * 0.55f),
        end = Offset(cx + w * 0.65f, cy - h * 0.55f),
        strokeWidth = (4.5f * zoom).coerceIn(2.5f, 8f),
        cap = StrokeCap.Round,
    )
    drawLine(
        color = EmeraldBright.copy(alpha = 0.14f),
        start = Offset(cx - w * 0.65f, cy + h * 0.55f),
        end = Offset(cx + w * 0.65f, cy - h * 0.55f),
        strokeWidth = 1.2f,
    )
}

private fun statusPinColor(status: DeviceStatus): Color = when (status) {
    DeviceStatus.ONLINE -> EmeraldBright
    DeviceStatus.OFFLINE -> AmberWarning
    DeviceStatus.LOW_BATTERY -> AmberWarning
    DeviceStatus.STOLEN -> CoralAlert
}
