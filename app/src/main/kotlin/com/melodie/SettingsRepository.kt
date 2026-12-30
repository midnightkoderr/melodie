package app.melodie

import android.content.Context
import android.util.Log
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import kotlin.math.roundToInt

val CARRIER_RANGE = 100f..500f
val BEAT_RANGE = 0.5f..40f
val FREQUENCY_RANGE = 20f..20_000f
val SWEEP_SECONDS_RANGE = 1f..60f
const val DEFAULT_AMBIENT_VOLUME = 0.5f

/** All are shorter than the shortest sleep timer. */
val TIMER_FADE_SECONDS = listOf(30, 60, 300)

/** HEADPHONES is a true binaural beat. SPEAKER is one pulsing tone, which needs no headphones. */
enum class ToneMode { HEADPHONES, SPEAKER }

/** The volume is kept while a sound is off, so that switching it back on restores its level. */
data class AmbientLevel(val enabled: Boolean, val volume: Float)

/**
 * Everything that is heard. Only one kind of sound is on at a time: the binaural beat, the noise, the
 * frequency tone or the ambient sounds. Use the with... functions to switch sounds on, since they keep to that rule.
 */
data class Mix(
    val toneEnabled: Boolean = true,
    val carrierHz: Float = 200f,
    val beatHz: Float = 6f,
    val toneVolume: Float = 0.5f,
    val toneMode: ToneMode = ToneMode.HEADPHONES,
    val noiseType: NoiseType = NoiseType.OFF,
    val noiseVolume: Float = 0.4f,
    val noiseWarmth: Float = 0f,
    val frequency: FrequencyTone = FrequencyTone(),
    val ambient: Map<String, AmbientLevel> = emptyMap(),
) {
    val audibleAmbient: Map<String, Float>
        get() = ambient.filterValues { it.enabled && it.volume > 0f }.mapValues { it.value.volume }

    val hasSynth: Boolean
        get() = (toneEnabled && toneVolume > 0f) || (noiseType != NoiseType.OFF && noiseVolume > 0f) ||
            (frequency.enabled && frequency.volume > 0f)

    val isEverythingOff: Boolean
        get() = !toneEnabled && noiseType == NoiseType.OFF && !frequency.enabled &&
            ambient.values.none { it.enabled }

    fun withTone(enabled: Boolean): Mix =
        if (enabled) silenced().copy(toneEnabled = true) else copy(toneEnabled = false)

    fun withNoise(type: NoiseType): Mix =
        if (type != NoiseType.OFF) silenced().copy(noiseType = type) else copy(noiseType = type)

    fun withFrequency(tone: FrequencyTone): Mix =
        if (tone.enabled) silenced().copy(frequency = tone) else copy(frequency = tone)

    /** Ambient sounds do play together with each other. */
    fun withAmbient(id: String, level: AmbientLevel): Mix {
        val changed = ambient + (id to level)
        return if (level.enabled) silenced().copy(ambient = changed) else copy(ambient = changed)
    }

    /** Repairs a mix from a file in which several kinds are on, keeping the most deliberate choice. */
    fun withOneKind(): Mix = when {
        ambient.values.any { it.enabled } -> silenced().copy(ambient = ambient)
        noiseType != NoiseType.OFF -> withNoise(noiseType)
        frequency.enabled -> withFrequency(frequency)
        else -> this
    }

    private fun silenced() = copy(
        toneEnabled = false,
        noiseType = NoiseType.OFF,
        frequency = frequency.copy(enabled = false),
        ambient = ambient.mapValues { it.value.copy(enabled = false) },
    )
}

data class SavedMix(val name: String, val mix: Mix)

data class AppSettings(
    val mix: Mix = Mix(),
    val savedMixes: List<SavedMix> = emptyList(),
    val haptics: Boolean = true,
    val playAlongside: Boolean = false,
    val timerFadeSeconds: Int = TIMER_FADE_SECONDS.first(),
)

