# Messung

Stand: 2026-12-08. Protokoll nach Kit `expertenwissen/03-evaluation.md`. Bewertet mit dem unveränderten `werkzeuge/auswerten.py` aus dem Kit. Rohausgabe: `messlauf-ergebnis.md`. Neu erzeugen mit:

```sh
python3 tools/messlauf.py   # braucht JDK 17+, Python 3.9+, ffmpeg
```

## Wichtigste Vorbehalte

- **Die 13 Prüfriffs sind zugleich die Entwicklungsdaten.** Schwellen wurden an ihnen eingestellt. Die Zahlen sind deshalb optimistisch und **kein Maß für unbekannte Songs**. Das Kit sagt das selbst: „ein Entwicklungstest, kein Test der Trefferrate“.
- Die Prüfriffs 01–12 sind synthetisch erzeugte Gitarren-Samples. Nur Clip 13 enthält eine echte Drum-Spur. **Volle Mixe mit verzerrter Gitarre, Bass und Kick sind nicht gemessen.**
- Alle Laufzeiten stammen aus der JVM im Build-Container, **nicht vom Xiaomi 15**. Gerätelatenz und Gerätelaufzeit sind offen; siehe `GERAETETEST.md`.

## Ergebnisse auf den Prüfriffs

| Messung | Ergebnis | Pilotziel (Kit) |
|---|---|---|
| Chug-Onsets, F1 ±25 ms | **0,995** (204 Treffer, 0 Fehlalarme, 2 verpasst; beide in Clip 13) | ≥ 0,85 auf unabhängigen klaren Riffs |
| Chug-Onsets, streng (¼ kleinster Referenz-IOI) | 0,995 | – |
| Interne Grenzen, F1 ±50 ms | **0,992** | ≥ 0,75 |
| Komplette Folge (Enthaltung zählt als verfehlt) | **10/11** im Modus `both+cycle` | ≥ 70 % |
| Zyklus, rotationsinvariant | 10/11 | – |
| Drum-Kontrolle 09 | `no_target`, 0 Gruppen | 0 bestätigte Gruppen |
| Gleichförmiger Clip 08 | `ambiguous`, also berechtigt offen | – |

Verfehlt: **Clip 13** (echter Metal-Drumstem). Die Ausgabe lautet `1+3+2+1+2+3+2` statt `2+3+3+2+3+3`. Zwei Anschläge fehlen. Vermutlich überdecken die echten Drums sie; das ist nicht einzeln geprüft. Mit den fehlenden Anschlägen passt die Akzent-Trennung nicht mehr zur Referenz.

## Ablation: Was Akzent und Wiederholung bringen

| Modus | Folge exakt | Grenzen-F1 ±50 ms | Editierdistanz (Summe) |
|---|---|---|---|
| `gap` (nur Pausen, entspricht der Abstandsregel des Kits) | 4/11 | 0,523 | 49 |
| `accent` | 9/11 | 0,992 | 4 |
| `both` (Akzent, sonst Pause) | 9/11 | 0,992 | 4 |
| `both+cycle` (+ Wiederholung) | **10/11** | 0,992 | 4 |

- **Akzent** bringt den großen Sprung: von 4 auf 9 exakte Folgen.
- **Pausen** helfen zusätzlich zu Akzenten auf diesem Set nicht messbar.
- **Wiederholung** rettet Clip 10: Das verkürzte Ende `3+3+1` wird erst über den Zyklus als `right_partial` erkannt.
- Die Kit-Baseline (Abstandsregel auf Referenz-Anschlägen) erreicht ebenfalls 4/11. Der Modus `gap` auf echtem Audio reproduziert das.

## Echte Gitarre und echte Negativspur

| Test | Ergebnis |
|---|---|
| 20 DI-Noten aus Guitar-TECHS (10× Palm Mute, 10× gehalten), als Kette | **20/20** erkannt, 0 Zusatztreffer. Zeitversatz zur Startschwelle: Median +0,1 ms, Spanne −4,0 … +4,5 ms. |
| MDB-Drums++ SpeedMetal, nur Drums, 36 s | **0** von 190 Kandidaten als Gitarre angenommen, **0** Gruppen pro Minute. |

Eine einzelne DI-Note wird absichtlich nie gezählt. Die Präsenzregel verlangt mindestens 3 starke, periodische Anschläge in ±2 s.

## Laufzeit (Container, nicht Telefon)

36 s Audio brauchen etwa 0,6 s Analyse in der JVM, also etwa 60× schneller als Echtzeit. Ein 5-Minuten-Song braucht hochgerechnet etwa 5 s im Container. Auf dem Telefon ist das noch zu messen.

## Python-Prototyp vs. Kotlin-Kern

Der Kotlin-Kern reproduziert den Python-Prototyp:

- `both+cycle` 10/11 in beiden.
- Onset-F1: Kotlin 0,995, Python 0,990. Vermutliche Ursache: Der Klassifikator nutzt in Kotlin ±2 s Kontext, im Python-Prototyp den ganzen Clip. Das ist nicht einzeln geprüft.
- DI-Noten: Python prüfte jede Datei einzeln auf genau einen Kandidaten (20/20). Kotlin prüft die Kette mit Präsenzregel (20/20). Die Verfahren sind verschieden.
- MDB-Drumspur: 0 Treffer in beiden.

## Nicht gemessen (offen)

- Ende-zu-Anzeige-Latenz, Laufzeit, RAM und Akku auf dem Xiaomi 15.
- Echte Mixe mit verzerrter Gitarre.
- Konfidenz-Kalibrierung (Treffer gegen Abdeckung). Dafür fehlen unabhängige Daten.
- Stem-Trennung als Vorstufe.
- „Subject Zero“ (Veil of Maya, ab etwa 1:50) ist ein verblindeter Hörtest des Nutzers. **Dafür gibt es hier keine Zählung.**
