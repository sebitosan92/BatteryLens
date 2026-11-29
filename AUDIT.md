# BatteryLens — audyt (Etap 0)

Data: 2026-11-28 · Zakres: cały moduł `:app` (≈1400 linii, 20 plików Kotlin) · Niczego w kodzie nie zmieniano.

## 1. Podsumowanie

- **Rdzeń funkcjonalny jest zaskakująco solidny.** Warstwa uprzywilejowana (Shizuku) ma allowlistę komend, timeouty, limit rozmiaru wyjścia. Akcje są transakcyjne: odczyt stanu, zapis, weryfikacja, dziennik i cofanie. Parser `batterystats --checkin` jest defensywny. Uprawnienia INTERNET nie ma (sprawdzone w scalonym manifeście).
- **Warstwa UI to w praktyce prototyp.** Cała aplikacja to jedna `Column` z rzędem `FilterChip` jako nawigacją. Ekrany to listy `Text` + `OutlinedButton`. Nie ma motywu, ikony aplikacji, obsługi „wstecz”, stanów ładowania ani pustych stanów. Kod jest bardzo gęsty i ma długie linie, przez co trudno go utrzymywać.
- **Kilka poważnych problemów działania:** automatyczne `force-idle` nigdy nie jest cofane, główny wątek jest blokowany przez `getprop`, Historia przeładowuje do 86 tys. wierszy co 30 s, a projekt próbkowania sprawia, że statystyki „ekran wyłączony / Doze” są praktycznie puste.
- Brak repozytorium git (patrz §8).

## 2. Build, lint, testy

| Krok | Wynik |
|---|---|
| `assembleDebug` | ✅ OK (wymaga `JAVA_HOME` → JBR z Android Studio; bez tego gradlew nie startuje) |
| `testDebugUnitTest` | ✅ 6/6 (CheckinTest 3, DiagnosticTest 3) |
| `lintDebug` | ✅ 0 błędów, 14 ostrzeżeń |

Ostrzeżenia lint:
- `GradleDependency` ×4: compose-bom 2026.09.00 → 2026.11.01, **datastore-preferences 1.0.0 → 1.3.0** (wersja z 2021 r.), work 2.11.2 → 2.12.0, lifecycle 2.11.0 → 2.11.1. Do tego Gradle 9.9.1 → 9.9.3.
- `MissingApplicationIcon`: aplikacja **nie ma ikony**.
- `DataExtractionRules`: samo `allowBackup=false` bez `dataExtractionRules`.
- `SwitchIntDef` (`Controls.read`, „Pakiet”): stan `COMPONENT_ENABLED_STATE_DISABLED` (2) kończy się błędem „Nieobsługiwany stan pakietu”.
- `UseKtx` ×6: kosmetyka.

Lint nie wychwytuje większości realnych problemów. Te są niżej.

## 3. Architektura i zależności

- Jeden moduł, bez version catalog. AGP 9.5.1 z wbudowanym Kotlinem, Kotlin Compose plugin 2.4.21, KSP, Hilt 2.60.1, Room 2.8.5, Glance 1.2.0, Shizuku 13.1.5.
- **Hilt jest używany pozornie.** Wstrzykuje tylko `db` i `bridge` do `LensApp`, a reszta kodu pobiera je przez globalny `Context.lens` (service locator). `MainActivity` nie ma `@AndroidEntryPoint`, a ViewModel nie jest `@HiltViewModel`.
- Jeden `AndroidViewModel` (`LensModel`) na wszystkie ekrany. Ekrany wywołują DAO, `Controls` i `Profiles` bezpośrednio z composable.
- Brak Navigation Compose, brak Material Icons/Symbols, brak biblioteki wykresów, brak ładowania ikon aplikacji.
- Brak konfiguracji release (R8/minify wyłączone, brak podpisu, brak Baseline Profile).
- `gradle.properties`: eksperymentalne `android.disallowKotlinSourceSets=false` (ostrzeżenie AGP przy każdym buildzie).
- Motyw manifestu: platformowy `@android:style/Theme.Material.NoActionBar`, a nie DayNight ani Material3. Nie ma splash screenu.
- Room: `exportSchema=false`, ręczna migracja 1→2. Do bazy trafiają **polskie stringi jako wartości domenowe** („Ekran”, „Ograniczenie”, „Wykonano”, „Błąd: …”, a nazwy profili służą jako klucze DataStore). Lokalizacja na angielski wymaga przejścia na kody/enumy z migracją danych.

