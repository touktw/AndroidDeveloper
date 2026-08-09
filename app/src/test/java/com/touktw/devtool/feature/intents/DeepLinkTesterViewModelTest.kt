package com.touktw.devtool.feature.intents

import com.touktw.devtool.support.CommonEvent
import com.touktw.devtool.support.Event
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@ExperimentalCoroutinesApi
class DeepLinkTesterViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state loads history from the store`() {
        val store = mockk<IntentHistoryStore> { every { load() } returns listOf("myapp://a", "myapp://b") }

        val viewModel = DeepLinkTesterViewModel(store)

        assertEquals(listOf("myapp://a", "myapp://b"), viewModel.state.value.history)
    }

    @Test
    fun `prepareLaunch with blank input does nothing and returns null`() {
        val store = mockk<IntentHistoryStore> { every { load() } returns emptyList() }
        val viewModel = DeepLinkTesterViewModel(store)

        val result = viewModel.prepareLaunch("   ")

        assertNull(result)
        verify(exactly = 0) { store.record(any()) }
    }

    @Test
    fun `prepareLaunch trims input, records it, and updates state`() {
        val store = mockk<IntentHistoryStore>(relaxed = true) {
            every { load() } returnsMany listOf(emptyList(), listOf("myapp://a"))
        }
        val viewModel = DeepLinkTesterViewModel(store)

        val result = viewModel.prepareLaunch("  myapp://a  ")

        assertEquals("myapp://a", result)
        verify { store.record("myapp://a") }
        assertEquals("myapp://a", viewModel.state.value.uriInput)
        assertEquals(listOf("myapp://a"), viewModel.state.value.history)
    }

    @Test
    fun `deleteHistoryItem removes from store and updates state`() {
        val store = mockk<IntentHistoryStore>(relaxed = true) {
            every { load() } returnsMany listOf(listOf("myapp://a"), emptyList())
        }
        val viewModel = DeepLinkTesterViewModel(store)
        assertEquals(listOf("myapp://a"), viewModel.state.value.history)

        viewModel.deleteHistoryItem("myapp://a")

        verify { store.remove("myapp://a") }
        assertEquals(emptyList<String>(), viewModel.state.value.history)
    }

    @Test
    fun `reportLaunchFailed sends an error event`() = runTest(dispatcher) {
        val store = mockk<IntentHistoryStore> { every { load() } returns emptyList() }
        val viewModel = DeepLinkTesterViewModel(store)

        val events = mutableListOf<Event>()
        val collectJob = launch { viewModel.event.toList(events) }
        viewModel.reportLaunchFailed()
        dispatcher.scheduler.advanceUntilIdle()
        collectJob.cancel()

        assertEquals(1, events.size)
        assertEquals("실행할 수 있는 앱이 없습니다.", (events.single() as CommonEvent.Error).message)
    }
}
