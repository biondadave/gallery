package dev.davide.gallery.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.CancellationSignal
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.davide.gallery.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.max

/**
 * Grid and viewer bitmaps.
 *
 * Everything goes through [android.content.ContentResolver.loadThumbnail] first. It reads
 * MediaStore's own thumbnail cache — so most cells cost a file read rather than a decode —
 * it treats video exactly like stills, and, unlike BitmapFactory, **it applies EXIF
 * orientation**. Hand-rolled galleries that skip it are the ones showing sideways photos.
 */
object Thumbnails {

    /**
     * A grid holds far more live bitmaps than a file list does, so this is a share of the
     * heap rather than a fixed budget — clamped, because maxMemory on a big phone is
     * larger than anything a thumbnail cache should claim.
     */
    private val cache = object : LruCache<String, ImageBitmap>(
        (Runtime.getRuntime().maxMemory() / 8)
            .coerceIn(8L * 1024 * 1024, 96L * 1024 * 1024).toInt()
    ) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    /**
     * Four decodes at a time. Without a cap, one hard fling queues a request per cell it
     * flew past and the grid keeps stuttering for seconds after your finger has left it.
     */
    private val gate = Semaphore(4)

    /** Keyed on mtime too, so an edited file does not keep its stale preview. */
    private fun key(item: MediaItem, sizePx: Int) = "${item.id}:${item.modifiedAt}:$sizePx"

    suspend fun grid(context: Context, item: MediaItem, sizePx: Int): ImageBitmap? {
        val key = key(item, sizePx)
        cache.get(key)?.let { return it }
        return gate.withPermit {
            // Another cell may have decoded the same row while we waited for a permit.
            cache.get(key) ?: decodeOnIo(context, item, sizePx)
                ?.asImageBitmap()
                ?.also { cache.put(key, it) }
        }
    }

    /**
     * Full-screen bitmap for the viewer, deliberately uncached: one of these is a few
     * megabytes, and the pager only ever needs three of them alive at once.
     */
    suspend fun preview(context: Context, item: MediaItem, maxPx: Int): ImageBitmap? =
        gate.withPermit {
            withContext(Dispatchers.IO) {
                val bitmap = if (item.isVideo) {
                    // A video page shows a poster frame; the player takes over on tap.
                    thumbnail(context, item, maxPx, signalTiedToJob())
                } else {
                    decodeImage(context, item.uri, maxPx)
                        ?: thumbnail(context, item, maxPx, signalTiedToJob())
                }
                bitmap?.asImageBitmap()
            }
        }

    private suspend fun decodeOnIo(context: Context, item: MediaItem, sizePx: Int): Bitmap? =
        withContext(Dispatchers.IO) { thumbnail(context, item, sizePx, signalTiedToJob()) }

    /**
     * Ties the provider call to the coroutine, so a thumbnail scrolled past is abandoned
     * inside MediaProvider rather than decoded in full for nobody.
     */
    private suspend fun signalTiedToJob(): CancellationSignal {
        val signal = CancellationSignal()
        coroutineContext.job.invokeOnCompletion { signal.cancel() }
        return signal
    }

    private fun thumbnail(
        context: Context,
        item: MediaItem,
        sizePx: Int,
        signal: CancellationSignal,
    ): Bitmap? = try {
        context.contentResolver.loadThumbnail(item.uri, Size(sizePx, sizePx), signal)
    } catch (e: Throwable) {
        // Do not pay for the fallback when the answer is simply no longer wanted.
        when {
            signal.isCanceled -> null
            item.isVideo -> decodeVideoFrame(context, item.uri, sizePx)
            else -> decodeImage(context, item.uri, sizePx)
        }
    }

    /** ImageDecoder subsamples during decode, so a 50 MP photo never lands on the heap whole. */
    private fun decodeImage(context: Context, uri: Uri, maxPx: Int): Bitmap? = try {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val longest = max(info.size.width, info.size.height)
            decoder.setTargetSampleSize(max(1, longest / maxPx))
            decoder.isMutableRequired = false
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } catch (e: Throwable) {
        null // corrupt files and OOM both mean "no preview"
    }

    private fun decodeVideoFrame(context: Context, uri: Uri, sizePx: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.getScaledFrameAtTime(
                0,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                sizePx,
                sizePx,
            )
        } catch (e: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
