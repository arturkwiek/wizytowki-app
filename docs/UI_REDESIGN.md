# Nowy wygląd i ikona (zaakceptowane 2026-11-28)

Projekt: https://claude.ai/artifact/DDs5rPTb7siqFk3Z3beLh3
(ikona: wariant A „Skaner”; ekrany: Ekran główny, Kontakty i firmy, Podgląd skanu).
Zmiana dotyczy wyglądu. Logika, baza i przepływy zostają bez zmian.

## 1. Kolory (stałe, bez kolorów dynamicznych)

`WizytowkiAppTheme`: `dynamicColor = false` (aplikacja ma wyglądać tak samo na każdym telefonie).
Ciemny motyw (główny):

| Rola M3 | Kolor |
|---|---|
| background / surface | #0E121B |
| surfaceContainer (karty, pola) | #161B27 |
| surfaceContainerHigh (kafle, wyszukiwarka) | #1A2030 |
| bottom bar | #121722, górna linia #232A3A |
| outlineVariant / separatory | #232A3A |
| onSurface | #E6E9F2 |
| onSurfaceVariant | #A9B0C2 (podpisy), #8A92A6 (daty, wersja) |
| primary | #2F5BEA, onPrimary #FFFFFF |
| primary jasny (linki, ikony, nagłówki sekcji) | #AFC6FF / #8FA9F5 |
| ostrzeżenie (pole do sprawdzenia, wpis bez nazwiska) | tło #2E2412 / #3A2E14, obrys i tekst #F6C86A, tekst #FBE3B0 |

