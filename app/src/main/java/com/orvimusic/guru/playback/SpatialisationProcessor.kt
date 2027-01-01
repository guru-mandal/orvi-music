/*
 * Copyright (C) 2026 LastWave Authors (https://github.com/Clash-Projects/LastWave-Native)
 *
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of Orvi Music.
 *
 * Orvi Music is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License.
 *
 * Orvi Music is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Orvi Music. If not, see <https://www.gnu.org/licenses/>.
 */

package com.orvimusic.guru.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Opens stereo music up around the listener. Voices and bass stay in front at their own level; the
 * instruments get wider, and a soft diffuse space slowly travels around them. Nothing swings from ear
 * to ear and no single echo stands out, which is what tires the ears.
 *
 * Switched off, samples pass through untouched. Audio thread only.
 */
internal class SpatialField {
    var left = 0f
        private set
    var right = 0f
        private set

    private var rate = 0
    private var amount = 0f
    private var eightDAmount = 0f
    private var bassBoostAmount = 0f
    private var karaokeAmount = 0f
    private var monoAmount = 0f
    private var crossfeedAmount = 0f
    private var trebleAmount = 0f
    private var vocalBoostAmount = 0f
    private var widenerAmount = 0f
    private var rumbleAmount = 0f
    private var nightAmount = 0f
    private var preAmpAmount = 0f
    private var fade = 0f
    private var eightDFade = 0f
    private var bassBoostFade = 0f
    private var karaokeFade = 0f
    private var monoFade = 0f
    private var crossfeedFade = 0f
    private var trebleFade = 0f
    private var vocalBoostFade = 0f
    private var widenerFade = 0f
    private var rumbleFade = 0f
    private var nightFade = 0f
    private var preAmpFade = 0f
    private var rumbleLeft = 0f
    private var rumbleRight = 0f
    private var rumblePole = 0f
    private var vocalLowLeft = 0f
    private var vocalLowRight = 0f
    private var vocalLowPole = 0f
    private var vocalHighLeft = 0f
    private var vocalHighRight = 0f
    private var vocalHighPole = 0f
    private var nightEnv = 0f
    private var swapChannels = false
    private var cfLeft = 0f
    private var cfRight = 0f
    private var cfPole = 0f
    private var trebleLeft = 0f
    private var trebleRight = 0f
    private var treblePole = 0f
    private var boostBassLeft = 0f
    private var boostBassRight = 0f
    private var boostPole = 0f
    private var vocalBassLeft = 0f
    private var vocalBassRight = 0f
    private var panSin = 0.0
    private var panCos = 1.0
    private var panStepSin = 0.0
    private var panStepCos = 1.0
    private var turnSin = 0.0
    private var turnCos = 1.0
    private var stepSin = 0.0
    private var stepCos = 1.0
    private var bassPole = 0f
    private var airPole = 0f
    private var bassLeft = 0f
    private var bassRight = 0f
    private var airMiddle = 0f
    private var airSide = 0f
    private var spaceLeft: Space? = null
    private var spaceRight: Space? = null

