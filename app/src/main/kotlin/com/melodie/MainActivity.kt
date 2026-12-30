package com.melodie

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.graphics.Color.TRANSPARENT
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(TRANSPARENT), SystemBarStyle.dark(TRANSPARENT))
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = OledColors) { MelodieScreen() }
        }
    }
}

// region Theme

private val Indigo = Color(0xFF9FA8FF)
private val Teal = Color(0xFF6FD6CA)
private val TrackGray = Color(0xFF3A3A42)

private val OledColors = darkColorScheme(
    primary = Indigo,
    onPrimary = Color(0xFF10163F),
    primaryContainer = Color(0xFF2B3270),
    onPrimaryContainer = Color(0xFFDFE1FF),
    secondary = Teal,
    onSecondary = Color(0xFF00302B),
    secondaryContainer = Color(0xFF14403B),
    onSecondaryContainer = Color(0xFFB9F2EA),
    background = Color.Black,
    onBackground = Color(0xFFE4E4EA),
    surface = Color.Black,
    onSurface = Color(0xFFE4E4EA),
    surfaceVariant = Color(0xFF26262B),
    onSurfaceVariant = Color(0xFFA5A5B0),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF121215),
    surfaceContainer = Color(0xFF0B0B0D),
    surfaceContainerHigh = Color(0xFF1A1A1E),
    surfaceContainerHighest = Color(0xFF222227),
    outline = Color(0xFF55555F),
    outlineVariant = Color(0xFF2C2C32),
)

// endregion

private enum class Tab(val label: String, val icon: Int) {
    TONES("Tones", R.drawable.ic_graphic_eq),
    FREQUENCY("Frequency", R.drawable.ic_airwave),
    AMBIENT("Ambient", R.drawable.ic_waves),
    SETTINGS("Settings", R.drawable.ic_settings),
}

private class Brainwave(val name: String, val hz: Float, val description: String)

private val Brainwaves = listOf(
    Brainwave("Delta", 2f, "Deep Sleep & Recovery"),
    Brainwave("Theta", 6f, "Meditation & Creativity"),
    Brainwave("Schumann", 7.83f, "Popular for Grounding & Relaxation"),
    Brainwave("Alpha", 10f, "Calm Focus & Relaxation"),
    Brainwave("SMR", 14f, "Calm, Steady Focus"),
    Brainwave("Beta", 18f, "Active Concentration"),
    Brainwave("Gamma", 40f, "Peak Alertness"),
)