Jasny motyw: te same odcienie primary (#2F5BEA) i ostrzeżenia, tła jasne (Material 3 z seed #2F5BEA).
Kolory awatarów z inicjałami (tło/tekst), dobierane stabilnie z hasha imienia+nazwiska:
#2B3A6B/#D9E2FF, #4A3A1F/#FBDFA6, #1F4A43/#B8EFE3, #46284A/#F3C8F0.

Kształty: karty i sekcje 20 dp, pola 14 dp, przyciski główne 18 dp, kafel „Skanuj” 28 dp, pigułka wyszukiwarki 28 dp.
Typografia: Roboto (systemowa). Tytuł ekranu 22–26 sp bold, nagłówek sekcji 13 sp bold, WERSALIKI, #8FA9F5.
Wszystkie elementy klikalne ≥ 48 dp.

## 2. Ekran główny

- Góra: mała ikona aplikacji (40 dp) + „Wizytówki” (26 sp bold), po prawej okrągły przycisk Ustawienia.
- Dwa kafle-liczniki obok siebie: „8 / osób w bazie”, „5 / firm w bazie” (poprawna odmiana liczebników PL i EN).
- Duży kafel primary „Skanuj wizytówkę” z białym kwadratem z ikoną skanera i podpisem „Przód, potem tył · około 30 sekund”.
- Dwa mniejsze kafle: „Kontakty i firmy”, „Dodaj ręcznie” (ikona + tekst), zamiast obrysowanych przycisków.
- „Ostatnio dodane” + link „Wszystkie”; lista w jednej karcie z separatorami: awatar z inicjałami, imię i nazwisko,
  jedna linia „stanowisko · firma” z wielokropkiem, data po prawej (dziś / wczoraj / 12 lis).
- Na dole drobno: „Wersja 0.1.0 · <commit>”.

## 3. Kontakty i firmy

- Górny pasek: Wstecz, tytuł, ikona Eksportuj (otwiera dotychczasowy eksport). Usunąć duże przyciski „Eksportuj kontakty” i „Wstecz” z dołu.
- Wyszukiwarka-pigułka (tło #1A2030), podpowiedź „Szukaj osoby, firmy, telefonu…”.
- Przełącznik Osoby · 8 / Firmy · 5 jako segmenty w pigułce (wybrany = primary).
- Jeśli są wpisy bez imienia i nazwiska: pasek ostrzeżenia „N wpis(y) bez nazwiska do uzupełnienia” + „Pokaż” (filtruje listę).
- Lista z nagłówkami liter (A, K, P…), wiersz: awatar 44 dp, imię i nazwisko, „stanowisko · firma”.
- Przycisk pływający „Skanuj” (extended FAB) w prawym dolnym rogu.
- Zakładka Firmy analogicznie, awatar z inicjałami firmy.

## 4. Podgląd skanu (Nowy kontakt)

- Górny pasek: X (anuluj), „Nowy kontakt”, plakietka wykrytych języków („PL + EN”).
- Miniatury przodu i tyłu obok siebie (dotknięcie = pełny ekran, jak teraz).
- Sekcja OSOBA: Imię i Nazwisko w jednym wierszu; Stanowisko z przełącznikiem PL · EN w samym polu
  (zamiast osobnych pól „Stanowisko · PL” i „Stanowisko · EN”); tak samo Dział i Adres.
- Sekcja FIRMA I KONTAKT: Firma, Telefon, E-mail, WWW…
- Pola wypełnione: tło #161B27, etykieta nad wartością. Pole o niskiej pewności: bursztynowe tło i obrys, etykieta „Sprawdź”.
- Stały dolny pasek: kwadratowy przycisk Dyktuj komentarz (mikrofon) + szeroki „Zapisz kontakt”
  (przy wizytówce firmy bez osoby: „Zapisz firmę”).

## 5. Ikona – wariant A „Skaner”

`res/values/colors.xml`: `ic_launcher_background` = `#2F5BEA`.

`res/drawable/ic_launcher_foreground.xml` (zawartość mieści się w bezpiecznej strefie 66 dp):

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <path android:strokeColor="#B9CCFF" android:strokeWidth="4" android:strokeLineCap="round"
        android:pathData="M24,36v-8a4,4 0,0 1,4 -4h8M72,24h8a4,4 0,0 1,4 4v8M84,72v8a4,4 0,0 1,-4 4h-8M36,84h-8a4,4 0,0 1,-4 -4v-8" />
    <path android:fillColor="#FFFFFF"
        android:pathData="M36,38h36a5,5 0,0 1,5 5v22a5,5 0,0 1,-5 5h-36a5,5 0,0 1,-5 -5v-22a5,5 0,0 1,5 -5z" />
    <path android:fillColor="#2F5BEA"
        android:pathData="M42,51m-5,0a5,5 0,1 1,10 0a5,5 0,1 1,-10 0" />
    <path android:fillColor="#2F5BEA"
        android:pathData="M52.75,47h15.5a1.75,1.75 0,0 1,0 3.5h-15.5a1.75,1.75 0,0 1,0 -3.5z" />
    <path android:fillColor="#8FA9F5"
        android:pathData="M52.5,54h10a1.5,1.5 0,0 1,0 3h-10a1.5,1.5 0,0 1,0 -3z" />
    <path android:fillColor="#C9D6FB"
        android:pathData="M38.5,62h30a1.5,1.5 0,0 1,0 3h-30a1.5,1.5 0,0 1,0 -3z" />
</vector>
```

`res/drawable/ic_launcher_monochrome.xml` (ikony motywowe Androida 13+, jeden kolor):

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <path android:strokeColor="#FFFFFFFF" android:strokeWidth="5" android:strokeLineCap="round"
        android:pathData="M28,40v-8a4,4 0,0 1,4 -4h8M68,28h8a4,4 0,0 1,4 4v8M80,68v8a4,4 0,0 1,-4 4h-8M40,80h-8a4,4 0,0 1,-4 -4v-8" />
    <path android:strokeColor="#FFFFFFFF" android:strokeWidth="5"
        android:pathData="M40,42h28a4,4 0,0 1,4 4v16a4,4 0,0 1,-4 4h-28a4,4 0,0 1,-4 -4v-16a4,4 0,0 1,4 -4z" />
</vector>
```

`mipmap-anydpi-v26/ic_launcher.xml`: `<monochrome android:drawable="@drawable/ic_launcher_monochrome" />`.
Ta sama ikona (40 dp) w nagłówku ekranu głównego.