    /** Call before every block of [next]; false means the block must stay as it is. */
    fun begin(
        on: Boolean,
        sampleRate: Int,
        eightD: Boolean = false,
        bassBoost: Boolean = false,
        karaoke: Boolean = false,
        mono: Boolean = false,
        crossfeed: Boolean = false,
        swapLR: Boolean = false,
        trebleBoost: Boolean = false,
        vocalBoost: Boolean = false,
        stereoWidener: Boolean = false,
        rumbleFilter: Boolean = false,
        nightMode: Boolean = false,
        preAmpBoost: Boolean = false,
    ): Boolean {
        if (sampleRate !in 1..MAX_RATE ||
            (!on && amount == 0f && !eightD && eightDAmount == 0f &&
                !bassBoost && bassBoostAmount == 0f && !karaoke && karaokeAmount == 0f &&
                !mono && monoAmount == 0f && !crossfeed && crossfeedAmount == 0f &&
                !swapLR && !trebleBoost && trebleAmount == 0f &&
                !vocalBoost && vocalBoostAmount == 0f && !stereoWidener && widenerAmount == 0f &&
                !rumbleFilter && rumbleAmount == 0f && !nightMode && nightAmount == 0f &&
                !preAmpBoost && preAmpAmount == 0f)
        ) return false
        swapChannels = swapLR
        if (sampleRate != rate) {
            rate = sampleRate
            stepSin = sin(2 * PI / (rate * TURN_SECONDS))
            stepCos = cos(2 * PI / (rate * TURN_SECONDS))
            panStepSin = sin(2 * PI / (rate * EIGHT_D_TURN_SECONDS))
            panStepCos = cos(2 * PI / (rate * EIGHT_D_TURN_SECONDS))
            bassPole = pole(BASS_HZ)
            boostPole = pole(BASS_BOOST_HZ)
            cfPole = pole(CROSSFEED_HZ)
            treblePole = pole(TREBLE_HZ)
            rumblePole = pole(RUMBLE_HZ)
            vocalLowPole = pole(VOCAL_LOW_HZ)
            vocalHighPole = pole(VOCAL_HIGH_HZ)
            airPole = pole(AIR_HZ)
            clear()
            // Different times on each side, so the two never add up to one audible echo.
            spaceLeft = Space(rate, 7.3f, 2.9f, 5.3f, 8.9f, 13.1f)
            spaceRight = Space(rate, 8.9f, 3.7f, 6.1f, 7.7f, 14.9f)
        }
        fade = (if (on) 1f else -1f) / (rate * FADE_SECONDS)
        eightDFade = (if (eightD) 1f else -1f) / (rate * FADE_SECONDS)
        bassBoostFade = (if (bassBoost) 1f else -1f) / (rate * FADE_SECONDS)
        karaokeFade = (if (karaoke) 1f else -1f) / (rate * FADE_SECONDS)
        monoFade = (if (mono) 1f else -1f) / (rate * FADE_SECONDS)
        crossfeedFade = (if (crossfeed) 1f else -1f) / (rate * FADE_SECONDS)
        trebleFade = (if (trebleBoost) 1f else -1f) / (rate * FADE_SECONDS)
        vocalBoostFade = (if (vocalBoost) 1f else -1f) / (rate * FADE_SECONDS)
        widenerFade = (if (stereoWidener) 1f else -1f) / (rate * FADE_SECONDS)
        rumbleFade = (if (rumbleFilter) 1f else -1f) / (rate * FADE_SECONDS)
        nightFade = (if (nightMode) 1f else -1f) / (rate * FADE_SECONDS)
        preAmpFade = (if (preAmpBoost) 1f else -1f) / (rate * FADE_SECONDS)
        // Rounding would slowly change the size of the circle.
        val radius = hypot(turnSin, turnCos)
        turnSin /= radius
        turnCos /= radius
        val panRadius = hypot(panSin, panCos)
        panSin /= panRadius
        panCos /= panRadius
        return true
    }

