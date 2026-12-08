#!/usr/bin/env python3
"""Messlauf: runs the Kotlin analysis on the research kit and scores it with the kit's
own werkzeuge/auswerten.py. Needs Python 3.9+, ffmpeg and a JDK.

    python3 tools/messlauf.py            # writes build/messlauf/ergebnis.md
"""
import json
import subprocess
import sys
import wave
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "build" / "messlauf"
MODES = ["gap", "accent", "both", "both+cycle"]


def run(cmd, **kw):
    return subprocess.run(cmd, check=True, text=True, capture_output=True, **kw).stdout


def levenshtein(a, b):
    prev = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        cur = [i]
        for j, y in enumerate(b, 1):
            cur.append(min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (x != y)))
        prev = cur
    return prev[-1]


def shortest_cycle(sizes):
    n = len(sizes)
    for p in range(1, n // 2 + 1):
        body = sizes[:n - 1]
        if all(body[i] == body[i + p] for i in range(len(body) - p)) and n >= 2 * p and sizes[-1] <= sizes[n - 1 - p]:
            if p == 1 and n < 3:
                continue
            return sizes[:p]
    return None


def same_rotation(a, b):
    return a is not None and b is not None and len(a) == len(b) and any(a[k:] + a[:k] == b for k in range(len(a)))


def main():
    kit = Path(run([str(ROOT / "tools" / "kit.sh")]).strip())
    sys.path.insert(0, str(kit / "werkzeuge"))
    from auswerten import evaluate  # the kit's evaluator, unchanged

    run([str(ROOT / "gradlew"), "-q", ":core:installDist"], cwd=ROOT)
    cli = ROOT / "core" / "build" / "install" / "core" / "bin" / "core"
    OUT.mkdir(parents=True, exist_ok=True)
    timing = run([str(cli), "predict", str(kit / "data" / "pruefriffs"), str(OUT / "pred"), ",".join(MODES)])

    refs = {p.stem: json.loads(p.read_text(encoding="utf-8")) for p in sorted((kit / "data" / "pruefriffs").glob("*.json"))}
    lines = ["# Messlauf (automatisch erzeugt)", "", "Werkzeug: `tools/messlauf.py`, Bewertung mit `werkzeuge/auswerten.py` aus dem Kit.", ""]
    summary = {}
    for mode in MODES:
        rows = []
        agg = {tol: [0, 0, 0] for tol in (25, 50)}
        strict = [0, 0, 0]  # tolerance = a quarter of the clip's smallest reference IOI (protocol, fast passages)
        bnd = {tol: [0, 0, 0] for tol in (25, 50)}
        exact = labeled = abstain = cyc_ok = 0
        edit = 0
        neg_groups = 0
        status_ok = []
        for name, ref in refs.items():
            pred = json.loads((OUT / "pred" / mode.replace("+", "_") / f"{name}.json").read_text(encoding="utf-8"))
            res = {tol: evaluate(ref, pred, tol) for tol in (25, 50)}
            for tol in (25, 50):
                o = res[tol]["onsets"]
                for k, key in enumerate(("tp", "fp", "fn")):
                    agg[tol][k] += o[key]
            ref_on = ref["onsets_ms"]
            if len(ref_on) >= 2:
                q = max(5, min(b - a for a, b in zip(ref_on, ref_on[1:])) // 4)
                o = evaluate(ref, pred, q)["onsets"]
                for k, key in enumerate(("tp", "fp", "fn")):
                    strict[k] += o[key]
            pseq = [g["hits"] for g in pred["groups"]]
            if ref["status"] == "labeled":
                labeled += 1
                exact += bool(res[25]["any_exact"])
                if pred["status"] != "labeled":
                    abstain += 1
                for tol in (25, 50):
                    best = max(res[tol]["readings"], key=lambda r: r["internal_boundaries"]["tp"])
                    for k, key in enumerate(("tp", "fp", "fn")):
                        bnd[tol][k] += best["internal_boundaries"][key]
                rseq = [g["hits"] for g in ref["readings"][0]["groups"]]
                edit += levenshtein(rseq, pseq)
                pc = pred["cycles"][0]["pattern"] if pred.get("cycles") else None
                cyc_ok += same_rotation(pc, shortest_cycle(rseq))
                verdict = "ja" if res[25]["any_exact"] else "nein"
                expected = "+".join(map(str, rseq))
            else:
                status_ok.append(f"{name}: {pred['status']} (erwartet {ref['status']})")
                neg_groups += len(pred["groups"])
                verdict = "ja" if res[25]["status_correct"] and not pred["groups"] else "nein"
                expected = ref["status"]
            o25 = res[25]["onsets"]
            rows.append(f"| {name} | {expected} | {'+'.join(map(str, pseq)) or pred['status']} | {verdict} | {o25['tp']}/{o25['tp'] + o25['fn']} | {o25['fp']} |")

        def f1(t):
            tp, fp, fn = t
            return 2 * tp / (2 * tp + fp + fn) if tp + fp + fn else float("nan")

        summary[mode] = dict(exact=exact, labeled=labeled, abstain=abstain, on25=f1(agg[25]), on50=f1(agg[50]),
                             b25=f1(bnd[25]), b50=f1(bnd[50]), edit=edit, cyc=cyc_ok, neg=neg_groups)
        lines += [f"## Modus `{mode}`", "",
                  f"- Komplette Folge exakt: **{exact}/{labeled}** (Enthaltungen zählen als verfehlt; davon Enthaltungen: {abstain})",
                  f"- Onset-F1: **{f1(agg[25]):.3f}** bei ±25 ms, {f1(agg[50]):.3f} bei ±50 ms (tp/fp/fn bei 25 ms: {agg[25]}); "
                  f"streng (¼ des kleinsten Referenz-IOI je Clip): {f1(strict):.3f}",
                  f"- Interne Grenzen F1: {f1(bnd[25]):.3f} bei ±25 ms, **{f1(bnd[50]):.3f}** bei ±50 ms",
                  f"- Editierdistanz der Hit-Zahlen, Summe: {edit}; Zyklus bis auf Rotation richtig: {cyc_ok}/{labeled}",
                  f"- Kontrollen: {'; '.join(status_ok)}; feste Gruppen auf Kontrollen: {neg_groups}", "",
                  "| Clip | Referenz | Ausgabe | exakt | Onsets gefunden | Fehlalarme |", "|---|---|---|---|---|---|", *rows, ""]

    table = ["## Ablation (Gruppierungs-Hinweise)", "",
             "| Modus | Folge exakt | Onset-F1 ±25 ms | Grenzen-F1 ±50 ms | Editierdistanz | Zyklus (rotationsinvariant) | Gruppen auf Kontrollen |",
             "|---|---|---|---|---|---|---|"]
    for mode, m in summary.items():
        table.append(f"| `{mode}` | {m['exact']}/{m['labeled']} | {m['on25']:.3f} | {m['b50']:.3f} | {m['edit']} | {m['cyc']}/{m['labeled']} | {m['neg']} |")
    lines[4:4] = table + [""]

    # DI notes (Guitar-TECHS): one isolated note can never pass the presence rule (>= 3 strong
    # attacks within +-2 s), so the 20 real notes are chained: each cut to 400 ms with a 20 ms
    # fade-out, one every 500 ms, 1 s silence before. Expected: 20 hits, timing per note.
    import array, math
    di_dir = OUT / "di"
    di_dir.mkdir(exist_ok=True)
    notes = []
    for mp3 in sorted((kit / "data" / "guitar-techs-di").glob("*.mp3")):
        raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(mp3), "-ac", "1", "-ar", "16000", "-f", "s16le", "-"],
                             check=True, capture_output=True).stdout
        a = array.array("h", raw)
        peak = max(abs(v) for v in a)
        start = next(i for i, v in enumerate(a) if abs(v) > 0.035 * peak)  # kit rule, baue_pruefriffs.py
        pre = 160  # keep 10 ms before the threshold crossing
        seg = [v / 32768.0 for v in a[max(0, start - pre):max(0, start - pre) + 6400]]
        for k in range(320):
            seg[-1 - k] *= k / 320.0
        notes.append((mp3.stem, seg, min(pre, start)))
    sr, step, lead = 16000, 8000, 16000
    total = lead + step * len(notes) + 16000
    mix = [0.0] * total
    expected = []
    for idx, (_, seg, pre) in enumerate(notes):
        at = lead + idx * step
        for k, v in enumerate(seg):
            mix[at + k] += v
        expected.append((at + pre) * 1000 / sr)
    chain = di_dir / "di_kette.wav"
    with wave.open(str(chain), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(sr)
        w.writeframes(array.array("h", (max(-32768, min(32767, int(round(v * 32767)))) for v in mix)).tobytes())
    r = json.loads(run([str(cli), "analyze", str(chain)]).strip())
    got = r["hit_times_ms"]
    offsets, missed = [], []
    for (name, _, _), e in zip(notes, expected):
        near = [g - e for g in got if abs(g - e) <= 25]
        if near:
            offsets.append(min(near, key=abs))
        else:
            missed.append(name)
    extra = len(got) - len(offsets)
    offsets.sort()
    med = offsets[len(offsets) // 2] if offsets else float("nan")
    span = f"{offsets[0]:+.1f} … {offsets[-1]:+.1f} ms" if offsets else "–"
    lines += ["## Echte Gitarre: 20 DI-Noten (Guitar-TECHS) als Kette", "",
              "Einzelne Noten bestehen die Präsenzregel absichtlich nie (≥ 3 starke Anschläge in ±2 s). Darum: "
              "jede Note auf 400 ms gekürzt, alle 500 ms eine, 1 s Stille davor.", "",
              f"- Getroffen (±25 ms): **{len(offsets)}/{len(notes)}**; verfehlt: {missed or 'keine'}; zusätzliche Treffer: {extra}",
              f"- Zeitversatz erkannt minus Startschwelle (3,5 % Peak, Regel aus baue_pruefriffs.py): Median {med:+.1f} ms, Spanne {span}", ""]

    # Real negative clip: the full MDB Drums++ SpeedMetal drum stem (no guitar).
    neg = json.loads(run([str(cli), "analyze", str(kit / "data" / "mdb-drums-pp" / "audio" / "MusicDelta_SpeedMetal_Drum.wav")]).strip())
    minutes = neg["duration_ms"] / 60000
    lines += ["## Reale Negativspur (MusicDelta_SpeedMetal, nur Drums, 36 s)", "",
              f"- Als Gitarre angenommene Ereignisse: **{neg['hits']}** von {neg['candidates']} Kandidaten",
              f"- Feste Gitarrengruppen: **{neg['groups']}** ({neg['groups'] / minutes:.2f} pro Minute)",
              f"- Laufzeit der Analyse (JVM, Container, nicht Telefon): {neg['analysis_ms']:.0f} ms für {neg['duration_ms'] / 1000:.1f} s Audio", ""]
    lines += ["## Laufzeit pro Prüfriff (JVM, Container)", "", "```", timing.strip(), "```", ""]
    (OUT / "ergebnis.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    print("\n".join(lines))


if __name__ == "__main__":
    main()