## 4. Ekrany i funkcje

Legenda: ✅ działa · ⚠️ działa częściowo lub z błędami · 🧪 do weryfikacji na telefonie · ❌ brak

### 4.1 Pomiary (`Dashboard`, MainActivity.kt)
| Funkcja | Stan |
|---|---|
| Poziom %, prąd chwilowy/średni, moc, napięcie, temperatura, cykle, ładunek | ✅ (prąd dopiero po autokalibracji, ≥90 s i ≥250 µAh zmiany) |
| Autokalibracja jednostki i znaku `CURRENT_NOW` | ✅ pomysłowa; 🧪 na S23U |
| Szacunek pojemności i % vs 5000 mAh (tylko SM-S918B) | ✅, ale przy SOC z dokładnością do 1% to szacunek mocno szumiący |
| Start/stop monitora w tle | ✅ |
| Sekcja „Sprzęt”: Hz, jasność, lokalizacja, NFC, modem, BT, hotspot, sygnał, AOD | ✅ odczyt |
| Skróty do Device Care / oszczędzania energii | ✅ (intenty z fallbackiem) |
| Diagnostyka `dumpsys` (power, deviceidle, alarm, jobscheduler, thermal) | ✅ wymaga Shizuku |
| Szacowany czas pracy, sugestie, przycisk „Optymalizuj” | ❌ nie istnieją |

**UI/UX:** to ściana tekstu typu „Doze · false     Oszczędzanie · false”, w której surowe wartości boolean i liczby (stan termiczny jako int) trafiają prosto do UI. Nie ma hierarchii wizualnej, a 5 przycisków diagnostyki ma identyczny wygląd. Data ostatniego zapisu pochodzi z `Date.toString()`, więc wyświetla się po angielsku („Sat Nov 28 …”). Statusy uprawnień nie są widoczne.

### 4.2 Historia (`History.kt`)
| Funkcja | Stan |
|---|---|
| Zakres 1/7/30 dni, wykres poziom/moc/temperatura (Canvas) | ⚠️ działa, ale bez osi, etykiet i downsamplingu |
| Kursor (Slider) z aplikacją na pierwszym planie w danej chwili | ✅ |
| Podsumowanie: ekran wł./wył./Doze, średnia moc | ⚠️ dane wył./Doze prawie zawsze puste (patrz B5) |
| Ranking zużycia aplikacji z migawek UID (Shizuku) | ✅ |
| Nocne wakelocki | ✅ |
| „Przed/po” ostatniej zmiany + ekstrapolacja dla 1000 mAh | ✅ logika; 🧪 sensowność danych |
| Pobór telefonu wg aplikacji na pierwszym planie | ✅ |
| Eksport CSV/JSON (SAF) | ✅ |
| Dotknięcie wykresu, zoom, animacje | ❌ |

**UI/UX:** jest jeden 150 dp wykres bez osi, a suwak pod wykresem zastępuje dotyk. Wszystkie wnioski to listy `Text`. Przyciski eksportu stoją na górze, a powinny być w ustawieniach lub menu.

### 4.3 Aplikacje (`Management.kt: Apps`)
| Funkcja | Stan |
|---|---|
| Lista pakietów z mAh od naładowania (Shizuku), wyszukiwanie, filtry Wszystkie/Systemowe/Użytkownika/W tle | ✅ |
| Szczegóły: opis z katalogu, rozbicie (CPU, wakelocki, alarmy, joby, sync, GPS, sieć) | ✅ (jako lista tekstów) |
| Akcje: force-stop, ogranicz tło, kubełek standby ×4, wyłącz/włącz pakiet, Device Care | ✅ z dialogiem potwierdzenia |
| Ochrona własna („Chroń tę aplikację”) + ochrona automatyczna | ✅ |
| Ikony, paski udziału, odznaki, sortowanie | ❌ |
| Cofnij ze Snackbara | ❌ (cofanie jest tylko w Dzienniku) |

