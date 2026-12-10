package pl.zse.bydgoszcz.elektron.presentation.common

import java.util.Locale

/**
 * Liczby w interfejsie. Aplikacja jest po polsku (tylko `values/`), więc ułamki zawsze
 * dostają przecinek dziesiętny ("4,32", "waga 2,0"), także gdy telefon ma ustawiony
 * inny język systemu. Wcześniej `Locale.US` dawało "4.32" — niespójne z resztą tekstu.
 *
 * Formatowanie nie zależy tu od języka systemu celowo: średnia i waga oceny muszą
 * wyglądać tak samo na każdym telefonie w tej samej szkole.
 */
object NumberFormatting {
    private val POLISH = Locale.forLanguageTag("pl-PL")

    /**
     * `String.format` po polsku, np. [format]`("%.2f", 4.316)` -> "4,32",
     * [format]`("Śr: %.2f", avg)` -> "Śr: 4,32".
     */
    fun format(template: String, vararg args: Any?): String =
        String.format(POLISH, template, *args)
}
