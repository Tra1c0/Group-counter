# Messlauf (automatisch erzeugt)

Werkzeug: `tools/messlauf.py`, Bewertung mit `werkzeuge/auswerten.py` aus dem Kit.

## Ablation (Gruppierungs-Hinweise)

| Modus | Folge exakt | Onset-F1 ±25 ms | Grenzen-F1 ±50 ms | Editierdistanz | Zyklus (rotationsinvariant) | Gruppen auf Kontrollen |
|---|---|---|---|---|---|---|
| `gap` | 4/11 | 0.995 | 0.523 | 49 | 0/11 | 0 |
| `accent` | 9/11 | 0.995 | 0.992 | 4 | 0/11 | 0 |
| `both` | 9/11 | 0.995 | 0.992 | 4 | 0/11 | 0 |
| `both+cycle` | 10/11 | 0.995 | 0.992 | 4 | 10/11 | 0 |

## Modus `gap`

- Komplette Folge exakt: **4/11** (Enthaltungen zählen als verfehlt; davon Enthaltungen: 5)
- Onset-F1: **0.995** bei ±25 ms, 0.995 bei ±50 ms (tp/fp/fn bei 25 ms: [204, 0, 2]); streng (¼ des kleinsten Referenz-IOI je Clip): 0.995
- Interne Grenzen F1: 0.523 bei ±25 ms, **0.523** bei ±50 ms
- Editierdistanz der Hit-Zahlen, Summe: 49; Zyklus bis auf Rotation richtig: 0/11
- Kontrollen: 08-gleichfoermig: ambiguous (erwartet ambiguous); 09-nur-drums: no_target (erwartet no_target); feste Gruppen auf Kontrollen: 0

| Clip | Referenz | Ausgabe | exakt | Onsets gefunden | Fehlalarme |
|---|---|---|---|---|---|
| 01-akzent-332 | 3+3+2+3+3+2 | ambiguous | nein | 16/16 | 0 |
| 02-akzent-323 | 3+2+3+3+2+3 | ambiguous | nein | 16/16 | 0 |
| 03-pausen-und-chugs | 3+2+3+2 | 2+1+2+2+1+2 | nein | 10/10 | 0 |
| 04-sieben-ueber-vier | 3+2+2+3+2+2+3+2+2 | ambiguous | nein | 21/21 | 0 |
| 05-doublekick | 2+3+2+2+3+2 | 2+3+2+2+3+2 | ja | 14/14 | 0 |
| 06-sextolen | 4+2+3+4+2+3 | 4+2+3+4+2+3 | ja | 18/18 | 0 |
| 07-tempowechsel | 3+2+4+3+2+4 | 3+2+4+3+2+4 | ja | 18/18 | 0 |
| 08-gleichfoermig | ambiguous | ambiguous | ja | 16/16 | 0 |
| 09-nur-drums | no_target | no_target | ja | 0/0 | 0 |
| 10-verkuerztes-ende | 3+3+2+3+3+1 | ambiguous | nein | 15/15 | 0 |
| 11-doppelspur | 3+1+3+3+1+3 | 3+1+3+3+1+3 | ja | 14/14 | 0 |
| 12-gruppenwechsel | 3+3+2+2+2+4+3+3+2+2+2+4 | ambiguous | nein | 32/32 | 0 |
| 13-echter-metaldrumstem | 2+3+3+2+3+3 | 13+1 | nein | 14/16 | 0 |

## Modus `accent`

- Komplette Folge exakt: **9/11** (Enthaltungen zählen als verfehlt; davon Enthaltungen: 0)
- Onset-F1: **0.995** bei ±25 ms, 0.995 bei ±50 ms (tp/fp/fn bei 25 ms: [204, 0, 2]); streng (¼ des kleinsten Referenz-IOI je Clip): 0.995
- Interne Grenzen F1: 0.992 bei ±25 ms, **0.992** bei ±50 ms
- Editierdistanz der Hit-Zahlen, Summe: 4; Zyklus bis auf Rotation richtig: 0/11
- Kontrollen: 08-gleichfoermig: ambiguous (erwartet ambiguous); 09-nur-drums: no_target (erwartet no_target); feste Gruppen auf Kontrollen: 0

