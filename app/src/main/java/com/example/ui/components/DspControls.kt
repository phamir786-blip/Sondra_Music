package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AudioTelemetry
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Precision studio rotary knob (Poweramp-inspired tactile dial).
 * Drag vertically or horizontally to adjust; double-tap to reset to defaultValue.
 */
@Composable
fun RotaryStudioKnob(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    defaultValue: Float,
    valueFormatter: (Float) -> String,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    enabled: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val externalNorm = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val dialSurface = MaterialTheme.colorScheme.surfaceVariant
    val dialRing = MaterialTheme.colorScheme.outline
    val activeColor = if (enabled) accentColor else trackColor

    var isDragging by remember { mutableStateOf(false) }
    var localNorm by remember { mutableFloatStateOf(externalNorm) }
    LaunchedEffect(externalNorm, isDragging) {
        if (!isDragging) {
            localNorm = externalNorm
        }
    }

    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestDefault by rememberUpdatedState(defaultValue)
    val latestExternalNorm by rememberUpdatedState(externalNorm)
    val displayNorm = if (isDragging) localNorm else externalNorm
    val displayValue = valueRange.start + displayNorm * span

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .pointerInput(enabled, valueRange) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onDoubleTap = {
                            val resetVal = latestDefault.coerceIn(valueRange.start, valueRange.endInclusive)
                            localNorm = ((resetVal - valueRange.start) / span).coerceIn(0f, 1f)
                            latestOnValueChange(resetVal)
                        }
                    )
                }
                .pointerInput(enabled, valueRange) {
                    if (!enabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = {
                            isDragging = true
                            localNorm = latestExternalNorm
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val delta = (-dragAmount.y + dragAmount.x * 0.4f) / 220f
                            val nextNorm = (localNorm + delta).coerceIn(0f, 1f)
                            localNorm = nextNorm
                            latestOnValueChange(valueRange.start + nextNorm * span)
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 5.dp.toPx()
                val pad = strokeW * 0.8f
                val arcSize = Size(this.size.width - pad * 2, this.size.height - pad * 2)
                val topLeft = Offset(pad, pad)

                // Outer background arc (270 deg sweep from 135 deg)
                drawArc(
                    color = trackColor.copy(alpha = 0.5f),
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                )

                // Active arc
                drawArc(
                    color = activeColor,
                    startAngle = 135f,
                    sweepAngle = 270f * displayNorm,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                )

                // Inner metallic cap
                val center = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
                val innerR = (this.size.minDimension * 0.5f) - strokeW * 2.1f
                drawCircle(
                    color = dialSurface,
                    radius = innerR,
                    center = center,
                )
                drawCircle(
                    color = dialRing.copy(alpha = 0.55f),
                    radius = innerR,
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )

                // Pointer notch
                val angleRad = (135.0 + 270.0 * displayNorm) * PI / 180.0
                val pStart = Offset(
                    center.x + (innerR * 0.35f) * cos(angleRad).toFloat(),
                    center.y + (innerR * 0.35f) * sin(angleRad).toFloat(),
                )
                val pEnd = Offset(
                    center.x + (innerR * 0.85f) * cos(angleRad).toFloat(),
                    center.y + (innerR * 0.85f) * sin(angleRad).toFloat(),
                )
                drawLine(
                    color = activeColor,
                    start = pStart,
                    end = pEnd,
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = valueFormatter(displayValue),
            style = MaterialTheme.typography.labelMedium,
            color = activeColor,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Vertical graphic/parametric EQ fader with center-zero fill bar.
 * Double-tap resets band to 0.0 dB.
 */
@Composable
fun VerticalEqFader(
    freqLabel: String,
    gainDb: Float,
    enabled: Boolean,
    onGainChange: (Float) -> Unit,
    bandIndex: Int,
    modifier: Modifier = Modifier,
    columnWidth: Dp = 32.dp,
    faderHeight: Dp = 136.dp,
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val outline = MaterialTheme.colorScheme.outlineVariant
    val thumbBg = MaterialTheme.colorScheme.surfaceVariant
    val externalNorm = ((gainDb + 15f) / 30f).coerceIn(0f, 1f)

    var isDragging by remember { mutableStateOf(false) }
    var localNorm by remember { mutableFloatStateOf(externalNorm) }
    LaunchedEffect(externalNorm, isDragging) {
        if (!isDragging) {
            localNorm = externalNorm
        }
    }

    val latestOnGainChange by rememberUpdatedState(onGainChange)
    val latestExternalNorm by rememberUpdatedState(externalNorm)
    val displayGain = if (isDragging) {
        val raw = localNorm * 30f - 15f
        (kotlin.math.round(raw * 2f) / 2f).coerceIn(-15f, 15f)
    } else {
        gainDb
    }
    val activeColor = if (!enabled) outline else if (displayGain >= 0f) primary else secondary

    Column(
        modifier = modifier.width(columnWidth),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = String.format(Locale.US, "%+.0f", displayGain).let {
                if (kotlin.math.abs(displayGain % 1f) > 0.1f) String.format(Locale.US, "%+.1f", displayGain) else it
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )

        Box(
            modifier = Modifier
                .width(columnWidth)
                .height(faderHeight)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onDoubleTap = {
                            localNorm = 0.5f
                            latestOnGainChange(0f)
                        }
                    )
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = {
                            isDragging = true
                            localNorm = latestExternalNorm
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val delta = -dragAmount.y / size.height.toFloat()
                            val nextNorm = (localNorm + delta).coerceIn(0f, 1f)
                            localNorm = nextNorm
                            val db = (nextNorm * 30f - 15f)
                            val snapped = (kotlin.math.round(db * 2f) / 2f).coerceIn(-15f, 15f)
                            latestOnGainChange(snapped)
                        },
                    )
                }
                .testTag("eq_fader_$bandIndex"),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackW = 4.dp.toPx()
                val cx = size.width * 0.5f
                val topPad = 8.dp.toPx()
                val usableH = size.height - topPad * 2
                val midY = topPad + usableH * 0.5f

                // Track background
                drawRoundRect(
                    color = outline.copy(alpha = 0.45f),
                    topLeft = Offset(cx - trackW * 0.5f, topPad),
                    size = Size(trackW, usableH),
                    cornerRadius = CornerRadius(trackW * 0.5f),
                )

                // Zero dB tick
                drawLine(
                    color = outline.copy(alpha = 0.7f),
                    start = Offset(cx - 8.dp.toPx(), midY),
                    end = Offset(cx + 8.dp.toPx(), midY),
                    strokeWidth = 1.dp.toPx(),
                )

                // Value fill from 0 dB center
                val normForThumb = ((displayGain + 15f) / 30f).coerceIn(0f, 1f)
                val thumbY = topPad + (1f - normForThumb) * usableH
                val barTop = minOf(midY, thumbY)
                val barH = kotlin.math.abs(midY - thumbY)
                if (barH > 1f) {
                    drawRoundRect(
                        color = activeColor,
                        topLeft = Offset(cx - trackW * 0.5f, barTop),
                        size = Size(trackW, barH),
                        cornerRadius = CornerRadius(trackW * 0.5f),
                    )
                }

                // Fader cap
                val capW = (size.width * 0.72f).coerceIn(18.dp.toPx(), 24.dp.toPx())
                val capH = 12.dp.toPx()
                drawRoundRect(
                    color = thumbBg,
                    topLeft = Offset(cx - capW * 0.5f, thumbY - capH * 0.5f),
                    size = Size(capW, capH),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                )
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(cx - capW * 0.5f, thumbY - capH * 0.5f),
                    size = Size(capW, capH),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
        }

        Text(
            text = freqLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
fun EqFrequencyCurve(
    bandsDb: List<Float>,
    eqEnabled: Boolean,
    toneEnabled: Boolean = false,
    bassStrength: Float = 0f,
    trebleStrength: Float = 0f,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val outline = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(74.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.65f))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        val w = size.width
        val h = size.height
        val midY = h * 0.5f

        listOf(0.15f, 0.5f, 0.85f).forEach { frac ->
            drawLine(
                color = outline.copy(alpha = if (frac == 0.5f) 0.55f else 0.22f),
                start = Offset(0f, h * frac),
                end = Offset(w, h * frac),
                strokeWidth = 1.dp.toPx(),
            )
        }

        val composite = bandsDb.mapIndexed { idx, eqDb ->
            val base = if (eqEnabled) eqDb else 0f
            val bassContrib = if (toneEnabled) {
                val weight = when (idx) {
                    0 -> 1.0f
                    1 -> 0.85f
                    2 -> 0.45f
                    3 -> 0.15f
                    else -> 0f
                }
                bassStrength * 9f * weight
            } else 0f
            val trebleContrib = if (toneEnabled) {
                val weight = when (idx) {
                    7 -> 0.25f
                    8 -> 0.70f
                    9 -> 1.0f
                    else -> 0f
                }
                trebleStrength * 9f * weight
            } else 0f
            (base + bassContrib + trebleContrib).coerceIn(-15f, 15f)
        }

        val peakMag = composite.maxOfOrNull { kotlin.math.abs(it) } ?: 0f
        val visualScale = kotlin.math.max(9f, peakMag * 1.15f)

        val stepX = w / (composite.size - 1).coerceAtLeast(1)
        val linePath = Path()
        val fillPath = Path()
        composite.forEachIndexed { idx, db ->
            val x = idx * stepX
            val y = midY - (db / visualScale) * (h * 0.42f)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, midY)
                fillPath.lineTo(x, y)
            } else {
                val prevX = (idx - 1) * stepX
                val prevY = midY - (composite[idx - 1] / visualScale) * (h * 0.42f)
                val cx = (prevX + x) * 0.5f
                linePath.cubicTo(cx, prevY, cx, y, x, y)
                fillPath.cubicTo(cx, prevY, cx, y, x, y)
            }
            if (idx == composite.lastIndex) {
                fillPath.lineTo(x, midY)
                fillPath.close()
            }
        }

        val curveActive = eqEnabled || toneEnabled
        if (curveActive) {
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    listOf(primary.copy(alpha = 0.28f), secondary.copy(alpha = 0.06f))
                ),
            )
        }
        drawPath(
            path = linePath,
            brush = Brush.horizontalGradient(
                if (curveActive) listOf(primary, secondary) else listOf(outline, outline)
            ),
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
        )
        if (curveActive) {
            composite.forEachIndexed { idx, db ->
                val x = idx * stepX
                val y = midY - (db / visualScale) * (h * 0.42f)
                drawCircle(
                    color = if (db >= 0f) primary else secondary,
                    radius = 2.6.dp.toPx(),
                    center = Offset(x, y),
                )
            }
        }
    }
}

@Composable
fun LiveTelemetrySummaryLine(
    telemetryFlow: StateFlow<AudioTelemetry>,
) {
    val telemetry by telemetryFlow.collectAsStateWithLifecycle()
    Text(
        text = "${telemetry.activeDecoderName} · ${telemetry.activeSampleRateHz / 1000} kHz · GR ${String.format(Locale.US, "%.1f", telemetry.gainReductionDb)} dB",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.secondary,
    )
}

