package com.example.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.example.data.model.VocalChannelMode
import java.nio.ByteBuffer

/**
 * Zero-pause in-place PCM stereo channel router for classic KTV MVs
 * (e.g., Left = Accompaniment, Right = Original Vocal, or Stereo mix).
 * Changing [channelMode] takes effect on the next ~20ms audio frame without
 * pausing, re-buffering, or resetting ExoPlayer renderers.
 */
@OptIn(UnstableApi::class)
class KtvVocalChannelAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var channelMode: VocalChannelMode = VocalChannelMode.STEREO

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        // Process 16-bit stereo PCM in-place; pass through all other formats safely untouched
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount == 2) {
            return inputAudioFormat
        }
        return AudioFormat.NOT_SET
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val mode = channelMode
        val output = replaceOutputBuffer(remaining)

        if (mode == VocalChannelMode.STEREO) {
            output.put(inputBuffer)
            output.flip()
            return
        }

        // 16-bit stereo frame = 4 bytes: [L_lo, L_hi, R_lo, R_hi]
        var pos = inputBuffer.position()
        val limit = inputBuffer.limit()
        while (pos + 4 <= limit) {
            val l0 = inputBuffer.get(pos)
            val l1 = inputBuffer.get(pos + 1)
            val r0 = inputBuffer.get(pos + 2)
            val r1 = inputBuffer.get(pos + 3)

            when (mode) {
                VocalChannelMode.LEFT_ONLY -> {
                    output.put(l0)
                    output.put(l1)
                    output.put(l0)
                    output.put(l1)
                }
                VocalChannelMode.RIGHT_ONLY -> {
                    output.put(r0)
                    output.put(r1)
                    output.put(r0)
                    output.put(r1)
                }
                VocalChannelMode.STEREO -> {
                    output.put(l0)
                    output.put(l1)
                    output.put(r0)
                    output.put(r1)
                }
            }
            pos += 4
        }
        inputBuffer.position(limit)
        output.flip()
    }
}