    /** Takes one pair of samples (full scale is 1) and leaves the result in [left] and [right]. */
    fun next(inLeft: Float, inRight: Float) {
        amount = (amount + fade).coerceIn(0f, 1f)
        eightDAmount = (eightDAmount + eightDFade).coerceIn(0f, 1f)
        bassBoostAmount = (bassBoostAmount + bassBoostFade).coerceIn(0f, 1f)
        karaokeAmount = (karaokeAmount + karaokeFade).coerceIn(0f, 1f)
        monoAmount = (monoAmount + monoFade).coerceIn(0f, 1f)
        crossfeedAmount = (crossfeedAmount + crossfeedFade).coerceIn(0f, 1f)
        trebleAmount = (trebleAmount + trebleFade).coerceIn(0f, 1f)
        vocalBoostAmount = (vocalBoostAmount + vocalBoostFade).coerceIn(0f, 1f)
        widenerAmount = (widenerAmount + widenerFade).coerceIn(0f, 1f)
        rumbleAmount = (rumbleAmount + rumbleFade).coerceIn(0f, 1f)
        nightAmount = (nightAmount + nightFade).coerceIn(0f, 1f)
        preAmpAmount = (preAmpAmount + preAmpFade).coerceIn(0f, 1f)

        var workLeft = if (swapChannels) inRight else inLeft
        var workRight = if (swapChannels) inLeft else inRight

        // High-pass rumble filter cutting muddy sub-55 Hz on small speakers/earbuds.
        if (rumbleAmount > 0f) {
            rumbleLeft += rumblePole * (workLeft - rumbleLeft)
            rumbleRight += rumblePole * (workRight - rumbleRight)
            workLeft -= rumbleLeft * rumbleAmount
            workRight -= rumbleRight * rumbleAmount
        }

        // Extra-wide Mid/Side stereo soundstage expansion.
        if (widenerAmount > 0f) {
            val mid = (workLeft + workRight) * 0.5f
            val side = (workLeft - workRight) * 0.5f
            val wideL = soften(mid + side * STEREO_WIDTH)
            val wideR = soften(mid - side * STEREO_WIDTH)
            workLeft += (wideL - workLeft) * widenerAmount
            workRight += (wideR - workRight) * widenerAmount
        }

        // Center vocal presence lift (1.0–4.0 kHz band-pass lift on mid channel).
        if (vocalBoostAmount > 0f) {
            vocalLowLeft += vocalLowPole * (workLeft - vocalLowLeft)
            vocalLowRight += vocalLowPole * (workRight - vocalLowRight)
            vocalHighLeft += vocalHighPole * (workLeft - vocalHighLeft)
            vocalHighRight += vocalHighPole * (workRight - vocalHighRight)
            val bandMid = ((vocalHighLeft - vocalLowLeft) + (vocalHighRight - vocalLowRight)) * 0.5f
            val liftedL = soften(workLeft + bandMid * VOCAL_BOOST_GAIN)
            val liftedR = soften(workRight + bandMid * VOCAL_BOOST_GAIN)
            workLeft += (liftedL - workLeft) * vocalBoostAmount
            workRight += (liftedR - workRight) * vocalBoostAmount
        }

        // Clean +3 dB soft-limited preamp gain boost for quiet tracks.
        if (preAmpAmount > 0f) {
            val g = 1f + (PRE_AMP_GAIN - 1f) * preAmpAmount
            workLeft = soften(workLeft * g)
            workRight = soften(workRight * g)
        }

        // Night Mode: gentle peak soft-compressor so quiet listening stays balanced.
        if (nightAmount > 0f) {
            val peak = maxOf(abs(workLeft), abs(workRight))
            nightEnv = if (peak > nightEnv) nightEnv + 0.02f * (peak - nightEnv) else nightEnv + 0.0005f * (peak - nightEnv)
            val targetGain = if (nightEnv > NIGHT_THRESHOLD) (NIGHT_THRESHOLD / nightEnv).coerceIn(0.45f, 1f) else 1f
            val nightL = soften(workLeft * targetGain * 1.18f)
            val nightR = soften(workRight * targetGain * 1.18f)
            workLeft += (nightL - workLeft) * nightAmount
            workRight += (nightR - workRight) * nightAmount
        }

        // Gentle acoustic headphone crossfeed (~25% low-passed bleed between L and R).
        if (crossfeedAmount > 0f) {
            cfLeft += cfPole * (workLeft - cfLeft)
            cfRight += cfPole * (workRight - cfRight)
            val mixedL = workLeft * (1f - CROSSFEED_MIX * 0.5f) + cfRight * CROSSFEED_MIX
            val mixedR = workRight * (1f - CROSSFEED_MIX * 0.5f) + cfLeft * CROSSFEED_MIX
            workLeft += (mixedL - workLeft) * crossfeedAmount
            workRight += (mixedR - workRight) * crossfeedAmount
        }

        // Crisp high-frequency air & treble lift above ~4 kHz.
        if (trebleAmount > 0f) {
            trebleLeft += treblePole * (workLeft - trebleLeft)
            trebleRight += treblePole * (workRight - trebleRight)
            val highL = workLeft - trebleLeft
            val highR = workRight - trebleRight
            val brightL = soften(workLeft + highL * TREBLE_GAIN)
            val brightR = soften(workRight + highR * TREBLE_GAIN)
            workLeft += (brightL - workLeft) * trebleAmount
            workRight += (brightR - workRight) * trebleAmount
        }

        // Clean L+R stereo downmix to mono for single-earbud listening.
        if (monoAmount > 0f) {
            val mono = (workLeft + workRight) * 0.5f
            workLeft += (mono - workLeft) * monoAmount
            workRight += (mono - workRight) * monoAmount
        }

        // OrviTune Karaoke: real-time Mid/Side vocal reduction keeping bass intact.
        if (karaokeAmount > 0f) {
            vocalBassLeft += bassPole * (workLeft - vocalBassLeft)
            vocalBassRight += bassPole * (workRight - vocalBassRight)
            val highL = workLeft - vocalBassLeft
            val highR = workRight - vocalBassRight
            val mid = (highL + highR) * 0.5f
            val side = (highL - highR) * 0.5f
            val reducedMid = mid * 0.12f
            val karL = soften(vocalBassLeft + reducedMid + side * 1.15f)
            val karR = soften(vocalBassRight + reducedMid - side * 1.15f)
            workLeft += (karL - workLeft) * karaokeAmount
            workRight += (karR - workRight) * karaokeAmount
        }

        // OrviTune Bass Boost: smooth low-shelf sub-bass boost below ~120 Hz.
        if (bassBoostAmount > 0f) {
            boostBassLeft += boostPole * (workLeft - boostBassLeft)
            boostBassRight += boostPole * (workRight - boostBassRight)
            val boostedL = soften(workLeft + boostBassLeft * BASS_BOOST_GAIN)
            val boostedR = soften(workRight + boostBassRight * BASS_BOOST_GAIN)
            workLeft += (boostedL - workLeft) * bassBoostAmount
            workRight += (boostedR - workRight) * bassBoostAmount
        }

        if (amount > 0f) {
            val nextSin = turnSin * stepCos + turnCos * stepSin
            turnCos = turnCos * stepCos - turnSin * stepSin
            turnSin = nextSin
            val turn = turnSin.toFloat()

            bassLeft += bassPole * (inLeft - bassLeft)
            bassRight += bassPole * (inRight - bassRight)
            val middle = (inLeft - bassLeft + inRight - bassRight) * 0.5f
            val side = (inLeft - bassLeft - inRight + bassRight) * 0.5f
            airMiddle += airPole * (middle * MIDDLE_TO_SPACE - airMiddle)
            airSide += airPole * (side * SIDE_TO_SPACE - airSide)
            val aroundLeft = spaceLeft!!.next(airMiddle + airSide) * sqrt(1f + TRAVEL * turn)
            val aroundRight = spaceRight!!.next(airMiddle - airSide) * sqrt(1f - TRAVEL * turn)

            // Only what differs between the channels moves; a voice in the middle must not.
            val outLeft = (bassLeft + middle + side * WIDTH * (1f + SWAY * turn) + aroundLeft) * GAIN
            val outRight = (bassRight + middle - side * WIDTH * (1f - SWAY * turn) + aroundRight) * GAIN
            workLeft = inLeft + (soften(outLeft) - inLeft) * amount
            workRight = inRight + (soften(outRight) - inRight) * amount
        }

        if (eightDAmount > 0f) {
            val nextPanSin = panSin * panStepCos + panCos * panStepSin
            panCos = panCos * panStepCos - panSin * panStepSin
            panSin = nextPanSin
            // Smooth constant-power circular L <-> R orbit (~8s full rotation).
            val pan = panSin.toFloat() * EIGHT_D_DEPTH
            val angle = (pan + 1f) * (PI.toFloat() * 0.25f)
            val gainL = cos(angle) * 1.18f
            val gainR = sin(angle) * 1.18f
            val mono = (workLeft + workRight) * 0.5f
            val pannedL = soften((workLeft * 0.55f + mono * 0.45f) * gainL)
            val pannedR = soften((workRight * 0.55f + mono * 0.45f) * gainR)
            workLeft += (pannedL - workLeft) * eightDAmount
            workRight += (pannedR - workRight) * eightDAmount
        }

        left = workLeft
        right = workRight
    }

