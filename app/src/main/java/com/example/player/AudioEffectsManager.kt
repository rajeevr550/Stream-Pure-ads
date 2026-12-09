package com.example.player

import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import com.example.data.EqualizerPreset

class AudioEffectsManager {

    private var equalizer: Equalizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var attachedSessionId: Int = 0
    private var currentPreset: EqualizerPreset = EqualizerPreset.NORMAL

    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return
        release()
        attachedSessionId = audioSessionId
        runCatching {
            equalizer = Equalizer(0, audioSessionId).apply { enabled = true }
        }
        runCatching {
            loudnessEnhancer = LoudnessEnhancer(audioSessionId).apply { enabled = true }
        }
        applyPreset(currentPreset)
    }

    fun applyPreset(preset: EqualizerPreset) {
        currentPreset = preset
        val eq = equalizer
        if (eq != null) {
            runCatching {
                val bands = eq.numberOfBands.toInt()
                val levelRange = eq.bandLevelRange
                val minLevel = levelRange[0].toInt()
                val maxLevel = levelRange[1].toInt()

                fun clamped(mb: Int): Short = mb.coerceIn(minLevel, maxLevel).toShort()

                for (band in 0 until bands) {
                    val centerHz = eq.getCenterFreq(band.toShort()) / 1000
                    val gainMb = when (preset) {
                        EqualizerPreset.NORMAL -> 0
                        EqualizerPreset.BASS_BOOST -> when {
                            centerHz <= 120 -> 650
                            centerHz <= 350 -> 400
                            centerHz <= 1000 -> 100
                            else -> 50
                        }
                        EqualizerPreset.VOCAL_CLEAR -> when {
                            centerHz <= 150 -> -250
                            centerHz in 500..4000 -> 550
                            else -> 150
                        }
                    }
                    eq.setBandLevel(band.toShort(), clamped(gainMb))
                }
            }
        }
        loudnessEnhancer?.let { enhancer ->
            runCatching {
                val targetGain = when (preset) {
                    EqualizerPreset.NORMAL -> 0
                    EqualizerPreset.BASS_BOOST -> 250
                    EqualizerPreset.VOCAL_CLEAR -> 200
                }
                enhancer.setTargetGain(targetGain)
            }
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        loudnessEnhancer = null
        attachedSessionId = 0
    }
}
