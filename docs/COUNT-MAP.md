# Sonderfall Count-Map (beschrieben, nicht gebaut)

Eine Count-Map ist eine **unabhängig erstellte, versionsgenaue Zählung** einer bestimmten Aufnahme, etwa aus einer GroupCounter-Analyse mit menschlicher Korrektur. Sie würde eine Anzeige zu einer Wiedergabe erlauben, deren Audio die App nicht analysieren darf, etwa Spotify mit App Remote.

## Inhalt einer Count-Map

- Aufnahme: Tracktitel, Künstler, Album, ISRC oder Anbieter-ID, Dauer in ms, Version (Remaster, Live, Edit).
- Fingerabdruck der Referenzaufnahme, z. B. Chromaprint der analysierten Datei, und SHA-256 der Datei.
- Zeitbasis: ms ab erstem dekodiertem Sample, Encoder-Delay der Referenzdatei und Analyseversion (`gc-offline-1`).
- Abschnitte mit Gruppen: `at_ms`, `end_ms`, `hits`, `span_units`, `edge`, Zyklus und Rotation, dazu Herkunft (automatisch oder von Hand).
- Ersteller, Datum und Bestätigung der Zuordnung durch eine zweite Person oder einen Hörtest.

## Synchronisation

Die Count-Map gilt nur, wenn alles zusammenpasst:

1. Titel, ID und Dauer stimmen. Toleranz für die Dauer: ±500 ms. Sonst ist es eine andere Version.
2. Die Wiedergabeposition kommt vom Player, z. B. App Remote `PlayerState.playbackPosition` mit Zeitstempel.
3. Der Audio-Ausgangsversatz ist geschätzt, z. B. Bluetooth-Latenz, und abziehbar. Ohne Schätzung zeigt die App eine Warnung.
4. Die Zuordnung ist bestätigt: Der Nutzer hört eine markante Stelle und bestätigt sie, oder ein lokaler Fingerabdruck passt.

## Definierter Abbruch oder Neusynchronisation

| Ereignis | Reaktion |
|---|---|
| Crossfade aktiv | Count-Map aus, bis der neue Titel allein läuft und Position plus Dauer passen. |
| Remote-Connect (Wiedergabe auf anderem Gerät) | Position nur übernehmen, wenn sie aktuell gemeldet wird. Sonst Anzeige „Position unbekannt“. |
| Abweichendes Master oder andere Dauer | Abbruch mit Hinweis „andere Version“. Keine Zählung anzeigen. |
| Fehlende oder veraltete Position (> 1 s ohne Update) | Anzeige einfrieren und als „nicht synchron“ markieren. Nach dem nächsten gültigen Update neu ausrichten. |
| Seek, Pause, Skip | Neu ausrichten an der gemeldeten Position. Die laufende Gruppe gilt bis zur Bestätigung als offen. |

## Rechtliche Voraussetzung

Die Count-Map darf nicht aus Spotify-Audio erzeugt werden. Sie muss aus einer eigenen, rechtmäßig vorliegenden Aufnahme derselben Version stammen. Ob ein Anbieter die mitlaufende Anzeige zu seinem Stream erlaubt, ist getrennt zu klären.
