/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.NotificationUtil
import androidx.media3.common.util.UnstableApi
import com.blazify.music.R
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Says which songs did not download, and how many have no file in Music. Each of the two is one
 * notification for all its songs. It used to be one for every song, so a playlist that met a full
 * phone buried everything else there, and none of them gave the reason.
 */
@OptIn(UnstableApi::class)
@Singleton
class DownloadFailures
@Inject
constructor(
    @ApplicationContext private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val notDownloaded = MutableStateFlow(FailedSongs())
    private val withoutFile = MutableStateFlow(FailedSongs())

    /** The message about files was still there, perhaps unread, when the app started. */
    private val filesUnread =
        context.getSystemService(NotificationManager::class.java).activeNotifications.any { it.id == WITHOUT_FILE_ID }

    init {
        // Songs that failed before the app was stopped are not all asked for again, so until another
        // one fails the old message stays.
        tell(notDownloaded.dropWhile { it.count == 0 }, NOT_DOWNLOADED_ID, R.string.download_failed_title) { songs ->
            if (songs.noRoom) context.getString(R.string.download_failed_no_room) else songs.titles
        }
        // Every missing file is made again at the start, and what was said of them is out of date.
        tell(withoutFile, WITHOUT_FILE_ID, R.string.download_no_file_title) { songs ->
            context.getString(if (songs.noRoom) R.string.download_no_file_no_room else R.string.download_no_file_desc)
        }
    }

    /** The download of [id] was given up on. */
    fun notDownloaded(
        id: String,
        title: String,
        error: Throwable?,
    ) = notDownloaded.update { it.plus(id, error, title) }

    /**
     * [id] is downloaded, but its file could not be made. [atStart] is for one tried again as the app
     * started: a full phone is worth another word, but a song whose file cannot be made at all would
     * come up at every start for ever.
     */
    fun withoutFile(
        id: String,
        error: Throwable,
        atStart: Boolean,
    ) {
        if (atStart && !filesUnread && !isOutOfRoom(error)) return
        withoutFile.update { it.plus(id, error) }
    }

    /** [id] is asked for again, downloaded after all or deleted. */
    fun forget(id: String) {
        notDownloaded.update { it.minus(id) }
        withoutFile.update { it.minus(id) }
    }

    private fun tell(
        failures: Flow<FailedSongs>,
        notificationId: Int,
        @StringRes title: Int,
        text: (FailedSongs) -> String,
    ) {
        scope.launch {
            failures.collect { songs ->
                val message = if (songs.count == 0) null else notification(context.getString(title, songs.count), text(songs))
                NotificationUtil.setNotification(context, notificationId, message)
                // A whole album can fail at once, and of messages that change many times a second
                // Android drops some: the count would stop short of the last songs.
                delay(UPDATE_INTERVAL_MS)
            }
        }
    }

    /** It goes out under the channel of the downloads, which is there since the first of them. */
    private fun notification(
        title: String,
        text: String,
    ): Notification =
        NotificationCompat.Builder(context, ExoDownloadService.CHANNEL_ID)
            .setSmallIcon(R.drawable.error)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .build()

    private companion object {
        const val NOT_DOWNLOADED_ID = ExoDownloadService.NOTIFICATION_ID + 1
        const val WITHOUT_FILE_ID = ExoDownloadService.NOTIFICATION_ID + 2
        const val UPDATE_INTERVAL_MS = 1_000L
    }
}

/** The songs of one message. A song counts once, however many times it failed. */
internal data class FailedSongs(
    private val songs: Map<String, Failure> = emptyMap(),
) {
    data class Failure(
        val noRoom: Boolean,
        val title: String?,
    )

    val count get() = songs.size

    /** A full phone stops every song after it too, so one is enough to name it as the reason. */
    val noRoom get() = songs.values.any { it.noRoom }

    val titles get() = songs.values.mapNotNull { it.title }.joinToString()

    fun plus(
        id: String,
        error: Throwable?,
        title: String? = null,
    ) = FailedSongs(songs + (id to Failure(isOutOfRoom(error), title)))

    fun minus(id: String) = FailedSongs(songs - id)
}

/** There is not enough room on the phone to begin with. */
internal class NoRoomException(
    message: String,
) : IOException(message)

/**
 * Whether [error] came of a full phone. When the room ran out half way, it goes by the words: part of
 * what writes a song gives no error number, and the words are the same everywhere.
 */
internal fun isOutOfRoom(error: Throwable?): Boolean =
    generateSequence(error) { it.cause }
        .take(MAX_CAUSES)
        .any { it is NoRoomException || NO_SPACE in it.message.orEmpty() }

private const val NO_SPACE = "No space left on device"

/** Deeper than errors are ever wrapped; one that names itself as its cause would go on for ever. */
private const val MAX_CAUSES = 10
