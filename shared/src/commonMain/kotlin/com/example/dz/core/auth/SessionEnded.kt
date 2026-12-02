package com.example.dz.core.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Carries the news that the server refused to renew the session, which has already been cleared
 * on this device by then.
 *
 * Only the request that hit the refusal hears about it directly, and a screen on its own can do
 * nothing with "sign in to continue" but offer a Try again that cannot work. So the refusal is
 * reported here as well, and the navigation takes the reader straight to sign-in.
 *
 * Held as state rather than fired as an event, so a refusal that lands while nothing is listening
 * (the app in the background, say) is still there when something is, until [consume] takes it.
 */
class SessionEnded {

    /** What a refusal leaves behind: the address the session belonged to, for the sign-in box. */
    data class Ending(val email: String?)

    private val _pending = MutableStateFlow<Ending?>(null)
    val pending: StateFlow<Ending?> = _pending.asStateFlow()

    fun report(email: String?) = _pending.update { Ending(email) }

    /** Takes [ending] off the queue, unless a newer one has already replaced it. */
    fun consume(ending: Ending) {
        _pending.compareAndSet(ending, null)
    }
}
