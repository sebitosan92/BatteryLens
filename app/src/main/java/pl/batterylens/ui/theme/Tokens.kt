package pl.batterylens.ui.theme

import androidx.compose.ui.unit.dp

/** Odstępy w siatce 4 dp. Ekrany używają wyłącznie tych wartości. */
object Spacing {
    val none = 0.dp
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 48.dp
    /** Margines poziomy ekranu. */
    val screen = 20.dp
}

/** Promienie zaokrągleń: karty w stylu One UI są wyraźnie zaokrąglone. */
object Radius {
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val pill = 100.dp
}

/** Elewacje tonalne (M3: kolor powierzchni zamiast cienia, co dobrze działa na AMOLED). */
object Elevation {
    val none = 0.dp
    val low = 1.dp
    val mid = 3.dp
    val high = 6.dp
}

/** Rozmiary elementów. */
object Size {
    val touch = 48.dp
    val icon = 24.dp
    val iconSmall = 18.dp
    val appIcon = 40.dp
    val ring = 220.dp
    val ringStroke = 18.dp
    val bar = 6.dp
    /** Maksymalna szerokość wartości w wierszu informacji, aby etykieta nie była ściskana. */
    val valueMax = 150.dp
    /** Maksymalna szerokość treści ekranu na szerokich wyświetlaczach. */
    val contentMax = 640.dp
}
