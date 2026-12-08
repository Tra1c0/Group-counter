# Machbarkeit pro Betriebsart

Stand: 2026-12-08. Umfang nach Entscheidung des Nutzers: **Offline-Songanalyse**. Live-Betrieb ist abgewählt („Es muss nicht live sein. Einfach ein song analysis tool, was zählen vereinfacht“).

| Betriebsart | Einschätzung | Status | Hindernis-Typ | Bedingung, unter der es geht |
|---|---|---|---|---|
| Eigene Datei, Offline-Voranalyse | Machbar | **Gebaut** (Android, Kotlin) | – | Datei liegt lokal vor und ist mit den Android-Decodern lesbar (MP3, AAC/M4A, FLAC, OGG, WAV). |
| Mikrofonmodus (eigene Gitarre, Lautsprecher) | Technisch machbar | Abgewählt | Umfang | Wieder aufnehmen, wenn Live-Zählen gewünscht ist; Raumakustik und Latenz müssen dann gemessen werden. |
| Android Playback Capture | Unklar | Abgewählt | Technisch und Anbieter | Geht nur, wenn die Quell-App Aufnahme erlaubt (`allowAudioPlaybackCapture`/`ALLOW_CAPTURE_BY_ALL`). Für Spotify ungeprüft; Messung mit eigenem Testplayer nötig. |
| Spotify-gekoppelte Analyse | Nicht zulässig | Nicht gebaut | Rechtlich (Anbieter) | Spotify-Developer-Policy verbietet die Analyse von Spotify-Inhalten (laut Kit-Notizen III.6, III.13, III.14); Audio-Analysis/Audio-Features sind für neue Apps seit 27.11.2024 gesperrt; Dev-Mode seit Februar 2026: Premium, 5 Nutzer, 1 Client-ID. Ginge nur mit schriftlicher Freigabe durch Spotify. |
| Spotify App Remote (nur Metadaten/Steuerung) | Machbar, aber ohne Audio | Nicht gebaut | Fachlich | Liefert Titel und Position, kein Audio. Nützlich nur zusammen mit einer Count-Map (siehe `COUNT-MAP.md`). |
| Versionsgenaue Count-Map | Machbar als späterer Sonderfall | Beschrieben | Daten und Freigabe | Unabhängig erstellte Zählung pro Aufnahmeversion plus bestätigte Zuordnung; siehe `COUNT-MAP.md`. |

## Was die gebaute Betriebsart verspricht

- Die Analyse läuft **offline**: Sie sieht die ganze Datei, bevor sie zählt. Sie ist **nicht kausal** und kein Beleg für Live-Tauglichkeit.
- Ein PCM-Zeitstrahl speist Wiedergabe, Analyse, Anzeige und Export. Alle Zeiten sind Millisekunden ab dem ersten dekodierten Sample.
- Ohne akustischen Hinweis (Akzent oder Pause) bleibt ein Abschnitt „Gruppierung offen“. Die App rät dann keine Gruppen.

## Belege

- Messung auf den 13 Prüfriffs, DI-Noten und einer echten Drum-Spur: `MESSUNG.md` und `messlauf-ergebnis.md`.
- Spotify-Bedingungen: Kit `expertenwissen/02-android-spotify.md`. Die Seite developer.spotify.com war aus der Build-Umgebung nicht erreichbar; die Angaben stammen aus dem Kit und wurden nicht erneut gegen die Live-Seite geprüft.
