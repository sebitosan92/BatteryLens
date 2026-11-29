# BatteryLens

Analiza i optymalizacja baterii dla Androida 14–17 (minSdk 34, targetSdk 37). Projektowana pod Galaxy S23 Ultra z One UI, działa też na innych telefonach. Podstawowe funkcje działają bez roota i bez Shizuku. Shizuku odblokowuje statystyki aplikacji i zmiany ustawień systemu.

Język: polski (domyślny) i angielski. Wybór w ustawieniach systemu: Aplikacje → BatteryLens → Język.

## Instalacja

1. Pobierz najnowszy plik `BatteryLens-x.y.z.apk` z [Releases](https://github.com/sebitosan92/BatteryLens/releases).
2. Otwórz go na telefonie i zezwól na instalację z tego źródła.
3. Przy pierwszym uruchomieniu przewodnik przeprowadzi Cię przez zgody, Shizuku i włączenie monitora (każdy krok można pominąć).

Kolejne wersje aplikacja pobiera sama: **Więcej → Ustawienia → Aktualizacje**, a raz na dobę sprawdza je automatycznie. Przed instalacją weryfikuje nazwę pakietu, wersję i certyfikat podpisu. Dane zostają.

## Co potrafi

- **Pulpit:** poziom baterii, moc, prąd, temperatura, napięcie, szacowany czas pracy (z licznika ładunku, z uwzględnieniem snu), stan monitora i Shizuku, sugestie, także dotyczące konkretnych aplikacji (np. która budziła telefon w nocy), przycisk **Optymalizuj** z podglądem i cofaniem.
- **Analiza → Raporty:** ostatnia noc (spadek, tempo, porównanie z poprzednimi nocami, co budziło telefon), dziś na tle wczoraj, ostatnie 7 dni.
- **Analiza → Wykresy:** poziom, moc i temperatura w czasie z przybliżaniem i aplikacją z pierwszego planu, podział na ekran i sen (z danych systemu), zużycie aplikacji w okresie, nocne wakelocki.
- **Aplikacje:** lista z ikonami, paskami i odznakami, szczegóły z czytelnym rozbiciem zużycia i historią 7 dni, akcje (zamknij, ogranicz tło, priorytet, wyłącz) z ostrzeżeniem i możliwością cofnięcia.
- **Profile:** reguły „jeśli… to…” (niski poziom, noc, 15 min wygaszenia, temperatura, limit ładowania) i aplikacje do ograniczania.
- **Więcej:** Ustawienia (motyw, kolory, raport nocy, przechowywanie historii, eksport, czyszczenie), Dostęp i uprawnienia, Dziennik zmian z logiem poleceń, Bateria i sprzęt (kondycja ogniwa w czasie, nawyki ładowania, zużycie samego BatteryLens).
- Widżet ekranu głównego, kafelek szybkich ustawień, poranny raport nocy i alerty z przyciskami.

## Shizuku

1. Zainstaluj [Shizuku](https://shizuku.rikka.app/download/) i uruchom usługę przez Debugowanie bezprzewodowe (Parowanie, potem Uruchom). Po restarcie telefonu usługę trzeba uruchomić ponownie. BatteryLens o tym przypomni.
2. W BatteryLens: **Więcej → Dostęp i uprawnienia → Połącz BatteryLens**, a potem **Nadaj uprawnienia**.

Wszystkie polecenia uprzywilejowane przechodzą przez jedno miejsce (`privileged/Bridge.kt`): ścisła lista dozwolonych poleceń w procesie Shizuku, limit czasu 12 s, limit wyjścia 16 MB i zapis każdego wywołania (Dziennik → Polecenia systemowe). BatteryLens nigdy nie ogranicza aplikacji systemowych, chronionych przez Ciebie ani pełniących ważne role: klawiatura, telefon, SMS, pulpit, przeglądarka, budzik, ułatwienia dostępu, odczyt powiadomień, administrator urządzenia, zegarki i opaski, tapeta. Każdą zmianę ustawień można cofnąć.

## One UI

- Lista **Nigdy nieusypiane** nie pokazuje aplikacji, które już mają tryb **Bez ograniczeń**. BatteryLens w tym trybie nie trzeba tam dodawać.
- Płynność ruchu: `secure/refresh_rate_mode` (0 = standardowa 60 Hz, 1 = adaptacyjna do 120 Hz).

## Prywatność i bateria

- Uprawnienie INTERNET służy wyłącznie do aktualizacji z GitHub Releases. Aplikacja nie wysyła żadnych danych, nie ma telemetrii, kopia zapasowa Androida jest wyłączona.
- Monitor bez stałego wakelocka: pomiar co 30 s przy włączonym ekranie, co 60 s przy ładowaniu i do 15 min po wygaszeniu, potem co 3 min. Zdarzenia ekranu i zasilania budzą go od razu. Statystyki aplikacji (Shizuku) co godzinę. Zużycie samego BatteryLens widać w **Bateria i sprzęt** (cel: poniżej 0,5% na dobę).
- Historia jest przechowywana 7, 30 lub 90 dni (Ustawienia), eksport do CSV/JSON wybierasz sam.

## Budowa ze źródeł

Wymagania: Android Studio z AGP 9.5, SDK Platform 37.1, JDK z Android Studio (JBR).

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

- Testy jednostkowe i UI (Robolectric): `app/src/test`. Zrzuty ekranu (Roborazzi, jasny i ciemny): `gradlew recordRoborazziDebug` nagrywa, `gradlew verifyRoborazziDebug` porównuje ze wzorcami w `app/src/test/screenshots`.
- Baseline Profile (szybszy start): `$env:ANDROID_SERIAL="emulator-5554"; .\gradlew.bat :app:generateBaselineProfile` (moduł `baselineprofile`).
- CI na GitHubie (`.github/workflows/ci.yml`) uruchamia build, testy, porównanie zrzutów i lint przy każdej zmianie.

## Wydania (dla autora)

1. Podnieś `versionCode` i `versionName` w `app/build.gradle.kts` i zatwierdź zmianę.
2. `.\scripts\release.ps1 -Notes "Opis zmian"` uruchamia testy, buduje podpisany APK (R8), tworzy tag i wydanie na GitHubie.

Klucz podpisu wydań leży w `%USERPROFILE%\.batterylens\` (`release.jks` + `keystore.properties`) i **nie trafia do repozytorium**. Zrób kopię zapasową tego katalogu. Bez tego klucza kolejne wersje nie zainstalują się jako aktualizacja.

## Struktura

| Katalog (`app/src/main/java/pl/batterylens`) | Zawartość |
|---|---|
| `data` | Room (próbki, dziennik, migawki UID, log poleceń, kondycja), migracje, miernik baterii |
| `domain` | Parser batterystats, kontrola zmian z dziennikiem, profile, szacunki, raporty, sugestie, kody |
| `privileged` | Jedyne miejsce poleceń uprzywilejowanych (Shizuku UserService) |
| `monitor` | Usługa pomiarowa, alerty, raport nocy, widżet, kafelek, watchdog |
| `update` | Aktualizacje z GitHub Releases z weryfikacją podpisu |
| `ui` | Motyw i komponenty (`theme`, `components`), ekrany (`screens`) |