**UI/UX:** nie ma ikon ani pasków, a mAh widać tylko jako tekst. Szczegóły podmieniają listę zamiast otwierać osobny ekran, a **systemowy „wstecz” wtedy zamyka aplikację** (B3). W szczegółach jest 9 przycisków w kolumnie, a „Włącz pakiet” widać także przy włączonym pakiecie. Przy wejściu na zakładkę lista jest pusta, bo nie ma stanu ładowania. Dane sprzętowe `pwi` są doklejone na końcu listy aplikacji.

### 4.4 Reguły (`Management.kt: Rules`)
| Funkcja | Stan |
|---|---|
| 5 stałych profili (Zrównoważony, Maks. oszczędzanie, Gaming, Podróż, Noc) | ✅ |
| Progi: niski poziom, temperatura, alert ładowania, godziny nocy, Hz, timeout ekranu | ✅ |
| Lista pakietów (tekst rozdzielany przecinkami) | ⚠️ literówka w nazwie pakietu daje `NameNotFoundException` jako komunikat |
| Automatyzacja: przy „niski poziom”/„noc” → plan (Hz, timeout, AOD=0, ograniczenie tła pakietów); po 15 min wygaszenia → force-stop pakietów + force-idle | ⚠️ patrz B1, B2 |
| Podgląd optymalizacji z potwierdzeniem | ✅ |
| Ręczny wybór wartości wykrytych ustawień ekranu | ✅ |
| Edytor „jeśli… to…” | ❌ reguły są zaszyte w `Monitor.kt`, profile to tylko parametry |

**UI/UX:** **dotknięcie chipa profilu od razu go aktywuje**, a nie tylko otwiera do edycji. Przełączenie chipa bez zapisu po cichu porzuca zmiany. Godziny nocy to dwa suwaki bez etykiet. Plan po cichu ustawia AOD=0, a UI tego nie zapowiada. 🧪 Klucz `peak_refresh_rate` to klucz AOSP. One UI używa `refresh_rate_mode` (secure), więc **zmiana Hz na S23U najpewniej nic nie robi**. `discovered()` po prostu go nie znajdzie.

### 4.5 Dziennik (`Journal`)
✅ Lista zmian ze stanem i cofaniem pojedynczym lub całości, z weryfikacją stanu przed i po. UI: surowe stringi („disable-user → enable”) zamiast zrozumiałych opisów, brak dat.

### 4.6 Dostęp (`Setup`)
✅ Statusy i skróty: dostęp do użycia, powiadomienia, wyjątek optymalizacji, listy uśpienia Samsunga, kroki Shizuku, nadanie BATTERY_STATS/DUMP/WRITE_SECURE_SETTINGS przez Shizuku. To jest pierwsza strona przy pierwszym uruchomieniu.
UI/UX: jedna długa kolumna tekstów i przycisków, bez kroków, postępu i ilustracji. Statusy nie odświeżają się po powrocie z ustawień (wyjątek: część przez `tick` w `onResume`).

### 4.7 Powierzchnie systemowe
- **Monitor (FGS specialUse):** ✅ działa; ⚠️ patrz §6.
- **Watchdog (WorkManager co 15 min):** ✅ czyści DB i powiadamia o przerwie w pomiarach. Nie restartuje monitora i nie ma autostartu po restarcie telefonu (zgodnie z README).
- **Widżet Glance:** ⚠️ działa, ale biały prostokąt z dwoma `Text`, bez trybu ciemnego.
- **Kafelek QS:** ✅ podsumowanie i stan, ikona systemowa.
- **Powiadomienia:** ⚠️ ikona systemowa `ic_lock_idle_charging`; alert „Ochrona baterii” przy **każdym** podłączeniu ładowarki to szum.

### 4.8 Ustawienia, Raporty, Onboarding
❌ Osobnego ekranu ustawień ani raportów nie ma. Eksport siedzi w Historii, dziennik w Dzienniku.

