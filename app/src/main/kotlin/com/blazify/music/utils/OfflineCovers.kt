package com.blazify.music.utils

import android.content.Context
import coil3.disk.DiskCache
import coil3.imageLoader
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import com.blazify.music.ui.utils.resize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.security.MessageDigest

/**
 * Pictures kept on the phone for the songs saved on it, downloaded or whole in the song cache: their
 * covers, and those of their albums and artists. A song that plays offline also looks right offline.
 *
 * The image cache alone cannot promise that: it holds only what happened to be shown, at whatever
 * size it was shown, and it throws the oldest away when it fills. Here a picture is saved once, at
 * the player's size, and every screen that asks for it — at any size — gets it from here. It stays
 * as long as a saved song needs it: see [keepOnly].
 */
object OfflineCovers {
    private const val TAG = "OfflineCovers"

    /** The size the player shows a cover at; every smaller use scales down from it. */
    private const val SAVED_SIZE = 1080

    private const val SIZE_PAUSE_MS = 500L

    private val client by lazy { com.blazify.innertube.NetworkRoute.applyTo(OkHttpClient.Builder()).build() }

    /** One picture at a time: the songs of an album finish together, and all ask for the same cover. */
    private val saving = Mutex()

    /** Goes up each time pictures are saved or deleted. */
    private val changes = MutableStateFlow(0)

    private fun dir(context: Context) = File(context.filesDir, "covers")

    /**
     * One name for every size of the same picture: the sizing YouTube's image addresses carry
     * after `=` (`=w544-h544…`, `=s88…`) and any query are left out.
     */
    internal fun key(url: String): String {
        val base =
            if ("googleusercontent.com/" in url || "ggpht.com/" in url) {
                url.substringBefore('=')
            } else {
                url.substringBefore('?')
            }
        val digest = MessageDigest.getInstance("SHA-1").digest(base.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun fileFor(context: Context, url: String): File? =
        File(dir(context), key(url)).takeIf { it.isFile && it.length() > 0 }

    /** The space the pictures take, in bytes, counted again whenever some come or go. */
    fun size(context: Context): Flow<Long> =
        changes
            .transform {
                emit(dir(context).listFiles().orEmpty().sumOf { it.length() })
                // Hundreds can be saved in a row, and each count goes through the whole folder.
                delay(SIZE_PAUSE_MS)
            }.flowOn(Dispatchers.IO)

    /**
     * Save the cover at [url], unless it already is. Quietly does nothing without a connection.
     *
     * The player has mostly just shown the cover at this very size, so it is taken from the image
     * cache when it is there, and downloaded only when it is not.
     */
    suspend fun save(context: Context, url: String?) {
        if (url.isNullOrBlank() || !url.startsWith("http")) return
        withContext(Dispatchers.IO) {
            saving.withLock {
                if (fileFor(context, url) != null) return@withLock
                runCatching {
                    val target = File(dir(context).apply { mkdirs() }, key(url))
                    val part = File(target.path + ".part")
                    val address = url.resize(SAVED_SIZE, SAVED_SIZE)
                    val images = context.imageLoader.diskCache
                    if (images == null || !copyFrom(images, address, part)) download(address, part)
                    if (!part.renameTo(target)) error("could not put the file in its place")
                    // From now on the picture is served from here, and the other copy only takes up space.
                    images?.remove(address)
                    changes.update { it + 1 }
                }.onFailure { Timber.tag(TAG).d("could not save cover: ${it.message}") }
            }
        }
    }

    /** Copies the picture kept under [address] in the image cache to [target]. False when it is not there. */
    internal fun copyFrom(
        images: DiskCache,
        address: String,
        target: File,
    ): Boolean {
        val picture = images.openSnapshot(address) ?: return false
        picture.use { it.data.toFile().copyTo(target, overwrite = true) }
        return true
    }

    private fun download(
        address: String,
        target: File,
    ) = client.newCall(Request.Builder().url(address).build()).execute().use { response ->
        if (!response.isSuccessful) error("HTTP ${response.code}")
        val body = response.body ?: error("empty answer")
        target.outputStream().use { out -> body.byteStream().copyTo(out) }
    }

    /**
     * Keeps the pictures at the addresses [wanted] gives and no others: what is left of songs that
     * are gone is deleted, and what is missing is fetched.
     *
     * The folder is read first and only then is [wanted] asked. The other way round, the cover of a
     * song saved in between would be in the folder but not among the wanted, and be deleted. And if
     * [wanted] fails, nothing is deleted: no answer does not mean that no song is saved.
     */
    suspend fun keepOnly(
        context: Context,
        wanted: suspend () -> List<String>,
    ) = withContext(Dispatchers.IO) {
        val kept = dir(context).list().orEmpty().toList()
        val addresses =
            try {
                wanted()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Could not tell which covers are needed, all of them stay")
                return@withContext
            }
        val leftOver = leftOver(kept, addresses)
        if (leftOver.isNotEmpty()) {
            saving.withLock { leftOver.forEach { File(dir(context), it).delete() } }
            changes.update { it + 1 }
        }
        addresses.forEach { save(context, it) }
    }

    /** Which of the [kept] files are none of the [wanted] pictures. One that was never finished is among them. */
    internal fun leftOver(
        kept: List<String>,
        wanted: List<String>,
    ): List<String> = kept - wanted.map(::key).toSet()

    /**
     * Serves a saved cover in place of the address asked for: straight away, since the picture
     * never changes and it spares the data, and in particular when there is no connection.
     */
    class Serve(private val context: Context) : Interceptor {
        override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
            // Screens ask with the address as text; the lock screen and the notification ask
            // with a Uri. Read as text only, those went to the network and came back with no
            // cover whenever the phone was offline.
            val url =
                when (val data = chain.request.data) {
                    is String -> data
                    is android.net.Uri, is coil3.Uri -> data.toString()
                    else -> return chain.proceed()
                }
            if (!url.startsWith("http")) return chain.proceed()
            val saved = fileFor(context, url) ?: return chain.proceed()
            return chain.withRequest(chain.request.newBuilder().data(saved).build()).proceed()
        }
    }
}
