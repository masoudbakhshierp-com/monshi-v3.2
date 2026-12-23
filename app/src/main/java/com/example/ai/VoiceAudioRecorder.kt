package com.example.ai

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

class VoiceAudioRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var isRecordingActive: Boolean = false

    fun start(): File {
        cancel()
        val file = File(context.cacheDir, "voice_order_${System.currentTimeMillis()}.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        try {
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioChannels(1)
            mr.setAudioSamplingRate(16000)
            mr.setAudioEncodingBitRate(64000)
            mr.setOutputFile(file.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            outputFile = file
            isRecordingActive = true
            return file
        } catch (e: Exception) {
            runCatching { mr.reset() }
            runCatching { mr.release() }
            runCatching { file.delete() }
            recorder = null
            outputFile = null
            isRecordingActive = false
            throw e
        }
    }

    fun pollNormalizedAmplitude(): Float {
        val mr = recorder ?: return 0f
        if (!isRecordingActive) return 0f
        val raw = runCatching { mr.maxAmplitude }.getOrDefault(0)
        return (raw / 18000f).coerceIn(0f, 1f)
    }

    fun stopAndReadBytes(): ByteArray {
        val mr = recorder
        val file = outputFile
        isRecordingActive = false
        recorder = null
        outputFile = null
        try {
            if (mr != null) {
                runCatching { mr.stop() }
                runCatching { mr.reset() }
                runCatching { mr.release() }
            }
            if (file == null || !file.exists()) return ByteArray(0)
            return file.readBytes()
        } finally {
            runCatching { file?.delete() }
        }
    }

    fun cancel() {
        val mr = recorder
        val file = outputFile
        isRecordingActive = false
        recorder = null
        outputFile = null
        if (mr != null) {
            runCatching { mr.stop() }
            runCatching { mr.reset() }
            runCatching { mr.release() }
        }
        runCatching { file?.delete() }
    }
}
