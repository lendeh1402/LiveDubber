package com.example.livedubber

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

class AudioEngine(
    private val onPcmChunkCaptured: (ByteArray, Float) -> Unit
) {
    private val isRecording = AtomicBoolean(false)
    private var recorder: AudioRecord? = null
    private var recordThread: Thread? = null

    @Volatile
    private var dubVolume: Float = 1.0f

    private val outputSampleRate = 24000
    private val minOutBufferSize = AudioTrack.getMinBufferSize(
        outputSampleRate,
        AudioFormat.CHANNEL_OUT_MONO,
        AudioFormat.ENCODING_PCM_16BIT
    ).coerceAtLeast(4096)

    private val player: AudioTrack by lazy {
        AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(outputSampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minOutBufferSize * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
            .apply { play() }
    }

    fun setDubVolumePercent(percent: Int) {
        dubVolume = (percent.coerceIn(0, 100)) / 100f
    }

    @SuppressLint("MissingPermission")
    fun startRecording() {
        if (isRecording.get()) return

        val sampleRate = 16000
        val minInBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minInBuffer * 2
        )

        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            audioRecord.release()
            return
        }

        recorder = audioRecord
        isRecording.set(true)
        audioRecord.startRecording()

        recordThread = Thread {
            val buffer = ByteArray(1024)
            while (isRecording.get()) {
                val read = audioRecord.read(buffer, 0, buffer.size)
                if (read > 0) {
                    val chunk = buffer.copyOf(read)
                    val amp = calculatePcmAmplitude(chunk)
                    onPcmChunkCaptured(chunk, amp)
                }
            }
        }.apply { start() }
    }

    private fun calculatePcmAmplitude(pcm: ByteArray): Float {
        if (pcm.size < 2) return 0f
        val shortBuf = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        var maxSample = 0
        while (shortBuf.hasRemaining()) {
            val v = abs(shortBuf.get().toInt())
            if (v > maxSample) maxSample = v
        }
        return (maxSample / 32767f).coerceIn(0f, 1f)
    }

    fun stopRecording() {
        isRecording.set(false)
        try {
            recordThread?.join(500)
        } catch (_: InterruptedException) {
        }
        recordThread = null
        recorder?.run {
            try {
                stop()
            } catch (_: IllegalStateException) {
            }
            release()
        }
        recorder = null
    }

    fun playPcm24k(pcmBytes: ByteArray) {
        if (pcmBytes.isEmpty()) return
        val scaled = applyGainPcm16(pcmBytes, dubVolume)
        try {
            player.write(scaled, 0, scaled.size)
        } catch (_: IllegalStateException) {
        }
    }

    private fun applyGainPcm16(pcm: ByteArray, gain: Float): ByteArray {
        if (gain >= 0.99f) return pcm
        val out = ByteArray(pcm.size)
        val inBuf = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN)
        val outBuf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        while (inBuf.remaining() >= 2) {
            val sample = (inBuf.short * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            outBuf.putShort(sample)
        }
        return out
    }

    fun release() {
        stopRecording()
        try {
            player.stop()
        } catch (_: IllegalStateException) {
        }
        player.release()
    }
}
