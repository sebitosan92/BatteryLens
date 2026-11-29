package pl.batterylens.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/**
 * Generuje Baseline Profile: start aplikacji i przejście przez główne zakładki (nazwy PL i EN).
 * Uruchomienie: ANDROID_SERIAL=emulator-5554 gradlew :app:generateBaselineProfile
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(packageName = "pl.batterylens", includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
        listOf("Analiza|Analysis", "Aplikacje|Apps", "Profile|Profiles", "Więcej|More", "Pulpit|Home").forEach { tab ->
            device.findObject(By.text(Pattern.compile(tab)))?.click()
            device.wait(Until.hasObject(By.text(Pattern.compile(tab))), 3_000)
            device.waitForIdle()
        }
    }
}
