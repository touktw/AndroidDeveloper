package com.touktw.devtool.feature.quicklaunch

import com.touktw.devtool.feature.deviceinfo.InstalledAppsProvider
import com.touktw.devtool.feature.deviceinfo.InstalledAppSummary
import com.touktw.devtool.feature.devoptions.AdbSettingsRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class AddQuickLaunchViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun summary(packageName: String, appName: String, isSystemApp: Boolean = false) =
        InstalledAppSummary(packageName, appName, versionName = "1.0", isSystemApp = isSystemApp, icon = null)

    private fun buildViewModel(
        apps: List<InstalledAppSummary>,
        launchableIds: Set<String> = apps.map { it.packageName }.toSet(),
        counts: Map<String, Int> = emptyMap(),
        pinned: Set<String> = emptySet(),
        debugOff: Set<String> = emptySet(),
        adbSettingsRepository: AdbSettingsRepository = mockk(relaxed = true),
        hasAdbPermission: () -> Boolean = { true },
    ): AddQuickLaunchViewModel {
        val installedAppsProvider = mockk<InstalledAppsProvider> {
            every { listInstalledApps() } returns apps
        }
        val filter = mockk<QuickLaunchAppFilter> {
            every { isLaunchable(any()) } answers { firstArg<String>() in launchableIds }
        }
        val launchCountStore = mockk<AppLaunchCountStore>(relaxed = true) {
            every { loadCounts() } returns counts
        }
        val pinnedAppsStore = mockk<PinnedAppsStore>(relaxed = true) {
            every { loadPinned() } returns pinned
        }
        val debugOffOnLaunchStore = mockk<DebugOffOnLaunchStore>(relaxed = true) {
            every { loadEnabled() } returns debugOff
        }
        return AddQuickLaunchViewModel(
            installedAppsProvider,
            filter,
            launchCountStore,
            pinnedAppsStore,
            debugOffOnLaunchStore,
            adbSettingsRepository,
            hasAdbPermission,
            dispatcher,
        )
    }

    @Test
    fun `only launchable apps are shown`() = runTest(dispatcher) {
        val viewModel = buildViewModel(
            apps = listOf(summary("com.a", "A"), summary("com.b", "B")),
            launchableIds = setOf("com.a"),
        )
        dispatcher.scheduler.advanceUntilIdle()

        val ids = viewModel.state.value.displayedApps.map { it.packageName }
        assertEquals(listOf("com.a"), ids)
    }

    @Test
    fun `apps are sorted by launch count descending, then name`() = runTest(dispatcher) {
        val viewModel = buildViewModel(
            apps = listOf(summary("com.a", "Zeta"), summary("com.b", "Alpha"), summary("com.c", "Beta")),
            counts = mapOf("com.b" to 5, "com.c" to 5, "com.a" to 1),
        )
        dispatcher.scheduler.advanceUntilIdle()

        val ids = viewModel.state.value.displayedApps.map { it.packageName }
        // com.b and com.c tie on count(5) -> alphabetical (Alpha, Beta); com.a(1) last
        assertEquals(listOf("com.b", "com.c", "com.a"), ids)
    }

    @Test
    fun `pinned apps sort above unpinned regardless of launch count`() = runTest(dispatcher) {
        val viewModel = buildViewModel(
            apps = listOf(summary("com.a", "A"), summary("com.b", "B")),
            counts = mapOf("com.a" to 100, "com.b" to 0),
            pinned = setOf("com.b"),
        )
        dispatcher.scheduler.advanceUntilIdle()

        val ids = viewModel.state.value.displayedApps.map { it.packageName }
        assertEquals(listOf("com.b", "com.a"), ids)
    }

    @Test
    fun `excludeSystemApps filters out system apps by default`() = runTest(dispatcher) {
        val viewModel = buildViewModel(
            apps = listOf(summary("com.a", "A", isSystemApp = true), summary("com.b", "B", isSystemApp = false)),
        )
        dispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.state.value.excludeSystemApps)
        val ids = viewModel.state.value.displayedApps.map { it.packageName }
        assertEquals(listOf("com.b"), ids)

        viewModel.onToggleExcludeSystemApps(false)
        val idsAfter = viewModel.state.value.displayedApps.map { it.packageName }
        assertEquals(setOf("com.a", "com.b"), idsAfter.toSet())
    }

    @Test
    fun `search query filters by partial app name match`() = runTest(dispatcher) {
        val viewModel = buildViewModel(
            apps = listOf(summary("com.a", "Chrome"), summary("com.b", "Firefox")),
        )
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onSearchQueryChange("rom")
        val ids = viewModel.state.value.displayedApps.map { it.packageName }
        assertEquals(listOf("com.a"), ids)
    }

    @Test
    fun `recordLaunch increments count and re-sorts`() = runTest(dispatcher) {
        val viewModel = buildViewModel(
            apps = listOf(summary("com.a", "A"), summary("com.b", "B")),
            counts = mapOf("com.a" to 0, "com.b" to 0),
        )
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(0, viewModel.state.value.apps.first { it.packageName == "com.b" }.launchCount)

        viewModel.recordLaunch("com.b")

        val ids = viewModel.state.value.displayedApps.map { it.packageName }
        assertEquals(listOf("com.b", "com.a"), ids)
        assertEquals(1, viewModel.state.value.apps.first { it.packageName == "com.b" }.launchCount)
    }

    @Test
    fun `togglePin flips pin state and re-sorts to top`() = runTest(dispatcher) {
        val apps = listOf(summary("com.a", "A"), summary("com.b", "B"))
        val pinnedAppsStore = mockk<PinnedAppsStore>(relaxed = true) {
            every { loadPinned() } returns emptySet()
            // togglePin returns the NEW state; the store owns that flip-flop semantics,
            // so the mock must return true then false across the two calls.
            every { togglePin("com.b") } returnsMany listOf(true, false)
        }
        val viewModel = AddQuickLaunchViewModel(
            mockk<InstalledAppsProvider> { every { listInstalledApps() } returns apps },
            mockk<QuickLaunchAppFilter> { every { isLaunchable(any()) } returns true },
            mockk<AppLaunchCountStore>(relaxed = true) { every { loadCounts() } returns emptyMap() },
            pinnedAppsStore,
            mockk<DebugOffOnLaunchStore>(relaxed = true) { every { loadEnabled() } returns emptySet() },
            mockk(relaxed = true),
            { true },
            dispatcher,
        )
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.togglePin("com.b")

        assertTrue(viewModel.state.value.apps.first { it.packageName == "com.b" }.isPinned)
        assertEquals(listOf("com.b", "com.a"), viewModel.state.value.displayedApps.map { it.packageName })

        viewModel.togglePin("com.b")
        assertFalse(viewModel.state.value.apps.first { it.packageName == "com.b" }.isPinned)
    }

    @Test
    fun `toggleDisableDebugOnLaunch flips the flag without changing sort order`() = runTest(dispatcher) {
        val debugOffOnLaunchStore = mockk<DebugOffOnLaunchStore>(relaxed = true) {
            every { loadEnabled() } returns emptySet()
            every { toggle("com.b") } returnsMany listOf(true, false)
        }
        val installedAppsProvider = mockk<InstalledAppsProvider> {
            every { listInstalledApps() } returns listOf(summary("com.a", "A"), summary("com.b", "B"))
        }
        val viewModel = AddQuickLaunchViewModel(
            installedAppsProvider,
            mockk<QuickLaunchAppFilter> { every { isLaunchable(any()) } returns true },
            mockk<AppLaunchCountStore>(relaxed = true) { every { loadCounts() } returns emptyMap() },
            mockk<PinnedAppsStore>(relaxed = true) { every { loadPinned() } returns emptySet() },
            debugOffOnLaunchStore,
            mockk(relaxed = true),
            { true },
            dispatcher,
        )
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.toggleDisableDebugOnLaunch("com.b")

        assertTrue(viewModel.state.value.apps.first { it.packageName == "com.b" }.disableDebugOnLaunch)
        // alphabetical order preserved — this flag doesn't affect sorting
        assertEquals(listOf("com.a", "com.b"), viewModel.state.value.displayedApps.map { it.packageName })
    }

    @Test
    fun `prepareLaunch turns off usb and wireless debugging first when flagged and permitted`() = runTest(dispatcher) {
        val adbSettingsRepository = mockk<AdbSettingsRepository>(relaxed = true)
        val viewModel = buildViewModel(
            apps = listOf(summary("com.a", "A")),
            debugOff = setOf("com.a"),
            adbSettingsRepository = adbSettingsRepository,
            hasAdbPermission = { true },
        )
        dispatcher.scheduler.advanceUntilIdle()

        var launched = false
        viewModel.prepareLaunch("com.a") { launched = true }
        dispatcher.scheduler.advanceUntilIdle()

        verify { adbSettingsRepository.setUsbDebuggingEnabled(false) }
        verify { adbSettingsRepository.setWirelessDebuggingEnabled(false) }
        assertTrue(launched)
    }

    @Test
    fun `prepareLaunch skips disabling debugging when the app is not flagged`() = runTest(dispatcher) {
        val adbSettingsRepository = mockk<AdbSettingsRepository>(relaxed = true)
        val viewModel = buildViewModel(
            apps = listOf(summary("com.a", "A")),
            debugOff = emptySet(),
            adbSettingsRepository = adbSettingsRepository,
        )
        dispatcher.scheduler.advanceUntilIdle()

        var launched = false
        viewModel.prepareLaunch("com.a") { launched = true }

        verify(exactly = 0) { adbSettingsRepository.setUsbDebuggingEnabled(any()) }
        assertTrue(launched)
    }

    @Test
    fun `prepareLaunch skips disabling debugging without WRITE_SECURE_SETTINGS permission`() = runTest(dispatcher) {
        val adbSettingsRepository = mockk<AdbSettingsRepository>(relaxed = true)
        val viewModel = buildViewModel(
            apps = listOf(summary("com.a", "A")),
            debugOff = setOf("com.a"),
            adbSettingsRepository = adbSettingsRepository,
            hasAdbPermission = { false },
        )
        dispatcher.scheduler.advanceUntilIdle()

        var launched = false
        viewModel.prepareLaunch("com.a") { launched = true }

        verify(exactly = 0) { adbSettingsRepository.setUsbDebuggingEnabled(any()) }
        assertTrue(launched)
    }
}
