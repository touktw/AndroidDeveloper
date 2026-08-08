package com.touktw.devtool.core.util

import timber.log.Timber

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
