package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.model.AccentPalette
import com.example.data.model.AppSettings
import com.example.data.model.AudioFocusBehavior
import com.example.data.model.AudioOutputPlugin
import com.example.data.model.BufferProfile
import com.example.data.model.CoverArtStyle
import com.example.data.model.DecoderMode
import com.example.data.model.DspSettings
import com.example.data.model.HardwareOutputSnapshot
import com.example.data.model.LibrarySortOption
import com.example.data.model.OutputBitDepth
import com.example.data.model.OutputRoutingTarget
import com.example.data.model.OutputSampleRate
import com.example.data.model.ReplayGainMode
import com.example.data.model.ResamplerQuality
import com.example.data.model.SondraReleaseHistory
import com.example.data.model.ThemeMode
import java.util.Locale
import kotlin.math.roundToInt

private enum class SettingsCategory(val title: String, val icon: ImageVector) {
    AUDIO_ENGINE("Audio Engine & Output", Icons.Rounded.Speaker),
    DSP_EQUALIZER("Equalizer & Tone DSP", Icons.Rounded.GraphicEq),
    PLAYBACK("Playback & Queue", Icons.Rounded.PlayCircleOutline),
    HEADSET_MEDIA("Headset, Bluetooth & Notification", Icons.Rounded.Headphones),
    LIBRARY("Library & Folders", Icons.Rounded.LibraryMusic),
    LOOK_FEEL("Look, Feel & Interface", Icons.Rounded.Palette),
    BACKUP_RESET("Backup & Reset", Icons.Rounded.Backup),
    ABOUT("About Sondra", Icons.Rounded.Info),
}

private enum class CategoryResetTarget(val title: String, val message: String) {
    AUDIO_ENGINE("Restore Audio Engine Defaults?", "Resets output plugin, bit depth, sample rate target, resampler quality, routing target, decoder priority, buffer profile, float32 output, DVC, and trim silence."),
    DSP("Restore Equalizer & DSP Defaults?", "Resets 10-band EQ, preamp, bass & treble tone shelves, spatializer, crossfeed, reverb, and limiter."),
    PLAYBACK("Restore Playback & Queue Defaults?", "Resets gapless playback, play/pause fade, crossfade, speed, pitch, launch resume, and sleep timer."),
    HEADSET("Restore Headset & Notification Defaults?", "Resets media notification, compact layout, lockscreen artwork, headset connect/disconnect, and audio focus."),
    LIBRARY("Restore Library Defaults?", "Resets auto-scan, minimum duration/size filters, voice note filter, cover art, and sort order. Imported folders stay untouched."),
    LOOK_FEEL("Restore Look & Feel Defaults?", "Resets theme, accent palette, cover art style, mini-player swipe, technical badges, and row density."),
    FACTORY_ALL("Factory Reset All Settings?", "Erases all preferences, restores every category and DSP curve to factory defaults, and clears the album art cache."),
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    dsp: DspSettings,
    hardwareSnapshot: HardwareOutputSnapshot,
    initialOpenAudioEngine: Boolean = false,
    onConsumedInitialOpenAudioEngine: () -> Unit = {},
    onUpdateAppSettings: ((AppSettings) -> AppSettings) -> Unit,
    onUpdateDspSettings: ((DspSettings) -> DspSettings) -> Unit,
    onPickSafFolder: () -> Unit,
    onRemoveSafFolder: (String) -> Unit,
    onRescanLibrary: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onClearArtCache: () -> Unit,
    onResetAudioEngine: () -> Unit,
    onResetDsp: () -> Unit,
    onResetPlayback: () -> Unit,
    onResetHeadsetAndMedia: () -> Unit,
    onResetLibraryPreferences: () -> Unit,
    onResetLookAndFeel: () -> Unit,
    onResetAllSettings: () -> Unit,
    onNotificationEnabledRequest: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeCategory by remember { mutableStateOf<SettingsCategory?>(null) }
    var pendingReset by remember { mutableStateOf<CategoryResetTarget?>(null) }

    LaunchedEffect(initialOpenAudioEngine) {
        if (initialOpenAudioEngine) {
            activeCategory = SettingsCategory.AUDIO_ENGINE
            onConsumedInitialOpenAudioEngine()
        }
    }

