package com.spotioffline.feature.music.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spotioffline.core.datastore.EqualizerSettings
import com.spotioffline.core.datastore.PlaybackSettings
import com.spotioffline.core.datastore.VolumeLevelling
import com.spotioffline.core.datastore.stateIn
import com.spotioffline.feature.playback.SonaEqualizer
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

/** The settings and equalizer screens: each value read from its store, each change written straight back. */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val playback: PlaybackSettings,
    private val equalizerSettings: EqualizerSettings,
    val equalizer: SonaEqualizer,
) : ViewModel() {

    val crossfadeSeconds = playback.crossfadeSeconds.stateIn(viewModelScope)
    val volumeLevelling = playback.volumeLevelling.stateIn(viewModelScope)
    val skipsSilence = playback.skipsSilence.stateIn(viewModelScope)
    val skipsUnplayable = playback.skipsUnplayable.stateIn(viewModelScope)
    val restoresQueue = playback.restoresQueue.stateIn(viewModelScope)
    val headsetAutoplay = playback.headsetAutoplay.stateIn(viewModelScope)
    val bluetoothAutoplay = playback.bluetoothAutoplay.stateIn(viewModelScope)
    val rewindBeforeSkipBack = playback.rewindBeforeSkipBack.stateIn(viewModelScope)
    val pausesListenHistory = playback.pausesListenHistory.stateIn(viewModelScope)
    val equalizerChoices = equalizerSettings.choices.stateIn(viewModelScope)

    private fun write(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    fun setCrossfadeSeconds(seconds: Int) = write { playback.setCrossfadeSeconds(seconds) }
    fun setVolumeLevelling(levelling: VolumeLevelling) = write { playback.setVolumeLevelling(levelling) }
    fun setSkipsSilence(enabled: Boolean) = write { playback.setSkipsSilence(enabled) }
    fun setSkipsUnplayable(enabled: Boolean) = write { playback.setSkipsUnplayable(enabled) }
    fun setRestoresQueue(enabled: Boolean) = write { playback.setRestoresQueue(enabled) }
    fun setHeadsetAutoplay(enabled: Boolean) = write { playback.setHeadsetAutoplay(enabled) }
    fun setBluetoothAutoplay(enabled: Boolean) = write { playback.setBluetoothAutoplay(enabled) }
    fun setRewindBeforeSkipBack(enabled: Boolean) = write { playback.setRewindBeforeSkipBack(enabled) }
    fun setPausesListenHistory(enabled: Boolean) = write { playback.setPausesListenHistory(enabled) }

    fun setEqualizerEnabled(enabled: Boolean) = write { equalizerSettings.setEnabled(enabled) }
    fun setBandLevels(levelsMb: List<Int>) = write { equalizerSettings.setBandLevels(levelsMb) }
    fun applyFlat() = write { equalizer.applyFlatPreset() }
    fun applySystemPreset(index: Int) = write { equalizer.applySystemPreset(index) }
    fun setBassBoost(strength: Int) = write {
        equalizerSettings.setBassBoostEnabled(strength > 0)
        equalizerSettings.setBassBoostStrength(strength)
    }
    fun setVirtualizer(strength: Int) = write {
        equalizerSettings.setVirtualizerEnabled(strength > 0)
        equalizerSettings.setVirtualizerStrength(strength)
    }
}
