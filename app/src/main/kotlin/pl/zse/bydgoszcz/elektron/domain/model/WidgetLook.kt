package pl.zse.bydgoszcz.elektron.domain.model

enum class WidgetColorMode(val key: String) {
    FOLLOW_APP("follow_app"),
    WALLPAPER("wallpaper"),
    CUSTOM("custom");

    companion object {
        fun fromKey(key: String?): WidgetColorMode =
            entries.firstOrNull { it.key == key } ?: FOLLOW_APP
    }
}

enum class WidgetThemeOverride(val key: String) {
    FOLLOW_APP("follow_app"),
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromKey(key: String?): WidgetThemeOverride =
            entries.firstOrNull { it.key == key } ?: FOLLOW_APP
    }
}

/** Wygląd widżetów (Ustawienia -> Widżety), wspólny dla wszystkich widżetów. */
data class WidgetLook(
    /** Krycie tła w procentach: 100 = pełne tło, 0 = całkiem przezroczyste. */
    val opacity: Int = 100,
    val showTeacher: Boolean = true,
    val showRoom: Boolean = true,
    val colorMode: WidgetColorMode = WidgetColorMode.FOLLOW_APP,
    val themeOverride: WidgetThemeOverride = WidgetThemeOverride.FOLLOW_APP,
    val accent: AccentSetting = AccentSetting(),
    val tintedBackground: Boolean = false,
    val mergeConsecutiveLessons: Boolean = true
)