    if (activeCategory != null) {
        BackHandler { activeCategory = null }
    }

    if (activeCategory == null) {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }

            item { SectionHeaderLabel("Audio & Processing") }
            item {
                CategoryCardGroup {
                    CategoryListItem(
                        category = SettingsCategory.AUDIO_ENGINE,
                        summary = "${settings.outputPlugin.displayName} · ${hardwareSnapshot.negotiatedRateHz / 1000} kHz · ${hardwareSnapshot.negotiatedFormatLabel}",
                        onClick = { activeCategory = SettingsCategory.AUDIO_ENGINE },
                    )
                    SectionDivider()
                    CategoryListItem(
                        category = SettingsCategory.DSP_EQUALIZER,
                        summary = if (dsp.masterBypass) "DSP Bypassed" else "${dsp.activePreset.displayName} · Limiter ${if (dsp.limiterEnabled) "ON" else "OFF"}",
                        onClick = { activeCategory = SettingsCategory.DSP_EQUALIZER },
                    )
                }
            }

            item { SectionHeaderLabel("Playback & System") }
            item {
                CategoryCardGroup {
                    CategoryListItem(
                        category = SettingsCategory.PLAYBACK,
                        summary = "Gapless ${if (settings.gaplessPlayback) "ON" else "OFF"} · Crossfade ${settings.crossfadeSeconds}s · ${String.format(Locale.US, "%.2fx", settings.playbackSpeed)}",
                        onClick = { activeCategory = SettingsCategory.PLAYBACK },
                    )
                    SectionDivider()
                    CategoryListItem(
                        category = SettingsCategory.HEADSET_MEDIA,
                        summary = if (settings.showMediaNotification) "Notification ON · System Media Active" else "Notification OFF · System Media Active",
                        onClick = { activeCategory = SettingsCategory.HEADSET_MEDIA },
                    )
                }
            }

            item { SectionHeaderLabel("Library & Appearance") }
            item {
                CategoryCardGroup {
                    CategoryListItem(
                        category = SettingsCategory.LIBRARY,
                        summary = "Sort: ${settings.sortOption.displayName} · ${settings.safTreeUris.size} custom folders",
                        onClick = { activeCategory = SettingsCategory.LIBRARY },
                    )
                    SectionDivider()
                    CategoryListItem(
                        category = SettingsCategory.LOOK_FEEL,
                        summary = "${settings.themeMode.displayName} · ${settings.accentPalette.displayName}",
                        onClick = { activeCategory = SettingsCategory.LOOK_FEEL },
                    )
                }
            }

