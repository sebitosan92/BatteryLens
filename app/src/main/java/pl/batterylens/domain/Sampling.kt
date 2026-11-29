package pl.batterylens.domain

/**
 * Odstęp do następnej próbki monitora [ms], dobrany tak, by ograniczyć narzut na baterię:
 * - ekran włączony: 30 s (przypisanie poboru do aplikacji na pierwszym planie),
 * - ładowanie albo pierwsze 15 min po wygaszeniu: 60 s (wykrycie reguł „15 min wygaszenia”),
 * - dłużej wygaszony: 3 min (telefon i tak głównie śpi; zdarzenia ekranu/ładowania budzą monitor od razu).
 */
fun sampleInterval(screen: Boolean, charging: Boolean, sinceOffMs: Long): Long = when {
    screen -> 30_000
    charging -> 60_000
    sinceOffMs < 15 * 60_000 -> 60_000
    else -> 180_000
}

/** Czy odświeżyć powiadomienie i zapis stanu: zawsze przy włączonym ekranie, inaczej najwyżej co 10 min. */
fun shouldPublish(screen: Boolean, sinceLastPublishMs: Long): Boolean = screen || sinceLastPublishMs >= 10 * 60_000

/** Odstęp między zrzutami statystyk aplikacji przez Shizuku (najdroższa operacja monitora). */
const val COUNTER_INTERVAL_MS = 60 * 60_000L