private val TimerOptions = listOf(0, 15, 30, 45, 60)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MelodieScreen(viewModel: MainViewModel = viewModel()) {
    val settings = viewModel.settings.collectAsStateWithLifecycle().value ?: return
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val pendingImport by viewModel.pendingImport.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableStateOf(Tab.TONES) }
    var showTimer by rememberSaveable { mutableStateOf(false) }
    var showCredits by rememberSaveable { mutableStateOf(false) }
    var showSaveMix by rememberSaveable { mutableStateOf(false) }
    var mixToDelete by remember { mutableStateOf<SavedMix?>(null) }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(it) } }

    val play = rememberPlayAction(viewModel::play)

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Melodie") },
                actions = {
                    if (tab != Tab.SETTINGS) {
                        IconButton(onClick = { showSaveMix = true }) {
                            Icon(painterResource(R.drawable.ic_bookmark_add), contentDescription = "Save mix")
                        }
                    }
                    TimerButton(playback) { showTimer = true }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Black),
            )
        },
        bottomBar = {
            Column {
                // Also shown for a selection that is stopped, since tapping it again would switch it off.
                if (playback.isActive || !settings.mix.isEverythingOff) {
                    NowPlayingBar(settings, playback, play, viewModel::pause, viewModel::stop)
                }
                NavigationBar(containerColor = Color.Black) {
                    Tab.entries.forEach {
                        NavigationBarItem(
                            selected = tab == it,
                            onClick = { tab = it },
                            icon = { Icon(painterResource(it.icon), contentDescription = null) },
                            label = { Text(it.label) },
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                Tab.TONES -> TonesTab(settings, viewModel, playback.isPlaying, play, onDeleteMix = { mixToDelete = it })
                Tab.FREQUENCY -> FrequencyTab(settings.mix.frequency, viewModel::updateFrequency, play)
                Tab.AMBIENT -> AmbientTab(settings, viewModel, play, onDeleteMix = { mixToDelete = it })
                Tab.SETTINGS -> SettingsTab(settings, viewModel, onShowCredits = { showCredits = true })
            }
        }
    }

    if (showTimer) TimerSheet(playback, settings.timerFadeSeconds, viewModel::setTimer) { showTimer = false }
    if (showCredits) CreditsSheet { showCredits = false }
    if (showSaveMix) {
        SaveMixDialog(settings.savedMixes, viewModel::saveMix) { showSaveMix = false }
    }
    mixToDelete?.let { saved ->
        ConfirmDialog(
            title = "Delete \"${saved.name}\"?",
            text = "This saved mix will be removed.",
            confirm = "Delete",
            onConfirm = { viewModel.deleteMix(saved) },
            onDismiss = { mixToDelete = null },
        )
    }
    pendingImport?.let { backup ->
        ConfirmDialog(
            title = "Restore backup?",
            text = "The backup has ${backup.savedMixes.size} saved mixes. It replaces your current settings " +
                "and your ${settings.savedMixes.size} saved mixes.",
            confirm = "Restore",
            onConfirm = viewModel::confirmImport,
            onDismiss = viewModel::cancelImport,
        )
    }
}

/** Asks for the notification permission on the first play. Playback starts whatever the answer is. */
@Composable
private fun rememberPlayAction(play: () -> Unit): () -> Unit {
    val context = LocalContext.current
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { play() }
    return {
        val mustAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !asked &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (mustAsk) {
            asked = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            play()
        }
    }
}

/** Sits above the tabs, so that it never covers a control. */
@Composable
private fun NowPlayingBar(
    settings: AppSettings,
    playback: PlaybackState,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(start = 20.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                describe(settings.mix),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                when {
                    playback.isPlaying -> "Playing"
                    playback.isActive -> "Paused"
                    else -> "Ready to play"
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (playback.isActive) {
            IconButton(onClick = onStop) {
                Icon(painterResource(R.drawable.ic_stop), contentDescription = "Stop")
            }
        }
        PlayPauseButton(playback.isPlaying, settings.haptics, onClick = if (playback.isPlaying) onPause else onPlay)
    }
}

/** A circle while paused and a rounded square while playing, so that the state shows at a glance. */
@Composable
private fun PlayPauseButton(isPlaying: Boolean, vibrate: Boolean, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val interactions = remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) 0.9f else 1f, label = "press")
    val corner by animateDpAsState(if (isPlaying) 16.dp else 26.dp, label = "shape")

    FilledIconButton(
        onClick = {
            if (vibrate) haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
            onClick()
        },
        modifier = Modifier.size(52.dp).graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        shape = RoundedCornerShape(corner),
        interactionSource = interactions,
    ) {
        AnimatedContent(
            targetState = isPlaying,
            transitionSpec = {
                (fadeIn() + scaleIn(initialScale = 0.6f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.6f))
            },
            label = "icon",
        ) { playing ->
            Icon(
                painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow),
                contentDescription = if (playing) "Pause" else "Play",
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

private fun describe(mix: Mix): String {
    val ambient = SoundCatalog.sounds.filter { mix.ambient[it.id]?.enabled == true }
    return when {
        mix.toneEnabled -> "${findBrainwave(mix.beatHz)?.name ?: "Binaural beat"} · ${formatHz(mix.beatHz)}"
        mix.noiseType != NoiseType.OFF -> "${noiseName(mix.noiseType)} noise"
        mix.frequency.enabled && mix.frequency.sweep ->
            "Sweep · ${formatHz(mix.frequency.hz)} to ${formatHz(mix.frequency.sweepEndHz)}"
        mix.frequency.enabled -> "${waveformName(mix.frequency.waveform)} · ${formatHz(mix.frequency.hz)}"
        ambient.isNotEmpty() -> ambient.joinToString(" + ") { it.name }
        else -> "Nothing selected"
    }
}

private fun findBrainwave(hz: Float): Brainwave? = Brainwaves.find { abs(it.hz - hz) < 0.05f }

private fun noiseName(type: NoiseType): String = type.name.lowercase().replaceFirstChar(Char::uppercase)

// region Tones

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun TonesTab(
    settings: AppSettings,
    viewModel: MainViewModel,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onDeleteMix: (SavedMix) -> Unit,
) {
    val mix = settings.mix
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SavedMixRow(settings, { viewModel.loadMix(it); onPlay() }, onDeleteMix)

        Section(
            "Binaural beat",
            trailing = {
                Switch(
                    checked = mix.toneEnabled,
                    onCheckedChange = {
                        viewModel.setToneEnabled(it)
                        if (it) onPlay()
                    },
                    modifier = Modifier.semantics { contentDescription = "Binaural beat" },
                )
            },
        ) {
            val selected = findBrainwave(mix.beatHz)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Brainwaves.forEach {
                    val isSelected = mix.toneEnabled && it == selected
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            // A second tap stops the beat. It stays selected, so a third tap resumes it.
                            if (isSelected && isPlaying) {
                                viewModel.pause()
                            } else {
                                viewModel.selectBrainwave(it.hz)
                                onPlay()
                            }
                        },
                        label = { Text("${it.name} · ${formatHz(it.hz)}") },
                    )
                }
            }
            Text(
                selected?.description ?: "Custom beat",
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(12.dp))
            LabeledSlider("Beat frequency", formatHz(mix.beatHz), mix.beatHz, BEAT_RANGE, mix.toneEnabled) {
                viewModel.setBeat((it * 2).roundToInt() / 2f)
            }
            LabeledSlider("Carrier frequency", formatHz(mix.carrierHz), mix.carrierHz, CARRIER_RANGE, mix.toneEnabled) {
                viewModel.setCarrier(it.roundToInt().toFloat())
            }
            LabeledSlider(
                "Volume",
                formatPercent(mix.toneVolume),
                mix.toneVolume,
                0f..1f,
                enabled = mix.toneEnabled,
                onChange = viewModel::setToneVolume,
            )
            Spacer(Modifier.height(8.dp))
            ToneModeSetting(mix.toneMode, viewModel::setToneMode)
        }

        Section("Background noise") {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                NoiseType.entries.forEachIndexed { index, type ->
                    SegmentedButton(
                        selected = mix.noiseType == type,
                        onClick = {
                            viewModel.setNoiseType(type)
                            if (type != NoiseType.OFF) onPlay()
                        },
                        shape = SegmentedButtonDefaults.itemShape(index, NoiseType.entries.size),
                    ) {
                        Text(noiseName(type))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            LabeledSlider(
                "Volume",
                formatPercent(mix.noiseVolume),
                mix.noiseVolume,
                0f..1f,
                enabled = mix.noiseType != NoiseType.OFF,
                onChange = viewModel::setNoiseVolume,
            )
            LabeledSlider(
                "Warmth",
                if (mix.noiseWarmth == 0f) "Bright" else formatPercent(mix.noiseWarmth),
                mix.noiseWarmth,
                0f..1f,
                enabled = mix.noiseType != NoiseType.OFF,
                onChange = viewModel::setNoiseWarmth,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToneModeSetting(mode: ToneMode, onSelect: (ToneMode) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        ToneMode.entries.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == mode,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, ToneMode.entries.size),
            ) {
                Text(if (option == ToneMode.HEADPHONES) "Headphones" else "Speaker")
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    when (mode) {
        ToneMode.HEADPHONES -> Badge(R.drawable.ic_headphones, "Headphones required for binaural effect")
        ToneMode.SPEAKER -> Badge(R.drawable.ic_volume_up, "Pulsing tone, works without headphones")
    }
}

@Composable
private fun Badge(icon: Int, text: String) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Icon(painterResource(icon), null, Modifier.size(16.dp), tint = color)
        Text(text, color = color, style = MaterialTheme.typography.labelMedium)
    }
}

// endregion

// region Frequency

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FrequencyTab(
    tone: FrequencyTone,
    onUpdate: ((FrequencyTone) -> FrequencyTone) -> Unit,
    onPlay: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Section(
            "Tone",
            trailing = {
                Switch(
                    checked = tone.enabled,
                    onCheckedChange = { enabled ->
                        onUpdate { it.copy(enabled = enabled) }
                        if (enabled) onPlay()
                    },
                    modifier = Modifier.semantics { contentDescription = "Tone" },
                )
            },
        ) {
            Text(
                formatHz(tone.hz),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.displayMedium,
            )
            FrequencyField { hz ->
                onUpdate { it.copy(enabled = true, hz = hz) }
                onPlay()
            }
            Spacer(Modifier.height(12.dp))
            PitchSlider(if (tone.sweep) "Start" else "Frequency", tone.hz) { hz -> onUpdate { it.copy(hz = hz) } }
            LabeledSlider("Volume", formatPercent(tone.volume), tone.volume, 0f..1f) { volume ->
                onUpdate { it.copy(volume = volume) }
            }
            Text(
                "Start quietly. High tones can harm your ears before they sound loud.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Section("Waveform") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Waveform.entries.forEach { waveform ->
                    FilterChip(
                        selected = tone.waveform == waveform,
                        onClick = { onUpdate { it.copy(waveform = waveform) } },
                        label = { Text(waveformName(waveform)) },
                    )
                }
            }
        }

        Section(
            "Sweep",
            trailing = {
                Switch(
                    checked = tone.sweep,
                    onCheckedChange = { sweep -> onUpdate { it.copy(sweep = sweep) } },
                    modifier = Modifier.semantics { contentDescription = "Sweep" },
                )
            },
        ) {
            if (tone.sweep) {
                PitchSlider("End", tone.sweepEndHz) { hz -> onUpdate { it.copy(sweepEndHz = hz) } }
                LabeledSlider(
                    "Time each way",
                    "${tone.sweepSeconds.roundToInt()} s",
                    tone.sweepSeconds,
                    SWEEP_SECONDS_RANGE,
                ) { seconds -> onUpdate { it.copy(sweepSeconds = seconds.roundToInt().toFloat()) } }
            } else {
                SectionHint("Glides between two frequencies and back")
            }
        }

        Section(
            "Pulse",
            trailing = {
                Switch(
                    checked = tone.pulse,
                    onCheckedChange = { pulse -> onUpdate { it.copy(pulse = pulse) } },
                    modifier = Modifier.semantics { contentDescription = "Pulse" },
                )
            },
        ) {
            if (tone.pulse) {
                LabeledSlider("Pulses per second", formatHz(tone.pulseHz), tone.pulseHz, BEAT_RANGE) { hz ->
                    onUpdate { it.copy(pulseHz = (hz * 2).roundToInt() / 2f) }
                }
            } else {
                SectionHint("Turns the tone up and down in an even rhythm (isochronic)")
            }
        }
    }
}

