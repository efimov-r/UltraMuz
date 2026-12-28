/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.recognition

import com.blazify.shazamkit.models.RecognitionResult
import com.blazify.shazamkit.models.RecognitionStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The recording here is only as long as its number: one byte for the first step, two for the next. */
class FindWhileListeningTest {
    private val asked = mutableListOf<Int>()

    private val song =
        RecognitionStatus.Success(
            RecognitionResult(
                trackId = "1",
                title = "Song",
                artist = "Artist",
                album = null,
                coverArtUrl = null,
                coverArtHqUrl = null,
                genre = null,
                releaseDate = null,
                label = null,
                lyrics = null,
                shazamUrl = null,
                appleMusicUrl = null,
                spotifyUrl = null,
                isrc = null,
            ),
        )

    @Test
    fun `a song known from the first seconds stops the recording`() = runBlocking {
        var stopped = false
        val heard =
            flow {
                try {
                    emit(ByteArray(1))
                    awaitCancellation()
                } finally {
                    stopped = true
                }
            }

        assertEquals(song, findWhileListening(heard) { song })
        assertTrue(stopped)
    }

    @Test
    fun `a song not known yet is asked about again with more of it heard`() = runBlocking {
        val answered = List(2) { CompletableDeferred<Unit>() }
        val heard =
            flow {
                emit(ByteArray(1))
                answered[0].await()
                emit(ByteArray(2))
                answered[1].await()
                emit(ByteArray(3))
            }

        val status =
            findWhileListening(heard) { audio ->
                asked += audio.size
                answered.getOrNull(audio.size - 1)?.complete(Unit)
                if (audio.size == 3) song else RecognitionStatus.NoMatch()
            }

        assertEquals(song, status)
        assertEquals(listOf(1, 2, 3), asked)
    }

    @Test
    fun `after a slow answer everything heard since is asked about at once`() = runBlocking {
        val lookingUp = CompletableDeferred<Unit>()
        val heardAll = CompletableDeferred<Unit>()
        val heard =
            flow {
                emit(ByteArray(1))
                lookingUp.await()
                emit(ByteArray(2))
                emit(ByteArray(3))
                heardAll.complete(Unit)
            }

        val status =
            findWhileListening(heard) { audio ->
                asked += audio.size
                if (audio.size == 1) {
                    lookingUp.complete(Unit)
                    heardAll.await()
                }
                RecognitionStatus.NoMatch()
            }

        assertTrue(status is RecognitionStatus.NoMatch)
        assertEquals(listOf(1, 3), asked) // the second step is inside the third
    }

    @Test
    fun `an error is shown at once, not after the whole recording`() = runBlocking {
        val offline = RecognitionStatus.Error("offline")

        val status =
            findWhileListening(flowOf(ByteArray(1), ByteArray(2))) { audio ->
                asked += audio.size
                offline
            }

        assertEquals(offline, status)
        assertEquals(1, asked.size)
    }
}