## 5. Błędy i ryzyka (priorytety)

**Krytyczne / wysokie**
- **B1 — `force-idle` nigdy nie jest zdejmowany.** Reguła „po 15 min wygaszenia” wykonuje `cmd deviceidle force-idle`, ale nic nie wywołuje `unforce` po włączeniu ekranu lub podłączeniu ładowarki. Wymuszony Doze może opóźniać powiadomienia, alarmy i synchronizację także przy aktywnym używaniu, aż do ręcznego „Cofnij” w Dzienniku. Do potwierdzenia na One UI 9, ale ryzyko jest realne.
- **B2 — automatyczny `force-stop` wybranych aplikacji co noc** odbywa się bez cofania i bez ostrzeżenia w UI o skutkach: aplikacja nie dostaje FCM, jej alarmy i joby są kasowane do czasu ręcznego otwarcia. Ostrzeżenie jest tylko w ręcznym dialogu. To istniejące zachowanie, nie zmieniam go bez zgody, ale proponuję wyraźne ostrzeżenie przy włączaniu.
- **B3 — brak obsługi „wstecz”.** W szczegółach aplikacji, czyli w każdym widoku, gest wstecz zamyka aktywność. Predictive back nie jest skonfigurowany.
- **B4 — blokowanie głównego wątku.** `oneUi()` uruchamia `ProcessBuilder("getprop")` z `waitFor(1 s)` w `remember{}` (Dashboard, Setup), a w szczegółach aplikacji **przy każdej rekompozycji** (`Management.kt:40`, bez `remember`). Do tego `Settings.*.get`, `LocationManager`, `NfcAdapter` i `signalStrength` są wołane bezpośrednio w kompozycji.
- **B5 — statystyki uśpienia są strukturalnie puste.** Próbkowanie opiera się na `delay()` bez alarmu ani wakelocka, więc przy wygaszonym ekranie, a zwłaszcza w Doze, próbki prawie nie powstają. Historia odrzuca odstępy >120 s, więc „Ekran wyłączony” i „Doze” pokazują ~0 min, a ranking „przed/po” rzadko ma 30 min danych. Rozwiązanie: liczyć okresy z różnic `charge counter` między próbkami lub z `batterystats` zamiast z ciągłości próbek.
- **B6 — Historia: wydajność i pamięć.** `produceState(…, last?.time)` przeładowuje całą historię **przy każdej nowej próbce** (co 30 s), a dla 30 dni to do ~86 tys. wierszy. Canvas rysuje każdy segment bez downsamplingu. Filtry segmentów są liczone w kompozycji bez `remember`. Ranking czyta wszystkie migawki `Counter` z 30 dni do pamięci.
- **B7 — rozrost bazy `Counter`.** Migawka co 15 min × ~200 UID × 30 dni daje ~575 tys. wierszy z JSON-em wakelocków w każdym, co przekłada się na dziesiątki MB. Potrzebne są: zapis tylko zmienionych UID, agregacja dzienna starszych danych i indeks.

**Średnie**
- **B8 — `TimeoutCancellationException` z `Bridge.connect()` jest połykany po cichu.** `LensModel.task` przepuszcza `CancellationException` dalej, a timeout jest jej podklasą. Użytkownik nie dostaje komunikatu, a w monitorze akcja znika bez śladu.
- **B9 — wyciek `ServiceConnection`.** Każde ponowne `connect()` po śmierci bindera tworzy nowe połączenie, nigdy nie wywołuje `unbindUserService`, a `remote` nie jest `@Volatile`.
- **B10 — `Apps` przy każdym wejściu na zakładkę** (`key(page)` niszczy stan) robi `refresh()`, czyli `loadLabel` dla każdego pakietu i `controls.protected()` per pakiet. To 5–6 wywołań IPC na pakiet (home, dialer, SMS, lista IME), czyli setki do tysięcy wywołań przy ~400 pakietach. Spowalnia to listę o sekundy.
- **B11 — dwa niezależne `Meter`.** UI próbkuje co 10 s, a serwis co 30–60 s. Oba prowadzą kalibrację i nadpisują ten sam `SharedPreferences`.
- **B12 — `Controls.read("Pakiet")`** nie obsługuje stanu `DISABLED`(2) ani `DISABLED_UNTIL_USED`(4) (lint `SwitchIntDef`).
- **B13 — Reguły:** wybór chipa zmienia aktywny profil (efekt uboczny). Zmiany bez zapisu przepadają. Literówka w pakiecie daje nieczytelny błąd.
- **B14 — powiadomienia:** „Ochrona baterii” przy każdym podłączeniu. ID powiadomień z `flag.hashCode()`.
- **B15 — brak edge-to-edge i motywu.** Platformowy motyw nie dobiera koloru ikon paska statusu, a przy targetSdk 37 edge-to-edge jest wymuszony.
- **B16 — formaty:** `Date.toString()` po angielsku, ręczne `"%.1f"` wszędzie, wartości boolean i enumy surowo w UI.

