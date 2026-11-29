package pl.batterylens.domain

/**
 * Rodzaje akcji zapisywane w bazie (Dzienniku zmian). Kody są niezależne od języka;
 * opisy dla użytkownika powstają w UI z zasobów (describe/valueLabel).
 */
object Kind {
    const val SCREEN = "screen"
    const val RESTRICT = "restrict"
    const val BUCKET = "bucket"
    const val PACKAGE = "package"
    const val STOP = "stop"
    const val DOZE = "doze"
    const val GRANT = "grant"
}

/** Stany wpisu w Dzienniku zmian. Błąd zapisuje komunikat po prefiksie [ERROR]. */
object ChangeState {
    const val PENDING = "pending"
    const val DONE = "done"
    const val UNDONE = "undone"
    const val ERROR = "error:"
    fun error(message: String) = ERROR + message.take(160)
    fun isError(state: String) = state.startsWith(ERROR)
    fun message(state: String) = state.removePrefix(ERROR)
}

/** Migracja danych z wersji 2 (polskie słowa w bazie) na kody. */
val LEGACY_KINDS = mapOf(
    "Ekran" to Kind.SCREEN, "Ograniczenie" to Kind.RESTRICT, "Kubełek" to Kind.BUCKET, "Pakiet" to Kind.PACKAGE,
    "Zatrzymanie" to Kind.STOP, "Doze" to Kind.DOZE, "Dostęp" to Kind.GRANT,
)
val LEGACY_STATES = mapOf("W toku" to ChangeState.PENDING, "Wykonano" to ChangeState.DONE, "Cofnięto" to ChangeState.UNDONE)