| Clip | Referenz | Ausgabe | exakt | Onsets gefunden | Fehlalarme |
|---|---|---|---|---|---|
| 01-akzent-332 | 3+3+2+3+3+2 | 3+3+2+3+3+2 | ja | 16/16 | 0 |
| 02-akzent-323 | 3+2+3+3+2+3 | 3+2+3+3+2+3 | ja | 16/16 | 0 |
| 03-pausen-und-chugs | 3+2+3+2 | 3+2+3+2 | ja | 10/10 | 0 |
| 04-sieben-ueber-vier | 3+2+2+3+2+2+3+2+2 | 3+2+2+3+2+2+3+2+2 | ja | 21/21 | 0 |
| 05-doublekick | 2+3+2+2+3+2 | 2+3+2+2+3+2 | ja | 14/14 | 0 |
| 06-sextolen | 4+2+3+4+2+3 | 4+2+3+4+2+3 | ja | 18/18 | 0 |
| 07-tempowechsel | 3+2+4+3+2+4 | 3+2+4+3+2+4 | ja | 18/18 | 0 |
| 08-gleichfoermig | ambiguous | ambiguous | ja | 16/16 | 0 |
| 09-nur-drums | no_target | no_target | ja | 0/0 | 0 |
| 10-verkuerztes-ende | 3+3+2+3+3+1 | 3+3+2+3+3+1 | nein | 15/15 | 0 |
| 11-doppelspur | 3+1+3+3+1+3 | 3+1+3+3+1+3 | ja | 14/14 | 0 |
| 12-gruppenwechsel | 3+3+2+2+2+4+3+3+2+2+2+4 | 3+3+2+2+2+4+3+3+2+2+2+4 | ja | 32/32 | 0 |
| 13-echter-metaldrumstem | 2+3+3+2+3+3 | 1+3+2+1+2+3+2 | nein | 14/16 | 0 |

## Modus `both`

- Komplette Folge exakt: **9/11** (Enthaltungen zählen als verfehlt; davon Enthaltungen: 0)
- Onset-F1: **0.995** bei ±25 ms, 0.995 bei ±50 ms (tp/fp/fn bei 25 ms: [204, 0, 2]); streng (¼ des kleinsten Referenz-IOI je Clip): 0.995
- Interne Grenzen F1: 0.992 bei ±25 ms, **0.992** bei ±50 ms
- Editierdistanz der Hit-Zahlen, Summe: 4; Zyklus bis auf Rotation richtig: 0/11
- Kontrollen: 08-gleichfoermig: ambiguous (erwartet ambiguous); 09-nur-drums: no_target (erwartet no_target); feste Gruppen auf Kontrollen: 0

| Clip | Referenz | Ausgabe | exakt | Onsets gefunden | Fehlalarme |
|---|---|---|---|---|---|
| 01-akzent-332 | 3+3+2+3+3+2 | 3+3+2+3+3+2 | ja | 16/16 | 0 |
| 02-akzent-323 | 3+2+3+3+2+3 | 3+2+3+3+2+3 | ja | 16/16 | 0 |
| 03-pausen-und-chugs | 3+2+3+2 | 3+2+3+2 | ja | 10/10 | 0 |
| 04-sieben-ueber-vier | 3+2+2+3+2+2+3+2+2 | 3+2+2+3+2+2+3+2+2 | ja | 21/21 | 0 |
| 05-doublekick | 2+3+2+2+3+2 | 2+3+2+2+3+2 | ja | 14/14 | 0 |
| 06-sextolen | 4+2+3+4+2+3 | 4+2+3+4+2+3 | ja | 18/18 | 0 |
| 07-tempowechsel | 3+2+4+3+2+4 | 3+2+4+3+2+4 | ja | 18/18 | 0 |
| 08-gleichfoermig | ambiguous | ambiguous | ja | 16/16 | 0 |
| 09-nur-drums | no_target | no_target | ja | 0/0 | 0 |
| 10-verkuerztes-ende | 3+3+2+3+3+1 | 3+3+2+3+3+1 | nein | 15/15 | 0 |
| 11-doppelspur | 3+1+3+3+1+3 | 3+1+3+3+1+3 | ja | 14/14 | 0 |
| 12-gruppenwechsel | 3+3+2+2+2+4+3+3+2+2+2+4 | 3+3+2+2+2+4+3+3+2+2+2+4 | ja | 32/32 | 0 |
| 13-echter-metaldrumstem | 2+3+3+2+3+3 | 1+3+2+1+2+3+2 | nein | 14/16 | 0 |

## Modus `both+cycle`

