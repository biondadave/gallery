package dev.davide.gallery.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.CancellationSignal
import android.provider.MediaStore
import dev.davide.gallery.model.MediaItem
import dev.davide.gallery.model.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import kotlin.coroutines.coroutineContext

/**
 * The whole point of the app: everything on the phone, ordered by when it *arrived*.
 *
 * Stock galleries sort on DATE_TAKEN, the capture time baked into the file, so anything
 * you were sent or copied across lands wherever it was originally shot — months back,
 * nowhere near where you just put it. DATE_ADDED is the moment MediaStore first saw the
 * row, which is as close as Android gets to "when this appeared on my phone".
 */
object MediaQuery {

    /**
     * Two collection queries rather than one MediaStore.Files query over
     * `media_type IN (1, 3)`.
     *
     * Android 14's partial photo access ("Select photos") is scoped to the visual media
     * collections; a Files query is not guaranteed to be filtered the same way. Asking
     * Images and Video directly is correct under both a full and a partial grant, and
     * hands back type-correct URIs into the bargain. The merge is one sort of a list we
     * already hold, which costs nothing next to the two cursors.
     */
    suspend fun load(context: Context): List<MediaItem> = withContext(Dispatchers.IO) {
        val signal = CancellationSignal()
        coroutineContext.job.invokeOnCompletion { signal.cancel() }

        val zone = ZoneId.systemDefault()
        val images = query(context, imageCollection(), isVideo = false, zone = zone, signal = signal)
        val videos = query(context, videoCollection(), isVideo = true, zone = zone, signal = signal)

        // The _ID tiebreak is not cosmetic. DATE_ADDED has one-second resolution, so a
        // folder of 40 pictures copied across in one second has 40 rows with the same
        // key; without a second sort term the provider's arbitrary order leaks through
        // and the grid reshuffles itself between refreshes. Row ids climb with insertion.
        (images + videos).sortedWith(
            compareByDescending<MediaItem> { it.addedAt }.thenByDescending { it.id }
        )
    }

    fun imageCollection(): Uri = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)

    fun videoCollection(): Uri = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)

    private fun query(
        context: Context,
        collection: Uri,
        isVideo: Boolean,
        zone: ZoneId,
        signal: CancellationSignal,
    ): List<MediaItem> = try {
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            add(MediaStore.MediaColumns.RELATIVE_PATH)
            // Meaningless on a still, and some providers are fussy about being asked.
            if (isVideo) add(MediaStore.MediaColumns.DURATION)
        }.toTypedArray()

        val order = "${MediaStore.MediaColumns.DATE_ADDED} DESC, ${MediaStore.MediaColumns._ID} DESC"

        val found = ArrayList<MediaItem>()
        context.contentResolver.query(collection, projection, null, null, order, signal)?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val addedCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            val modifiedCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            val nameCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val bucketCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            val pathCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
            val durationCol = if (isVideo) c.getColumnIndex(MediaStore.MediaColumns.DURATION) else -1

            found.ensureCapacity(c.count)
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                // Seconds, both of them. A handful of rows come back with no date_added
                // at all; without the fallback they would pile up at the bottom of time.
                val addedSec = c.getLong(addedCol)
                val modifiedSec = c.getLong(modifiedCol)
                val added = (if (addedSec > 0L) addedSec else modifiedSec) * 1000L

                found += MediaItem(
                    id = id,
                    uri = ContentUris.withAppendedId(collection, id),
                    isVideo = isVideo,
                    addedAt = added,
                    modifiedAt = modifiedSec,
                    epochDay = Instant.ofEpochMilli(added).atZone(zone).toLocalDate()
                        .toEpochDay().toInt(),
                    durationMs = if (durationCol >= 0) c.getLong(durationCol) else 0L,
                    displayName = c.getString(nameCol) ?: "",
                    source = Source.classify(c.getString(pathCol), c.getString(bucketCol)),
                )
            }
        }
        found
    } catch (e: Exception) {
        // A provider that refuses the query means an empty collection, not a crash.
        emptyList()
    }
}
