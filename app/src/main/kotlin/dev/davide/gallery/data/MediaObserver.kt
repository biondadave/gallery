package dev.davide.gallery.data

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Emits whenever the media database changes underneath us — a screenshot, a download,
 * a picture arriving in a chat. Callers debounce and re-query; the app should never
 * need a pull-to-refresh to show something that just landed.
 */
fun mediaChanges(context: Context): Flow<Unit> = callbackFlow {
    val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            trySend(Unit)
        }
    }
    val resolver = context.contentResolver
    // notifyForDescendants: the provider notifies on the individual row URI, not the
    // collection, so without this a new photo would go unnoticed.
    resolver.registerContentObserver(MediaQuery.imageCollection(), true, observer)
    resolver.registerContentObserver(MediaQuery.videoCollection(), true, observer)
    awaitClose { resolver.unregisterContentObserver(observer) }
}