**Niskie**
- Hilt jako atrapa, globalny `Context.lens`, brak testów `Controls`/allowlisty/`totals`/`Profiles`.
- Teksty: około połowa jest zaszyta w kodzie, nie ma `plurals` („1 dzień / $it dni” robione ręcznie).
- `QUERY_ALL_PACKAGES`: przy sideloadzie OK, przy dystrybucji przez Play będzie problemem.

### Bezpieczeństwo komend Shizuku — ocena
- ✅ `ShellService.allowed()` to ścisła allowlista argumentów (dumpsys, settings get/put tylko dla kluczy z JSON-a, pm/am/appops/deviceidle z regexem pakietu). Timeout 12 s, limit 16 MB, `Bridge` z mutexem.
- ✅ Ochrona pakietów obejmuje: współdzielone UID, UID<10000, systemowe spoza katalogu, Knox, systemui, dialer, launcher, GMS, domyślny launcher, dialer i SMS, klawiatury, samą siebie i Shizuku.
- ⚠️ Logika ochrony jest rozproszona w trzech miejscach (`Controls.protected`, `Profiles.plan`, zapis w `Rules`), a allowlista w czwartym (`Bridge`). Brakuje w niej m.in. aktywnych usług dostępności, administratorów urządzenia, domyślnej przeglądarki, aplikacji zegara/alarmu, Galaxy Wearable i aplikacji z aktywną tapetą. Do rozważenia.
- ⚠️ Akcje ręczne mają potwierdzenie. Automatyczne (B1, B2, AOD=0) działają bez potwierdzenia po jednorazowym zaznaczeniu checkboxa, z opisem, który nie mówi o skutkach.
- ⚠️ Dziennik loguje się do Room, ale nie ma logu samych wywołań shell (jest tylko `Log.i` z dwoma pierwszymi argumentami).

## 6. Narzut aplikacji na baterię

| Źródło | Częstotliwość | Ocena |
|---|---|---|
| FGS `Monitor`, pętla `delay` | 30 s (ekran wł.) / 60 s (wył., gdy CPU nie śpi) | 🟡 bez wakelocka (dobrze); każda próbka to sticky broadcast + `queryEvents` + insert Room + 2× odczyt DataStore + zapis SharedPreferences + **aktualizacja powiadomienia FGS** |
| `dumpsys batterystats --checkin` przez Shizuku | co 15 min + przy alercie temperatury | 🔴 najdroższy element: pełny zrzut batterystats (MB tekstu, sekundy CPU w `system_server` i shell), parsowanie, ~200 wierszy do DB |
| Aktualizacja widżetu | co 15 min (monitor) + 30 min (`updatePeriodMillis`) | 🟡 podwójny mechanizm |
| Watchdog WorkManager | co 15 min | 🟡 budzi urządzenie, aby zrobić 2× DELETE i sprawdzić heartbeat |
| UI Pulpitu | co 10 s, gdy widoczny | 🟢 tylko na pierwszym planie |
| Wakelocki | brak własnych | 🟢 (WorkManager deklaruje WAKE_LOCK na czas zadań) |

