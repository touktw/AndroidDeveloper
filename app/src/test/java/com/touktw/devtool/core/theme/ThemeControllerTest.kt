package com.touktw.devtool.core.theme

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ThemeControllerTest {

    @Test
    fun `loads the persisted mode on creation`() {
        val store = mockk<ThemePreferenceStore> {
            every { load() } returns ThemeMode.DARK
        }

        val controller = ThemeController(store)

        assertEquals(ThemeMode.DARK, controller.themeMode.value)
    }

    @Test
    fun `defaults to SYSTEM when nothing is persisted`() {
        val store = mockk<ThemePreferenceStore> {
            every { load() } returns ThemeMode.SYSTEM
        }

        val controller = ThemeController(store)

        assertEquals(ThemeMode.SYSTEM, controller.themeMode.value)
    }

    @Test
    fun `setThemeMode updates state and persists`() {
        val store = mockk<ThemePreferenceStore>(relaxed = true) {
            every { load() } returns ThemeMode.SYSTEM
        }
        val controller = ThemeController(store)

        controller.setThemeMode(ThemeMode.LIGHT)

        assertEquals(ThemeMode.LIGHT, controller.themeMode.value)
        verify { store.save(ThemeMode.LIGHT) }
    }
}
