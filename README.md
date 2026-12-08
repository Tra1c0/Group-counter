# GroupCounter

GroupCounter ist eine Android-App, die das Zählen in Gruppen leichter macht. Sie analysiert einen Song offline auf dem Telefon, findet die Anschläge der Rhythmusgitarre und zeigt die Gruppenfolge, z. B. `3 + 3 + 2`, dazu den gerade gehörten Anschlag. Mit Loop, langsamer Wiedergabe und Korrekturen.

Status: vertikaler Prototyp. Gemessen auf den 13 Prüfriffs des Research-Kits; auf dem Telefon noch nicht verifiziert. Siehe [docs/MESSUNG.md](docs/MESSUNG.md) und [docs/GERAETETEST.md](docs/GERAETETEST.md).

## Ablauf in der App

1. **Datei öffnen**: Systemauswahl, MP3/M4A/FLAC/OGG/WAV bis 15 min. Die Analyse läuft auf dem Gerät; Audio verlässt es nicht.
2. **Abspielen**: Die Zählanzeige folgt dem Spielkopf. Die Zeitleiste zeigt Anschläge (Akzente höher und orange), Gruppen mit Zahl, Musteranfänge (weiße Linie) und offene Stellen.
3. **Loopen**: „Loop Gruppe“, „Loop Muster“ oder A/B von Hand. Tempo 1,0× / 0,75× / 0,5× bei gleicher Tonhöhe.
4. **Korrigieren**: Anschlag in der Zeitleiste antippen, dann „Grenze an/aus“, „Teilen“, „Verbinden“ oder „Muster drehen“. „Einheit“ wechselt zwischen Anschlägen und Rasterschritten. Korrekturen werden pro Datei (SHA-256) mit Zeitbasis und Analyseversion gespeichert.
5. **Export** (Menü ⋮): Vorhersage im Kit-Format oder einen Abschnitt als Referenz (Schema v1).

Anzeigezustände: „Muster bestätigt“, „Gruppe offen“ (abgeschnitten, abweichend oder Ende unsicher), „Gruppierung offen“ (keine Akzente oder Pausen: die App rät nicht), „Kein Riff an dieser Stelle“, „Transportfehler“.

## Aufbau

| Pfad | Inhalt |
|---|---|
| `core/` | Analyse in reinem Kotlin/JVM: Anschlagserkennung, Klassifikator, Gruppierung, Zyklus, Zählanzeige, Export, CLI |
| `app/` | Android-App ohne AndroidX: Decoder, AudioTrack-Player, Zeitleiste, Korrekturen, Update-Prüfung |
| `tools/messlauf.py` | Messlauf auf dem Research-Kit mit dem Kit-eigenen `auswerten.py` |
| `docs/` | Machbarkeit, Messung, Count-Map, Gerätetest |

## Bauen und messen

Voraussetzungen: JDK 17+ (getestet mit 21), Android SDK Platform 36, Python 3.9+, ffmpeg.

```sh
./gradlew :core:test              # Kern-Tests
python3 tools/messlauf.py         # Messlauf -> build/messlauf/ergebnis.md
./gradlew :app:assembleDebug      # Debug-APK -> app/build/outputs/apk/debug/
```

## Release und Updates

Ein Tag `v*` (z. B. `v0.1.0`) startet `.github/workflows/release.yml`. Der Workflow baut eine signierte APK und hängt sie an ein GitHub-Release. Die App prüft beim Start höchstens einmal pro Tag `releases/latest` dieses Repositorys. Über das Menü lässt sich die Prüfung auch von Hand starten. Android installiert ein Update nur, wenn es mit demselben Schlüssel signiert ist.

Benötigte Repository-Secrets (Settings → Secrets and variables → Actions):

| Secret | Inhalt |
|---|---|
| `GC_KEYSTORE_BASE64` | Release-Keystore (PKCS12) als Base64 |
| `GC_KEYSTORE_PASSWORD` | Keystore-Passwort |
| `GC_KEY_ALIAS` | `groupcounter` |
| `GC_KEY_PASSWORD` | Schlüssel-Passwort (bei PKCS12 gleich dem Keystore-Passwort) |

Der Keystore liegt nie im Repository (`.gitignore` schließt `*.jks` aus). Bewahre Keystore und Passwort sicher auf. Ohne sie lassen sich keine Updates mehr signieren, die sich über die installierte App legen.

## Grenzen

- Offline-Analyse, nicht kausal. Kein Live- oder Spotify-Modus (siehe [docs/MACHBARKEIT.md](docs/MACHBARKEIT.md)).
- Getestet nur auf synthetischen Prüfriffs, DI-Noten und einer Drum-Spur. Volle Mixe sind ungemessen.
- Gleichförmige Chugs ohne Akzent und ohne Pause bleiben „Gruppierung offen“, bis du eine Grenze setzt.
