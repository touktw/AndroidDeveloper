plugins {
    id("com.android.application") version "8.9.1" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.0.21" apply false
    id("de.mannodermaus.android-junit5") version "1.10.0.0" apply false
    id("idea")
}

// Keep git worktrees (used for isolated task implementations) out of
// Android Studio's project view and indexing — they duplicate the whole
// module tree and aren't meant to be browsed/edited from here.
idea {
    module {
        excludeDirs.add(file(".worktrees"))
    }
}
