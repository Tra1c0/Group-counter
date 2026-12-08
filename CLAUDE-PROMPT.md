# GroupCounter für Android

Entpacke zuerst `GroupCounter-Research-Kit.zip` aus dem Repository. Die im Auftrag genannten Daten- und Dokumentpfade beziehen sich auf den entpackten Ordner `GroupCounter-Research-Kit/`.

Ich will beim Hören eines Progmetal- oder Deathcore-Riffs die Anschläge mitsprechen können. Wenn die Rhythmusgitarre zwei Dreier und einen Zweier spielt, möchte ich drei Gruppen sehen und die laufende Position darin verfolgen. Ich will wissen, wann das Pattern wieder anfängt, auch wenn darüber die Becken weiter in Vierteln laufen. Mein Ausgangswunsch ist, dass das während Spotify funktioniert. Erhalte diesen Anwendungsfall als eigene Produktfrage und bewerte die realen Zugangsbedingungen.

## Dein erster Auftrag

Lies README.md in diesem Paket, die Fachnotizen, die Datentabelle, das Annotationsprotokoll und die 13 WAV/JSON-Paare. Prüfe das vorhandene Repository. Gib mir zuerst eine knappe Machbarkeitseinschätzung pro Betriebsart, die drei wichtigsten offenen Fragen und die Belege. Nutze anschließend die freigegebenen Betriebsarten für einen lauffähigen vertikalen Prototyp. Dokumentiere konkrete Messergebnisse. Sprich Deutsch. Wenn das Repo inzwischen Code enthält, baue auf dessen Einstiegspunkten auf.

## Was „Zählen“ hier bedeutet

1. Primärspur ist die palm-muted Rhythmusgitarre. Ein erneut gepickter Powerchord zählt einmal. Gruppiere gemeinsam gespielte Saiten und gedoppelte Spuren zu einem Angriff. Bei zwei eigenständigen Riffs markiere die verfolgte Stimme. Kick und Becken liefern Kontext. Eine Kick ohne Gitarrenanschlag erhöht den Gitarrenzähler nicht. Als erste Voreinstellung zählt „Chugs“. Andere Gitarrenartikulationen können die Gruppengrenze erklären.
2. Führe für jede Gruppe Anschlagszahl, Zeitspanne, Rastereinheit, Start und Ende separat. Eine Pause darf zur Gruppe gehören. Ermittle Akzente, Pausen, Artikulationswechsel, Tonhöhenkontur und Wiederholung als Hinweise. Prüfe Triolen/Sextolen, Half-/Double-Time, gleichmäßige Tremoli, Taktwechsel, Auftakte, polyrhythmische Schichten und abgeschnittene Zyklen. Erzwinge weder 4/4 noch das Ende des Riffs am Taktstrich.
3. Zeige als Standard die Folge wie `3 + 3 + 2`, darunter den aktuell gehörten Schlag. Während der ersten Gruppe ist z. B. „2 gehört · Gruppe offen“ ehrlicher als ein festes „2 von 3“. Nach einem bestätigten Zyklus darfst du die nächste Gruppe vorhersagen und als erwartet markieren. Zeige bei uneindeutiger Lesart eine Alternative oder „Gruppierung offen“. Unterscheide laufende Erkennung, noch offene Gruppe, bestätigtes Pattern und schlichten Transportfehler.
4. Eine Korrektur muss im laufenden Loop möglich sein. Erlaube Grenze setzen/löschen, Pattern drehen, einzelne Gruppe teilen/verbinden und die Zähleinheit zwischen Anschlägen und Rasterplätzen umschalten. Korrekturen lokal mit Quelle, Zeitbasis und Versionskennung speichern. Nach Seek, Pause, Replay oder Quellenwechsel den passenden Zustand wiederherstellen.

## Eingänge und Reihenfolge

