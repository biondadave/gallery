package dev.davide.gallery.data

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The expensive half of a row, fetched one row at a time when the info sheet opens.
 * Keeping these columns out of the timeline query is what lets the list stay cheap.
 */
data class MediaDetails(
    val relativePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    /** Capture time in milliseconds — note DATE_TAKEN is ms where DATE_ADDED is seconds.
     *  0 when the file carries no capture metadata, which is most non-camera media. */
    val takenAt: Long,
)

object MediaDetailsQuery {

    suspend fun load(context: Context, uri: Uri): MediaDetails? = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.DATE_TAKEN,
        )
        try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@withContext null
                MediaDetails(
                    relativePath = c.getString(0) ?: "",
                    mimeType = c.getString(1) ?: "",
                    sizeBytes = c.getLong(2),
                    width = c.getInt(3),
                    height = c.getInt(4),
                    takenAt = c.getLong(5),
                )
            }
        } catch (e: Exception) {
            null
        }
    }
}
