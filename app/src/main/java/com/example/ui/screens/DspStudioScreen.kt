package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SpatialAudio
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AudioTelemetry
import com.example.data.model.CrossfeedMode
import com.example.data.model.DspSettings
import com.example.data.model.EqPreset
import com.example.data.model.HardwareOutputSnapshot
import com.example.data.model.ReplayGainMode
import com.example.ui.components.EqFrequencyCurve
import com.example.ui.components.LiveTelemetrySummaryLine
import com.example.ui.components.RotaryStudioKnob
import com.example.ui.components.VerticalEqFader
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.roundToInt

private enum class DspConsolePage(val title: String) {
    EQUALIZER("Equalizer"),
    SPATIAL("Spatial"),
    DYNAMICS("Dynamics"),
}

@Composable
fun DspStudioScreen(
    dsp: DspSettings,
    telemetryFlow: StateFlow<AudioTelemetry>,
    hardwareSnapshot: HardwareOutputSnapshot,
    onOpenOutputSettings: () -> Unit,
    onUpdateDsp: ((DspSettings) -> DspSettings) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onUpdateBand: (Int, Float) -> Unit,
    onResetDsp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var activePage by remember { mutableStateOf(DspConsolePage.EQUALIZER) }
    var showPresetDialog by remember { mutableStateOf(false) }
    var showCrossfeedDialog by remember { mutableStateOf(false) }
    var showReplayGainDialog by remember { mutableStateOf(false) }

    val dspActive = !dsp.masterBypass

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Studio DSP",
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        LiveTelemetrySummaryLine(telemetryFlow = telemetryFlow)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onResetDsp,
                            modifier = Modifier.testTag("reset_dsp_btn"),
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset DSP")
                        }
                        Switch(
                            checked = dspActive,
                            onCheckedChange = { enabled -> onUpdateDsp { it.copy(masterBypass = !enabled) } },
                            modifier = Modifier.testTag("master_dsp_switch"),
                        )
                    }
                }

                // Hardware Output Route Telemetry Pill (tapping jumps directly to Output Settings)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenOutputSettings)
                        .testTag("dsp_output_route_pill"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "${hardwareSnapshot.activeDeviceName} · ${String.format(Locale.US, "%.1f", hardwareSnapshot.negotiatedRateHz / 1000f)} kHz · ${hardwareSnapshot.negotiatedFormatLabel}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                        if (hardwareSnapshot.bitPerfectActive) {
                            Text(
                                text = "BIT-PERFECT",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.Bold,
                            )
                        } else {
                            Text(
                                text = "Output →",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }

        // Clean 3-tab Segmented Switcher (single word labels, zero wrapping)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                DspConsolePage.entries.forEach { page ->
                    val selected = activePage == page
                    val icon = when (page) {
                        DspConsolePage.EQUALIZER -> Icons.Rounded.GraphicEq
                        DspConsolePage.SPATIAL -> Icons.Rounded.SpatialAudio
                        DspConsolePage.DYNAMICS -> Icons.Rounded.Tune
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surface
                            )
                            .clickable { activePage = page }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = page.title,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp),
                            )
                            Text(
                                text = page.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        when (activePage) {
            DspConsolePage.EQUALIZER -> {
                // 10-Band Precision Graphic EQ (all 10 bands visible across width)
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable { showPresetDialog = true }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                        .testTag("eq_preset_picker"),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = dsp.activePreset.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.ExpandMore,
                                        contentDescription = "Choose EQ preset",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "EQ",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Switch(
                                        checked = dsp.eqEnabled,
                                        onCheckedChange = { enabled -> onUpdateDsp { it.copy(eqEnabled = enabled) } },
                                        enabled = dspActive,
                                    )
                                }
                            }

                            EqFrequencyCurve(
                                bandsDb = dsp.eqBandsDb,
                                eqEnabled = dspActive && dsp.eqEnabled,
                                toneEnabled = dspActive && dsp.toneEnabled,
                                bassStrength = dsp.bassBoostStrength,
                                trebleStrength = dsp.trebleStrength,
                            )

                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val slotWidth = (maxWidth / 10).coerceAtLeast(29.dp)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    for (idx in 0 until dsp.eqBandsDb.size) {
                                        VerticalEqFader(
                                            freqLabel = DspSettings.EQ_LABELS[idx],
                                            gainDb = dsp.eqBandsDb[idx],
                                            enabled = dspActive && dsp.eqEnabled,
                                            onGainChange = { g -> onUpdateBand(idx, g) },
                                            bandIndex = idx,
                                            columnWidth = slotWidth,
                                            faderHeight = 132.dp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Tone (Bass & Treble) + Pre-Amp Rotary Dials right below EQ (Poweramp ergonomics)
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text("Tone & Pre-Amp", style = MaterialTheme.typography.titleLarge)
                                    Text(
                                        text = "Bass ${dsp.bassBoostFreqHz} Hz · Treble ${dsp.trebleFreqHz / 1000} kHz",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Tone",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Switch(
                                        checked = dsp.toneEnabled,
                                        onCheckedChange = { v -> onUpdateDsp { it.copy(toneEnabled = v) } },
                                        enabled = dspActive,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                RotaryStudioKnob(
                                    label = "Bass",
                                    value = dsp.bassBoostStrength,
                                    valueRange = 0f..1f,
                                    defaultValue = 0.22f,
                                    valueFormatter = { "+${String.format(Locale.US, "%.1f", it * 9f)} dB" },
                                    onValueChange = { v -> onUpdateDsp { it.copy(bassBoostStrength = v) } },
                                    enabled = dspActive && dsp.toneEnabled,
                                    size = 86.dp,
                                )
                                RotaryStudioKnob(
                                    label = "Treble",
                                    value = dsp.trebleStrength,
                                    valueRange = -1f..1f,
                                    defaultValue = 0.12f,
                                    valueFormatter = { "${String.format(Locale.US, "%+.1f", it * 9f)} dB" },
                                    onValueChange = { v -> onUpdateDsp { it.copy(trebleStrength = v) } },
                                    enabled = dspActive && dsp.toneEnabled,
                                    size = 86.dp,
                                    accentColor = MaterialTheme.colorScheme.secondary,
                                )
                                RotaryStudioKnob(
                                    label = "Pre-Amp",
                                    value = dsp.preAmpDb,
                                    valueRange = -12f..12f,
                                    defaultValue = 0f,
                                    valueFormatter = { "${String.format(Locale.US, "%+.1f", it)} dB" },
                                    onValueChange = { v -> onUpdateDsp { it.copy(preAmpDb = v) } },
                                    enabled = dspActive,
                                    size = 86.dp,
                                )
                            }
                        }
                    }
                }
            }

            DspConsolePage.SPATIAL -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            Text("Stereo & Reverb Console", style = MaterialTheme.typography.titleLarge)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                RotaryStudioKnob(
                                    label = "Stereo X",
                                    value = dsp.spatialWidth,
                                    valueRange = 0f..2f,
                                    defaultValue = 1.1f,
                                    valueFormatter = { "${(it * 100).roundToInt()}%" },
                                    onValueChange = { v -> onUpdateDsp { it.copy(spatialWidth = v) } },
                                    enabled = dspActive,
                                    accentColor = MaterialTheme.colorScheme.secondary,
                                )
                                RotaryStudioKnob(
                                    label = "Crossfeed",
                                    value = dsp.crossfeedStrength,
                                    valueRange = 0f..1f,
                                    defaultValue = 0.28f,
                                    valueFormatter = { "${(it * 100).roundToInt()}%" },
                                    onValueChange = { v -> onUpdateDsp { it.copy(crossfeedStrength = v) } },
                                    enabled = dspActive && dsp.crossfeedMode != CrossfeedMode.OFF,
                                    accentColor = MaterialTheme.colorScheme.secondary,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                RotaryStudioKnob(
                                    label = "Reverb",
                                    value = dsp.reverbMix,
                                    valueRange = 0f..1f,
                                    defaultValue = 0f,
                                    valueFormatter = { "${(it * 100).roundToInt()}%" },
                                    onValueChange = { v -> onUpdateDsp { it.copy(reverbMix = v) } },
                                    enabled = dspActive,
                                )
                                RotaryStudioKnob(
                                    label = "Room Size",
                                    value = dsp.reverbRoomSize,
                                    valueRange = 0.1f..1f,
                                    defaultValue = 0.45f,
                                    valueFormatter = { "${(it * 100).roundToInt()}%" },
                                    onValueChange = { v -> onUpdateDsp { it.copy(reverbRoomSize = v) } },
                                    enabled = dspActive && dsp.reverbMix > 0.01f,
                                )
                            }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showCrossfeedDialog = true }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text("Headphone Crossfeed", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = dsp.crossfeedMode.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = dsp.crossfeedMode.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            DspCleanToggle(
                                title = "Hardware Spatializer",
                                subtitle = "Enable Android Spatializer when supported by headset",
                                checked = dsp.hardwareSpatializerEnabled,
                                enabled = dspActive,
                                onCheckedChange = { v -> onUpdateDsp { it.copy(hardwareSpatializerEnabled = v) } },
                            )
                        }
                    }
                }
            }

            DspConsolePage.DYNAMICS -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Text("Limiter & Channel Balance", style = MaterialTheme.typography.titleLarge)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                RotaryStudioKnob(
                                    label = "Limiter",
                                    value = dsp.limiterCeilingDb,
                                    valueRange = -6f..0f,
                                    defaultValue = -0.3f,
                                    valueFormatter = { "${String.format(Locale.US, "%.1f", it)} dB" },
                                    onValueChange = { v -> onUpdateDsp { it.copy(limiterCeilingDb = v) } },
                                    enabled = dspActive && dsp.limiterEnabled,
                                )
                                RotaryStudioKnob(
                                    label = "Balance",
                                    value = dsp.balance,
                                    valueRange = -1f..1f,
                                    defaultValue = 0f,
                                    valueFormatter = {
                                        when {
                                            it < -0.05f -> "L ${(-it * 100).roundToInt()}%"
                                            it > 0.05f -> "R ${(it * 100).roundToInt()}%"
                                            else -> "Center"
                                        }
                                    },
                                    onValueChange = { v -> onUpdateDsp { it.copy(balance = v) } },
                                    enabled = dspActive,
                                    accentColor = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            DspCleanToggle(
                                title = "True-Peak Soft Limiter",
                                subtitle = "Zero digital clipping at high EQ & tone gain",
                                checked = dsp.limiterEnabled,
                                enabled = dspActive,
                                onCheckedChange = { v -> onUpdateDsp { it.copy(limiterEnabled = v) } },
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showReplayGainDialog = true }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text("ReplayGain Mode", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "Volume normalization across albums & tracks",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = dsp.replayGainMode.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            DspCleanToggle(
                                title = "TPDF Dithering",
                                subtitle = "Smooth quantization noise shaping for 16-bit output",
                                checked = dsp.ditherEnabled,
                                enabled = dspActive,
                                onCheckedChange = { v -> onUpdateDsp { it.copy(ditherEnabled = v) } },
                            )
                            DspCleanToggle(
                                title = "Mono Downmix",
                                subtitle = "Sum L + R channels cleanly to mono",
                                checked = dsp.monoDownmix,
                                enabled = dspActive,
                                onCheckedChange = { v -> onUpdateDsp { it.copy(monoDownmix = v) } },
                            )
                            DspCleanToggle(
                                title = "Swap L / R Channels",
                                subtitle = "Invert stereo Left and Right output",
                                checked = dsp.swapChannels,
                                enabled = dspActive,
                                onCheckedChange = { v -> onUpdateDsp { it.copy(swapChannels = v) } },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPresetDialog) {
        AlertDialog(
            onDismissRequest = { showPresetDialog = false },
            title = { Text("EQ Presets") },
            text = {
                Column {
                    EqPreset.entries.filter { it != EqPreset.CUSTOM }.forEach { preset ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectPreset(preset)
                                    showPresetDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = dsp.activePreset == preset,
                                onClick = {
                                    onSelectPreset(preset)
                                    showPresetDialog = false
                                },
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(preset.displayName, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPresetDialog = false }) { Text("Close") }
            }
        )
    }

    if (showCrossfeedDialog) {
        AlertDialog(
            onDismissRequest = { showCrossfeedDialog = false },
            title = { Text("Headphone Crossfeed") },
            text = {
                Column {
                    CrossfeedMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateDsp { it.copy(crossfeedMode = mode) }
                                    showCrossfeedDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = dsp.crossfeedMode == mode,
                                onClick = {
                                    onUpdateDsp { it.copy(crossfeedMode = mode) }
                                    showCrossfeedDialog = false
                                },
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(mode.displayName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = mode.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCrossfeedDialog = false }) { Text("Close") }
            }
        )
    }

    if (showReplayGainDialog) {
        AlertDialog(
            onDismissRequest = { showReplayGainDialog = false },
            title = { Text("ReplayGain Mode") },
            text = {
                Column {
                    ReplayGainMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateDsp { it.copy(replayGainMode = mode) }
                                    showReplayGainDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = dsp.replayGainMode == mode,
                                onClick = {
                                    onUpdateDsp { it.copy(replayGainMode = mode) }
                                    showReplayGainDialog = false
                                },
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(mode.displayName, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReplayGainDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun DspCleanToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}
