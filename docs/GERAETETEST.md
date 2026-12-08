# Gerätetest Xiaomi 15

Diese Punkte ließen sich im Build-Container nicht prüfen: kein Gerät, kein Emulator (kein KVM). Bitte auf dem Xiaomi 15 abhaken und Abweichungen notieren.

## Vorbereitung

1. APK installieren: aus dem GitHub-Release (`GroupCounter-<version>.apk`) oder aus dem CI-Artefakt `groupcounter-debug`.
2. Die 13 Prüfriffs aus `GroupCounter-Research-Kit.zip` (`data/pruefriffs/*.wav`) aufs Telefon kopieren, dazu 2–3 eigene Songs (MP3/FLAC/M4A, 3–6 min).
3. Notieren: HyperOS-Version, Android-Version, Ausgabeweg (Lautsprecher, Kabel-Kopfhörer, Bluetooth-Modell).

## Prüfpunkte

| # | Was | Erwartung | Ergebnis |
|---|---|---|---|
| 1 | Prüfriff 01 öffnen | Anzeige `3 + 3 + 2`, „Muster bestätigt“ | |
| 2 | Prüfriffs 02–12 öffnen | Folgen wie in `messlauf-ergebnis.md`, Modus `both+cycle`; 08 „Gruppierung offen“; 09 „Keine Gitarre erkannt“ | |
| 3 | Eigener Song 5 min | Analyse ohne Absturz; Dauer steht in der Statuszeile („Analyse x s“) | Dauer: |
| 4 | Song 10 min | kein Speicherfehler | |
| 5 | Abspielen, Zeitleiste ansehen | Spielkopf und hörbare Anschläge wirken synchron | |
| 6 | Latenz messen: zweites Handy filmt Bildschirm und Ton (Zeitlupe 240 fps), Loop über eine Gruppe | Abstand Strich-unter-Spielkopf ↔ hörbarer Anschlag; Median und p95 über ≥ 20 Anschläge | Lautsprecher: / Kabel: / Bluetooth: |
| 7 | Tempo 0,75× und 0,5× | Tonhöhe bleibt gleich; Spielkopf bleibt synchron | |
| 8 | „Loop Gruppe“, „Loop Muster“, A/B | Loop ohne Lücke oder Knacken; Anzeige springt mit | |
| 9 | Im laufenden Loop Anschlag antippen → „Grenze an/aus“ | Anzeige ändert sich sofort, Wiedergabe läuft weiter | |
| 10 | Datei schließen (andere öffnen), dann wieder öffnen | Korrekturen und Einheit sind wieder da („Korrekturen geladen“) | |
| 11 | „Muster drehen“, „Einheit: Rasterschritte“, „Rückgängig“ | Folge rotiert; Einheit wechselt; letzte Änderung zurück | |
| 12 | Menü → Vorhersage exportieren, Datei mit `werkzeuge/auswerten.py` gegen die Referenz von Prüfriff 01 | gleiche Zahlen wie im Messlauf | |
| 13 | Anruf oder andere App spielt Ton | Wiedergabe pausiert | |
| 14 | Hoch- und Querformat, Gestennavigation | nichts unter Statusleiste oder Gestenleiste verdeckt | |
| 15 | Menü → Nach Update suchen (nach einem zweiten Release) | Dialog „Version … verfügbar“ → Download → System-Installer → Update ohne Datenverlust | |

## Was bei Abweichung hilft

- Bei Punkt 5 oder 6 mit Bluetooth gilt: Verzögerung ist dort normal. Wird sie nicht über AudioTrack-Zeitstempel ausgeglichen, braucht die App einen Versatz-Regler. Diesen Wert bitte melden.
- Bei Punkt 7 gilt: Lehnt das Gerät ein Tempo ab, zeigt die App „Tempo … lehnt dieses Gerät ab“. Bitte melden, welches Tempo betroffen ist.