- Starte mit Android, Kotlin und einem eigenen Player für per System-Dateiauswahl gewählte, zur Analyse nutzbare Aufnahmen. Ein einziger PCM-Zeitstrahl speist Analyse und Anzeige. Verifiziere die erste Version auf dem Xiaomi 15. Die 13 enthaltenen Clips bilden den ersten durchgehenden Test. Behandle Offline-Voranalyse und kausale Live-Analyse als getrennte Leistungsversprechen.
- Ergänze einen bewusst gestarteten Mikrofonmodus für eigene Gitarre, Verstärker oder freigegebene Lautsprecherwiedergabe. Er braucht Start/Stopp, sichtbaren Status und eine saubere Reaktion auf Rechteentzug. Bei Kopfhörerwiedergabe dient das Mikrofon nicht als interne Audioquelle. Analysiere lokal, verwerfe den Audiopuffer nach Verarbeitung und speichere Rohaufnahmen erst auf ausdrücklichen Wunsch.
- Prüfe Android Playback Capture mit einem eigenen Testplayer bei erlaubter und gesperrter Aufnahme. Berichte OS, Routing, Quelle und Pegel. Spotify App Remote stellt Metadaten/Steuerung bereit. Für eine Spotify-gekoppelte Analyse oder mitlaufende Visualisierung dokumentiere technische Voraussetzungen und Anbieterfreigabe getrennt. Baue einen solchen Modus nur bei geklärter Zulässigkeit und verfügbarem Eingang. Bei Ausfall im UI den tatsächlichen Quellenstatus zeigen. Der lokale Hauptpfad bleibt vollständig nutzbar.
- Beschreibe für eine spätere Freigabe den Sonderfall einer unabhängig erstellten, versionsgenauen Count-Map. Tracktitel, etwaige ID, Dauer, Version, Position und geschätzter Audioausgangsversatz müssen zusammenpassen. Eine passende Aufnahme und bestätigte Zuordnung sind Voraussetzung. Crossfade, Remote-Connect, abweichendes Master und fehlende Position brauchen einen definierten Abbruch oder eine Neusynchronisation.

## Arbeitsauftrag für die Erkennung

Beginne mit zwei überprüfbaren Baselines. Führe zuerst die mitgelieferte Abstandsregel auf Referenzanschlägen aus. Implementiere dann einen billigen kausalen Onset-Kandidaten auf echtem Audio. Vergleiche die Ausgabe mit den Gitarrenereignissen, bevor du ein größeres Modell einbindest. Verwende getrennte Wahrscheinlichkeiten für Gitarrenanschlag, Gruppenanfang und Pattern-Wiederkehr. Prüfe, welchen Gewinn Akzente und Wiederholung jeweils bringen. Eine optionale Stem-Trennung für Voranalyse darf mit ihrer vollständigen Rechenzeit verglichen werden. Für Live-Ausgaben dürfen nur Daten bis zur Ausgabefrist in die Berechnung eingehen.

Der sichtbare Schnitt soll Datei öffnen → passende Passage loopen → Zählweise live mitlesen → Grenze korrigieren → erneut abspielen abdecken. Erzeuge erst danach einen aufwendigeren Modellpfad. Miss im Protokoll aus expertenwissen/03-evaluation.md Hits, Grenzen, komplette Folgen, Enthaltung und Ende-zu-Anzeige-Latenz. Melde gemessene Grenzen, soweit die vorhandenen Geräte und Daten reichen. Bei leeren Daten oder unklarem Audio bleibt der Status offen.

## Abnahme durch mich

„Subject Zero“ von Veil of Maya, der Teil um **1:50 nach den ersten Chugs**, ist ein verblindeter Hörtest. Version, exakter Ausschnitt und menschliche Zählung fehlen. Übernimm dafür keine geschätzte Ziffernfolge. Nutze dieselbe Prüfroutine später auch auf bislang unbekannten Bands. Bis dahin reichen die mitgelieferten Prüfriffs für die erste Implementierung. Frag mich nach wenigen gezielten Beispielen für musikalische Entscheidungen, die sich mit den Quellen wirklich nicht auflösen lassen.
