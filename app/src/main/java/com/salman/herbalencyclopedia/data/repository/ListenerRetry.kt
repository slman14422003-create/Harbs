package com.salman.herbalencyclopedia.data.repository

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.retryWhen

internal const val MAX_LISTENER_RETRIES = 6L

internal fun isPermanentFirestoreError(t: Throwable): Boolean {
    val code = (t as? FirebaseFirestoreException)?.code ?: return false
    return code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
        code == FirebaseFirestoreException.Code.UNAUTHENTICATED ||
        code == FirebaseFirestoreException.Code.INVALID_ARGUMENT ||
        code == FirebaseFirestoreException.Code.FAILED_PRECONDITION
}

internal fun listenerBackoffMs(attempt: Long): Long =
    (1000L shl attempt.toInt().coerceIn(0, 6)).coerceAtMost(60_000L)

/**
 * Retries a failed snapshot-listener flow with exponential backoff (1s, 2s, 4s ... capped at 60s),
 * at most [maxRetries] times. Permanent errors (permission, auth, bad query) are not retried.
 * Every failure is logged; when retries are exhausted the original exception is propagated to the
 * collector so the caller can surface it and restart the listener explicitly (for example when
 * connectivity returns).
 */
internal fun <T> Flow<T>.retryWithBackoff(tag: String, maxRetries: Long = MAX_LISTENER_RETRIES): Flow<T> =
    retryWhen { cause, attempt ->
        when {
            cause is CancellationException -> false
            isPermanentFirestoreError(cause) || attempt >= maxRetries -> {
                Log.e(tag, "listener stopped (attempt=$attempt)", cause)
                false
            }
            else -> {
                Log.w(tag, "listener error, retrying (attempt=$attempt)", cause)
                delay(listenerBackoffMs(attempt))
                true
            }
        }
    }
