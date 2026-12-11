package com.example.dz.data.repository

import com.example.dz.core.result.AppResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * One request per question, however many ask it: a request already on its way is joined rather
 * than sent again, and its answer is reused for [keepMillis] after it arrives.
 *
 * Requests run in [scope], not in the asker's. One whose asker has gone still finishes, and its
 * answer is there for whoever asks next. That is what lets the splash start Home's catalogue and
 * leave before it answers. Failures are not kept, so asking again after one sends a new request.
 *
 * At most [maxKept] answers are kept, oldest dropped first, since some questions (a book's
 * subject, for "more like this") are as many as the books opened.
 */
internal class SharedAnswers<K, V>(
    private val scope: CoroutineScope,
    private val keepMillis: Long,
    private val now: () -> Long,
    private val maxKept: Int = 50,
) {
    private class Kept<V>(val at: Long, val value: V)

    private val lock = Mutex()
    private val running = mutableMapOf<K, Deferred<AppResult<V>>>()

    /** Oldest first: a map keeps the order its keys went in. */
    private val kept = mutableMapOf<K, Kept<V>>()

    suspend fun get(key: K, fetch: suspend () -> AppResult<V>): AppResult<V> {
        val request = lock.withLock {
            kept[key]?.let { answer ->
                if (now() - answer.at < keepMillis) return AppResult.Success(answer.value)
                kept.remove(key)
            }
            running.getOrPut(key) { scope.async { fetchAndKeep(key, fetch) } }
        }
        return request.await()
    }

    private suspend fun fetchAndKeep(key: K, fetch: suspend () -> AppResult<V>): AppResult<V> {
        var result: AppResult<V>? = null
        try {
            return fetch().also { result = it }
        } finally {
            // Always let go of the running request, or a request that threw would be joined forever.
            withContext(NonCancellable) {
                lock.withLock {
                    running.remove(key)
                    (result as? AppResult.Success)?.let { keep(key, it.data) }
                }
            }
        }
    }

    private fun keep(key: K, value: V) {
        val at = now()
        kept.remove(key)
        kept[key] = Kept(at, value)
        kept.entries.removeAll { at - it.value.at >= keepMillis }
        while (kept.size > maxKept) kept.remove(kept.keys.first())
    }
}