    fun clear() {
        bassLeft = 0f
        bassRight = 0f
        boostBassLeft = 0f
        boostBassRight = 0f
        vocalBassLeft = 0f
        vocalBassRight = 0f
        cfLeft = 0f
        cfRight = 0f
        trebleLeft = 0f
        trebleRight = 0f
        rumbleLeft = 0f
        rumbleRight = 0f
        vocalLowLeft = 0f
        vocalLowRight = 0f
        vocalHighLeft = 0f
        vocalHighRight = 0f
        nightEnv = 0f
        airMiddle = 0f
        airSide = 0f
        spaceLeft?.clear()
        spaceRight?.clear()
    }

    private fun pole(hz: Float) = (1.0 - exp(-2.0 * PI * hz / rate)).toFloat()

    /** Rounds off peaks above [KNEE] instead of cutting them, which would crackle. */
    private fun soften(value: Float): Float {
        val size = abs(value)
        if (size <= KNEE) return value
        val rounded = KNEE + (1f - KNEE) * tanh((size - KNEE) / (1f - KNEE))
        return if (value < 0f) -rounded else rounded
    }

    /** One wait, then all-pass stages: they smear a sound over time without changing its tone. */
    private class Space(rate: Int, vararg millis: Float) {
        private val lines = Array(millis.size) { FloatArray((millis[it] * rate / 1000f).toInt().coerceAtLeast(1)) }
        private val at = IntArray(millis.size)

