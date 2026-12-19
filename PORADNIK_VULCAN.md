# 📖 Poradnik: Jak połączyć Elektron-Vulcan z kontem eduVULCAN

Ten poradnik wyjaśnia krok po kroku, jak połączyć konto **eduVULCAN** z aplikacją **Elektron-Vulcan**, aby automatycznie pobierać sprawdziany, prace klasowe, kartkówki, zadania domowe oraz oceny i frekwencję wprost do planu lekcji.

---

## 💡 Dlaczego logowanie do konta eduVULCAN?

Tradycyjne mobilne API VULCAN (oparte na kodach rejestracyjnych: Token, Symbol, PIN) w większości szkół przestało działać po przejściu na scentralizowany system **eduVULCAN**. 

**Elektron-Vulcan** łączy się bezpośrednio z kontem **eduVULCAN** (`eduvulcan.pl`). Po zalogowaniu może odświeżać dane w tle, również gdy telefon jest zablokowany.

---

## 🔒 Bezpieczeństwo i prywatność

* **Brak serwerów pośredniczących:** Logowanie odbywa się bezpośrednio na oficjalnych stronach eduVULCAN (`eduvulcan.pl`). Twoje dane logowania ani hasło nigdy nie trafiają do twórców aplikacji ani na zewnętrzne serwery.
* **Bezpieczny magazyn Androida:** Dane autoryzacyjne (ciasteczka sesyjne) są szyfrowane i zapisywane wyłącznie lokalnie w chronionym magazynie Twojego telefonu.
* **Pełna kontrola:** W każdej chwili możesz wylogować się i odłączyć konto w Ustawieniach, co natychmiast usuwa wszystkie zaimportowane dane.

---

## 🚀 Metoda 1: Bezpośrednie logowanie do eduVULCAN (Zalecane)

To najwygodniejszy i w pełni zautomatyzowany sposób:

1. Otwórz aplikację **Elektron-Vulcan** na telefonie.
2. Dotknij przycisku **Menu** w pływającym dolnym pasku i przejdź do **Ustawienia → 1. Twoja Klasa i Dziennik** (albo otwórz zakładkę **Dziennik** w dolnym pasku i dotknij **Połącz**).
3. W Ustawieniach znajdź sekcję **„Dziennik eduVULCAN (Oceny, Sprawdziany, Frekwencja)”**.
4. Kliknij **„Zaloguj się do eduVULCAN (Login i Hasło)”**.
5. W wyświetlonym oknie logowania:
   - Wpisz swój login (adres e-mail) oraz hasło do konta eduVULCAN.
   - Kliknij **„Zaloguj się”**.
6. Aplikacja automatycznie przeprowadzi autoryzację, wykryje Twój profil ucznia w szkole (np. *Jan Kowalski (ZSE)*) i pobierze aktualne dane.
7. Gotowe! Po zalogowaniu sprawdziany, kartkówki, prace domowe, oceny i frekwencja zostaną natychmiast zsynchronizowane.

---

## 📲 Metoda 2: Zaciąganie danych z aplikacji eduVULCAN na telefonie

Jeśli masz już na swoim telefonie zainstalowaną oficjalną aplikację mobilną eduVULCAN i jesteś w niej zalogowany, możesz skorzystać z wbudowanego mostka powiadomień:

1. W **Ustawieniach** aplikacji Elektron-Vulcan odszukaj sekcję **„Dziennik eduVULCAN”**.
2. Kliknij opcję **„Zaciągaj dane z aplikacji eduVULCAN na telefonie”**.
3. Przyznaj uprawnienie do odczytu powiadomień w ustawieniach systemu Android.
4. Gdy oficjalny dziennik eduVULCAN przyśle powiadomienie o nowym sprawdzianie, kartkówce lub zadaniu domowym, Elektron-Vulcan automatycznie przechwyci wpis i doda go do Twojego terminarza!

---

## 🗓️ Metoda 3: Alternatywny link kalendarza iCal (.ics)

