package com.touktw.devtool.feature.logcat

import com.touktw.devtool.support.CommonEvent
import com.touktw.devtool.support.Event
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@ExperimentalCoroutinesApi
class LogcatViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    private val infoLine = LogLine("08-08 10:00:00.000", 100, 100, LogLevel.INFO, "TagA", "info message")
    private val warnLine = LogLine("08-08 10:00:00.100", 200, 200, LogLevel.WARN, "TagB", "warn message")
    private val errorLine = LogLine("08-08 10:00:00.200", 300, 300, LogLevel.ERROR, "TagC", "error message")

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `streams lines from the reader into state when permission is granted`() = runTest(dispatcher) {
        val reader = mockk<LogcatReader> { every { start() } returns flowOf(infoLine, warnLine) }
        val resolver = mockk<PackageNameResolver> { every { resolve(any()) } returns null }

        val viewModel = LogcatViewModel(reader, resolver, hasPermission = { true }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf(infoLine, warnLine), viewModel.state.value.lines)
    }

    @Test
    fun `resolves package name for each line via the injected resolver`() = runTest(dispatcher) {
        val reader = mockk<LogcatReader> { every { start() } returns flowOf(infoLine) }
        val resolver = mockk<PackageNameResolver> { every { resolve(100) } returns "com.example.app" }

        val viewModel = LogcatViewModel(reader, resolver, hasPermission = { true }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals("com.example.app", viewModel.state.value.lines.single().packageName)
    }

    @Test
    fun `minLevel filters displayedLines but keeps lines intact`() = runTest(dispatcher) {
        val reader = mockk<LogcatReader> { every { start() } returns flowOf(infoLine, warnLine, errorLine) }
        val resolver = mockk<PackageNameResolver> { every { resolve(any()) } returns null }
        val viewModel = LogcatViewModel(reader, resolver, hasPermission = { true }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.updateMinLevel(LogLevel.WARN)

        assertEquals(3, viewModel.state.value.lines.size)
        assertEquals(listOf(warnLine, errorLine), viewModel.state.value.displayedLines)
    }

    @Test
    fun `searchQuery matches tag, message, or resolved package name`() = runTest(dispatcher) {
        val reader = mockk<LogcatReader> { every { start() } returns flowOf(infoLine, warnLine, errorLine) }
        val resolver = mockk<PackageNameResolver> {
            every { resolve(100) } returns null
            every { resolve(200) } returns null
            every { resolve(300) } returns "com.example.target"
        }
        val viewModel = LogcatViewModel(reader, resolver, hasPermission = { true }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.updateSearchQuery("TagA")
        assertEquals(listOf(infoLine), viewModel.state.value.displayedLines)

        viewModel.updateSearchQuery("warn message")
        assertEquals(listOf(warnLine), viewModel.state.value.displayedLines)

        viewModel.updateSearchQuery("example.target")
        assertEquals(listOf(errorLine.copy(packageName = "com.example.target")), viewModel.state.value.displayedLines)
    }

    @Test
    fun `clear empties lines without stopping the stream`() = runTest(dispatcher) {
        val source = MutableSharedFlow<LogLine>()
        val reader = mockk<LogcatReader> { every { start() } returns source }
        val resolver = mockk<PackageNameResolver> { every { resolve(any()) } returns null }
        val viewModel = LogcatViewModel(reader, resolver, hasPermission = { true }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        source.emit(infoLine)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, viewModel.state.value.lines.size)

        viewModel.clear()
        assertTrue(viewModel.state.value.lines.isEmpty())

        source.emit(warnLine)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(listOf(warnLine), viewModel.state.value.lines)
    }

    @Test
    fun `does not start streaming when permission is not granted`() = runTest(dispatcher) {
        val reader = mockk<LogcatReader>()
        val resolver = mockk<PackageNameResolver>()

        val viewModel = LogcatViewModel(reader, resolver, hasPermission = { false }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        assertFalse(viewModel.state.value.isStreaming)
        assertTrue(viewModel.state.value.lines.isEmpty())
        verify(exactly = 0) { reader.start() }
    }

    @Test
    fun `refreshPermission starts streaming once permission becomes available`() = runTest(dispatcher) {
        var granted = false
        val reader = mockk<LogcatReader> { every { start() } returns flowOf(infoLine) }
        val resolver = mockk<PackageNameResolver> { every { resolve(any()) } returns null }
        val viewModel = LogcatViewModel(reader, resolver, hasPermission = { granted }, ioDispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()
        assertTrue(viewModel.state.value.lines.isEmpty())

        granted = true
        viewModel.refreshPermission()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf(infoLine), viewModel.state.value.lines)
    }

    @Test
    fun `sends an error event and stops streaming when the reader throws`() = runTest(dispatcher) {
        val reader = mockk<LogcatReader> { every { start() } returns flow { throw RuntimeException("boom") } }
        val resolver = mockk<PackageNameResolver>()
        val viewModel = LogcatViewModel(reader, resolver, hasPermission = { true }, ioDispatcher = dispatcher)

        val events = mutableListOf<Event>()
        val collectJob = launch { viewModel.event.toList(events) }
        dispatcher.scheduler.advanceUntilIdle()
        collectJob.cancel()

        assertFalse(viewModel.state.value.isStreaming)
        assertEquals(1, events.size)
        assertEquals("boom", (events.single() as CommonEvent.Error).message)
    }
}