private val Context.dataStore by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** Single source of truth for settings. Changes apply in memory at once and reach the disk shortly after. */
class SettingsRepository(context: Context, scope: CoroutineScope) {
    private val dataStore = context.applicationContext.dataStore
    private val _settings = MutableStateFlow<AppSettings?>(null)

    /** Null until the stored settings have been read. */
    val settings: StateFlow<AppSettings?> = _settings.asStateFlow()

    init {
        scope.launch {
            _settings.value = load()
            @OptIn(FlowPreview::class)
            _settings.filterNotNull().drop(1).debounce(300).collect(::save)
        }
    }

    fun update(transform: (AppSettings) -> AppSettings) = _settings.update { it?.let(transform) }

    private suspend fun load(): AppSettings = try {
        dataStore.data.first()[KEY]?.let(SettingsJson::decode) ?: AppSettings()
    } catch (e: IOException) {
        Log.e(TAG, "Could not read settings", e)
        AppSettings()
    } catch (e: JSONException) {
        Log.e(TAG, "Stored settings are damaged", e)
        AppSettings()
    }

    private suspend fun save(settings: AppSettings) {
        try {
            dataStore.edit { it[KEY] = SettingsJson.encode(settings) }
        } catch (e: IOException) {
            Log.e(TAG, "Could not save settings", e)
        }
    }

    private companion object {
        const val TAG = "SettingsRepository"
        val KEY = stringPreferencesKey("settings_json")
    }
}

/** One JSON format for both the local store and the backup files. */
object SettingsJson {
    private const val APP = "melodie"
    private const val VERSION = 1
    private const val MAX_NAME_LENGTH = 40

    fun encode(settings: AppSettings): String = JSONObject()
        .put("app", APP)
        .put("version", VERSION)
        .put("haptics", settings.haptics)
        .put("playAlongside", settings.playAlongside)
        .put("timerFadeSeconds", settings.timerFadeSeconds)
        .put("current", encodeMix(settings.mix))
        .put(
            "savedMixes",
            JSONArray().apply {
                settings.savedMixes.forEach { put(JSONObject().put("name", it.name).put("mix", encodeMix(it.mix))) }
            },
        )
        .toString(2)

    /**
     * Reads a backup. Values out of range are clamped and unknown sounds are skipped, since the file
     * may have been edited by hand.
     *
     * @throws JSONException if this is not a Melodie backup that this version understands.
     */
    fun decode(text: String): AppSettings {
        val root = JSONObject(text)
        if (root.optString("app") != APP) throw JSONException("Not a Melodie backup")
        if (root.optInt("version") !in 1..VERSION) throw JSONException("Unsupported backup version")

        val saved = root.optJSONArray("savedMixes") ?: JSONArray()
        return AppSettings(
            mix = decodeMix(root.getJSONObject("current")),
            savedMixes = (0 until saved.length()).map { index ->
                val entry = saved.getJSONObject(index)
                SavedMix(cleanName(entry.getString("name")), decodeMix(entry.getJSONObject("mix")))
            }.filter { it.name.isNotEmpty() }.distinctBy { it.name },
            haptics = root.optBoolean("haptics", true),
            playAlongside = root.optBoolean("playAlongside", false),
            timerFadeSeconds = root.optInt("timerFadeSeconds").takeIf { it in TIMER_FADE_SECONDS }
                ?: TIMER_FADE_SECONDS.first(),
        )
    }

    fun cleanName(name: String): String = name.trim().take(MAX_NAME_LENGTH).trim()

