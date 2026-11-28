# BatteryLens

Lokalny monitor baterii dla Androida 14–17. Konfiguracja projektu używa minSdk 34 i compileSdk/targetSdk 37. Urządzeniem docelowym jest Galaxy S23 Ultra SM-S918B. Tryb podstawowy działa również bez Shizuku.

## Instalacja gotowego APK

1. Skopiuj `app/build/outputs/apk/debug/app-debug.apk` na telefon.
2. Otwórz plik w aplikacji Moje pliki. Gdy Android poprosi o zgodę, zezwól temu źródłu na instalację. Po instalacji możesz wyłączyć tę zgodę.
3. Uruchom BatteryLens, przejdź do **Pomiary** i wybierz **Włącz monitor w tle**. Zezwól na powiadomienia, aby widzieć odczyt i alerty.
4. W **Historii** sprawdź godzinę pierwszej próbki. Monitor zbiera próbki co około 30 s przy aktywnym ekranie i 60 s przy wygaszonym, kiedy proces może wykonywać pracę. System może opóźniać pomiary.

## Budowa ze źródeł

Zainstaluj Android Studio z obsługą AGP 9.5.1, Android SDK Platform 37 i JDK zgodny z dołączonym Gradle 9.9.1. Lokalna kompilacja korzystała z JBR dołączonego do Android Studio. Wskaż katalog SDK przez Android Studio, `ANDROID_HOME` lub `sdk.dir` w lokalnym pliku `local.properties`. Pierwsza synchronizacja Gradle wymaga dostępu do repozytoriów zależności na komputerze.

W katalogu projektu w PowerShell wykonaj:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

Wyniki testów znajdują się w `app/build/reports/tests/testDebugUnitTest/index.html`. Po włączeniu i autoryzacji debugowania USB lub sparowaniu ADB przez Wi-Fi możesz zainstalować kompilację na wybranym urządzeniu:

```powershell
adb devices
adb -s SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
```

Zastąp SERIAL identyfikatorem telefonu. APK jest podpisany kluczem debugowym tego środowiska. Aktualizacja zachowuje historię, jeśli kolejny APK ma ten sam identyfikator pakietu i podpis.

## Pierwsza konfiguracja na Galaxy

