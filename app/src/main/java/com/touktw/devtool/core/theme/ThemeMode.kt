package com.touktw.devtool.core.theme

enum class ThemeMode {
    LIGHT,
    DARK,
    SYSTEM,
}

val ThemeMode.label: String
    get() = when (this) {
        ThemeMode.LIGHT -> "라이트"
        ThemeMode.DARK -> "다크"
        ThemeMode.SYSTEM -> "기기 설정 따라가기"
    }