    private fun encodeMix(mix: Mix) = JSONObject()
        .put("toneEnabled", mix.toneEnabled)
        .put("carrierHz", rounded(mix.carrierHz))
        .put("beatHz", rounded(mix.beatHz))
        .put("toneVolume", rounded(mix.toneVolume))
        .put("toneMode", mix.toneMode.name.lowercase())
        .put("noiseType", mix.noiseType.name.lowercase())
        .put("noiseVolume", rounded(mix.noiseVolume))
        .put("noiseWarmth", rounded(mix.noiseWarmth))
        .put(
            "frequency",
            JSONObject()
                .put("enabled", mix.frequency.enabled)
                .put("hz", rounded(mix.frequency.hz))
                .put("volume", rounded(mix.frequency.volume))
                .put("waveform", mix.frequency.waveform.name.lowercase())
                .put("sweep", mix.frequency.sweep)
                .put("sweepEndHz", rounded(mix.frequency.sweepEndHz))
                .put("sweepSeconds", rounded(mix.frequency.sweepSeconds))
                .put("pulse", mix.frequency.pulse)
                .put("pulseHz", rounded(mix.frequency.pulseHz)),
        )
        .put(
            "ambient",
            JSONObject().apply {
                mix.ambient.toSortedMap().forEach { (id, level) ->
                    put(id, JSONObject().put("enabled", level.enabled).put("volume", rounded(level.volume)))
                }
            },
        )

    private fun decodeMix(json: JSONObject): Mix {
        val defaults = Mix()
        val ambient = json.optJSONObject("ambient") ?: JSONObject()
        return Mix(
            toneEnabled = json.optBoolean("toneEnabled", defaults.toneEnabled),
            carrierHz = json.float("carrierHz", defaults.carrierHz, CARRIER_RANGE),
            beatHz = json.float("beatHz", defaults.beatHz, BEAT_RANGE),
            toneVolume = json.float("toneVolume", defaults.toneVolume, 0f..1f),
            toneMode = ToneMode.entries.find { it.name.equals(json.optString("toneMode"), ignoreCase = true) }
                ?: defaults.toneMode,
            noiseType = NoiseType.entries.find { it.name.equals(json.optString("noiseType"), ignoreCase = true) }
                ?: defaults.noiseType,
            noiseVolume = json.float("noiseVolume", defaults.noiseVolume, 0f..1f),
            noiseWarmth = json.float("noiseWarmth", defaults.noiseWarmth, 0f..1f),
            frequency = decodeFrequency(json.optJSONObject("frequency") ?: JSONObject()),
            ambient = ambient.keys().asSequence().filter { it in SoundCatalog.byId }.associateWith { id ->
                val level = ambient.getJSONObject(id)
                AmbientLevel(level.optBoolean("enabled"), level.float("volume", DEFAULT_AMBIENT_VOLUME, 0f..1f))
            },
        ).withOneKind()
    }

    private fun decodeFrequency(json: JSONObject): FrequencyTone {
        val defaults = FrequencyTone()
        return FrequencyTone(
            enabled = json.optBoolean("enabled"),
            hz = json.float("hz", defaults.hz, FREQUENCY_RANGE),
            volume = json.float("volume", defaults.volume, 0f..1f),
            waveform = Waveform.entries.find { it.name.equals(json.optString("waveform"), ignoreCase = true) }
                ?: defaults.waveform,
            sweep = json.optBoolean("sweep"),
            sweepEndHz = json.float("sweepEndHz", defaults.sweepEndHz, FREQUENCY_RANGE),
            sweepSeconds = json.float("sweepSeconds", defaults.sweepSeconds, SWEEP_SECONDS_RANGE),
            pulse = json.optBoolean("pulse"),
            pulseHz = json.float("pulseHz", defaults.pulseHz, BEAT_RANGE),
        )
    }

    private fun JSONObject.float(key: String, default: Float, range: ClosedFloatingPointRange<Float>): Float {
        val value = optDouble(key, default.toDouble()).toFloat()
        return if (value.isNaN()) default else value.coerceIn(range)
    }

    /** Keeps the file readable: 0.6 instead of 0.6000000238418579. */
    private fun rounded(value: Float): Double = (value * 1000).roundToInt() / 1000.0
}
