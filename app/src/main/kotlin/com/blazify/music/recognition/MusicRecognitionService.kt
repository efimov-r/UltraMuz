/**
 * Music Recognition Feature
 *
 * This feature is based on the original MusicRecognizer project by Aleksey Saenko.
 * Original project: https://github.com/aleksey-saenko/MusicRecognizer
 *
 * Special thanks to Aleksey Saenko for the music recognition implementation.
 */

package com.blazify.music.recognition

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.blazify.shazamkit.Shazam
import com.blazify.shazamkit.models.RecognitionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.nio.ByteOrder

/**
 * Service for recognizing music using audio fingerprinting.
 * Records audio from the microphone, generates a Shazam-compatible fingerprint,
 * and sends it to the Shazam API for recognition.
 */
object MusicRecognitionService {

    // Recording parameters
    private const val RECORDING_SAMPLE_RATE = 44100
    private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
    private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
    // When Shazam is asked, each time about everything heard so far. A song that is heard well need
    // not wait for the whole recording; 12 seconds are for the ones that are hard to make out.
    private val LISTEN_STEPS_MS = longArrayOf(4_000L, 8_000L, 12_000L)
    private const val TAG = "MusicRecognitionService"

    private val _recognitionStatus = MutableStateFlow<RecognitionStatus>(RecognitionStatus.Ready)
    val recognitionStatus: StateFlow<RecognitionStatus> = _recognitionStatus.asStateFlow()

    // The recognition that is running, from the screen or from the quick settings tile. Only this
    // one may change the status: a cancelled one ends a little later, and must not speak for the next.
    private var currentRun: Job? = null

    fun hasRecordPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Start the music recognition process.
     * Records audio, generates fingerprint, and queries Shazam API.
     *
     * One that is already running stops, so there are never two recordings at once. Stopped by
     * [reset], it throws [CancellationException].
     */
    suspend fun recognize(context: Context): RecognitionStatus = withContext(Dispatchers.IO) {
        if (!hasRecordPermission(context)) {
            Timber.tag(TAG).w("Microphone permission not granted, aborting recognition")
            return@withContext RecognitionStatus.Error("Microphone permission not granted")
        }

        val run = coroutineContext.job
        begin(run)
        Timber.tag(TAG).d("Starting music recognition")

        val status =
            try {
                findWhileListening(
                    heard = recordAudio().onCompletion { if (it == null) report(run, RecognitionStatus.Processing) },
                    find = ::findSong,
                )
            } catch (e: CancellationException) {
                // Taken for a failure, leaving the screen while it listened showed "Recognition
                // error" the next time the screen was opened.
                Timber.tag(TAG).d("Recognition cancelled")
                finish(run, RecognitionStatus.Ready)
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Recognition failed with exception")
                RecognitionStatus.Error(e.message ?: "Recognition failed")
            }
        finish(run, status)
        status
    }

    /** Asks Shazam about [audioData]. Only its fingerprint is sent, never the sound itself. */
    private suspend fun findSong(audioData: ByteArray): RecognitionStatus {
        // Step 1: Convert to mono if needed and resample to 16kHz
        Timber.tag(TAG).d("Resampling audio from %dHz to %dHz", RECORDING_SAMPLE_RATE, VibraSignature.REQUIRED_SAMPLE_RATE)
        val decodedAudio = DecodedAudio(
            data = audioData,
            channelCount = 1,
            sampleRate = RECORDING_SAMPLE_RATE,
            pcmEncoding = AUDIO_FORMAT
        )

        val resampledAudio = AudioResampler.resample(
            decodedAudio,
            VibraSignature.REQUIRED_SAMPLE_RATE
        ).getOrElse { error ->
            Timber.tag(TAG).e(error, "Audio resampling failed")
            return RecognitionStatus.Error("Failed to resample audio: ${error.message}")
        }
        Timber.tag(TAG).d("Resampled audio: %d bytes, %d channels, %dHz", resampledAudio.data.size, resampledAudio.channelCount, resampledAudio.sampleRate)

        // Verify format
        require(
            resampledAudio.channelCount == 1 &&
            resampledAudio.sampleRate == VibraSignature.REQUIRED_SAMPLE_RATE &&
            resampledAudio.pcmEncoding == AudioFormat.ENCODING_PCM_16BIT &&
            ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN &&
            resampledAudio.data.isNotEmpty() &&
            resampledAudio.data.size % 2 == 0
        ) { "Invalid audio format for fingerprint generation" }

        // Step 2: Generate fingerprint
        val signature = try {
            VibraSignature.fromI16(resampledAudio.data)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Fingerprint generation failed")
            return RecognitionStatus.Error("Failed to generate fingerprint: ${e.message}")
        }

        // Step 3: Send to Shazam API
        val sampleDurationMs = (resampledAudio.data.size / 2) * 1000L / VibraSignature.REQUIRED_SAMPLE_RATE
        Timber.tag(TAG).d("Fingerprint generated, sampleDurationMs=%d", sampleDurationMs)

        return Shazam.recognize(signature, sampleDurationMs).fold(
            onSuccess = { recognitionResult ->
                Timber.tag(TAG).i("Recognition successful: '%s' by %s", recognitionResult.title, recognitionResult.artist)
                RecognitionStatus.Success(recognitionResult)
            },
            onFailure = { error ->
                val message = error.message ?: "Unknown error"
                Timber.tag(TAG).w(error, "Recognition API returned failure: %s", message)
                if (message.contains("No match", ignoreCase = true)) {
                    RecognitionStatus.NoMatch("No matches found. Try again with clearer audio.")
                } else {
                    RecognitionStatus.Error(message)
                }
            }
        )
    }

