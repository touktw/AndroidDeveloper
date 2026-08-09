package com.touktw.devtool.feature.librarysearch

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@ExperimentalCoroutinesApi
class LibrarySearchViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<LibrarySearchRepository>()
    private val libraryEntity = LibraryEntity(LibrarySource.MAVEN_CENTRAL, "com.squareup.retrofit2", "retrofit", "2.11.0", 0L)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { repository.networkError } returns MutableStateFlow(false)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `debounces query updates before calling the repository`() = runTest(dispatcher) {
        every { repository.search("retrofit") } returns flowOf(listOf(libraryEntity))
        val viewModel = LibrarySearchViewModel(repository, debounceMs = 400)

        viewModel.updateQuery("r")
        viewModel.updateQuery("re")
        viewModel.updateQuery("retrofit")
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf(libraryEntity), viewModel.state.value.results)
        verify(exactly = 0) { repository.search("r") }
        verify(exactly = 0) { repository.search("re") }
        verify(exactly = 1) { repository.search("retrofit") }
    }

    @Test
    fun `blank query clears results without calling the repository`() = runTest(dispatcher) {
        val viewModel = LibrarySearchViewModel(repository, debounceMs = 400)

        viewModel.updateQuery("   ")
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(emptyList<LibraryEntity>(), viewModel.state.value.results)
        verify(exactly = 0) { repository.search(any()) }
    }

    @Test
    fun `reflects repository network error in state`() = runTest(dispatcher) {
        val networkError = MutableStateFlow(false)
        every { repository.networkError } returns networkError
        every { repository.search("retrofit") } returns flowOf(listOf(libraryEntity))
        val viewModel = LibrarySearchViewModel(repository, debounceMs = 400)

        viewModel.updateQuery("retrofit")
        dispatcher.scheduler.advanceUntilIdle()
        assertTrue(!viewModel.state.value.networkError)

        networkError.value = true
        dispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.state.value.networkError)
    }

    @Test
    fun `reflects a pre-existing network error immediately without waiting for the debounce window`() = runTest(dispatcher) {
        val networkError = MutableStateFlow(true)
        every { repository.networkError } returns networkError
        val viewModel = LibrarySearchViewModel(repository, debounceMs = 400)

        dispatcher.scheduler.runCurrent()

        assertTrue(viewModel.state.value.networkError)
    }

    @Test
    fun `manualRefresh delegates to the repository`() = runTest(dispatcher) {
        coEvery { repository.refreshGoogleMavenIndex() } returns true
        val viewModel = LibrarySearchViewModel(repository, debounceMs = 400)

        viewModel.manualRefresh()
        dispatcher.scheduler.advanceUntilIdle()

        coVerify { repository.refreshGoogleMavenIndex() }
    }
}