- Komplette Folge exakt: **10/11** (Enthaltungen zählen als verfehlt; davon Enthaltungen: 0)
- Onset-F1: **0.995** bei ±25 ms, 0.995 bei ±50 ms (tp/fp/fn bei 25 ms: [204, 0, 2]); streng (¼ des kleinsten Referenz-IOI je Clip): 0.995
- Interne Grenzen F1: 0.992 bei ±25 ms, **0.992** bei ±50 ms
- Editierdistanz der Hit-Zahlen, Summe: 4; Zyklus bis auf Rotation richtig: 10/11
- Kontrollen: 08-gleichfoermig: ambiguous (erwartet ambiguous); 09-nur-drums: no_target (erwartet no_target); feste Gruppen auf Kontrollen: 0

| Clip | Referenz | Ausgabe | exakt | Onsets gefunden | Fehlalarme |
|---|---|---|---|---|---|
| 01-akzent-332 | 3+3+2+3+3+2 | 3+3+2+3+3+2 | ja | 16/16 | 0 |
| 02-akzent-323 | 3+2+3+3+2+3 | 3+2+3+3+2+3 | ja | 16/16 | 0 |
| 03-pausen-und-chugs | 3+2+3+2 | 3+2+3+2 | ja | 10/10 | 0 |
| 04-sieben-ueber-vier | 3+2+2+3+2+2+3+2+2 | 3+2+2+3+2+2+3+2+2 | ja | 21/21 | 0 |
| 05-doublekick | 2+3+2+2+3+2 | 2+3+2+2+3+2 | ja | 14/14 | 0 |
| 06-sextolen | 4+2+3+4+2+3 | 4+2+3+4+2+3 | ja | 18/18 | 0 |
| 07-tempowechsel | 3+2+4+3+2+4 | 3+2+4+3+2+4 | ja | 18/18 | 0 |
| 08-gleichfoermig | ambiguous | ambiguous | ja | 16/16 | 0 |
| 09-nur-drums | no_target | no_target | ja | 0/0 | 0 |
| 10-verkuerztes-ende | 3+3+2+3+3+1 | 3+3+2+3+3+1 | ja | 15/15 | 0 |
| 11-doppelspur | 3+1+3+3+1+3 | 3+1+3+3+1+3 | ja | 14/14 | 0 |
| 12-gruppenwechsel | 3+3+2+2+2+4+3+3+2+2+2+4 | 3+3+2+2+2+4+3+3+2+2+2+4 | ja | 32/32 | 0 |
| 13-echter-metaldrumstem | 2+3+3+2+3+3 | 1+3+2+1+2+3+2 | nein | 14/16 | 0 |

## Echte Gitarre: 20 DI-Noten (Guitar-TECHS) als Kette

Einzelne Noten bestehen die Präsenzregel absichtlich nie (≥ 3 starke Anschläge in ±2 s). Darum: jede Note auf 400 ms gekürzt, alle 500 ms eine, 1 s Stille davor.

- Getroffen (±25 ms): **20/20**; verfehlt: keine; zusätzliche Treffer: 0
- Zeitversatz erkannt minus Startschwelle (3,5 % Peak, Regel aus baue_pruefriffs.py): Median +0.1 ms, Spanne -4.0 … +4.5 ms

## Reale Negativspur (MusicDelta_SpeedMetal, nur Drums, 36 s)

- Als Gitarre angenommene Ereignisse: **0** von 190 Kandidaten
- Feste Gitarrengruppen: **0** (0.00 pro Minute)
- Laufzeit der Analyse (JVM, Container, nicht Telefon): 594 ms für 36.0 s Audio

## Laufzeit pro Prüfriff (JVM, Container)

```
01-akzent-332 analysed in 135.9 ms (2.3 s audio)
02-akzent-323 analysed in 70.7 ms (2.3 s audio)
03-pausen-und-chugs analysed in 42.3 ms (2.2 s audio)
04-sieben-ueber-vier analysed in 57.7 ms (3.2 s audio)
05-doublekick analysed in 53.2 ms (2.2 s audio)
06-sextolen analysed in 35.2 ms (2.1 s audio)
07-tempowechsel analysed in 43.9 ms (3.0 s audio)
08-gleichfoermig analysed in 41.7 ms (2.3 s audio)
09-nur-drums analysed in 51.8 ms (3.5 s audio)
10-verkuerztes-ende analysed in 29.2 ms (2.0 s audio)
11-doppelspur analysed in 30.8 ms (2.4 s audio)
12-gruppenwechsel analysed in 59.4 ms (3.6 s audio)
13-echter-metaldrumstem analysed in 31.4 ms (1.8 s audio)
```