Bez pomiaru na urządzeniu szacuję narzut na **~0,5–1,5%/dzień**, z czego większość przypada na zrzuty checkin i budzenie co 15 min. Plan redukcji opisuję w Etapie 4 (§7).

## 7. Proponowany plan (kolejność priorytetów)

**Krok 0 — przygotowanie (bez zmian zachowania)**
1. `git init`, commit stanu wyjściowego na `main` (+ `AUDIT.md`), gałąź `redesign`.
2. Aktualizacja zależności zgłoszonych przez lint (BOM, datastore 1.3, work, lifecycle, Gradle 9.9.3) + version catalog + Navigation Compose, Material Symbols (font lub zestaw wektorów), Coil/AppIcon loader. Build + testy.

**Krok 1 — poprawki krytyczne (przed redesignem, bo dotyczą bezpieczeństwa telefonu)**
3. B1: automatyczne `unforce` po włączeniu ekranu lub ładowaniu, jeśli to monitor wymusił Doze.
4. B4/B8/B9: usunięcie blokowania wątku głównego (`oneUi` liczone raz w tle i cache'owane), poprawna obsługa timeoutu i połączenia Shizuku.
5. B6/B10: wydajność Historii i listy aplikacji (zapytania zakresowe, downsampling w SQL/Kotlinie, cache „chronionych” liczonych raz na odświeżenie).

**Krok 2 — Etap 1: design system** (`ui/theme`, `ui/components`) zgodnie z briefem. Przed implementacją pokażę **2–3 warianty kierunku wizualnego jako `@Preview`** (np. „AMOLED graphite + akcent limonkowy”, „głęboki granat + cyjan”, „Material You first”) do wyboru.

**Krok 3 — Etap 2: ekrany** w kolejności: nawigacja + szkielet (predictive back, edge-to-edge) → Pulpit → Aplikacje (+ szczegóły jako osobny ekran, bottom sheet, Snackbar „Cofnij”) → Analiza → Optymalizacja → Onboarding → Ustawienia/Dziennik/Raporty. Proponowana nawigacja (5 sekcji): **Pulpit · Analiza (Wykresy | Raporty) · Aplikacje · Optymalizacja · Więcej (Ustawienia, Dziennik, Dostęp, Sprzęt i diagnostyka)**.

**Krok 4 — Etap 4 (część backendowa, równolegle z ekranami tam, gdzie jest potrzebna)**
6. Warstwa repozytoriów + ViewModel per ekran (Hilt naprawdę używany), `PrivilegedGateway` jako jedno miejsce komend z ochroną pakietów, logowaniem wywołań i stanem połączenia jako `StateFlow` (brak, nieuruchomione, brak zgody, połączone, utracone).
7. Kody domenowe zamiast polskich stringów w DB (migracja Room 2→3), strings.xml + plurals, przygotowanie `values-en`.
8. Monitor: adaptacyjne próbkowanie (gęsto tylko przy ekranie wł. lub ładowaniu), checkin co 60 min lub tylko przy realnej zmianie (np. ≥1% baterii), jeden mechanizm odświeżania widżetu, deduplikacja `Counter` + agregacja dzienna, liczenie okresów uśpienia z liczników zamiast ciągłości próbek (B5).
9. Testy: parsery, allowlista `Bridge.allowed`, `totals`, logika reguł i planu, Compose UI tests kluczowych ekranów, Roborazzi (jasny i ciemny).

**Krok 5 — Etap 3 (polish):** animacje, haptyka, Baseline Profile, widżet i kafelek w nowym stylu, ikona adaptacyjna + monochrome, dostępność, duża czcionka, tryb poziomy i dzielony ekran.

## 8. Decyzje, których potrzebuję

1. **Git:** katalog nie jest repozytorium. Czy mam zrobić `git init` + commit stanu wyjściowego na `main` i gałąź `redesign`? (lokalnie, bez remote)
2. **Kolejność:** czy akceptujesz, że poprawki krytyczne (Krok 1) idą przed design systemem?
3. **Nowe funkcje z briefu, których dziś nie ma** (to nie redesign, tylko nowa logika): szacowany czas pracy, sugestie na Pulpicie, przycisk „Optymalizuj” (proponuję oprzeć go na istniejącym „Podglądzie optymalizacji” aktywnego profilu), raporty dzienne i tygodniowe, ogólny edytor reguł „jeśli… to…”. Ten ostatni zastąpiłby zaszyte w kodzie wyzwalacze, więc **zmienia zachowanie**. Proponuję zachować obecne reguły jako predefiniowane „jeśli… to…” (1:1 z obecnym działaniem) i dopiero na tym budować edytor.
4. **B2 (nocny force-stop):** zostawiam działanie, ale dodaję ostrzeżenie przy włączaniu i wpis w Dzienniku. OK?
5. **Plan AOD=0 i Hz na One UI:** po cichu wyłączane AOD zamierzam pokazywać w podglądzie jako osobną, odznaczalną pozycję. Klucz Hz Samsunga (`refresh_rate_mode`) wymaga sprawdzenia na Twoim telefonie: `adb shell settings get secure refresh_rate_mode`.
6. **Nawigacja:** czy pasuje układ 5 sekcji z §7, czyli Raporty jako zakładka Analizy i Dziennik, Dostęp oraz Sprzęt w „Więcej”?

---

## 9. Stan po zmianach (wersja 1.7.0, 2026-11-29)

| Problem | Stan |
|---|---|
| B1 wymuszony Doze nigdy niezdejmowany | ✅ zdejmowany od razu po włączeniu ekranu/ładowaniu (zdarzenia systemowe) i przy zatrzymaniu monitora |
| B2 nocny force-stop bez ostrzeżenia | ✅ zachowanie bez zmian, wyraźne ostrzeżenie w regule Profilu |
| B3 brak „wstecz” | ✅ Navigation Compose, predictive back, przejścia z elementem współdzielonym |
| B4 blokowanie wątku głównego | ✅ `oneUi()` bez procesu `getprop`, odczyty systemowe poza kompozycją |
| B5 statystyki snu puste | ✅ czasy ekranu i głębokiego/lekkiego snu z batterystats; czas pracy z licznika ładunku |
| B6 Historia przeładowywana co 30 s | ✅ odczyt co 5 min, downsampling do 720 punktów w widocznym zakresie |
| B7 rozrost bazy migawek | ✅ migawki co 60 min, krótkie etykiety wspólnych UID, retencja 7/30/90 dni |
| B8 połykany timeout Shizuku | ✅ czytelny błąd |
| B9 wyciek ServiceConnection | ✅ jedno połączenie, zwalniane przed ponownym |
| B10 wolna lista aplikacji | ✅ role systemowe liczone raz na 30 s, lista ładowana raz |
| B11 dwa niezależne mierniki | ✅ wspólny `Meter` |
| B12 stany pakietu DISABLED | ✅ obsłużone |
| B13 wybór profilu = aktywacja | ✅ osobny przycisk aktywacji; niezapisane zmiany widać po aktywnym przycisku „Zapisz zmiany” |
| B14 „Ochrona baterii” przy każdym podłączeniu | ✅ jednorazowa wskazówka; „Ekran wyłączony” i „Noc” bez powiadomień |
| B15 brak edge-to-edge i motywu | ✅ motyw Północ/Grafit/tapeta, jasny/ciemny, edge-to-edge |
| B16 formaty, surowe wartości | ✅ słowa zamiast kodów, daty i liczby wg języka telefonu |
| Nowo znaleziony: migawki UID nigdy się nie zapisywały | ✅ UID z drugiego profilu (Folder bezpieczny) rzucał SecurityException i przerywał zapis |
| Polskie słowa w bazie | ✅ kody + migracja 2→3 z testem |
| Teksty w kodzie, brak EN | ✅ wszystkie teksty w zasobach, wersja angielska |
| R8, Baseline Profile, CI | ✅ APK 33 MB → 4,5 MB, profil startowy, GitHub Actions |
| Osobny ViewModel dla każdego ekranu | ⏸ świadomie odłożone: ekrany korzystają ze wspólnego `LensModel` i czystych funkcji domeny (testowanych); rozdzielenie nie zmienia działania, a niesie ryzyko regresji |
