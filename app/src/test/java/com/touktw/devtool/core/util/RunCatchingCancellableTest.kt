package com.touktw.devtool.core.util

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

@ExperimentalCoroutinesApi
class RunCatchingCancellableTest {

    @Test
    fun `returns the value on success`() {
        assertEquals(42, runCatchingCancellable { 42 }.getOrNull())
    }

    @Test
    fun `captures ordinary failures just like runCatching`() {
        val result = runCatchingCancellable { error("boom") }

        assertTrue(result.isFailure)
        assertEquals("boom", result.exceptionOrNull()?.message)
    }

    @Test
    fun `rethrows CancellationException instead of capturing it`() {
        assertThrows<CancellationException> {
            runCatchingCancellable { throw CancellationException("cancelled") }
        }
    }

    @Test
    fun `a cancelled coroutine actually stops instead of continuing past the block`() = runTest {
        val gate = CompletableDeferred<Unit>()
        var reachedCodeAfterBlock = false

        val job = launch {
            runCatchingCancellable { gate.await() }
            reachedCodeAfterBlock = true
        }
        advanceUntilIdle()
        job.cancel()
        advanceUntilIdle()

        assertFalse(reachedCodeAfterBlock)
    }
}