Dla użytkowników korzystających z zewnętrznych kalendarzy:
1. W sekcji **Dziennik eduVULCAN** kliknij **„Alternatywny link kalendarza iCal”**.
2. Wklej publiczny lub prywatny link do kalendarza w formacie `.ics` (lub `webcal://`).

---

## 🎯 Gdzie zobaczysz swoje sprawdziany i oceny?

Po połączeniu dane pojawią się automatycznie w kluczowych miejscach aplikacji:

1. **Na kafelkach lekcji w planie zajęć:**
   - Obok nazwy przedmiotu pojawią się kolorowe etykiety: `📝 SPRAWDZIAN`, `📄 KARTKÓWKA`, `📌 ZADANIE`.
2. **W szczegółach lekcji:**
   - Po dotknięciu danej lekcji zobaczysz dokładny opis pracy klasowej, zakres materiału oraz nazwisko nauczyciela.
3. **Ekran główny (Dashboard):**
   - Karta *Nadchodzące sprawdziany* z odliczaniem dni do najbliższych testów.
4. **Widżety Glance na pulpicie:**
   - Widżety *Plan dnia* i *Następna lekcja* bezpośrednio pokazują oznaczenia sprawdzianów na ekranie głównym Twojego telefonu.
5. **Strażnik Frekwencji, Symulator Ocen i Bilans Godzin:**
   - Wirtualny symulator ocen („Co jeśli”) z natychmiastowym przeliczaniem średniej ważonej przedmiotu oraz średniej ogólnej.
   - Dokładny podgląd obecności z konfigurowalnym progiem docelowym (50% – 95%), wyliczeniem bezpiecznego zapasu godzin oraz godzin do odrobienia.

---

## ❓ Najczęściej zadawane pytania (FAQ)

### 1. Dlaczego nie ma już logowania Tokenem, Symbolem i PIN-em?
Wiele szkół po przejściu na eduVULCAN nie obsługuje już starszego sposobu rejestracji urządzenia. Elektron-Vulcan korzysta z logowania przez stronę eduVULCAN.

### 2. Czy moje hasło jest bezpieczne?
Elektron-Vulcan nie zapisuje hasła. Aplikacja odnawia połączenie za pomocą ciasteczek sesji. Jeśli portal wymaga ponownego logowania, wpisz dane na stronie eduVULCAN otwartej w aplikacji.

### 3. Co zrobić, gdy mam konto z kilkoma profilami lub rodzeństwem?
Elektron-Vulcan automatycznie wykrywa profile powiązane z Twoim kontem i pozwala wybrać właściwego ucznia lub zmienić profil w każdej chwili w Ustawieniach.

### 4. Jak odświeżyć dane?
Wystarczy pociągnąć ekran główny w dół (Pull-to-Refresh), dotknąć przycisku **Synchronizuj** w zakładce **Dziennik** albo wejść w **Menu → Ustawienia → Dziennik eduVULCAN** i kliknąć **„Synchronizuj oceny, sprawdziany i frekwencję”**.

### 5. Co zrobić, gdy po nocy brakuje nowych ocen?

Otwórz aplikację przy aktywnym połączeniu z internetem. Po dłuższej przerwie Elektron-Vulcan spróbuje pobrać zaległe dane. Możesz też wybrać **Dziennik → Synchronizuj**.

- Jeśli widzisz **Zaloguj ponownie**, otwórz tę opcję i wybierz ten sam profil ucznia. Zapisane dane pozostają dostępne. Opcja **Odłącz konto** usuwa zaimportowane dane.
- Jeśli widzisz tylko błąd synchronizacji, sprawdź internet i spróbuj ponownie później. Serwer może być chwilowo niedostępny.
- Jeśli problem powtarza się po zablokowaniu telefonu, sprawdź, czy Android zezwala aplikacji na pracę i transmisję danych w tle. Nazwy ustawień zależą od modelu telefonu.

Android może opóźniać zaplanowane sprawdzenia sesji, szczególnie w trybie oszczędzania baterii. Godzina ostatniego pobrania danych pozostaje bez zmian po samym sprawdzeniu sesji. O tym, jak długo logowanie pozostaje ważne, decyduje eduVULCAN.
