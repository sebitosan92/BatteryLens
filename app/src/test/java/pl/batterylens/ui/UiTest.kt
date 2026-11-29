package pl.batterylens.ui

import pl.batterylens.domain.Kind
import pl.batterylens.domain.ChangeState
import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pl.batterylens.domain.Action
import pl.batterylens.ui.components.BatteryRing
import pl.batterylens.ui.components.SuggestionCard
import pl.batterylens.ui.screens.ConfirmSheet
import pl.batterylens.ui.screens.describe
import pl.batterylens.ui.screens.valueLabel
import pl.batterylens.ui.theme.BatteryLensTheme
import pl.batterylens.ui.theme.DrainLevel

/** Testy UI kluczowych elementów i czytelności tekstów (Compose na Robolectric). */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "pl")
class UiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun suggestionActionIsClickable() {
        var clicked = 0
        rule.setContent { BatteryLensTheme { SuggestionCard("Monitor jest wyłączony", "Bez niego nie powstaje historia", DrainLevel.High, "Włącz", { clicked++ }) } }
        rule.onNodeWithText("Monitor jest wyłączony").assertIsDisplayed()
        rule.onNodeWithText("Włącz").assertHasClickAction().performClick()
        assertEquals(1, clicked)
    }

    @Test fun batteryRingIsDescribedForTalkBack() {
        rule.setContent { BatteryLensTheme { BatteryRing(72, false, "Rozładowanie") } }
        rule.onNodeWithContentDescription("Bateria 72 procent, Rozładowanie").assertExists()
    }

    @Test fun confirmSheetCallsBack() {
        var confirmed = false; var dismissed = false
        rule.setContent { BatteryLensTheme { ConfirmSheet("Zatrzymaj procesy", "TikTok", "Aplikacja zostanie zamknięta.", "To pakiet systemowy.",
            onDismiss = { dismissed = true }) { confirmed = true } } }
        rule.onNodeWithText("To pakiet systemowy.").assertExists()
        rule.onNodeWithText("Potwierdź").performClick()
        assertTrue(confirmed); assertFalse(dismissed)
    }

    @Test fun changesAreDescribedInPlainLanguage() {
        rule.setContent { BatteryLensTheme {
            Text(describe(Action(Kind.SCREEN, "system/screen_off_timeout", "30000")))
            Text(describe(Action(Kind.DOZE, "urządzenie", "force-idle")))
        } }
        rule.onNodeWithText("Wygaszanie ekranu → 30 s").assertExists()
        rule.onNodeWithText("Wymuszony głęboki sen → włączony").assertExists()
        rule.onAllNodes(hasText("system/", substring = true)).assertCountEquals(0)
    }

    @Test fun valuesUseWordsNotCodes() {
        val c = ApplicationProvider.getApplicationContext<Application>()
        assertEquals("Rzadka", valueLabel(c, Kind.BUCKET, "pl.x", "40"))
        assertEquals("ograniczone", valueLabel(c, Kind.RESTRICT, "pl.x", "ignore"))
        assertEquals("wyłączona", valueLabel(c, Kind.PACKAGE, "pl.x", "disable-user"))
        assertEquals("30 s", valueLabel(c, Kind.SCREEN, "system/screen_off_timeout", "30000"))
        assertEquals("standardowa", valueLabel(c, Kind.SCREEN, "secure/refresh_rate_mode", "0"))
    }
}

/** Wersja angielska: te same opisy po angielsku, bez polskich słów i surowych kodów. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "en")
class UiEnglishTest {
    @get:Rule val rule = createComposeRule()

    @Test fun englishDescriptions() {
        rule.setContent { BatteryLensTheme { Text(describe(Action(pl.batterylens.domain.Kind.SCREEN, "system/screen_off_timeout", "30000"))) } }
        rule.onNodeWithText("Screen timeout → 30 s").assertExists()
        val c = ApplicationProvider.getApplicationContext<Application>()
        assertEquals("Rare", valueLabel(c, pl.batterylens.domain.Kind.BUCKET, "pl.x", "40"))
        assertEquals("Balanced", c.getString(pl.batterylens.domain.profileLabel("Zrównoważony")))
    }
}
