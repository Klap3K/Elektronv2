package pl.zse.bydgoszcz.elektron.domain.model

/**
 * Kolor akcentu aplikacji i widżetów (Ustawienia -> Wygląd).
 * Domyślnie SWISS (monochromatyczny Swiss Signal + koralowy sygnał), pozostałe palety
 * oraz własny kolor z próbnika HSL ([AccentMath]).
 */
enum class AccentColor(val key: String) {
    SWISS("swiss"),
    BLUE("blue"),
    PURPLE("purple"),
    PINK("pink"),
    RED("red"),
    GREEN("green"),
    /** Własny kolor z próbnika - odcienie liczone przez [AccentMath]. */
    CUSTOM("custom");

    companion object {
        fun fromKey(key: String?): AccentColor = when {
            key.isNullOrBlank() -> SWISS
            else -> entries.firstOrNull { it.key == key } ?: BLUE
        }
    }
}

/** Wybór akcentu: paleta + własny kolor (pamiętany także, gdy wybrana jest inna paleta). */
data class AccentSetting(
    val color: AccentColor = AccentColor.SWISS,
    val custom: Long = DEFAULT_CUSTOM
) {
    companion object {
        /** Startowy kolor próbnika: turkus. */
        const val DEFAULT_CUSTOM = 0xFF1EA896
    }
}
