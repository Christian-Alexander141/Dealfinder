# Dealfinder

Dealfinder ist eine Android-App zum Finden, Vergleichen und Buchen lokaler Dienstleister mit verifizierten Bewertungen und aktiven Sonderangeboten.

## Funktionen

- **Suche mit Filtern** – Volltextsuche (Name/Beschreibung), Standort-Filter, Kategorie-Chips, Mindestbewertung (nur verifizierte Bewertungen), Angebotsfilter und Sortierung; debounce-basierte Live-Suche
- **Buchungs-Flow** – Service → Datum (14-Tage-Auswahl) → Zeitfenster (dauerabhängig generiert) → Bestätigung mit Personenanzahl und Notiz; Duplikat- und Validierungsprüfung; Storno nur für zukünftige Termine
- **Angebote & Vormerkungen** – aktive Gutscheine mit Ablaufdatum, vormerken und unter „Meine Angebote" verwalten
- **Favoriten** – favorisieren mit Undo-Feedback, nutzerspezifisch gespeichert
- **Onboarding & Registrierung** – Welcome-Screen, Nutzerart (Privat/Unternehmen), lokale Demo-Registrierung ohne Passwort, Session persistiert über DataStore
- **Profil & Einstellungen** – Kennzahlen-Badges, Demo-Daten zurücksetzen, Standort (optional, nur auf Nutzerwunsch)
- **Dark Mode & Dynamic Color** – Material-3-Theming, auf Android 12+ geräteadaptiv

## Architektur

MVVM mit reaktiver Datenhaltung, ohne externe DI-Bibliothek:

```
ui/screens + ui/components   Jetpack Compose (Material 3), Screens mit sealed UiStates
viewmodel/                   ViewModels: StateFlow für UI-Zustand,
                             Channel/SharedFlow für One-Shot-Events
data/repository(+impl)       Repository-Interfaces mit Room-Implementierungen
data/dao + data/models       Room-Datenbank (Version 3), DAOs, JOIN-Queries
data/search                  Reine, testbare Such-/Filterlogik
di/AppModule                 Manueller Dependency-Container (Singletons)
navigation                   Navigation Compose, Bottom Navigation über Hierarchy-Matching
util                         BookingTimeSlots, GeoDistance, LocationHelper, AppPreferences
```

## Tech-Stack

| Bereich | Technologie |
|---|---|
| UI | Jetpack Compose, Material 3, Coil |
| Sprache | Kotlin, Coroutines/Flow |
| Persistenz | Room (SQLite), DataStore Preferences |
| Navigation | Navigation Compose |
| Standort | Google Play Services Location (FusedLocationProvider) |
| SDK | minSdk 24, targetSdk/compileSdk 37, Java 11 + Core Library Desugaring |
| Tests | JUnit4, Robolectric, Coroutines Test |

## Build & Test

```bash
./gradlew :app:assembleDebug        # Debug-Build
./gradlew :app:testDebugUnitTest    # Unit-Tests (Robolectric)
```

Das Projekt wird in Android Studio geöffnet. API-Schlüssel sind nicht erforderlich.

## Hinweise

- Die App läuft mit lokal generierten Demodaten (`DemoDataInitializer`); der Reset erfolgt über Profil → Demo-Daten zurücksetzen.
- Bei Datenbankschema-Änderungen greift aktuell `fallbackToDestructiveMigration` – bestehende lokale Daten werden beim Versionswechsel durch frische Demodaten ersetzt.
- Der Standort wird ausschließlich nach expliziter Nutzerberechtigung abgefragt (kein Hintergrundtracking).