    /**
     * Listens, and hands over everything heard so far at each of [LISTEN_STEPS_MS]. The microphone
     * closes after the last one, or as soon as nobody waits for more.
     */
    @SuppressLint("MissingPermission")
    private fun recordAudio(): Flow<ByteArray> = flow {
        val bufferSize = AudioRecord.getMinBufferSize(
            RECORDING_SAMPLE_RATE,
            CHANNEL_CONFIG,
            AUDIO_FORMAT
        )
        Timber.tag(TAG).d("Recording audio: sampleRate=%d, bufferSize=%d, durationMs=%d", RECORDING_SAMPLE_RATE, bufferSize, LISTEN_STEPS_MS.last())

        val audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            RECORDING_SAMPLE_RATE,
            CHANNEL_CONFIG,
            AUDIO_FORMAT,
            bufferSize
        )

        val outputStream = ByteArrayOutputStream()
        val buffer = ByteArray(bufferSize)
        val startTime = System.currentTimeMillis()

        try {
            audioRecord.startRecording()
            Timber.tag(TAG).d("AudioRecord started")

            for (stepMs in LISTEN_STEPS_MS) {
                while (System.currentTimeMillis() - startTime < stepMs) {
                    currentCoroutineContext().ensureActive()
                    val bytesRead = audioRecord.read(buffer, 0, bufferSize)
                    if (bytesRead > 0) {
                        outputStream.write(buffer, 0, bytesRead)
                    }
                }
                Timber.tag(TAG).d("Heard %d bytes in %dms", outputStream.size(), stepMs)
                emit(outputStream.toByteArray())
            }
        } finally {
            audioRecord.stop()
            audioRecord.release()
        }
    }

    private fun begin(run: Job) =
        synchronized(this) {
            currentRun?.cancel()
            currentRun = run
            _recognitionStatus.value = RecognitionStatus.Listening
        }

    private fun report(run: Job, status: RecognitionStatus) =
        synchronized(this) {
            if (currentRun === run) _recognitionStatus.value = status
        }

    private fun finish(run: Job, status: RecognitionStatus) =
        synchronized(this) {
            if (currentRun === run) {
                currentRun = null
                _recognitionStatus.value = status
            }
        }

    /**
     * Stops the recognition that is running, wherever it was started, and forgets the result.
     *
     * Only the status went back before: the microphone stayed on after Cancel, and the song it
     * found still came up and went into the history.
     */
    fun reset() =
        synchronized(this) {
            Timber.tag(TAG).d("Recognition state reset")
            currentRun?.cancel()
            currentRun = null
            _recognitionStatus.value = RecognitionStatus.Ready
        }

    /** Forgets a result that has been seen, and leaves a recognition that is still running alone. */
    fun clearResult() =
        synchronized(this) {
            if (currentRun == null) _recognitionStatus.value = RecognitionStatus.Ready
        }
}

/**
 * Looks up what has been [heard] while the microphone goes on listening, and stops both at the
 * first answer other than "no match". A lookup slowed down by the network skips the steps it
 * missed and goes on with the newest one, which holds everything heard until then.
 */
internal suspend fun findWhileListening(
    heard: Flow<ByteArray>,
    find: suspend (ByteArray) -> RecognitionStatus,
): RecognitionStatus =
    heard
        .conflate()
        .map { find(it) }
        .firstOrNull { it !is RecognitionStatus.NoMatch }
        ?: RecognitionStatus.NoMatch()