@Composable
private fun SectionHint(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
}

/** Plays the typed frequency as soon as it is confirmed. */
@Composable
private fun FrequencyField(onSubmit: (Float) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val hz = text.trim().replace(',', '.').toFloatOrNull()?.takeIf { it in FREQUENCY_RANGE }
    val submit = {
        if (hz != null) {
            onSubmit(hz)
            text = ""
            focus.clearFocus()
        }
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it.take(8) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Type a frequency in Hz") },
        singleLine = true,
        isError = text.isNotBlank() && hz == null,
        supportingText = { Text("From 20 to 20,000 Hz") },
        trailingIcon = {
            TextButton(onClick = submit, enabled = hz != null) { Text("Play") }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { submit() }),
    )
}

/** Moves evenly in octaves, since most of a plain 20 to 20,000 Hz slider would be very high tones. */
@Composable
private fun PitchSlider(label: String, hz: Float, onChange: (Float) -> Unit) {
    val octaves = log2(FREQUENCY_RANGE.endInclusive / FREQUENCY_RANGE.start)
    LabeledSlider(label, formatHz(hz), log2(hz / FREQUENCY_RANGE.start) / octaves, 0f..1f) { position ->
        val exact = FREQUENCY_RANGE.start * 2f.pow(position * octaves)
        val precision = if (exact < 1000) 1 else 10
        onChange(((exact / precision).roundToInt() * precision).toFloat().coerceIn(FREQUENCY_RANGE))
    }
}

