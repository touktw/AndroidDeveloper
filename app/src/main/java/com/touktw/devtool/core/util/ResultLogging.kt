package com.touktw.devtool.core.util

import kotlinx.coroutines.CancellationException
import timber.log.Timber

/**
 * Like [runCatching], but never swallows a [CancellationException].
 *
 * Plain `runCatching` catches [Throwable], so inside a coroutine it also captures the
 * [CancellationException] thrown when the caller's job is cancelled and reports it as an
 * ordinary failure. That both breaks structured concurrency (the coroutine keeps running
 * after it was cancelled) and turns a normal cancellation - e.g. `flatMapLatest` dropping a
 * stale search - into a user-visible "failure". This variant rethrows cancellation and
 * behaves exactly like `runCatching` for every other throwable.
 *
 * Declared `inline` so it works the same way as `runCatching` inside suspend functions.
 */
inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
    runCatching(block).onFailure { if (it is CancellationException) throw it }

/**
 * Logs the throwable via Timber when this [Result] is a failure, then returns
 * the [Result] unchanged so it can keep chaining into getOrDefault/getOrNull/fold.
 */
fun <T> Result<T>.logOnFailure(message: String? = null): Result<T> = onFailure { throwable ->
    if (message != null) {
        Timber.e(throwable, message)
    } else {
        Timber.e(throwable)
    }
}
