package com.example.livedubber

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import java.util.concurrent.atomic.AtomicBoolean

class AudioEngine(
    private val onPcmChunkCaptured: (ByteArray) -> Unit
) {
    private val isRecording = AtomicBoolean(false)
    private var recorder: AudioRecord? = null
    private var recordThread: Thread? = null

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
                    onPcmChunkCaptured(buffer.copyOf(read))
                }
            }
        }.apply { start() }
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
        try {
            player.write(pcmBytes, 0, pcmBytes.size)
        } catch (_: IllegalStateException) {
        }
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
