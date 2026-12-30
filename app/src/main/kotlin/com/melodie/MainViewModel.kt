package com.melodie

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.IOException

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as MelodieApp
    private val repository = app.repository
    private val playbackController = app.playback

    /** Null while loading. */
    val settings: StateFlow<AppSettings?> = repository.settings
    val playback: StateFlow<PlaybackState> = playbackController.state

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    /** A backup that was read successfully and waits for the user to confirm replacing everything. */
    private val _pendingImport = MutableStateFlow<AppSettings?>(null)
    val pendingImport: StateFlow<AppSettings?> = _pendingImport.asStateFlow()

    fun play() {
        if (playback.value.isPlaying) return
        val mix = settings.value?.mix ?: return
        if (!mix.hasSynth && mix.audibleAmbient.isEmpty()) {
            _messages.trySend("Turn on a sound and raise its volume first")
        } else {
            playbackController.play()
        }
    }

    fun pause() = playbackController.pause()
    fun stop() = playbackController.stop()
    fun setTimer(minutes: Int) = playbackController.setTimer(minutes)

    fun setCarrier(hz: Float) = updateMix { it.copy(carrierHz = hz.coerceIn(CARRIER_RANGE)) }
    fun setBeat(hz: Float) = updateMix { it.copy(beatHz = hz.coerceIn(BEAT_RANGE)) }
    fun setToneEnabled(enabled: Boolean) = updateMix { it.withTone(enabled) }

    /** Picking a preset also switches the binaural beat on. */
    fun selectBrainwave(hz: Float) = updateMix { it.copy(beatHz = hz.coerceIn(BEAT_RANGE)).withTone(true) }
    fun setToneVolume(volume: Float) = updateMix { it.copy(toneVolume = volume) }
    fun setToneMode(mode: ToneMode) = updateMix { it.copy(toneMode = mode) }
    fun setNoiseType(type: NoiseType) = updateMix { it.withNoise(type) }
    fun setNoiseVolume(volume: Float) = updateMix { it.copy(noiseVolume = volume) }

    fun setNoiseWarmth(warmth: Float) = updateMix { it.copy(noiseWarmth = warmth) }

    fun updateFrequency(transform: (FrequencyTone) -> FrequencyTone) =
        updateMix { it.withFrequency(transform(it.frequency)) }

    fun toggleAmbient(id: String) = updateMix { mix ->
        val level = mix.ambient[id]
        val toggled = when {
            level == null -> AmbientLevel(true, DEFAULT_AMBIENT_VOLUME)
            level.enabled -> level.copy(enabled = false)
            else -> AmbientLevel(true, if (level.volume > 0f) level.volume else DEFAULT_AMBIENT_VOLUME)
        }
        mix.withAmbient(id, toggled)
    }

    /** The sound stays on at zero, because its slider would disappear in the middle of a drag. */
    fun setAmbientVolume(id: String, volume: Float) = updateMix {
        it.withAmbient(id, AmbientLevel(enabled = true, volume = volume))
    }

    fun setHaptics(enabled: Boolean) = repository.update { it.copy(haptics = enabled) }

    fun setPlayAlongside(enabled: Boolean) = repository.update { it.copy(playAlongside = enabled) }

    fun setTimerFade(seconds: Int) = repository.update { it.copy(timerFadeSeconds = seconds) }

    /** Saves the current mix. An existing mix of the same name is replaced. */
    fun saveMix(name: String) {
        val cleaned = SettingsJson.cleanName(name)
        if (cleaned.isEmpty()) return
        repository.update { settings ->
            val saved = SavedMix(cleaned, settings.mix)
            val index = settings.savedMixes.indexOfFirst { it.name == cleaned }
            settings.copy(
                savedMixes = if (index < 0) {
                    settings.savedMixes + saved
                } else {
                    settings.savedMixes.toMutableList().also { it[index] = saved }
                },
            )
        }
    }

    fun loadMix(saved: SavedMix) = updateMix { saved.mix }

    fun deleteMix(saved: SavedMix) =
        repository.update { it.copy(savedMixes = it.savedMixes - saved) }

    fun exportTo(uri: Uri) = fileOperation("Could not write the backup") {
        val json = SettingsJson.encode(settings.value ?: return@fileOperation)
        withContext(Dispatchers.IO) {
            // "wt" truncates; plain "w" can leave the tail of a longer old file behind.
            val stream = app.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("No stream")
            stream.use { it.write(json.toByteArray()) }
        }
        _messages.send("Backup saved")
    }

    fun readBackup(uri: Uri) = fileOperation("This is not a readable Melodie backup") {
        _pendingImport.value = withContext(Dispatchers.IO) {
            val stream = app.contentResolver.openInputStream(uri) ?: throw IOException("No stream")
            val bytes = stream.use { input ->
                val buffer = ByteArray(MAX_BACKUP_BYTES + 1)
                var size = 0
                while (size < buffer.size) {
                    val read = input.read(buffer, size, buffer.size - size)
                    if (read < 0) break
                    size += read
                }
                if (size > MAX_BACKUP_BYTES) throw IOException("File is too large")
                buffer.copyOf(size)
            }
            SettingsJson.decode(bytes.decodeToString())
        }
    }

    fun confirmImport() {
        val imported = _pendingImport.value ?: return
        _pendingImport.value = null
        repository.update { imported }
        _messages.trySend("Backup restored")
    }

    fun cancelImport() {
        _pendingImport.value = null
    }

    private fun updateMix(transform: (Mix) -> Mix) = repository.update { it.copy(mix = transform(it.mix)) }

    private fun fileOperation(errorMessage: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                _messages.send(errorMessage)
            } catch (_: JSONException) {
                _messages.send(errorMessage)
            } catch (_: SecurityException) {
                _messages.send(errorMessage)
            }
        }
    }

    private companion object {
        const val MAX_BACKUP_BYTES = 1_000_000
    }
}
