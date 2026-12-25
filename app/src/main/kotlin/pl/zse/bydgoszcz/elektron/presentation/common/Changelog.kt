package pl.zse.bydgoszcz.elektron.presentation.common

object Changelog {

    data class Entry(val versionCode: Int, val versionName: String, val items: List<String>)

    val entries: List<Entry> = listOf(
        Entry(67, "2.4.1", listOf(
            "Frekwencja podaje dokładną liczbę godzin do odrobienia. Przy częściowym pobraniu pozostałe przedmioty nie znikają.",
            "Symulowane oceny należą do wybranego semestru. Oceny procentowe z powiadomień eduVULCAN zapisują się poprawnie.",
            "Kalendarz iCal pomija odwołane wydarzenia i dobrze rozpoznaje kartkówki, sprawdziany oraz przeniesione terminy.",
            "Poprawiliśmy dyżury w weekend, godziny własnych aktywności i powiadomienia o starych ogłoszeniach."
        )),
        Entry(66, "2.4.0", listOf(
            "W planie tygodnia dotknij daty, aby zobaczyć lekcje. Odwołane zajęcia nie wydłużają dnia w podsumowaniu.",
            "W Dzienniku sprawdzisz oceny semestralne i roczne oraz ich średnie. Poprawiliśmy też import ocen z eduVULCAN.",
            "Nazwę i kolor przedmiotu zmienisz w szczegółach lekcji lub ustawieniach.",
            "Odświeżyliśmy motyw grafitowy, widżety i menu Więcej. Na szerokich ekranach nawigację znajdziesz z boku."
        )),
        Entry(59, "2.2.6", listOf(
            "Widżet Plan dnia: kolejne lekcje tego samego przedmiotu łączą się w jeden blok z numerami (np. 2.3) i godzinami, a zwolnienia do domu w jeden cienki pasek z numerami (np. 6.7.8) i godziną końca lekcji",
            "Niezawodna sesja eduVULCAN: nowa wartość ciasteczka z serwera zawsze wygrywa ze starą kopią, wylogowanie usuwa ciasteczko niezależnie od ścieżki, a równoległe synchronizacje nie unieważniają się nawzajem",
            "Brak utraty sprawdzianów przy pustej lub uszkodzonej odpowiedzi serwera; HTTP 403 nie kieruje już do ponownego logowania, a brakujące pola ocen nie pokazują „null”",
            "Delikatne odstępy między zapytaniami do eduVULCAN, aby ograniczyć ryzyko blokady HTTP 429"
        )),
        Entry(58, "2.2.5", listOf(
            "Widżet Plan dnia: kolejne lekcje tego samego przedmiotu łączą się w jeden większy blok z numerami po kropce (np. 2.3) i godzinami wszystkich lekcji",
            "Uczniowie zwolnieni do domu trafiają do jednego cienkiego paska z numerami lekcji (np. 6.7.8) oraz godziną zakończenia ostatniej lekcji tego dnia",
            "Ustawienia → Widżety: przełącznik „Łącz lekcje pod rząd” z podglądem na żywo; stabilniejsze podtrzymywanie sesji eduVULCAN i czytelniejsze komunikaty przy chwilowych błędach sieci"
        )),
        Entry(57, "2.2.4", listOf(
            "Customizacja kolorystyczna aplikacji: wybór gotowej palety (Swiss domyślny, niebieski, fioletowy, różowy, czerwony, zielony), próbnik własnego koloru HSL oraz Kolory z tapety (Material You na Androidzie 12+)",
            "Customizacja kolorystyczna widżetów z podglądem na żywo: osobny wybór motywu (Jak w aplikacji / Auto / Jasny / Ciemny), niezależnego akcentu lub kolorów z tapety, barwionego tła oraz poprawiony kontrast paska postępu i wyróżnionej lekcji",
            "Stabilniejsze i oszczędniejsze połączenia z eduVULCAN: ograniczenie synchronizacji w tle do rozsądnych interwałów (60 min w dzień, 2,5 h w nocy), cache /api/Context (1 zapytanie zamiast 3 na sync), obsługa limitów HTTP 429 z Retry-After oraz lepsze wykrywanie wygasłej sesji i częściowych błędów"
        )),
        Entry(56, "2.2.3", listOf(
            "Motyw Swiss Signal objął całą aplikację: Material, dialogi i przyciski korzystają z monochromatycznej palety z koralowym sygnałem zamiast koloru akcentu",
            "Widżety na ekranie głównym: białe/czarne cyfry i lekcje, biała pigułka bieżącej lekcji, koral wyłącznie dla zastępstw — zgodnie z aplikacją",
            "Ustawienia: usunięty wybór akcentu i kolory z tapety (nieaktywne po zmianie motywu), karta klasy i wiersze na tokenach Swiss",
            "Spójne kolory podglądów widżetów i tła okna w motywie jasnym"
        )),
        Entry(55, "2.2.2", listOf(
            "Trwała sesja eduVULCAN: izolacja ciasteczek per host/ścieżka (eduvulcan.pl SSO vs uczen.eduvulcan.pl), priorytet świeżych tokenów z DataStore nad starym CookieManagerem oraz zapis rotacji nawet przy błędach częściowych",
            "Dwuetapowe ciche odnawianie sesji: szybki powrót przez SSO w OkHttp i nocne podtrzymywanie aktywności (/api/Context), a dopiero w razie potrzeby dyskretne przejęcie przez WebView SSO",
            "Ochrona zaszyfrowanych danych w Keystore: bezpieczna pamięć awaryjna i brak usuwania zapisanego loginu przy przejściowym błędzie deszyfrowania OEM",
            "Bezpieczna obsługa weryfikacji w oknie logowania: po wykryciu weryfikacji lub komunikatu błędu na eduvulcan.pl aplikacja od razu pokazuje widoczny podgląd zamiast przerywać logowanie"
        )),
        Entry(54, "2.2.1", listOf(
            "Nowa typografia: Inter w całym interfejsie oraz IBM Plex Mono dla godzin, numerów lekcji i dat — czytelne polskie znaki i stała szerokość cyfr",
            "Nagłówek planu tygodnia: miesiące i numery dni w lekkim, spójnym kroju zamiast ciężkiego monospace",
            "Sprawdziany i kartkówki: dotknięcie karty otwiera szczegóły — rodzaj, data, godzina, sala, opis, licznik dni i skrót „Pokaż w planie dnia”",
            "Ustawienia w systemie Swiss Signal: nagłówki kategorii, separatory, wiersze akcji i przełączniki w tokenach OLED zamiast domyślnych kolorów Material"
        )),
        Entry(53, "2.2.0", listOf(
            "Nowy system wizualny Swiss Signal OLED v2: czysta czerń OLED (#000000), tryb Grafit (#0B0B0D) oraz koralowy akcent sygnałowy (#FF4D2E)",
            "Nawigacja Split Floating Dock (3+1): pływająca kapsuła Start | Plan | Dziennik + niezależny przycisk Menu z kropką powiadomień",
            "Bento Command Sheet: wysuwane centrum poleceń z siatką szybkiego przełączania klasy, kafelkami modułów, dzwonkami, dyżurnym, odliczaniem i przełącznikiem Czysty OLED / Grafit",
            "Przebudowany Start (Bento Dashboard): odwrócona biała karta Hero z postępem lekcji oraz siatka Bento 2×2 (średnia ocen, frekwencja z zapasem godzin, dyżurny, odliczanie)",
            "Plan lekcji jako pionowa oś czasu (Timeline OLED) z wyróżnieniem trwającej lekcji, przygaszeniem minionych oraz wyraźnymi oznaczeniami zastępstw i lekcji odwołanych",
            "Zunifikowany ekran Dziennik (Oceny · Frekwencja · Sprawdziany · Wiadomości) z obsługą symulacji ocen/frekwencji i wagi ocen na kafelkach"
        )),
        Entry(48, "2.1.1", listOf(
            "Konfigurowalny próg docelowy w Strażniku Frekwencji: wybór własnego celu obecności (50% – 95%, domyślnie bezpieczne 75%)",
            "Precyzyjny bilans godzin: wskaźnik bezpiecznego zapasu do opuszczenia lub godzin do odrobienia wprost przy każdym przedmiocie",
            "Podwójny próg bezpieczeństwa: równoległa ochrona przed progiem 50% (nieklasyfikowanie) oraz Twoim celem bezpiecznym",
            "Karta Strażnika na pulpicie: natychmiastowy podgląd bilansu godzin i zapasu do celu bez wchodzenia w szczegóły",
            "Czytelna obsługa wygasłej sesji eduVULCAN: dedykowany baner informacyjny o konieczności ponownego zalogowania"
        )),
        Entry(47, "2.1.0", listOf(
            "Symulator Ocen „Co jeśli”: natychmiastowa symulacja przewidywanych ocen i ich wpływu na średnią ważoną przedmiotu oraz średnią ogólną",
            "Strażnik Frekwencji: naprawione pobieranie wszystkich przedmiotów z eduVULCAN oraz kalkulator bezpiecznego progu z precyzyjnym limitem opuszczeń i godzinami do odrobienia",
            "Usprawniony interfejs symulatora frekwencji: pełne poziome przewijanie kafelków opuszczeń bez ucinania chipów (+8 h)",
            "Powiadomienia Smart Diff: powiadomienia o nowo wpisanych ocenach cząstkowych w tle przez WorkManager",
            "Stabilność sesji eduVULCAN: odporność na błędy OEM Keystore AES-GCM (brak wylogowywania po aktualizacji)",
            "Bezpieczeństwo WebView i czyszczenie pamięci: obsługa domen BCU, atomowe wylogowanie i deduplikacja workerów FCM"
        )),
        Entry(46, "2.0.9", listOf(
            "Pakiet poprawek audytu technicznego DeepSeek (stoper na lockscreen/AOD w Android 12-15, harmonogram alarmów)",
            "Ciągłe powiadomienie „Kiedy dzwonek?”: licznik na żywo na ekranie blokady i AOD, sala, lekcja i postęp bez zużycia baterii",
            "Dyżurny klasowy: informacje o dyżurze i obowiązkach, numer w dzienniku oraz plakietka w powiadomieniu",
            "Poprawiona karta ocen na stronie głównej: czytelna pozioma plakietka średniej bez ucinania tekstu",
            "Customizacja układu strony głównej: możliwość włączania/wyłączania i zmiany kolejności kart",
            "Przejrzyste Ustawienia podzielone na 4 główne kategorie z czytelnymi odznakami",
            "Automatyczny popup z informacją o nowej aktualizacji przy uruchomieniu aplikacji"
        )),
        Entry(45, "2.0.8", listOf(
            "Ciągłe powiadomienie „Kiedy dzwonek?”: licznik na żywo na ekranie blokady i AOD, sala, lekcja i postęp bez zużycia baterii",
            "Dyżurny klasowy: informacje o dyżurze i obowiązkach, numer w dzienniku oraz plakietka w powiadomieniu",
            "Poprawiona karta ocen na stronie głównej: czytelna pozioma plakietka średniej bez ucinania tekstu",
            "Customizacja układu strony głównej: możliwość włączania/wyłączania i zmiany kolejności kart",
            "Przejrzyste Ustawienia podzielone na 4 główne kategorie z czytelnymi odznakami",
            "Automatyczny popup z informacją o nowej aktualizacji przy uruchomieniu aplikacji"
        )),
        Entry(44, "2.0.7", listOf(
            "Pakiet poprawek bezpieczeństwa, szyfrowanie danych logowania Keystore i schemat Room v6"
        )),
        Entry(43, "2.0.6", listOf(
            "Odliczanie do wydarzeń (Wakacje, 100-dniówka, Egzaminy) z licznikiem dni szkolnych i Material 3 kalendarzem",
            "Auto DND: automatyczne wyciszanie na lekcjach i przywracanie profilu dźwięku na przerwach w tle",
            "Wbudowane pobieranie aktualizacji i instalator jednym kliknięciem bez wychodzenia do przeglądarki"
        )),
        Entry(38, "2.0.1", listOf(
            "Osobny identyfikator pakietu (pl.zse.bydgoszcz.elektron.vulcan) — instalacja obok oryginalnej aplikacji",
            "Zmiana nazwy aplikacji na Elektron-Vulcan oraz nowa ikona aplikacji i logo"
        )),
        Entry(37, "2.0.0", listOf(
            "Elektron-Vulcan: Obsługa technologii logowania do konta eduVULCAN, terminarz sprawdzianów i oceny",
            "Strażnik Frekwencji: obliczanie procentu obecności, limitu opuszczeń przed 50% i symulator",
            "Dyżurny klasowy: karta dyżuru na pulpicie i automatyczna rotacja tygodniowa",
            "Własne plany i aktywności użytkownika w terminarzu i planie lekcji (Room v5)",
            "Sprawdziany i kartkówki widoczne w widżecie Plan dnia i Następna lekcja na pulpicie telefonu"
        )),
        Entry(36, "1.0.1-beta1", listOf(
            "Zmiana samych uwag w zastępstwie (np. „za ostatnią lekcję”) aktualizuje powiadomienie",
            "Wczytanie starszych ogłoszeń nie wywołuje już powiadomień o dawnych wpisach",
            "Odświeżenie planu na przyszłym tygodniu aktualizuje też bieżący tydzień, widżety i przypomnienia",
            "Spóźnione przypomnienie o lekcji nie znika po synchronizacji w tle",
            "Widżet Plan dnia: dotknij „za Tobą”, aby zobaczyć wcześniejsze lekcje",
            "Odjazdy: kolejne połączenia pojawiają się płynnie po „Pokaż więcej”",
            "Strona główna: przy zastępstwie najpierw informacja od szkoły (np. „Zajęcia w auli”), pod nią nauczyciel",
            "Plan tygodniowy pokazuje treść zastępstwa zamiast samej strzałki",
            "Powiadomienia o zastępstwach działają także, gdy części wpisów na stronie szkoły nie da się odczytać",
            "Widżety pomijają lekcje, z których klasa jest zwolniona",
            "Dwa zastępstwa tej samej lekcji nie zastępują się w powiadomieniach",
            "Strona główna i plan nie pokazują jako trwającej lekcji, z której klasa jest zwolniona",
            "Plan tygodniowy: z pustego tygodnia można przejść gestem, a w weekend „dziś” to nadchodzący tydzień",
            "Kanał aktualizacji Stabilne zawsze widzi najnowszą wersję stabilną"
        )),
        Entry(35, "1.0.0", listOf(
            "Pierwsza stabilna wersja eLektrona",
            "Zastępstwa za lekcje, na które nie chodzisz, nie trafiają na stronę główną ani do powiadomień",
            "Czytelniejsze powiadomienia o zastępstwach: dzień i lekcja w tytule, „Za: przedmiot · nauczyciel”",
            "Poprawione przez szkołę zastępstwo zastępuje poprzednie powiadomienie",
            "Widżety: Zastępstwa pokazują czas sprawdzenia, Plan dnia zaczyna od bieżącej lekcji, a przezroczyste dopasowują tekst do tapety",
            "Przedmiot przy zastępstwach w zakładce i na stronie głównej",
            "Nowy widok ogłoszeń: cała treść, a zdjęcia w tym miejscu, co w poście",
            "Uporządkowane Ustawienia i wybór kanału aktualizacji: stabilne albo beta",
            "Wybór ikony aplikacji i krótsze skróty po przytrzymaniu ikony, także do Odjazdów",
            "Szybsze Odjazdy: ostatni wynik od razu po uruchomieniu, pierwsze kursy przed sprawdzeniem wszystkich przystanków i mniej zapytań",
            "Mniejsze zużycie baterii: widżety i nocna synchronizacja rzadziej budzą telefon"
        )),
        Entry(34, "1.0.0-rc7", listOf(
            "Usprawnienia Odjazdów i wyboru przystanków",
            "Czytelniejsze godziny i wyniki połączeń",
            "Równy pasek nawigacji ze zmianą kolejności ikon",
            "Pewniejszy zapis notatek, grup i ulubionych",
            "Poprawki odświeżania danych, przypomnień i widżetów"
        )),
        Entry(33, "1.0.0-rc6", listOf(
            "Nowa funkcja Odjazdy ze szkoły, włączana w Ustawieniach po wyborze celu",
            "Wyszukiwanie przystanków i mapa OpenStreetMap bez GPS",
            "Linia, kierunek, godziny rozkładowe, przyjazd i czas dojścia pieszo",
            "Wybór preferowanego przystanku początkowego oraz zmiana celu w Odjazdach",
            "Połączenia bezpośrednie lub opcjonalnie z przesiadką",
            "Pięć ostatnich celów i przystanków początkowych; Pokaż więcej dla późniejszych odjazdów"
        )),
        Entry(
            versionCode = 25,
            versionName = "1.0.0-rc5.1",
            items = listOf(
                "Edytor notatek nie otwiera się ponownie podczas pisania i zapisywania",
                "Notatki w widżetach Następna lekcja, Plan dnia i Zastępstwa",
                "Długość podglądu zależy od miejsca i rozmiaru czcionki; pełna treść po dotknięciu lekcji",
                "Widżety odświeżają notatki po zapisaniu lub usunięciu",
                "Poprawne wykrywanie aktualizacji hotfix RC5.1"
            )
        ),
        Entry(
            versionCode = 24,
            versionName = "1.0.0-rc5",
            items = listOf(
                "Udostępnianie planu dnia i tygodnia z grupami i zastępstwami",
                "Notatki do przyszłych lekcji po przytrzymaniu; edycja, usuwanie i lista w Ustawieniach",
                "Przypomnienia o notatkach: wybrana godzina dzień wcześniej lub liczba minut przed lekcją",
                "Udostępnianie jednego zastępstwa po przytrzymaniu oraz wszystkich widocznych z paska",
                "Skróty ikony: Strona główna, Plan lekcji, Zastępstwa i Ogłoszenia",
                "Ulubione offline, liczba zakładek i usuwanie wszystkich z potwierdzeniem",
                "Ogłoszenia zachowują formatowanie bez nadmiernych odstępów",
                "Zwarty pasek planu, prostszy status przypomnień i poprawki dużej czcionki",
                "Poprawki przełączania list, przypomnień i zachowania danych przy synchronizacji"
            )
        ),
        Entry(
            versionCode = 23,
            versionName = "1.0.0-rc4",
            items = listOf(
                "Mniejsze zużycie transferu dzięki poprawionej pamięci podręcznej sieci",
                "Rzadsze pobieranie planu, listy klas i ogłoszeń w tle; zastępstwa nadal co 15 minut",
                "Przypomnienia uwzględniają zastępstwa otrzymane przez push",
                "Szybsze przerywanie pobierania przy zmianie klasy",
                "Mniej zapisów identycznych danych i odświeżeń widżetów",
                "Poprawki pamięci planu, dopasowania tekstu i zegarów niewidocznych zakładek",
                "Pewniejsze wykrywanie błędnych stron szkoły i pobieranie starszych ogłoszeń"
            )
        ),
        Entry(
            versionCode = 22,
            versionName = "1.0.0-rc3",
            items = listOf(
                "Dotknięcie zastępstwa (zakładka i widżet) otwiera szczegóły tej lekcji w planie",
                "Widżety Następna lekcja i Plan dnia też otwierają szczegóły lekcji",
                "Szczegóły lekcji otwierają się od razu w całości",
                "Widżet Zastępstwa pokazuje tyle zastępstw, ile się mieści, a resztę jako „+N więcej”",
                "Jedna wspólna synchronizacja: bez podwójnych pobrań i powiadomień",
                "Poprawki stabilności: nieczytelne godziny planu, kodowanie znaków, aktualizacja w aplikacji, widżety"
            )
        ),
        Entry(
            versionCode = 21,
            versionName = "1.0.0-rc2",
            items = listOf(
                "Zastępstwa dla grup: każda grupa widzi swoje zastępstwo (plan, widżety, przypomnienia)",
                "Nierozpoznany wpis na stronie zastępstw nie kasuje już poprawnych zastępstw z tego dnia",
                "Aktualizacja w aplikacji działa też na wolnym łączu",
                "Gdy strona szkoły nie działa, aplikacja to pokazuje zamiast udawać aktualne dane",
                "Przypomnienia i widżety odświeżają się po zmianie klasy i po ręcznym odświeżeniu",
                "Plan minionych tygodni nie jest nadpisywany bieżącym planem"
            )
        ),
        Entry(
            versionCode = 20,
            versionName = "1.0.0-rc1",
            items = listOf(
                "Nowy widok tygodnia: siatka z godzinami i pięcioma dniami, szczegóły lekcji po dotknięciu",
                "Raport błędu z logami: kopiowanie albo zgłoszenie na GitHubie",
                "Zgłaszanie uwag i problemów (Ustawienia → O aplikacji)",
                "Sprawdzanie aktualizacji w osobnej sekcji Ustawień",
                "Gdy nie uda się odświeżyć planu albo zastępstw, aplikacja to pokazuje",
                "Czas do końca lekcji i przerwy aktualny od razu po powrocie do aplikacji",
                "Poprawki stabilności i pobierania danych ze strony szkoły"
            )
        ),
        Entry(
            versionCode = 19,
            versionName = "0.6.6-beta",
            items = listOf(
                "Dzisiejsze zastępstwa zostają w planie, gdy szkoła opublikuje już zastępstwa na jutro",
                "Odwołanie wszystkich zastępstw danego dnia jest od razu widoczne",
                "Nowy plan lekcji ogłoszony z wyprzedzeniem obowiązuje dopiero od swojej daty",
                "Gdy strona szkoły nie odpowiada, aplikacja to pokazuje, zamiast udawać aktualne dane",
                "Zrozumiałe komunikaty błędów zamiast technicznych",
                "Przypomnienia o lekcjach od razu po aktualizacji aplikacji i restarcie telefonu",
                "Kolory akcentu dostępne także przy kolorach z tapety - wybór koloru je wyłącza",
                "Widżet Plan dnia: ile zostało do końca trwającej lekcji"
            )
        ),
        Entry(
            versionCode = 18,
            versionName = "0.6.5-beta",
            items = listOf(
                "Trwająca lekcja: ile zostało do końca - w planie (z paskiem), na stronie głównej i w widżetach",
                "Czas do lekcji (plan, strona główna, widżety) tylko w przerwie albo 30 min przed lekcją - nie w trakcie lekcji ani w okienku",
                "Zastępstwo znika z zakładki i strony głównej po swojej lekcji, w planie zostaje",
                "Zastępstwa innych grup do podejrzenia w zakładce Zastępstwa",
                "Bez powiadomień o zastępstwach, które już minęły; czytelniejsze powiadomienia z Twoimi nazwami przedmiotów",
                "Grupy WF nazwane Grupa 1 i Grupa 2 zamiast j1 i j2"
            )
        ),
        Entry(
            versionCode = 17,
            versionName = "0.6.4-beta",
            items = listOf(
                "WAŻNE: zastępstwa odczytywane w całości - część zastępstw i powiadomień mogła dotąd nie docierać"
            )
        ),
        Entry(
            versionCode = 16,
            versionName = "0.6.3-beta",
            items = listOf(
                "Płynniejsze przełączanie zakładek - bez migania innej zawartości przed właściwą",
                "Plan otwiera się od razu na właściwym dniu, bez przeskoku",
                "Kółka ładowania tylko przy dłuższym wczytywaniu"
            )
        ),
        Entry(
            versionCode = 15,
            versionName = "0.6.2-beta",
            items = listOf(
                "Plan: brakujące lekcje wpisane na stronie szkoły tekstem (np. zajęcia wojskowe w klasach F, zajęcia 5B i 5D)",
                "Zajęcia łączone pokazują, z którą klasą są (np. łączona z 1A)",
                "Poprawiona nazwa zajęć bez przypisanej sali (zaj.woj. zamiast zaj.woj.@)"
            )
        ),
        Entry(
            versionCode = 14,
            versionName = "0.6.1-beta",
            items = listOf(
                "Grupy WF: wybór grupy w klasach z podziałem na WF (np. zajęcia łączone z inną klasą)",
                "Aktualizacje pobierane i instalowane w aplikacji, z paskiem postępu i sprawdzeniem pliku",
                "Wybór grup w Ustawieniach można anulować - zmiany zapisują się dopiero po Zapisz",
                "Przezroczystość widżetów ustawiana suwakiem, od 0 do 100%",
                "Strona główna: dotknij najbliższej lekcji lub zastępstwa, aby przejść do planu lub zastępstw",
                "Poprawki stabilności"
            )
        ),
        Entry(
            versionCode = 13,
            versionName = "0.6.0-beta",
            items = listOf(
                "Przypomnienia przed lekcją - przed pierwszą albo każdą lekcją, 5-30 minut wcześniej",
                "Własne nazwy i kolory przedmiotów - w planie, na stronie głównej i w widżetach",
                "Kolor akcentu aplikacji i widżetów: pięć palet albo własny kolor",
                "Ciche godziny: powiadomienia bez dźwięku, np. w nocy",
                "Wybór ekranu startowego, zapamiętany widok dnia lub tygodnia",
                "Widżety: przezroczystość tła, nauczyciel i sala do wyboru",
                "Plan po lekcjach od razu pokazuje następny dzień, a zwolnienia z lekcji nie liczą się jako lekcje",
                "Przewijanie lekcji nie przełącza już przypadkiem dnia",
                "Raporty awarii i przycisk Zgłoś problem w Ustawieniach",
                "Czytelniejszy jasny motyw, uporządkowane Ustawienia i wiele poprawek"
            )
        ),
        Entry(
            versionCode = 12,
            versionName = "0.5.0-alpha",
            items = listOf(
                "Przesuń palcem w lewo lub prawo, aby przejść do innej sekcji",
                "Plan: przesuń w górę - następny dzień, w dół - poprzedni; po lekcjach od razu następny dzień",
                "Grupy: szybki wybór dla całego podziału, np. 1/2 dla wszystkich przedmiotów",
                "Strona główna (dawniej Start): pasek postępu lekcji i przerwy, informacja o nowej wersji",
                "Widżety: nowy widżet Zastępstwa, przerwy, kolory motywu i tapety, dotknięcie lekcji otwiera aplikację",
                "Kafelek w szybkich ustawieniach; w godzinach lekcji aplikacja otwiera się na planie",
                "Ogłoszenia: wyszukiwanie i starsze wpisy z archiwum strony szkoły",
                "Zastępstwa: na pierwszym planie nauczyciel zastępujący, uwagi widoczne w planie i widżetach",
                "Ustawienia: kolory z tapety i Wyczyść dane podręczne",
                "Wersja bez usług Google (dla F-Droid), płynniejsze działanie i poprawki"
            )
        ),
        Entry(
            versionCode = 11,
            versionName = "0.4.0-alpha",
            items = listOf(
                "Widzety: Nastepna lekcja i Plan dnia (odswiezane z dzwonkiem)",
                "Plan lekcji: przesun palcem w lewo lub prawo, aby zmienic dzien lub tydzien",
                "Aktualizacje nie kasuja juz lokalnych danych aplikacji",
                "Przygotowanie do wydania podpisanej wersji"
            )
        ),
        Entry(
            versionCode = 10,
            versionName = "0.3.1-alpha",
            items = listOf(
                "Nowe logo z litera e",
                "Lista klas w Ustawieniach przewija sie niezaleznie od reszty ekranu",
                "Usunieto oznaczanie ogloszen jako przeczytane",
                "Naprawiono wieczne ladowanie po zmianie klasy",
                "Naprawiono wiszace Synchronizacja po przerwanym syncu",
                "Mniej zapisow do bazy przy powiadomieniach"
            )
        ),
        Entry(
            versionCode = 9,
            versionName = "0.3.0-alpha",
            items = listOf(
                "Grupy zajeciowe: wybierz swoje grupy, a plan i Start pokaza tylko Twoje lekcje",
                "Religia i podobne zajecia: przelacznik pokazuj / ukryj",
                "Zastepstwa dla innej grupy nie sa juz pokazywane ani zglaszane w powiadomieniach",
                "Grupy mozna zmienic w dowolnej chwili w Ustawieniach",
                "Usunieto panel dewelopera"
            )
        ),
        Entry(
            versionCode = 8,
            versionName = "0.2.1-alpha",
            items = listOf(
                "Nowe logo aplikacji",
                "Odswiezony wyglad: duze tytuly, nowe karty, plynniejsze przejscia",
                "Kolory aplikacji zgodne z logo, w trybie jasnym i ciemnym",
                "Ustawienia w formie grupowanej listy",
                "Obrazki ogloszen na cala szerokosc karty",
                "Poprawiony link do repozytorium w O aplikacji",
                "Usunieto zakladke powiadomien i licznik na Ogloszeniach"
            )
        ),
        Entry(
            versionCode = 7,
            versionName = "0.2.0-alpha",
            items = listOf(
                "Historia powiadomien dostepna z Start (dzwonek z licznikiem nieprzeczytanych)",
                "Licznik nieprzeczytanych ogloszen na dolnym pasku",
                "Pociagnij w dol, aby odswiezyc - takze w Ogloszeniach",
                "Trwa teraz i Za X min aktualizuja sie na biezaco przy otwartym ekranie",
                "Klikniecie powiadomienia nie doklada juz kolejnych kopii ekranu",
                "Nowa ikona powiadomien na pasku stanu",
                "Mniejszy transfer danych dzieki cache HTTP (bez utraty swiezosci)",
                "Drobne poprawki stabilnosci"
            )
        ),
        Entry(
            versionCode = 6,
            versionName = "0.1.3-alpha",
            items = listOf(
                "Pociagnij w dol, aby odswiezyc - teraz tez w Planie lekcji i Zastepstwach",
                "Nowe zastepstwa od razu pojawiaja sie na planie i w Nastepnej lekcji",
                "Naprawiono powtarzajace sie powiadomienia o tych samych ogloszeniach",
                "Plan: dzien bez lekcji pokazuje Brak lekcji zamiast wiecznego ladowania",
                "Usunieto baner o odswiezaniu na Start"
            )
        ),
        Entry(
            versionCode = 5,
            versionName = "0.1.2-alpha",
            items = listOf(
                "Naprawiono brak najblizszej lekcji na Start w weekend i po ostatniej lekcji w piatek",
                "Naprawiono wieczne Ladowanie na Start, gdy pierwszy sync sie nie udal",
                "Lista klas w Ustawieniach jest przewijana i pokazuje od razu Twoja klase",
                "Ponowne wybranie tej samej klasy nie odswieza juz wszystkiego od nowa",
                "Mniej zapytan do serwera szkoly przy przegladaniu planu"
            )
        ),
        Entry(
            versionCode = 4,
            versionName = "0.1.1-alpha",
            items = listOf(
                "Naprawiono zastepstwa wszystkich klas pokazywane na Start tuz po wyborze klasy",
                "Naprawiono brak najblizszej lekcji na Start podczas pierwszego syncu",
                "Powiadomienia push przez FCM (wymaga wlasnej konfiguracji Firebase)",
                "Optymalizacja: mniej danych pobieranych z bazy przy kazdej zmianie planu"
            )
        ),
        Entry(
            versionCode = 3,
            versionName = "0.1.0-alpha",
            items = listOf(
                "Wersja Alpha — pierwsza po pełnym audycie kodu",
                "Naprawiono resetowanie 'przeczytane' na ogloszeniach po kazdym syncu",
                "Naprawiono powiadomienie o ogloszeniu prowadzace donikad",
                "Naprawiono nakladanie zastepstwa na zly dzien w widoku tygodnia",
                "Naprawiono dialog Co nowego, ktory nigdy sie nie pokazywal",
                "Zastepstwa usuniete na stronie szkoly znikaja teraz z apki",
                "Poprawiono wyscig przy rownoleglej synchronizacji (Setup/Ustawienia/Start)",
                "Drobne poprawki stabilnosci i higieny kodu"
            )
        ),
        Entry(
            versionCode = 2,
            versionName = "0.2.0",
            items = listOf(
                "Zmiana nazwy aplikacji na eLektron",
                "Naprawiono ladowanie planu i zastepstw po pierwszym uruchomieniu",
                "Zastepstwa pokazuja tylko Twoja klase, bez przeszlych",
                "Plan lekcji: przycisk Dzien/Tydzien, badge Za X min przed lekcja",
                "Pull-to-refresh w Start",
                "Powiadomienia grupowe w systemie",
                "Panel dewelopera tylko w wersji debug",
                "Drobne poprawki stabilnosci"
            )
        ),
        Entry(
            versionCode = 1,
            versionName = "0.1.0",
            items = listOf("Pierwsza wersja - plan lekcji, zastepstwa, ogloszenia")
        )
    )

    fun forVersion(code: Int): Entry? = entries.firstOrNull { it.versionCode == code }
    fun newerThan(sinceCode: Int): List<Entry> =
        entries.filter { it.versionCode > sinceCode }.sortedByDescending { it.versionCode }
}