        fun next(input: Float): Float {
            var value = input
            for (i in lines.indices) {
                val line = lines[i]
                val index = at[i]
                val old = line[index]
                val stored = if (i == 0) value else value + SMEAR * old
                line[index] = stored
                value = if (i == 0) old else old - SMEAR * stored
                at[i] = if (index + 1 == line.size) 0 else index + 1
            }
            return value
        }

        fun clear() = lines.forEach { it.fill(0f) }
    }

    private companion object {
        const val MAX_RATE = 192_000
        const val TURN_SECONDS = 16.0
        const val EIGHT_D_TURN_SECONDS = 8.0
        const val EIGHT_D_DEPTH = 0.85f
        const val FADE_SECONDS = 0.4f
        const val BASS_HZ = 160f
        const val BASS_BOOST_HZ = 120f
        const val BASS_BOOST_GAIN = 0.65f
        const val CROSSFEED_HZ = 700f
        const val CROSSFEED_MIX = 0.25f
        const val TREBLE_HZ = 4_000f
        const val TREBLE_GAIN = 0.45f
        const val RUMBLE_HZ = 55f
        const val VOCAL_LOW_HZ = 1_000f
        const val VOCAL_HIGH_HZ = 4_000f
        const val VOCAL_BOOST_GAIN = 0.55f
        const val STEREO_WIDTH = 1.48f
        const val PRE_AMP_GAIN = 1.41f
        const val NIGHT_THRESHOLD = 0.35f
        const val AIR_HZ = 6_500f
        const val MIDDLE_TO_SPACE = 0.15f
        const val SIDE_TO_SPACE = 0.9f
        const val SMEAR = 0.55f
        const val WIDTH = 1.4f
        const val TRAVEL = 0.8f
        const val SWAY = 0.3f
        const val GAIN = 0.92f
        const val KNEE = 0.8f
    }
}

