package com.erkantaylan.listenalong.core.ui

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map

/** A short message for the user; with [action] ("Undo") it stays a little longer. */
class Notice(val text: String, val action: String? = null, val onAction: () -> Unit = {})

/**
 * Short confirmations and errors ("Added to Road trip", "Could not rename the
 * playlist: …"). ViewModels [say] them; the app shell shows each one once, in
 * a snackbar. One per process, in the app container.
 */
class UserMessages {
    private val _notices = MutableSharedFlow<Notice>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val notices: SharedFlow<Notice> = _notices.asSharedFlow()
    val messages: Flow<String> = _notices.map { it.text }

    fun say(text: String) {
        _notices.tryEmit(Notice(text))
    }

    fun offerUndo(text: String, undo: () -> Unit) {
        _notices.tryEmit(Notice(text, "Undo", undo))
    }
}
