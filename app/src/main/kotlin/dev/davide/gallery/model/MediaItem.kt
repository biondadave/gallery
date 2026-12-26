package dev.davide.gallery.model

import android.net.Uri

/**
 * One row of the timeline.
 *
 * Deliberately small — a phone with 30k pictures builds 30k of these, and everything
 * expensive (size, dimensions, path, capture time) is left to [dev.davide.gallery.data.MediaDetails]
 * to fetch for the single row whose info sheet is open.
 */
data class MediaItem(
    val id: Long,
    val uri: Uri,
    val isVideo: Boolean,
    /**
     * When this landed on the phone, in milliseconds. MediaStore keeps DATE_ADDED in
     * *seconds*; the conversion happens once, in MediaQuery, and never again.
     */
    val addedAt: Long,
    /** Only used to key the thumbnail cache, so an edited file re-decodes. */
    val modifiedAt: Long,
    /** Local day of [addedAt] as an epoch day. Precomputed: grouping and search both
     *  run on every keystroke, and neither should be building LocalDate objects. */
    val epochDay: Int,
    val durationMs: Long,
    val displayName: String,
    val source: String,
)
