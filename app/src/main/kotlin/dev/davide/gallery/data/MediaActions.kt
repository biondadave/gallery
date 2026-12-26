package dev.davide.gallery.data

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import dev.davide.gallery.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What a delete attempt needs from the activity next. */
sealed interface DeleteOutcome {
    /** Rows are gone; just refresh. */
    data object Done : DeleteOutcome

    /** The system wants to ask the user first — launch this and refresh on the result. */
    data class NeedsConfirmation(val sender: IntentSender) : DeleteOutcome

    data object Failed : DeleteOutcome
}

object MediaActions {

    /** These are already provider URIs, so there is no FileProvider dance to do. */
    fun shareIntent(items: List<MediaItem>): Intent {
        val uris = ArrayList(items.map { it.uri })
        val type = when {
            items.all { !it.isVideo } -> "image/*"
            items.all { it.isVideo } -> "video/*"
            else -> "*/*"
        }
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                setType(type)
                putExtra(Intent.EXTRA_STREAM, uris.first())
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                setType(type)
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            }
        }
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, if (uris.size == 1) "Share" else "Share ${uris.size} items")
    }

    /**
     * Android 11+ has one call that asks about the whole selection at once, with the
     * system's own dialog — no permission of ours involved. On 10 there is no such
     * request, so we try the delete and let the provider hand back an intent when the
     * file belongs to another app.
     */
    suspend fun delete(context: Context, uris: List<Uri>): DeleteOutcome =
        withContext(Dispatchers.IO) {
            if (uris.isEmpty()) return@withContext DeleteOutcome.Done
            val resolver = context.contentResolver
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                return@withContext DeleteOutcome.NeedsConfirmation(
                    MediaStore.createDeleteRequest(resolver, uris).intentSender
                )
            }
            try {
                uris.forEach { resolver.delete(it, null, null) }
                DeleteOutcome.Done
            } catch (e: RecoverableSecurityException) {
                DeleteOutcome.NeedsConfirmation(e.userAction.actionIntent.intentSender)
            } catch (e: Exception) {
                DeleteOutcome.Failed
            }
        }
}
