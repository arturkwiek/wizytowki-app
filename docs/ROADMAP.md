# Plan rozwoju

Pełna wersja z ryzykami: dokument „Plan rozwoju – aplikacja do wizytówek (Android)”. Bieżący etap: **1**.

## Etap 0. Fundamenty
- Projekt Android Studio: Kotlin, Jetpack Compose, minSdk 26
- Architektura MVVM, Hilt, Coroutines i Flow
- Baza Room z szyfrowaniem SQLCipher (tabele według modelu danych)
- Nawigacja między ekranami (zaślepki 9 ekranów)
- Motyw Material 3, tryb jasny i ciemny, teksty PL i EN
- Wrapper Gradle i działające CI
Kryterium: aplikacja uruchamia się, przechodzi między ekranami, baza tworzy się zaszyfrowana.

## Etap 1. Skanowanie
- Prototyp: ML Kit Document Scanner vs CameraX – decyzja w PR
- Przepływ: przód, potem tył albo „Pomiń – tył pusty”
- Wykrywanie krawędzi, kadrowanie, prostowanie
- Kontrola jakości i powtórzenie zdjęcia
- Zapis zdjęć w pamięci wewnętrznej, szkic przy przerwaniu
- Import z galerii
Kryterium: 10 różnych wizytówek bez błędów, przerwany skan da się wznowić.

## Etap 2. OCR i ekstrakcja
- Text Recognition v2 na obu stronach, offline
- Wykrywanie języka fragmentów
- Ekstrakcja encji: telefony, e-maile, WWW, adresy
- Reguły: NIP, kody pocztowe, +48, imię i nazwisko, stanowisko
- Scalanie danych z obu stron, wykrywanie konfliktów
- Pewność rozpoznania dla każdego pola
- Test dokładności na zestawie test-data (min. 30 wizytówek)
Kryterium: ≥ 90% pól poprawnie, analiza < 3 s.

## Etap 3. Weryfikacja i zapis
- Ekran podglądu z edycją pól i miniaturami
- Wyróżnienie pól o niskiej pewności
- Wersje PL i EN obok siebie lub przełącznik
- Komentarz tekstowy i dyktowany
- Data skanu, opcjonalnie lokalizacja i wydarzenie
- Zapis z komunikatem „Cofnij”
Kryterium: od zdjęcia do zapisu < 30 s.

## Etap 4. Baza kontaktów
- Powiązanie osoba–firma
- Duplikaty osób (e-mail, telefon, imię i nazwisko)
- Duplikaty firm (nazwa, domena, NIP)
- Ekran duplikatu: aktualizuj albo utwórz nowy
- Historia zatrudnienia i wszystkie wizytówki osoby
- Karta osoby i karta firmy z szybkimi akcjami
- Ręczne scalanie i rozdzielanie rekordów
Kryterium: wizytówka po zmianie pracy aktualizuje rekord z zachowaniem historii.

## Etap 4a. Wydarzenia (poza kolejnością, decyzja właściciela 2026-11-28)
Każdy punkt osobnym PR-em, kolejny po akceptacji właściciela. Tagi przeniesione do etapu 6 (decyzja właściciela 2026-11-29).
- Wydarzenie jako encja (nazwa, data od/do, miejsce), `eventId` w wizytówce; migracja bazy 2→3 zamienia teksty wydarzeń na wydarzenia (WF-36); `exportSchema = true` i testy migracji na zapisanych schematach
- Tryb „Jestem na wydarzeniu”: pasek na ekranie głównym, automatyczne przypisanie skanów, zmiana przypisania w podglądzie (WF-37)
- Zakładka „Wydarzenia” w „Kontakty i firmy”: lista z liczbą osób, ekran wydarzenia z eksportem tej grupy (WF-38)
Kryterium: skany z targów trafiają do jednego wydarzenia bez wpisywania nazwy, grupę da się wyeksportować; istniejące dane przechodzą migrację bez strat.

## Etap 5. Dopracowanie i wydanie 1.0
- Dostępność: TalkBack, duża czcionka, kontrast, obszary dotyku
- Obsługa jedną ręką, przegląd UX
- Uprawnienia z wyjaśnieniem celu
- RODO: usuwanie i eksport danych, polityka prywatności
- Kopia zapasowa: eksport i import pliku
- Testy na kilku telefonach
- Beta zamknięta w Google Play
- Karta w sklepie
- Test czasu OCR z rozgrzewką modeli przed pomiarem (#138)
- targetSdk 36
- Migracja schematu: firma w historii zatrudnienia opcjonalna (stanowisko bez pustej firmy), usunięcie starego pola tekstowego `event`
- Podpis wydania: klucz właściciela, ścieżka i hasła tylko w `~/.gradle/gradle.properties` (opis w SETUP.md), Play App Signing; AAB z minify
- Szyfrowana kopia zapasowa całej bazy ze zdjęciami, z przywracaniem: hasło (AES-256-GCM, klucz z PBKDF2), wersja formatu i schematu w nagłówku (migracja starszej kopii), automatyczna kopia obecnej bazy przed przywróceniem, weryfikacja hasła i integralności przed usunięciem czegokolwiek, ostrzeżenie, że zapomnianego hasła nie da się odzyskać; test na emulatorze: zapis → wyczyszczenie → przywrócenie → porównanie z oryginałem, ze zdjęciami
- Deklaracje „Bezpieczeństwo danych” w Google Play: diagnostyka ML Kit, dyktowanie, lokalizacja
- Pomiar dokładności OCR na 20 nowych kartach (#19) przed wydaniem
- Zamknięty test: min. 12 testerów przez 14 dni
- Test pełnego skanu w trybie samolotowym
Kryterium: 1.0 w Google Play bez krytycznych błędów.

## Etap 6 i dalej (po 1.0)
- Tagi na osobach z podpowiedziami i filtrem listy (WF-39, WF-40)