private fun waveformName(waveform: Waveform): String =
    waveform.name.lowercase().replaceFirstChar(Char::uppercase)

// endregion

// region Ambient

@Composable
private fun AmbientTab(
    settings: AppSettings,
    viewModel: MainViewModel,
    onPlay: () -> Unit,
    onDeleteMix: (SavedMix) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        OnNowPanel(settings.mix, viewModel::setAmbientVolume, viewModel::toggleAmbient)
        LazyVerticalGrid(
            modifier = Modifier.weight(1f),
            columns = GridCells.Adaptive(minSize = 156.dp),
            contentPadding = ScreenPadding,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                SavedMixRow(settings, { viewModel.loadMix(it); onPlay() }, onDeleteMix)
            }
            SoundCatalog.groups.forEach { (group, sounds) ->
                item(key = group, span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        group,
                        Modifier.padding(top = 8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                items(sounds, key = { it.id }) { sound ->
                    val level = settings.mix.ambient[sound.id] ?: AmbientLevel(false, DEFAULT_AMBIENT_VOLUME)
                    SoundCard(
                        sound,
                        level,
                        onToggle = {
                            viewModel.toggleAmbient(sound.id)
                            if (!level.enabled) onPlay()
                        },
                    )
                }
            }
        }
    }
}

/** Stays above the scrolling grid, so that every volume is in reach wherever the sound itself is. */
@Composable
private fun OnNowPanel(mix: Mix, onVolume: (String, Float) -> Unit, onTurnOff: (String) -> Unit) {
    val active = SoundCatalog.sounds.filter { mix.ambient[it.id]?.enabled == true }
    Column(Modifier.fillMaxWidth().animateContentSize()) {
        if (active.isEmpty()) return@Column
        Column(
            Modifier
                .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 8.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(start = 16.dp, top = 12.dp, end = 4.dp, bottom = 4.dp),
        ) {
            Text("On now", style = MaterialTheme.typography.titleSmall)
            // Three and a half rows: the cut off one shows that there is more to scroll to.
            Column(Modifier.heightIn(max = 168.dp).verticalScroll(rememberScrollState())) {
                active.forEach { sound ->
                    key(sound.id) {
                        OnNowRow(
                            sound,
                            mix.ambient.getValue(sound.id).volume,
                            onVolume = { onVolume(sound.id, it) },
                            onTurnOff = { onTurnOff(sound.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnNowRow(sound: AmbientSound, volume: Float, onVolume: (Float) -> Unit, onTurnOff: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painterResource(sound.iconId),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.secondary,
        )
        Text(
            sound.name,
            Modifier.padding(horizontal = 10.dp).width(96.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
        )
        NeutralSlider(
            value = volume,
            onValueChange = onVolume,
            modifier = Modifier.weight(1f).semantics { contentDescription = "${sound.name} volume" },
        )
        IconButton(onClick = onTurnOff) {
            Icon(
                painterResource(R.drawable.ic_close),
                contentDescription = "Turn off ${sound.name}",
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun SoundCard(sound: AmbientSound, level: AmbientLevel, onToggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (level.enabled) colors.surfaceContainerHighest else colors.surfaceContainerLow,
        ),
    ) {
        Column(Modifier.toggleable(level.enabled, role = Role.Switch) { onToggle() }.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (level.enabled) colors.secondary else colors.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(sound.iconId),
                        contentDescription = null,
                        tint = if (level.enabled) colors.onSecondary else colors.onSurfaceVariant,
                    )
                }
                Column(Modifier.padding(start = 10.dp)) {
                    Text(
                        sound.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        if (level.enabled) formatPercent(level.volume) else "Off",
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

// endregion

// region Saved mixes

@Composable
private fun SavedMixRow(
    settings: AppSettings,
    onLoad: (SavedMix) -> Unit,
    onDelete: (SavedMix) -> Unit,
) {
    if (settings.savedMixes.isEmpty()) return
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        items(settings.savedMixes, key = { it.name }) { saved ->
            InputChip(
                selected = saved.mix == settings.mix,
                onClick = { onLoad(saved) },
                label = { Text(saved.name) },
                trailingIcon = {
                    Icon(
                        painterResource(R.drawable.ic_close),
                        contentDescription = "Delete ${saved.name}",
                        modifier = Modifier.size(18.dp).clip(CircleShape).clickable { onDelete(saved) },
                    )
                },
            )
        }
    }
}

@Composable
private fun SaveMixDialog(existing: List<SavedMix>, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val cleaned = SettingsJson.cleanName(name)
    val replaces = existing.any { it.name == cleaned }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save this mix") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
                supportingText = if (replaces) {
                    { Text("Replaces the saved mix of this name") }
                } else {
                    null
                },
            )
        },
        confirmButton = {
            TextButton(enabled = cleaned.isNotEmpty(), onClick = { onSave(name); onDismiss() }) {
                Text(if (replaces) "Replace" else "Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// endregion

// region Settings

@Composable
private fun SettingsTab(settings: AppSettings, viewModel: MainViewModel, onShowCredits: () -> Unit) {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    val exporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> uri?.let(viewModel::exportTo) }
    val importer = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(viewModel::readBackup) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Section("Playback") {
            SettingsSwitch(
                R.drawable.ic_podcasts,
                "Play alongside other apps",
                "Keep playing under a podcast or audiobook",
                settings.playAlongside,
                viewModel::setPlayAlongside,
            )
            TimerFadeSetting(settings.timerFadeSeconds, viewModel::setTimerFade)
            SettingsSwitch(
                R.drawable.ic_vibration,
                "Haptic feedback",
                "Vibrate lightly on play and pause",
                settings.haptics,
                viewModel::setHaptics,
            )
        }
        Section("Backup") {
            SettingsRow(R.drawable.ic_upload, "Export backup", "Save settings and mixes to a JSON file") {
                runCatchingNoActivity { exporter.launch("melodie-backup-${LocalDate.now()}.json") }
            }
            SettingsRow(R.drawable.ic_download, "Import backup", "Restore from a JSON file") {
                // Some file managers don't report JSON files as application/json.
                runCatchingNoActivity {
                    importer.launch(arrayOf("application/json", "text/*", "application/octet-stream"))
                }
            }
        }
        Section("About") {
            SettingsRow(R.drawable.ic_info, "Audio credits & FOSS licenses", "Sounds, libraries and source code", onShowCredits)
            Text(
                "Melodie works fully offline. It has no network permission and collects nothing.",
                Modifier.padding(top = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Version $version",
                Modifier.padding(top = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** A device can lack a file picker; pressing the button should then do nothing instead of crashing. */
private inline fun runCatchingNoActivity(block: () -> Unit) {
    try {
        block()
    } catch (_: ActivityNotFoundException) {
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimerFadeSetting(selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.padding(vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(
                painterResource(R.drawable.ic_bedtime),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column {
                Text("Sleep timer fade", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "How slowly the sound fades out at the end",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            TIMER_FADE_SECONDS.forEachIndexed { index, seconds ->
                SegmentedButton(
                    selected = seconds == selected,
                    onClick = { onSelect(seconds) },
                    shape = SegmentedButtonDefaults.itemShape(index, TIMER_FADE_SECONDS.size),
                ) {
                    Text(if (seconds < 60) "$seconds sec" else "${seconds / 60} min")
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitch(
    icon: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun SettingsRow(icon: Int, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreditsSheet(onDismiss: () -> Unit) {
    val links = LocalUriHandler.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
            item {
                CreditEntry(
                    "Melodie",
                    "Free software: you may use, study, share and change it. It comes with no warranty.",
                    "https://github.com/midnightkoderr/melodie",
                    "GNU General Public License v3",
                    "https://www.gnu.org/licenses/gpl-3.0.html",
                    links,
                )
                Text("Audio", Modifier.padding(top = 20.dp), style = MaterialTheme.typography.titleLarge)
                Text(
                    "All recordings were changed for Melodie: trimmed, matched in loudness, crossfaded into " +
                        "loops and converted to Opus. The adapted CC BY-SA sounds are shared under the same license.",
                    Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            items(SoundCatalog.sounds, key = { it.id }) { sound ->
                CreditEntry(
                    sound.name,
                    "${sound.title}, by ${sound.author}",
                    sound.sourceUrl,
                    sound.license.label,
                    sound.license.url,
                    links,
                )
            }
            item {
                Text("Software", Modifier.padding(top = 20.dp), style = MaterialTheme.typography.titleLarge)
            }
            items(ApacheCredits) { (name, url) ->
                CreditEntry(name, null, url, "Apache License 2.0", "https://www.apache.org/licenses/LICENSE-2.0", links)
            }
            item {
                CreditEntry(
                    "Protocol Buffers",
                    "Copyright 2008 Google Inc.",
                    "https://github.com/protocolbuffers/protobuf",
                    "BSD 3-Clause License",
                    "https://opensource.org/license/bsd-3-clause",
                    links,
                )
            }
        }
    }
}

private val ApacheCredits = listOf(
    "AndroidX, Jetpack Compose and Media3" to "https://github.com/androidx",
    "Kotlin and kotlinx.coroutines" to "https://github.com/JetBrains/kotlin",
    "Okio" to "https://github.com/square/okio",
    "Guava" to "https://github.com/google/guava",
    "Material Symbols icons" to "https://github.com/google/material-design-icons",
)

/** The links open in the browser, so they need no network permission. */
@Composable
private fun CreditEntry(
    title: String,
    details: String?,
    sourceUrl: String,
    license: String,
    licenseUrl: String?,
    links: UriHandler,
) {
    fun open(url: String) {
        try {
            links.openUri(url)
        } catch (_: IllegalArgumentException) { // No browser installed. The address is on screen anyway.
        }
    }
    Column(Modifier.padding(vertical = 10.dp)) {
        Text(title, fontWeight = FontWeight.Medium)
        details?.let {
            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            sourceUrl,
            Modifier.clickable { open(sourceUrl) }.padding(vertical = 4.dp),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            if (licenseUrl == null) license else "$license · $licenseUrl",
            if (licenseUrl == null) Modifier else Modifier.clickable { open(licenseUrl) }.padding(vertical = 4.dp),
            color = MaterialTheme.colorScheme.secondary,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    HorizontalDivider()
}

// endregion

// region Sleep timer

@Composable
private fun TimerButton(playback: PlaybackState, onClick: () -> Unit) {
    if (playback.timerMinutes == 0) {
        IconButton(onClick = onClick) {
            Icon(painterResource(R.drawable.ic_timer), contentDescription = "Sleep timer")
        }
    } else {
        TextButton(
            onClick = onClick,
            modifier = Modifier.semantics { stateDescription = "Sleep timer running" },
        ) {
            Icon(painterResource(R.drawable.ic_timer), contentDescription = "Sleep timer", Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(formatCountdown(playback.timerRemainingMs))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun TimerSheet(playback: PlaybackState, fadeSeconds: Int, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Sleep timer", style = MaterialTheme.typography.titleLarge)
            Text(
                if (playback.timerMinutes == 0) "Off" else formatCountdown(playback.timerRemainingMs),
                Modifier.padding(vertical = 16.dp),
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.displayMedium,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                TimerOptions.forEach { minutes ->
                    FilterChip(
                        selected = playback.timerMinutes == minutes,
                        onClick = { onSelect(minutes) },
                        label = { Text(if (minutes == 0) "Off" else "${minutes}m") },
                    )
                }
            }
            Text(
                "Runs while sound is playing and fades out over the last ${formatFade(fadeSeconds)}.",
                Modifier.padding(top = 12.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

// endregion

// region Shared pieces

private val ScreenPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp)

@Composable
private fun Section(
    title: String,
    trailing: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                trailing()
            }
            content()
        }
    }
}

/** The default inactive track has the color of selected buttons, which makes silent sliders look switched on. */
@Composable
private fun NeutralSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
) {
    val state = remember(valueRange) { SliderState(value, trackRange = valueRange) }
    state.value = value
    Slider(
        state = state,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        colors = SliderDefaults.colors(inactiveTrackColor = TrackGray),
    )
}

@Composable
private fun LabeledSlider(
    label: String,
    readout: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    onChange: (Float) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(readout, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
    }
    NeutralSlider(
        value = value,
        onValueChange = onChange,
        valueRange = range,
        enabled = enabled,
        modifier = Modifier.semantics { contentDescription = label },
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** At most two decimals and no trailing zeros: 10 Hz, 2.5 Hz, 7.83 Hz. */
private fun formatHz(hz: Float): String =
    NumberFormat.getNumberInstance().apply { maximumFractionDigits = 2 }.format(hz) + " Hz"

private fun formatFade(seconds: Int): String = when {
    seconds < 60 -> "$seconds seconds"
    seconds == 60 -> "minute"
    else -> "${seconds / 60} minutes"
}

private fun formatPercent(volume: Float): String = "${(volume * 100).roundToInt()}%"

/** Rounds up, so that the countdown starts at the full time and only shows 0:00 at the end. */
private fun formatCountdown(ms: Long): String {
    val seconds = (ms + 999) / 1000
    return String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60)
}

// endregion
