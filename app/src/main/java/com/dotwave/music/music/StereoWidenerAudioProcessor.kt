package com.dotwave.music.music

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs

/**
 * Echo-Music inspired Mid-Side 8D Spatial Stereo Widener AudioProcessor built on Media3 BaseAudioProcessor.
 */
@UnstableApi
class StereoWidenerAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var width: Float = 1.0f
        set(value) {
            field = value.coerceIn(1.0f, 2.0f)
        }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount > 2) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val inputSize = inputBuffer.remaining()
        if (inputSize == 0) return

        val outputBuffer = replaceOutputBuffer(inputSize)
        val w = width
        if (inputAudioFormat.channelCount == 2 && w > 1.02f) {
            val frames = inputSize / 4
            for (i in 0 until frames) {
                val left = inputBuffer.getShort().toInt()
                val right = inputBuffer.getShort().toInt()
                val mid = (left + right) * 0.5
                val side = (left - right) * 0.5 * w
                var outL = mid + side
                var outR = mid - side
                val peak = maxOf(abs(outL), abs(outR))
                if (peak > 32767.0) {
                    val scale = 32767.0 / peak
                    outL *= scale
                    outR *= scale
                }
                outputBuffer.putShort(outL.toInt().toShort())
                outputBuffer.putShort(outR.toInt().toShort())
            }
            while (inputBuffer.hasRemaining()) {
                outputBuffer.put(inputBuffer.get())
            }
        } else {
            outputBuffer.put(inputBuffer)
        }
        outputBuffer.flip()
    }
}