            item { SectionHeaderLabel("Data & Info") }
            item {
                CategoryCardGroup {
                    CategoryListItem(
                        category = SettingsCategory.BACKUP_RESET,
                        summary = "Export/Import backup JSON · Clear cache · Factory reset",
                        onClick = { activeCategory = SettingsCategory.BACKUP_RESET },
                    )
                    SectionDivider()
                    CategoryListItem(
                        category = SettingsCategory.ABOUT,
                        summary = "v${BuildConfig.APP_VERSION_NAME} · ${BuildConfig.DEVELOPER_NAME} · Changelog",
                        onClick = { activeCategory = SettingsCategory.ABOUT },
                    )
                }
            }
        }
    } else {
        val cat = activeCategory!!
        Column(modifier = modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { activeCategory = null }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Settings")
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(cat.title, style = MaterialTheme.typography.headlineSmall)
            }

            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (cat) {
                    SettingsCategory.AUDIO_ENGINE -> {
                        item {
                            HardwareSignalChainCard(snapshot = hardwareSnapshot)
                        }

                        item {
                            CategoryCardGroup {
                                SettingChoiceItem(
                                    title = "Output Plugin",
                                    subtitle = settings.outputPlugin.summary,
                                    selectedValue = settings.outputPlugin.displayName,
                                    options = AudioOutputPlugin.entries.map { it.displayName to it },
                                    onSelect = { p -> onUpdateAppSettings { it.copy(outputPlugin = p) } },
                                )
                                SectionDivider()
                                SettingChoiceItem(
                                    title = "Output Bit Depth",
                                    subtitle = "Actual AudioTrack sample encoding sent to hardware HAL",
                                    selectedValue = settings.outputBitDepth.displayName,
                                    options = OutputBitDepth.entries.map { it.displayName to it },
                                    onSelect = { bd -> onUpdateAppSettings { it.copy(outputBitDepth = bd) } },
                                )
                                SectionDivider()
                                SettingChoiceItem(
                                    title = "Output Sample Rate Target",
                                    subtitle = "Bypass Android 48 kHz cap or lock rate to connected DAC",
                                    selectedValue = settings.outputSampleRate.displayName,
                                    options = OutputSampleRate.entries.map { it.displayName to it },
                                    onSelect = { sr -> onUpdateAppSettings { it.copy(outputSampleRate = sr) } },
                                )
                                SectionDivider()
                                SettingChoiceItem(
                                    title = "Resampler Engine",
                                    subtitle = "Precision interpolation filter when sample rate is converted",
                                    selectedValue = settings.resamplerQuality.displayName,
                                    options = ResamplerQuality.entries.map { it.displayName to it },
                                    onSelect = { rq -> onUpdateAppSettings { it.copy(resamplerQuality = rq) } },
                                )
                                SectionDivider()
                                SettingChoiceItem(
                                    title = "Preferred Output Routing",
                                    subtitle = "Pin playback to USB-C DAC, Wired, Bluetooth, or Speaker",
                                    selectedValue = settings.outputRoutingTarget.displayName,
                                    options = OutputRoutingTarget.entries.map { it.displayName to it },
                                    onSelect = { rt -> onUpdateAppSettings { it.copy(outputRoutingTarget = rt) } },
                                )
                            }
                        }

                        item {
                            CategoryCardGroup {
                                SettingChoiceItem(
                                    title = "Decoder Priority",
                                    subtitle = settings.decoderMode.summary,
                                    selectedValue = settings.decoderMode.displayName,
                                    options = DecoderMode.entries.map { it.displayName to it },
                                    onSelect = { m -> onUpdateAppSettings { it.copy(decoderMode = m) } },
                                )
                                SectionDivider()
                                SettingChoiceItem(
                                    title = "Audio Buffer Profile",
                                    subtitle = "Latency vs anti-stutter buffer headroom",
                                    selectedValue = settings.bufferProfile.displayName,
                                    options = BufferProfile.entries.map { it.displayName to it },
                                    onSelect = { b -> onUpdateAppSettings { it.copy(bufferProfile = b) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "32-Bit Float Audio Output",
                                    subtitle = "Full floating-point headroom from decoder to sink",
                                    checked = settings.float32Output,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(float32Output = v) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Direct Volume Control (DVC)",
                                    subtitle = "Avoid double gain reduction for cleaner dynamic range",
                                    checked = settings.directVolumeControl,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(directVolumeControl = v) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Trim Silence",
                                    subtitle = "Skip prolonged dead-air sections automatically",
                                    checked = settings.trimSilence,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(trimSilence = v) } },
                                )
                            }
                        }
                        item {
                            CategoryResetCard(
                                label = "Reset Audio Engine to Defaults",
                                onClick = { pendingReset = CategoryResetTarget.AUDIO_ENGINE },
                            )
                        }
                    }

                    SettingsCategory.DSP_EQUALIZER -> {
                        item {
                            CategoryCardGroup {
                                SettingSwitchItem(
                                    title = "Master DSP Engine",
                                    subtitle = "Enable Sondra EQ, tone shelves, spatializer & limiter",
                                    checked = !dsp.masterBypass,
                                    onCheckedChange = { v -> onUpdateDspSettings { it.copy(masterBypass = !v) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "10-Band Equalizer Stage",
                                    subtitle = "Precision biquad graphic/parametric equalizer",
                                    checked = dsp.eqEnabled,
                                    onCheckedChange = { v -> onUpdateDspSettings { it.copy(eqEnabled = v) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Bass & Treble Tone Stage",
                                    subtitle = "Analog low-shelf and high-shelf tone sculpting",
                                    checked = dsp.toneEnabled,
                                    onCheckedChange = { v -> onUpdateDspSettings { it.copy(toneEnabled = v) } },
                                )
                                SectionDivider()
                                SettingSliderItem(
                                    title = "Bass Shelf Cutoff",
                                    valueLabel = "${dsp.bassBoostFreqHz} Hz",
                                    value = dsp.bassBoostFreqHz.toFloat(),
                                    range = 40f..150f,
                                    onValueChange = { v -> onUpdateDspSettings { it.copy(bassBoostFreqHz = v.roundToInt()) } },
                                )
                                SectionDivider()
                                SettingSliderItem(
                                    title = "Treble Shelf Cutoff",
                                    valueLabel = "${dsp.trebleFreqHz} Hz",
                                    value = dsp.trebleFreqHz.toFloat(),
                                    range = 4000f..14000f,
                                    onValueChange = { v -> onUpdateDspSettings { it.copy(trebleFreqHz = v.roundToInt()) } },
                                )
                                SectionDivider()
                                SettingSliderItem(
                                    title = "Global Pre-Amp Gain",
                                    valueLabel = "${String.format(Locale.US, "%+.1f", dsp.preAmpDb)} dB",
                                    value = dsp.preAmpDb,
                                    range = -12f..12f,
                                    onValueChange = { v -> onUpdateDspSettings { it.copy(preAmpDb = v) } },
                                )
                            }
                        }

                        item {
                            CategoryCardGroup {
                                SettingSwitchItem(
                                    title = "True-Peak Soft Limiter",
                                    subtitle = "Prevent clipping distortion on boosted frequencies",
                                    checked = dsp.limiterEnabled,
                                    onCheckedChange = { v -> onUpdateDspSettings { it.copy(limiterEnabled = v) } },
                                )
                                SectionDivider()
                                SettingSliderItem(
                                    title = "Limiter Ceiling",
                                    valueLabel = "${String.format(Locale.US, "%.1f", dsp.limiterCeilingDb)} dBFS",
                                    value = dsp.limiterCeilingDb,
                                    range = -6f..0f,
                                    onValueChange = { v -> onUpdateDspSettings { it.copy(limiterCeilingDb = v) } },
                                )
                                SectionDivider()
                                SettingChoiceItem(
                                    title = "ReplayGain Mode",
                                    subtitle = "Normalize perceived track or album loudness",
                                    selectedValue = dsp.replayGainMode.displayName,
                                    options = ReplayGainMode.entries.map { it.displayName to it },
                                    onSelect = { m -> onUpdateDspSettings { it.copy(replayGainMode = m) } },
                                )
                                SectionDivider()
                                SettingSliderItem(
                                    title = "ReplayGain Pre-Amp",
                                    valueLabel = "${String.format(Locale.US, "%+.1f", dsp.replayGainPreAmpDb)} dB",
                                    value = dsp.replayGainPreAmpDb,
                                    range = -10f..10f,
                                    onValueChange = { v -> onUpdateDspSettings { it.copy(replayGainPreAmpDb = v) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "TPDF Dithering",
                                    subtitle = "Triangular probability density dither on 16-bit output",
                                    checked = dsp.ditherEnabled,
                                    onCheckedChange = { v -> onUpdateDspSettings { it.copy(ditherEnabled = v) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Hardware Spatializer",
                                    subtitle = "Use Android Spatializer when supported by headset",
                                    checked = dsp.hardwareSpatializerEnabled,
                                    onCheckedChange = { v -> onUpdateDspSettings { it.copy(hardwareSpatializerEnabled = v) } },
                                )
                            }
                        }

                        item {
                            CategoryResetCard(
                                label = "Reset Equalizer & DSP to Defaults",
                                onClick = { pendingReset = CategoryResetTarget.DSP },
                            )
                        }
                    }

                    SettingsCategory.PLAYBACK -> {
                        item {
                            CategoryCardGroup {
                                SettingSwitchItem(
                                    title = "Gapless Playback",
                                    subtitle = "Seamless zero-gap transitions for live & concept albums",
                                    checked = settings.gaplessPlayback,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(gaplessPlayback = v) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Smooth Fade on Play / Pause",
                                    subtitle = "Subtle 100ms anti-pop micro-fade on transport state change",
                                    checked = settings.fadeOnPlayPause,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(fadeOnPlayPause = v) } },
                                )
                                SectionDivider()
                                SettingSliderItem(
                                    title = "Manual Crossfade Duration",
                                    valueLabel = if (settings.crossfadeSeconds == 0) "Off" else "${settings.crossfadeSeconds}s",
                                    value = settings.crossfadeSeconds.toFloat(),
                                    range = 0f..15f,
                                    onValueChange = { v -> onUpdateAppSettings { it.copy(crossfadeSeconds = v.roundToInt()) } },
                                )
                                SectionDivider()
                                SettingSliderItem(
                                    title = "Playback Speed",
                                    valueLabel = String.format(Locale.US, "%.2fx", settings.playbackSpeed),
                                    value = settings.playbackSpeed,
                                    range = 0.5f..2.0f,
                                    onValueChange = { v -> onUpdateAppSettings { it.copy(playbackSpeed = v) } },
                                )
                                SectionDivider()
                                SettingSliderItem(
                                    title = "Playback Pitch",
                                    valueLabel = String.format(Locale.US, "%.2fx", settings.playbackPitch),
                                    value = settings.playbackPitch,
                                    range = 0.5f..2.0f,
                                    onValueChange = { v -> onUpdateAppSettings { it.copy(playbackPitch = v) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Resume Last Track on Launch",
                                    subtitle = "Restore last played track and position across restarts",
                                    checked = settings.resumeOnLaunch,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(resumeOnLaunch = v) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Keep Queue Across Sessions",
                                    subtitle = "Preserve active queue when app restarts",
                                    checked = settings.keepQueueOnRestart,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(keepQueueOnRestart = v) } },
                                )
                                SectionDivider()
                                SettingSliderItem(
                                    title = "Default Sleep Timer",
                                    valueLabel = "${settings.defaultSleepTimerMinutes} min",
                                    value = settings.defaultSleepTimerMinutes.toFloat(),
                                    range = 5f..120f,
                                    onValueChange = { v -> onUpdateAppSettings { it.copy(defaultSleepTimerMinutes = v.roundToInt()) } },
                                )
                            }
                        }
                        item {
                            CategoryResetCard(
                                label = "Reset Playback & Queue to Defaults",
                                onClick = { pendingReset = CategoryResetTarget.PLAYBACK },
                            )
                        }
                    }

                    SettingsCategory.HEADSET_MEDIA -> {
                        item {
                            CategoryCardGroup {
                                SettingSwitchItem(
                                    title = "Show Media Notification",
                                    subtitle = "Optional Yes/No — System Media Handler & lockscreen controls remain active",
                                    checked = settings.showMediaNotification,
                                    onCheckedChange = onNotificationEnabledRequest,
                                    testTag = "setting_show_notification",
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Compact Notification Buttons",
                                    subtitle = "Use minimal play/pause/skip controls in notification shade",
                                    checked = settings.notificationCompactMode,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(notificationCompactMode = v) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Show Artwork on Lock Screen",
                                    subtitle = "Expose album cover to Android System Media & Bluetooth AVRCP",
                                    checked = settings.showLockscreenArtwork,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(showLockscreenArtwork = v) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Pause on Headset / BT Disconnect",
                                    subtitle = "Auto-pause when wired headphones or Bluetooth disconnects",
                                    checked = settings.pauseOnDisconnect,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(pauseOnDisconnect = v) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Auto-Resume on Connect",
                                    subtitle = "Resume playback when trusted headset reconnects",
                                    checked = settings.resumeOnConnect,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(resumeOnConnect = v) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Headset Button Double-Tap Next",
                                    subtitle = "Double-press inline headset button to skip track",
                                    checked = settings.headsetDoubleTapNext,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(headsetDoubleTapNext = v) } },
                                )
                                SectionDivider()
                                SettingChoiceItem(
                                    title = "Audio Focus Behavior",
                                    subtitle = "Action when navigation or other apps play sound",
                                    selectedValue = settings.audioFocusBehavior.displayName,
                                    options = AudioFocusBehavior.entries.map { it.displayName to it },
                                    onSelect = { f -> onUpdateAppSettings { it.copy(audioFocusBehavior = f) } },
                                )
                            }
                        }
                        item {
                            CategoryResetCard(
                                label = "Reset Headset & Notification to Defaults",
                                onClick = { pendingReset = CategoryResetTarget.HEADSET },
                            )
                        }
                    }

                    SettingsCategory.LIBRARY -> {
                        item {
                            CategoryCardGroup {
                                SettingSwitchItem(
                                    title = "Auto-Scan on Startup",
                                    subtitle = "Index device MediaStore & SAF folders on launch",
                                    checked = settings.autoScanOnLaunch,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(autoScanOnLaunch = v) } },
                                )
                                SectionDivider()
                                SettingChoiceItem(
                                    title = "Default Library Sort",
                                    subtitle = "Default ordering for all track lists",
                                    selectedValue = settings.sortOption.displayName,
                                    options = LibrarySortOption.entries.map { it.displayName to it },
                                    onSelect = { s -> onUpdateAppSettings { it.copy(sortOption = s) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Ascending Sort Order",
                                    subtitle = "A-Z / Low-High when enabled; Z-A / Hi-Res first when disabled",
                                    checked = settings.sortAscending,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(sortAscending = v) } },
                                )
                                SectionDivider()
                                SettingSliderItem(
                                    title = "Minimum Track Duration",
                                    valueLabel = "${settings.minTrackDurationSec} sec",
                                    value = settings.minTrackDurationSec.toFloat(),
                                    range = 0f..120f,
                                    onValueChange = { v -> onUpdateAppSettings { it.copy(minTrackDurationSec = v.roundToInt()) } },
                                )
                                SectionDivider()
                                SettingSliderItem(
                                    title = "Minimum File Size",
                                    valueLabel = "${settings.minFileSizeKb} KB",
                                    value = settings.minFileSizeKb.toFloat(),
                                    range = 0f..1024f,
                                    onValueChange = { v -> onUpdateAppSettings { it.copy(minFileSizeKb = v.roundToInt()) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Ignore Voice Notes & Ringtones",
                                    subtitle = "Skip WhatsApp, Recordings, and Ringtones directories",
                                    checked = settings.ignoreVoiceNotes,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(ignoreVoiceNotes = v) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Prefer Embedded Album Art",
                                    subtitle = "Extract ID3 / FLAC / Vorbis cover art directly",
                                    checked = settings.preferEmbeddedArtwork,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(preferEmbeddedArtwork = v) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Parse Artist - Title from Filename",
                                    subtitle = "Smart fallback when audio tags are missing",
                                    checked = settings.parseFilenameMetadata,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(parseFilenameMetadata = v) } },
                                )
                            }
                        }

                        if (settings.safTreeUris.isNotEmpty()) {
                            item {
                                CategoryCardGroup {
                                    settings.safTreeUris.forEachIndexed { idx, uriStr ->
                                        if (idx > 0) SectionDivider()
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = uriStr.substringAfterLast("%3A").ifBlank { uriStr },
                                                style = MaterialTheme.typography.bodyMedium,
                                                modifier = Modifier.weight(1f),
                                            )
                                            IconButton(onClick = { onRemoveSafFolder(uriStr) }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove folder")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(onClick = onPickSafFolder, modifier = Modifier.weight(1f)) {
                                    Text("Add Folder")
                                }
                                OutlinedButton(onClick = onRescanLibrary, modifier = Modifier.weight(1f)) {
                                    Text("Rescan Now")
                                }
                            }
                        }

                        item {
                            CategoryResetCard(
                                label = "Reset Library Preferences to Defaults",
                                onClick = { pendingReset = CategoryResetTarget.LIBRARY },
                            )
                        }
                    }

                    SettingsCategory.LOOK_FEEL -> {
                        item {
                            CategoryCardGroup {
                                SettingChoiceItem(
                                    title = "Theme",
                                    subtitle = "Surface palette across Sondra",
                                    selectedValue = settings.themeMode.displayName,
                                    options = ThemeMode.entries.map { it.displayName to it },
                                    onSelect = { m -> onUpdateAppSettings { it.copy(themeMode = m) } },
                                )
                                SectionDivider()
                                SettingChoiceItem(
                                    title = "Accent Color",
                                    subtitle = "Primary studio highlight",
                                    selectedValue = settings.accentPalette.displayName,
                                    options = AccentPalette.entries.map { it.displayName to it },
                                    onSelect = { p -> onUpdateAppSettings { it.copy(accentPalette = p) } },
                                )
                                SectionDivider()
                                SettingChoiceItem(
                                    title = "Now Playing Cover Art Style",
                                    subtitle = "Artwork frame geometry",
                                    selectedValue = settings.coverArtStyle.displayName,
                                    options = CoverArtStyle.entries.map { it.displayName to it },
                                    onSelect = { c -> onUpdateAppSettings { it.copy(coverArtStyle = c) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Mini-Player Swipe to Skip",
                                    subtitle = "Swipe horizontally on mini-player to switch tracks",
                                    checked = settings.miniPlayerSwipeSkip,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(miniPlayerSwipeSkip = v) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Show Technical Format Badges",
                                    subtitle = "Display FLAC · kHz · bit-depth on track rows",
                                    checked = settings.showTechnicalBadges,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(showTechnicalBadges = v) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Compact Track Rows",
                                    subtitle = "Higher list density for large libraries",
                                    checked = settings.compactTrackRows,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(compactTrackRows = v) } },
                                )
                                SectionDivider()
                                SettingSwitchItem(
                                    title = "Keep Screen On in Now Playing",
                                    subtitle = "Keep display awake while viewing Now Playing",
                                    checked = settings.keepScreenOnNowPlaying,
                                    onCheckedChange = { v -> onUpdateAppSettings { it.copy(keepScreenOnNowPlaying = v) } },
                                )
                            }
                        }
                        item {
                            CategoryResetCard(
                                label = "Reset Look & Feel to Defaults",
                                onClick = { pendingReset = CategoryResetTarget.LOOK_FEEL },
                            )
                        }
                    }

                    SettingsCategory.BACKUP_RESET -> {
                        item {
                            CategoryCardGroup {
                                SettingActionItem(
                                    title = "Export Settings Backup",
                                    subtitle = "Save all Sondra settings, EQ presets & DSP tuning to a JSON file",
                                    onClick = onExportBackup,
                                )
                                SectionDivider()
                                SettingActionItem(
                                    title = "Import Settings Backup",
                                    subtitle = "Restore all Sondra settings & DSP curves from a saved JSON backup",
                                    onClick = onImportBackup,
                                )
                                SectionDivider()
                                SettingActionItem(
                                    title = "Clear Embedded Album Art Cache",
                                    subtitle = "Delete cached artwork thumbnails and rescan library",
                                    onClick = onClearArtCache,
                                )
                                SectionDivider()
                                SettingActionItem(
                                    title = "Factory Reset All Settings",
                                    subtitle = "Erase all preferences across every category and restore defaults",
                                    isDestructive = true,
                                    onClick = { pendingReset = CategoryResetTarget.FACTORY_ALL },
                                )
                            }
                        }
                    }

                    SettingsCategory.ABOUT -> {
                        item {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(150.dp)
                                            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.img_studio_banner),
                                            contentDescription = "Sondra mastering studio banner",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(Color.Transparent, Color(0xE00A0C11))
                                                    )
                                                )
                                        )
                                        Column(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(16.dp)
                                        ) {
                                            Text(
                                                text = "Sondra",
                                                style = MaterialTheme.typography.headlineMedium,
                                                color = Color.White,
                                            )
                                            Text(
                                                text = "Version ${BuildConfig.APP_VERSION_NAME} (Build ${BuildConfig.APP_VERSION_CODE}) · ${BuildConfig.DEVELOPER_NAME}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color(0xFFFFD166),
                                            )
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Rounded.VerifiedUser,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "100% Offline · Zero Network Permissions · R8 Release",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.secondary,
                                            )
                                        }
                                        Text(
                                            text = "Package: ${BuildConfig.APPLICATION_ID}\nDeveloper: ${BuildConfig.DEVELOPER_NAME}\nEngine: Media3 + Nextlib FFmpeg + 32-Bit Float DSP",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            CategoryCardGroup {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text("Changelog", style = MaterialTheme.typography.titleLarge)
                                    SondraReleaseHistory.entries.forEach { entry ->
                                        Text(
                                            text = "v${entry.version} — ${entry.title}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        entry.highlights.forEach { bullet ->
                                            Text(
                                                text = "• $bullet",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingReset?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingReset = null },
            title = { Text(action.title) },
            text = { Text(action.message) },
            confirmButton = {
                TextButton(onClick = {
                    when (action) {
                        CategoryResetTarget.AUDIO_ENGINE -> onResetAudioEngine()
                        CategoryResetTarget.DSP -> onResetDsp()
                        CategoryResetTarget.PLAYBACK -> onResetPlayback()
                        CategoryResetTarget.HEADSET -> onResetHeadsetAndMedia()
                        CategoryResetTarget.LIBRARY -> onResetLibraryPreferences()
                        CategoryResetTarget.LOOK_FEEL -> onResetLookAndFeel()
                        CategoryResetTarget.FACTORY_ALL -> onResetAllSettings()
                    }
                    pendingReset = null
                }) { Text("Restore") }
            },
            dismissButton = {
                TextButton(onClick = { pendingReset = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SectionHeaderLabel(title: String) {
    Text(
        text = title.uppercase(Locale.US),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 2.dp),
    )
}

@Composable
private fun HardwareSignalChainCard(snapshot: HardwareOutputSnapshot) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hardware_signal_chain_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "LIVE OUTPUT SIGNAL CHAIN",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = snapshot.activeDeviceName,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = snapshot.activeDeviceType,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (snapshot.bitPerfectActive) {
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                ) {
                    Text(
                        text = when {
                            snapshot.bitPerfectActive -> "BIT-PERFECT"
                            snapshot.bitPerfectSupported -> "USB DAC READY"
                            else -> "${snapshot.nativeHalRateHz / 1000} kHz HAL"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (snapshot.bitPerfectActive) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                thickness = 0.75.dp,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Hardware Track Format",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${String.format(Locale.US, "%.1f", snapshot.negotiatedRateHz / 1000f)} kHz · ${snapshot.negotiatedFormatLabel}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "AudioTrack Mode",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (snapshot.negotiatedBufferFrames > 0) {
                            "${snapshot.negotiatedPerfMode} · ${snapshot.negotiatedBufferFrames} fr"
                        } else {
                            snapshot.negotiatedPerfMode
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            if (snapshot.deviceSupportedRatesHz.isNotEmpty() || snapshot.deviceSupportedEncodings.isNotEmpty()) {
                val ratesText = snapshot.deviceSupportedRatesHz
                    .joinToString(" / ") { if (it % 1000 == 0) "${it / 1000}k" else String.format(Locale.US, "%.1fk", it / 1000f) }
                val encText = snapshot.deviceSupportedEncodings.joinToString(" · ")
                Text(
                    text = listOfNotNull(
                        ratesText.takeIf { it.isNotBlank() }?.let { "DAC Rates: $it" },
                        encText.takeIf { it.isNotBlank() },
                    ).joinToString("  |  "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CategoryCardGroup(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column { content() }
    }
}

@Composable
private fun CategoryResetCard(
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.RestartAlt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        thickness = 0.75.dp,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun CategoryListItem(
    category: SettingsCategory,
    summary: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("settings_category_${category.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = category.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(category.title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingActionItem(
    title: String,
    subtitle: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun <T> SettingChoiceItem(
    title: String,
    subtitle: String,
    selectedValue: String,
    options: List<Pair<String, T>>,
    onSelect: (T) -> Unit,
) {
    var openDialog by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { openDialog = true }
            .padding(horizontal = 16.dp, vertical = 14.dp),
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
        Text(
            text = selectedValue,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }

    if (openDialog) {
        AlertDialog(
            onDismissRequest = { openDialog = false },
            title = { Text(title) },
            text = {
                Column {
                    options.forEach { (label, value) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelect(value)
                                    openDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = label == selectedValue,
                                onClick = {
                                    onSelect(value)
                                    openDialog = false
                                },
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { openDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SettingSwitchItem(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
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
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
        )
    }
}

@Composable
private fun SettingSliderItem(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
        )
    }
}
