# Changelog

Wszystkie istotne zmiany w Elektron-Vulcan. Format oparty na
[Keep a Changelog](https://keepachangelog.com/pl/1.1.0/), numeracja wersji zgodna z
[SemVer](https://semver.org/lang/pl/). W nawiasie `versionCode` z Androida.

**Aktualna wersja stabilna [2.4.1] (build 67)** • [Pobierz Elektron-Vulcan.apk (v2.4.1)](https://github.com/Klap3K/Elektronv2/releases/download/v2.4.1/Elektron-Vulcan.apk)

## [2.4.1] - 2026-12-25 (67)

- Frekwencja: dokładna liczba godzin do odrobienia. Częściowe pobranie nie kasuje pozostałych przedmiotów.
- Oceny: symulacje przypisane do semestru, poprawny odczyt ocen z powiadomień, ręczna ocena nie przełącza widoku na stary semestr.
- Kalendarz iCal: przypomnienia, odwołane wydarzenia i zmienione terminy z serii są odczytywane poprawnie.
- Dyżury w weekend, godziny własnych aktywności i pierwsze powiadomienia o ogłoszeniach.
- Odłączenie konta eduVULCAN wymaga potwierdzenia.
- Zgłaszanie błędów przez GitHuba zamiast niedziałającego adresu e-mail.

Szczegóły w [opisie wydania](release-notes/2.4.1.md).

## [2.4.0] - 2026-12-20 (66)

- Nowy motyw Dark Slate Liquid Glass, dostosowanie nawigacji i zakładek do szerokości ekranu, odświeżone ustawienia i widżety.
- Plan dnia i tygodnia z wyborem daty na liście. Poprawiona godzina końca dnia po odwołaniu lekcji.
- Własne nazwy przedmiotów w planie, Dzienniku i symulatorze.
- Oceny semestralne i roczne ze średnimi. Migracja bazy do wersji 7 i kontrola kompletności importu ocen.

Szczegóły w [opisie wydania](release-notes/2.4.0.md).

## [2.3.2] - 2026-12-19 (65)

- Odnawianie sesji przez linki portalu, nocne podtrzymywanie i synchronizacja po powrocie do aplikacji.
- Ponowne logowanie z Dziennika i Ustawień po wygaśnięciu sesji.

Szczegóły w [opisie wydania](release-notes/2.3.2.md).

## [2.3.1] - 2026-12-18 (64)

Szczegóły w [opisie wydania](release-notes/2.3.1.md).

- Poprawiono odnawianie sesji eduVULCAN, obsługę ciasteczek i rozpoznawanie chwilowych awarii serwera.
- Naprawiono puste okno logowania na urządzeniach bez certyfikatu głównego Certum używanego przez eduVULCAN.
- Dodano rozwijaną listę przedmiotów w symulatorze ocen i w formularzu ręcznego dodawania oceny.

## [2.3.0] - 2026-12-17 (63)

Szczegóły: [release-notes/2.3.0.md](release-notes/2.3.0.md).

- **Rozkład dzwonków z planu:** dialog liczy godziny z aktualnego planu dnia, a nie z domyślnych dzwonków ZSE.
- **iCal z `http://`:** adres jest automatycznie podnoszony do `https://` zamiast kończyć się błędem blokady cleartext.
- **Audyt UX/dostępności:** kontrast AA tokenów w obu motywach, polski przecinek w liczbach, „NA PROGU” zamiast „-0H DO PROGU”, data z AppClock, obszary dotyku 48 dp, opisy widżetów dla TalkBacka.
- **Bezpieczniejsze logowanie eduVULCAN:** WebView bez automatycznych popupów JavaScript, zachowane `HttpOnly` ciasteczek sesyjnych, czyszczenie `CookieManager`, brak wycieku `WebView` po „Wróć” oraz ograniczenie wstrzykiwania loginu wyłącznie do hostów logowania SSO.
- **Powiadomienia i alarmy:** powiadomienie „Kiedy dzwonek?” pokazuje zastępstwa i własne nazwy przedmiotów, odświeża się po synchronizacji i zmianie grup, ma własne ID bez kolizji z przypomnieniami oraz pewny harmonogram w `SystemEventsReceiver`.
- **Audyt bezpieczeństwa i stabilności:** włączona migracja szyfrowania `CredentialMigration` (bez zapisywania hasła na dysku i z usunięciem starego pliku DataStore z backupu), weryfikacja podpisu certyfikatu APK i przekierowań GitHuba, utwardzona walidacja `SafeUrls` i iCal, atomowa aktualizacja ocen/frekwencji, rozdział zapisu wydarzeń per źródło, porcjowanie zapytań `IN (...)` w Room oraz redakcja wrażliwych URL-i w logach.
- **Poprawki UI i domeny:** przełączniki powiadomień w Ustawieniach, obsługa ekranu startowego „Zastępstwa”/„Odjazdy”, układ kart Bento i wydarzeń na pulpicie, `deepLink = "grades"` oraz dokładne liczenie `daysUntilDuty`.

## [2.2.8] - 2026-12-09 (61)

Szczegóły: [release-notes/2.2.8.md](release-notes/2.2.8.md).

- **Zachowana sesja po aktualizacji z 2.1.2 i starszych:** nowe wydanie kopiuje jednorazowo stary magazyn ustawień kalendarza (`calendar_preferences` → `calendar_prefs`), więc zapisane konto eduVULCAN i hasło nie znikają po instalacji aktualizacji. Istniejące dane nie są nadpisywane.
- **Brak fałszywej frekwencji:** usunięto automatyczne wstrzykiwanie siedmiu przykładowych przedmiotów, które bez zalogowania wyglądały jak prawdziwe dane i podbijały ostrzeżenia o frekwencji.
- **Bezpieczniejszy limit zapytań eduVULCAN:** odstęp między żądaniami jest teraz odporny na równoległe pobieranie ocen, frekwencji i synchronizację w tle (wcześniej wyścig mógł go pominąć).
- **Sprawniejsza synchronizacja:** oczekiwanie na WorkManagera oraz ponawianie żądań HTTP nie blokują wątku i respektują anulowanie.
- **Odporność na uszkodzone dane:** uszkodzony magazyn ustawień kalendarza jest odtwarzany zamiast wywalać ekran, a utrata dostępu do Android Keystore trafia do logu zamiast wyglądać jak ciche wylogowanie.
- **Czytelniejsze błędy:** nieudane pobieranie szczegółów sprawdzianu jest logowane zamiast po cichu zwracać `null`.

## [2.2.6] - 2026-12-08 (59)

Szczegóły: [release-notes/2.2.6.md](release-notes/2.2.6.md).

- **Niezawodna sesja eduVULCAN:** najnowsza wartość ciasteczka z `Set-Cookie` zawsze wygrywa ze starą kopią zapisaną pod węższą ścieżką; `Max-Age=0` usuwa ciasteczko niezależnie od ścieżki; równoległe pobieranie ocen, frekwencji i synchronizacja w tle są serializowane per konto, więc nie unieważniają swojej sesji.
- **Brak utraty sprawdzianów:** puste lub uszkodzone ciało odpowiedzi 200 listy wydarzeń jest błędem, a nie pustym wynikiem — zapisane wydarzenia nie są już kasowane. Poprawna pusta lista `[]` nadal oznacza brak wydarzeń.
- **Lepsza klasyfikacja błędów:** HTTP 403 jest traktowane jako brak dostępu (bez wymuszania ponownego logowania), a nieudane odświeżenie sesji nie jest już pokazywane jako „sesja wygasła”.
- **Odporność na nietypowe dane:** `uczniowie: null` nie przechodzi walidacji kontekstu, a brak nazwy przedmiotu w ocenach pokazuje „Inne” zamiast `null`.
- **Wydajność i limity:** delikatne odstępy między zapytaniami do eduVULCAN ograniczają ryzyko HTTP 429 przy większej liczbie sprawdzianów i przedmiotów.
- **Widżet „Plan dnia”:** bloki kolejnych lekcji tego samego przedmiotu oraz jeden cienki pasek zwolnień do domu (funkcje przygotowane w 2.2.5).

## [2.2.5] - 2026-12-08 (58)

Szczegóły: [release-notes/2.2.5.md](release-notes/2.2.5.md).

- **Widżet „Plan dnia” — bloki lekcji:** kolejne lekcje tego samego przedmiotu, nauczyciela i sali łączą się w jeden większy blok z numerami po kropce (np. `2.3`) i godzinami wszystkich lekcji.
- **Zwolnienia w jednym pasku:** kolejne lekcje „Uczniowie zwolnieni do domu” tworzą jeden cienki pasek z numerami (np. `6.7.8`) i godziną zakończenia ostatniej odbywającej się lekcji tego dnia.
- **Ustawienia → Widżety:** nowy przełącznik **„Łącz lekcje pod rząd”** (domyślnie włączony) z podglądem na żywo.
- **Stabilniejsze połączenie z eduVULCAN:** podtrzymywanie sesji przy każdym przebiegu synchronizacji w tle oraz zachowanie prawdziwej przyczyny przy chwilowych błędach sieci zamiast fałszywego „sesja wygasła”.

## [2.2.4] - 2026-12-07 (57)

Szczegóły: [release-notes/2.2.4.md](release-notes/2.2.4.md).

- **Customizacja kolorystyczna aplikacji:** wybór palety (Swiss domyślny, niebieski, fioletowy, różowy, czerwony, zielony), próbnik własnego koloru HSL oraz „Kolory z tapety” (Material You na Androidzie 12+) z pełną synchronizacją tokenów Swiss Signal i Material 3.
- **Customizacja kolorystyczna widżetów i podgląd na żywo:** niezależny motyw widżetów, wybór akcentu (jak w aplikacji / własny / z tapety), opcjonalne barwione tło z zachowaniem przezroczystości, podgląd na żywo w Ustawieniach oraz naprawiony kontrast paska postępu i numeru wyróżnionej lekcji.
- **Audyt i utwardzenie połączeń eduVULCAN:** ograniczenie pełnej synchronizacji w tle (60 min dzień / 2,5 h noc, keep-alive tylko w dzień), cache `/api/Context` w ramach jednego syncu, obsługa HTTP 429 z `Retry-After`, walidacja wygaśnięcia ciasteczek `@scope=`, wykrywanie HTML w `/api/Oceny` oraz usunięcie zbędnych duplikatów zapytań frekwencji.

## [2.2.3] - 2026-12-07 (56)

Szczegóły: [release-notes/2.2.3.md](release-notes/2.2.3.md).

- **Swiss Signal w całej aplikacji:** Material, dialogi, przyciski i kontrolki korzystają z palety monochromatycznej z koralowym sygnałem; usunięto nadpisywanie kolorów wybranym akcentem i Material You.
- **Widżety zgodne z motywem:** monochromatyczne numery lekcji i bieżąca lekcja w białej pigułce, koral wyłącznie dla zastępstw; podglądy widżetów i tło okna zsynchronizowane z paletą.
- **Ustawienia uproszczone:** usunięty wybór akcentu i „Kolory z tapety" (nieaktywne po redesignie); karta klasy, wiersze akcji i komunikaty błędów na tokenach Swiss.

## [2.2.2] - 2026-12-06 (55)

Szczegóły: [release-notes/2.2.2.md](release-notes/2.2.2.md).

- **Izolacja hostów i ochrona ciasteczek sesyjnych eduVULCAN:** oddzielne przechowywanie ciasteczek dla `eduvulcan.pl` (SSO) oraz `uczen.eduvulcan.pl` / `wiadomosci.eduvulcan.pl`, zachowanie zrotowanych ciasteczek nawet przy częściowych błędach i zawsze aktualny priorytet zapisanych/zrotowanych ciasteczek z DataStore nad nieaktualnym `CookieManagerem`.
- **Dwuetapowe ciche odświeżanie SSO (OkHttp -> WebView OIDC):** najpierw szybkie przejście przez `dostep-do-dziennika/` / profil ucznia w samym OkHttp (z podtrzymywaniem sesji także w oknie nocnym przez `pingEduVulcanContext`), a dopiero w razie formularza OIDC odświeżenie w tle przez WebView bez nieudanych prób obchodzenia ekranu logowania z CAPTCHA.
- **Odporność szyfrowanego magazynu Keystore i ochrona zapisanego loginu/hasła:** ponowienie odczytu i pamięć podręczna konta chronią przed fałszywym wylogowaniem przy chwilowym błędzie OEM Keystore oraz nie usuwają zapisanych danych logowania dla istniejącego konta.
- **Interaktywna weryfikacja w WebView:** wykrycie wyzwania `#captcha` lub komunikatu `#localMessage` automatycznie otwiera widoczne okno logowania do jednorazowego potwierdzenia przez użytkownika zamiast zrywać logowanie błędnym timeoutem.

## [2.2.1] - 2026-12-03 (54)

Szczegóły: [release-notes/2.2.1.md](release-notes/2.2.1.md).

- **Nowa typografia:** Inter dla całego interfejsu oraz IBM Plex Mono dla godzin, numerów lekcji i dat. Czytelne polskie znaki i techniczne cyfry o stałej szerokości.
- **Nagłówek planu tygodnia:** miesiące i numery dni przerysowane w stylu Swiss (mniejszy, spójny krój zamiast ciężkiego monospace).
- **Sprawdziany i kartkówki:** dotknięcie karty otwiera arkusz szczegółów z rodzajem, datą, godziną, salą, opisem, licznikiem dni i skrótem „Pokaż w planie dnia".
- **Ustawienia w systemie Swiss:** nagłówki kategorii, separatory, wiersze akcji i przełączniki używają tokenów OLED zamiast domyślnych kolorów Material.

## [2.2.0] - 2026-12-03 (53)

Szczegóły: [release-notes/2.2.0.md](release-notes/2.2.0.md).

- **Redesign UI/UX Swiss Signal OLED v2:**
  - Nowa paleta tokenów: **Czysty OLED** (`#000000`) i przełączalny na żywo tryb **Grafit** (`#0B0B0D`), z koralowym kolorem sygnałowym (`#FF4D2E`), zielonym wskaźnikiem zapasu (`#34D399`) i typografią `tabular-nums`.
- **Nawigacja Split Floating Dock (3+1) i Bento Command Sheet:**
  - Pływający dolny dock (`Start`, `Plan`, `Dziennik` + przycisk `Menu` animujący się w `X`) oraz wysuwane menu Bento z przełącznikiem klasy (4 kolumny), modułami, narzędziami (`Dzwonki`, `Dyżurny`, `Odliczanie`) i przełącznikiem powierzchni `Czysty OLED / Grafit`.
- **Nowe ekrany Start, Plan i Dziennik:**
  - `Start` jako asymetryczny Bento Dashboard z odwróconą wysokokontrastową kartą Hero, siatką 2×2 statystyk i płaską sekcją zastępstw/ogłoszeń.
  - `Plan` jako pionowa oś czasu OLED z podsumowaniem dnia i wyróżnieniem zastępstw/`WOLNE`.
  - Zunifikowany ekran `Dziennik` z segmentami `Oceny | Frekwencja | Sprawdziany | Wiadomości`, wagami na kafelkach ocen i rozpiską godzin frekwencji.

## [2.1.5] - 2026-12-03 (52)

Szczegóły: [release-notes/2.1.5.md](release-notes/2.1.5.md).

- **Nowe, minimalistyczne logo i ikony systemu Android:**
  - Czysty monochromatyczny sygnet atomu dla ikony domyślnej, wariantu ciemnego, ikony tematycznej Androida 13+, paska stanu i ekranu startowego.
- **Nowoczesne odświeżenie UI aplikacji:**
  - Odświeżona paleta kolorów, typografia, obwódki kart hairline, kapsułkowy pasek nawigacji, ulepszony hero widget najbliższej lekcji, czyste plakietki ikon zamiast surowych emoji na ekranie głównym i w planie lekcji.

## [2.1.4] - 2026-12-03 (51)

Szczegóły: [release-notes/2.1.4.md](release-notes/2.1.4.md).

- **Trwałość sesji eduVULCAN i obsługa `Set-Cookie`:**
  - Przechwytywanie i utrwalanie rotowanych ciasteczek (`Set-Cookie` / sliding expiration) w `VulcanApiClient` oraz zapis zwrotny do `DataStore` i `CookieManager`.
  - Bezpieczne podążanie za zaufanymi przekierowaniami SSO (`LoginEndpoint.aspx`) oraz rozróżnienie błędów `HTTP 5xx` od wygaśnięcia sesji.
- **Niezawodne ciche odświeżanie sesji w tle:**
  - Automatyczne dopasowanie profilu ucznia przy kontach wieloprofilowych (`selectMatchingProfileTile`) oraz próba bezhasłowego odnowienia przez żywą sesję SSO.
  - Pętla odpytywania formularza w headless WebView i obsługa cichego odświeżania w `AttendanceRepositoryImpl`.
- **Ochrona danych przy ponownym logowaniu:**
  - Zachowanie zapisanych poświadczeń i danych ocen/frekwencji przy re-autoryzacji tego samego konta; poprawka nazwy pliku `calendar_prefs.preferences_pb` w regułach kopii zapasowej.

## [2.1.3] - 2026-10-19 (50)

Szczegóły: [release-notes/2.1.3.md](release-notes/2.1.3.md).

- **Niezawodność integracji eduVULCAN i import ocen:**
  - Rozwiązano problem braku importu ocen wymuszający dotychczas ręczne przelogowanie konta w Ustawieniach.
  - Wykrywanie wygasłej sesji eduVULCAN (kody 401/403 i przekierowania) na endpointach ocen i okresów klasyfikacyjnych oraz automatyczne ciche odświeżenie sesji w tle z natychmiastowym ponowieniem próby (retry).
  - Przekazywanie parametru `idDziennik` wymaganego przez instancje eduVULCAN.
  - Odporny parser JSON obsługujący struktury kolumnowe, bezpośrednie tablice ocen oraz zróżnicowaną wielkość liter pól API.
  - Dodanie przycisku „Zaloguj ponownie” w oknie ocen przy trwałym wygaśnięciu sesji, umożliwiającego natychmiastowe odnowienie dostępu.
- **Audyt bezpieczeństwa i hardening aplikacji:**
  - Ścisła walidacja adresów RestURL (Hebe) pod kątem protokołu HTTPS, domen i poprawnego formatu symbolu.
  - Weryfikacja pochodzenia komunikatów WebView (`onContextSuccess`) dla portalu eduVULCAN.
  - Ochrona procesu pobierania aktualizacji APK: limit rozmiaru pliku (256 MiB), walidacja nagłówków i adresów pobierania.
  - Gwarantowane czyszczenie danych poprzedniego konta i wydarzeń kalendarza przy wylogowaniu i zmianie profilu.
  - Zabezpieczenie klucza Keystore przed przypadkowym skasowaniem przy przejściowych błędach odczytu.

## [2.1.2] - 2026-10-15 (49)

Szczegóły: [release-notes/2.1.2.md](release-notes/2.1.2.md).

- **Ukrywanie Religii w Strażniku Frekwencji:**
  - Po wyłączeniu Religii w Ustawieniach grup lekcyjnych (`Nie chodzę`) przedmiot ten jest automatycznie wykluczany ze Strażnika Frekwencji.
  - Wyłączona Religia nie zaniża ogólnej frekwencji ucznia i nie wywołuje fałszywych alarmów o nieklasyfikowaniu.
  - Elastyczne dopasowywanie wariantów nazewnictwa z planu lekcji i dziennika (`rel`, `religia`, `rel.`, `rel-1/1`).
- **Wiarygodne ostrzeżenie przed nieklasyfikowaniem:**
  - Karta główna Strażnika i karta na pulpicie (Dashboard) natychmiast przełączają się w stan ostrzegawczy przy jakimkolwiek przedmiocie < 50%, prezentując listę przedmiotów zagrożonych zamiast mylącego zielonego bilansu ogólnego.
- **Ulepszona lista przedmiotów i symulator:**
  - Wyniesienie przedmiotów zagrożonych na początek listy z wyróżnieniem graficznym.
  - Możliwość ukierunkowania symulatora opuszczeń na konkretny wybrany przedmiot.
  - Eliminacja kolizji UI i nieestetycznego zawijania tekstu bilansu godzin w wierszach przedmiotów.

## [2.1.1] - 2026-10-13 (48)

Szczegóły: [release-notes/2.1.1.md](release-notes/2.1.1.md).

- **Konfigurowalny próg docelowy w Strażniku Frekwencji:**
  - Dodano możliwość ustawienia własnego docelowego progu obecności (od 50% do 95%, domyślnie bezpieczne 75%) w Ustawieniach oraz bezpośrednio w oknie Strażnika Frekwencji.
  - Podwójna ocena stanu frekwencji: natychmiastowe wykrywanie zagrożenia nieklasyfikowaniem (< 50%) oraz monitorowanie bezpieczeństwa względem celu użytkownika.
- **Precyzyjny wskaźnik bilansu godzin (`AttendanceBalance`):**
  - Wyliczanie dokładnej liczby godzin, które można bezpiecznie opuścić przed spadkiem poniżej celu (`maxMissableToTarget`) lub liczby godzin obecności z rzędu potrzebnych do osiągnięcia celu (`recoveryNeededToTarget`).
  - Czytelny bilans przy każdym przedmiocie w liście przedmiotów (`Zapas: X h` / `Do 75%: +Y h (zapas: Z h do 50%)`).
- **Karta Strażnika Frekwencji na pulpicie:**
  - Prezentacja bilansu godzin do celu bezpośrednio na karcie strony głównej bez konieczności otwierania okna szczegółów.
- **Czytelna obsługa wygasłej sesji eduVULCAN:**
  - Wyraźny komunikat informacyjny o wygaśnięciu sesji i konieczności ponownego zalogowania w oknie logowania oraz w Ustawieniach.

## [2.1.0] - 2026-10-13 (47)

Szczegóły: [release-notes/2.1.0.md](release-notes/2.1.0.md).

- **Strażnik Frekwencji z symulatorem opuszczeń i odrabiania godzin:**
  - Moduł analizy frekwencji z dziennika eduVULCAN z podziałem na przedmioty i semestry.
  - Automatyczne ostrzeżenia o ryzyku nieklasyfikowania (ustawowy próg 50% zgodnie z art. 44k ustawy o systemie oświaty).
  - Interaktywny symulator pozwalający sprawdzić, ile godzin lekcyjnych można opuścić lub ile trzeba odrobić.
- **Eksport i udostępnianie zastępstw:**
  - Generowanie estetycznego podglądu zastępstw oraz bezpośrednie udostępnianie grafiki lub tekstu.
- **Automatyczny tryb Nie przeszkadzać (DND):**
  - Wyciszanie powiadomień w trakcie trwania lekcji zgodnie z planem.
- **Optymalizacja odświeżania widgetów pulpitu.**

## [2.0.9] - 2026-10-13 (46)

Szczegóły: [release-notes/2.0.9.md](release-notes/2.0.9.md).

- **Poprawki audytu bezpieczeństwa i stabilności:**
  - Zabezpieczenie deserializacji danych sesji eduVULCAN przed uszkodzonymi obiektami JSON.
  - Optymalizacja synchronizacji w tle pod kątem zużycia baterii i ograniczeń Android WorkManager.
  - Naprawa odświeżania planu lekcji po zmianie konfiguracji grup.

## [2.0.8] - 2026-10-13 (45)

Szczegóły: [release-notes/2.0.8.md](release-notes/2.0.8.md).

- **Usprawnienia integracji z eduVULCAN:**
  - Poprawa stabilności WebView podczas logowania dwuetapowego.
  - Szybsze przetwarzanie ocen i frekwencji.

## [2.0.7] - 2026-10-13 (44)

Szczegóły: [release-notes/2.0.7.md](release-notes/2.0.7.md).

- **Wsparcie dla Androida 15 (Target SDK 35):**
  - Dostosowanie do wymagań Edge-to-Edge i nowego modelu uprawnień.

## [2.0.6] - 2026-10-13 (43)

Szczegóły: [release-notes/2.0.6.md](release-notes/2.0.6.md).

- **Karty ocen i kalkulator średniej:**
  - Prezentacja ocen cząstkowych, wag, kategorii i dat wpisania.
  - Obliczanie średniej ważonej oraz symulacja ocen przewidywanych.

## [2.0.0] - 2026-10-13 (40)

- **Duże wydanie 2.0:**
  - Całkowicie nowy interfejs w Jetpack Compose i Material 3.
  - Nowa architektura z obsługą bazy Room i szyfrowaniem haseł.
