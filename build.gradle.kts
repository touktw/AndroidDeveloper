plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.android.junit5) apply false
    alias(libs.plugins.idea)
}

// Keep git worktrees (used for isolated task implementations) out of
// Android Studio's project view and indexing — they duplicate the whole
// module tree and aren't meant to be browsed/edited from here.
idea {
    module {
        excludeDirs.add(file(".worktrees"))
    }
}