1. **Podstawowy dostęp.** W **Pomiarach** odczytaj poziom, napięcie, temperaturę i dostępne liczniki baterii. Pozostaw monitor włączony podczas ładowania, a następnie po odłączeniu. Kalibracja wymaga przynajmniej 90 sekund spójnych pomiarów i mierzalnej zmiany ładunku w każdym kierunku. Prąd dodatni oznacza ładowanie. Brak stabilnej kalibracji daje komunikat o braku odczytu.
2. **Historia aplikacji.** W zakładce **Dostęp** wybierz **Dostęp do danych o użyciu**, znajdź BatteryLens i zezwól. Od tej chwili kolejne próbki mogą zawierać nazwę aktywnej aplikacji. Uprawnienia do telefonu i pobliskich urządzeń są opcjonalne i służą do odczytu modemu i Bluetooth.
3. **Monitor w tle.** Listę **Bateria → Limity użycia w tle → Aplikacje nigdy nieusypiane** możesz pominąć. Jeśli po dotknięciu **+** brakuje BatteryLens, przytrzymaj ikonę BatteryLens, dotknij **ⓘ → Bateria** i wybierz **Bez ograniczeń**, jeśli ta opcja jest dostępna. Wróć do **Pomiary → Włącz monitor w tle**, zgaś ekran na kilka minut i po odblokowaniu sprawdź godziny próbek w **Historii**.
4. **Shizuku.** Zainstaluj Shizuku z oficjalnej dystrybucji. W **Ustawienia → Telefon – informacje → Informacje o oprogramowaniu** stuknij siedem razy **Numer wersji**. Połącz telefon z Wi-Fi. W Opcjach programisty włącz **Debugowanie bezprzewodowe**.
5. W Shizuku wybierz **Parowanie**. W ustawieniach debugowania otwórz **Sparuj urządzenie za pomocą kodu parowania**. Wpisz kod w powiadomieniu Shizuku. Wróć do Shizuku i wybierz **Uruchom**. Oficjalny przewodnik opisuje także ponowne uruchomienie usługi po restarcie telefonu. [Instrukcja Shizuku](https://shizuku.rikka.app/guide/setup/)
6. W BatteryLens otwórz **Dostęp → Połącz BatteryLens** i zaakceptuj okno Shizuku. Po połączeniu można nadać aplikacji trzy opcjonalne uprawnienia diagnostyczne. Pierwszą kontrolę wykonaj w **Aplikacje → Odśwież dane**. Uprawnienia i polecenia mogą podlegać dodatkowym ograniczeniom producenta lub administratora profilu.
7. W **Aplikacjach** wyszukaj swój bank i inne ważne aplikacje. Wybierz **Chroń tę aplikację**. Przed zmianą pakietu sprawdź opis. Aplikacja blokuje operacje na współdzielonych UID, klawiaturach, aktywnych programach obsługi telefonu, SMS i pulpitu, pakietach Knox oraz systemowych spoza katalogu opcjonalnych aplikacji. Kontrola pakietów obejmuje główny profil użytkownika.
8. W **Regułach** wybierz profil, ustaw progi i zapisz. **Podgląd optymalizacji** pokazuje wykryte ustawienia oraz wybrane pakiety. Automatyzacja wymaga osobnego zaznaczenia i zapisu. Gdy jest włączona, reguły wykonują się podczas pracy monitora. W godzinach nocnych używane są parametry profilu **Noc**. Ręcznie sprawdź powiadomienia ważnych aplikacji po wprowadzeniu ograniczeń.
9. W **Dzienniku** wybierz **Cofnij** przy konkretnej zmianie lub **Przywróć wszystko**. Przywracanie odtwarza wartości w odwrotnej kolejności i kontroluje aktualny stan. Do przywrócenia zmian systemowych potrzebne jest działające Shizuku. Zatrzymanie procesu kończy jego bieżący stan. Aby ponownie korzystać z aplikacji, otwórz ją.
10. Aby dodać widżet, przytrzymaj pulpit i wybierz BatteryLens w galerii widżetów. Kafelek jest dostępny w edytorze szybkich ustawień. Eksport CSV/JSON z zakładki **Historia** zapisuje próbki z ostatnich 30 dni w miejscu wskazanym w systemowym oknie zapisu. Pliki mogą zawierać nazwy aplikacji używanych w określonych godzinach.

## Odczyty i ograniczenia

- **Energia i zdrowie.** Android podaje energię aplikacji szacowaną przez system. Jednostką identyfikacji jest UID. Pakiety ze wspólnym UID mają ten sam wynik. Na SM-S918B orientacyjny stosunek pojemności do 5000 mAh zależy od dokładności licznika ładunku i stanu naładowania. Liczba cykli pochodzi z systemu, o ile firmware ją udostępnia. Dokładność względem miernika zewnętrznego i przewaga nad Device Care wymagają pomiarów na fizycznym telefonie.
- **Uśpienie.** Raport rozróżnia wyłączony ekran, stan Doze i czas pracy CPU przy wygaszonym ekranie. Udział czasu czuwania pochodzi z liczników uptime/realtime raportowanych przez batterystats. Wakelocki i alarmy wskazują źródła aktywności. Liczniki obejmujące ten sam czas mogą się nakładać. Pełna rekonstrukcja każdej przyczyny wybudzenia jądra wymaga dostępu wykraczającego poza publiczne API.
- **Okres raportu.** Ekran aplikacji prezentuje dane od początku aktualnego okna batterystats. Historia dzienna i tygodniowa oblicza różnice między kolejnymi migawkami UID zapisanymi przez monitor z Shizuku. Zmiana początku okna, zbyt długa przerwa lub spadek licznika wykluczają nieporównywalne wartości. Wartości nocnych wakelocków obejmują odstępy zaobserwowane w skonfigurowanych godzinach.
- **Przed i po.** Średnią moc pokazano w mW, prąd w mA, energię przypisaną przez system w mAh. Raport porównuje okresy rozładowania po obu stronach ostatniej widocznej zmiany przy wygaszonym ekranie. Wymaga po 30 min obserwacji po obu stronach. Różnica czasu dla 1000 mAh jest ekstrapolacją zależną m.in. od sygnału radiowego, temperatury i aplikacji.
- **Samsung.** Integracja sprawdza producenta i właściwość One UI. Trzy listy uśpienia są wyświetlane w Device Care. Samsung dokumentuje skróty do tych list. Aplikacja nie udaje dostępu do prywatnej bazy Device Care. Gdy odpowiednia aktywność jest niedostępna, otwierają się ustawienia baterii. Tryby i dostępne limity ochrony wybiera się na telefonie. [Dokumentacja Samsung](https://developer.samsung.com/mobile/app-management.html)
- **Wyświetlacz.** Numer trybu z Display API opisuje wybrany tryb wyświetlania. Rzeczywista chwilowa częstotliwość LTPO może się różnić. Przed zapisem aplikacja odkrywa klucze przez odczyt trzech przestrzeni ustawień. Obsługiwane znaczenia i wartości opisuje `app/src/main/resources/display-settings.json`. Nieznane mapowania firmware’u wymagają systemowego ekranu płynności ruchu. Ustawienie górnego limitu Hz nie gwarantuje konkretnej częstotliwości panelu.
- **Monitor.** Brak stałego wakelocka pozwala urządzeniu zasnąć. Historia pokazuje przerwy w próbkowaniu. Budżet poniżej 0,5% pojemności dziennie wymaga co najmniej całodobowego porównania na SM-S918B przy zbliżonym sposobie użycia. Na emulatorze nie da się zmierzyć tego kosztu.
- **Prywatność.** Uprawnienie INTERNET służy wyłącznie do aktualizacji: zapytania o najnowsze wydanie do api.github.com i pobrania APK z GitHub Releases. Aplikacja nie wysyła żadnych danych ani telemetrii. Room i DataStore znajdują się w prywatnym katalogu aplikacji, a kopia zapasowa Androida jest wyłączona. Retencja próbek wynosi 30 dni. Dziennik zmian jest zachowywany dla przywracania ustawień. Eksportem zarządza użytkownik.

## Aktualizacje

W zakładce **Dostęp → Aktualizacje** wybierz **Sprawdź aktualizacje**. Aplikacja sprawdza też nowe wydania sama, najwyżej raz na dobę przy otwarciu. Przy pierwszej instalacji aktualizacji Android poprosi o zgodę **Instalowanie nieznanych aplikacji** dla BatteryLens. Przed instalacją aplikacja sprawdza, czy plik ma tę samą nazwę pakietu, wyższą wersję i ten sam certyfikat podpisu. Dane i ustawienia zostają zachowane.

## Wydania (dla autora)

1. Podnieś `versionCode` i `versionName` w `app/build.gradle.kts` i zatwierdź zmianę.
2. W PowerShell uruchom `.\scripts\release.ps1 -Notes "Opis zmian"`. Skrypt uruchomi testy, zbuduje podpisany APK, utworzy tag i wydanie na GitHubie.

Klucz podpisu wydań jest w `%USERPROFILE%\.batterylens\` (`release.jks` + `keystore.properties`) i **nie trafia do repozytorium**. Zrób kopię zapasową tego katalogu. Bez tego klucza kolejne wersje nie zainstalują się jako aktualizacja i trzeba będzie odinstalować aplikację razem z danymi.

## Kod i uprawnienia

| Lokalizacja w module app | Zakres |
|---|---|
| `src/main/AndroidManifest.xml` | Uprawnienia, komponenty, typ specialUse i usługa Shizuku |
| `src/main/java/pl/batterylens/data` | BatteryManager, kalibracja, Room, migawki UID i obliczanie różnic |
| `src/main/java/pl/batterylens/domain` | Parsery, ochrona pakietów, transakcje z dziennikiem i profile DataStore |
| `src/main/java/pl/batterylens/privileged`, `src/main/aidl` | Interfejs wykonawczy, Shizuku UserService, walidacja parametrów i limity czasu oraz rozmiaru |
| `src/main/java/pl/batterylens/monitor` | Usługa pomiarowa, reguły, powiadomienia, watchdog, Glance i kafelek |
| `src/main/java/pl/batterylens/ui` | Model widoku, ekrany Compose, wykresy, Device Care i eksport |
| `src/main/assets/katalog.json` | Edytowalny katalog opcjonalnych pakietów i skutków ich wyłączenia |
| `src/test` | Próbki checkin, testy parsera CSV i diagnostyki usług |

PACKAGE_USAGE_STATS wymaga zgody w ustawieniach dostępu specjalnego. QUERY_ALL_PACKAGES jest deklaracją widoczności pakietów, którą Android rozpatruje podczas instalacji. POST_NOTIFICATIONS, READ_PHONE_STATE i BLUETOOTH_CONNECT mają osobne zgody użytkownika. NFC pozwala odczytać stan adaptera. FOREGROUND_SERVICE i FOREGROUND_SERVICE_SPECIAL_USE obsługują monitor. BATTERY_STATS, DUMP i WRITE_SECURE_SETTINGS mogą być nadane przez shell. Dołączona biblioteka Shizuku deklaruje uprawnienie komunikacji z menedżerem. WorkManager dodaje uprawnienia do odtworzenia harmonogramu po restarcie, obsługi krótkiego wybudzenia na czas zadania i odczytu stanu połączenia. Uprawnienie odbiornika wewnętrznego ogranicza dostęp do tego odbiornika.

## Weryfikacja

Wykonano kompilację debug oraz testy jednostkowe. Na emulatorze API 37 uruchomiono ekran dostępu, pomiary, usługę pierwszoplanową, historię, listę pakietów i ekran profili. Wyeksportowano historię do JSON i odczytano zapisane pola. Sprawdzono formaty odpowiedzi Androida dla odczytu stanu Doze, AppOps i kubełka standby przez ADB. Do potwierdzenia na fizycznym SM-S918B pozostają kalibracja prądu, oszczędność energii i zachowanie operacji Shizuku oraz skrótów Device Care na konkretnym wydaniu One UI 9.