/** [SpatialField] for Media3's own sink, which Android TV plays through. Only 16-bit stereo is changed. */
internal class SpatialisationProcessor(
    private val enabled: () -> Boolean,
    private val eightDEnabled: () -> Boolean = { false },
    private val bassBoostEnabled: () -> Boolean = { false },
    private val karaokeEnabled: () -> Boolean = { false },
    private val monoEnabled: () -> Boolean = { false },
    private val crossfeedEnabled: () -> Boolean = { false },
    private val swapChannelsEnabled: () -> Boolean = { false },
    private val trebleBoostEnabled: () -> Boolean = { false },
    private val vocalBoostEnabled: () -> Boolean = { false },
    private val stereoWidenerEnabled: () -> Boolean = { false },
    private val rumbleFilterEnabled: () -> Boolean = { false },
    private val nightModeEnabled: () -> Boolean = { false },
    private val preAmpBoostEnabled: () -> Boolean = { false },
) : BaseAudioProcessor() {
    private val field = SpatialField()

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount == 2) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val frames = inputBuffer.remaining() / 4
        if (frames == 0) return
        val output = replaceOutputBuffer(frames * 4)
        if (field.begin(enabled(), inputAudioFormat.sampleRate, eightDEnabled(), bassBoostEnabled(), karaokeEnabled(), monoEnabled(), crossfeedEnabled(), swapChannelsEnabled(), trebleBoostEnabled(), vocalBoostEnabled(), stereoWidenerEnabled(), rumbleFilterEnabled(), nightModeEnabled(), preAmpBoostEnabled())) {
            repeat(frames) {
                field.next(inputBuffer.getShort() / 32768f, inputBuffer.getShort() / 32768f)
                output.putShort(pcm(field.left)).putShort(pcm(field.right))
            }
        } else {
            output.put(inputBuffer)
        }
        output.flip()
    }

    override fun onFlush() = field.clear()

    override fun onReset() = field.clear()

    private fun pcm(value: Float): Short = (value * 32768f).toInt().coerceIn(-32768, 32767).toShort()
}

/** [SpatialField] on the phone's own Float32 output, changed in place. Only stereo is changed. */
internal class SpatialStage(
    private val enabled: () -> Boolean,
    private val eightDEnabled: () -> Boolean = { false },
    private val bassBoostEnabled: () -> Boolean = { false },
    private val karaokeEnabled: () -> Boolean = { false },
    private val monoEnabled: () -> Boolean = { false },
    private val crossfeedEnabled: () -> Boolean = { false },
    private val swapChannelsEnabled: () -> Boolean = { false },
    private val trebleBoostEnabled: () -> Boolean = { false },
    private val vocalBoostEnabled: () -> Boolean = { false },
    private val stereoWidenerEnabled: () -> Boolean = { false },
    private val rumbleFilterEnabled: () -> Boolean = { false },
    private val nightModeEnabled: () -> Boolean = { false },
    private val preAmpBoostEnabled: () -> Boolean = { false },
) {
    private val field = SpatialField()

    fun process(output: ByteBuffer, channelCount: Int, sampleRate: Int) {
        if (channelCount != 2 || !field.begin(enabled(), sampleRate, eightDEnabled(), bassBoostEnabled(), karaokeEnabled(), monoEnabled(), crossfeedEnabled(), swapChannelsEnabled(), trebleBoostEnabled(), vocalBoostEnabled(), stereoWidenerEnabled(), rumbleFilterEnabled(), nightModeEnabled(), preAmpBoostEnabled())) return
        val samples = output.duplicate().order(ByteOrder.nativeOrder()).asFloatBuffer()
        for (i in 0 until samples.remaining() - 1 step 2) {
            field.next(samples.get(i), samples.get(i + 1))
            samples.put(i, field.left).put(i + 1, field.right)
        }
    }

    fun flush() = field.clear()
}
