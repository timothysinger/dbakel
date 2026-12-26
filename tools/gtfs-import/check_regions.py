#!/usr/bin/env python3
"""
Plausibilitätsprüfung nach import_regions.py: vergleicht die neuen Liniendaten mit den bisherigen.

Fehler (Rückgabewert 1): eine Region fehlt oder verliert zu viele Linien, Halte oder ein Verkehrsmittel, deutschlandweit
fehlen oder erscheinen auffällig viele Linien, Farben oder Verläufe gehen verloren, Dateien passen nicht zusammen.
Hinweise (Rückgabewert 0): kleinere Auffälligkeiten, die im Pull Request jemand ansehen soll.
Die Grenzen stehen unten. Zum Vergleich: Von 14.12. auf 26.12.2026 verlor die auffälligste Region 21 % ihrer Linien.

Aufruf (aus dem Repository-Wurzelverzeichnis), --old ist eine Kopie von app/src/main/assets vor dem Import:
    python3 tools/gtfs-import/check_regions.py --old /tmp/assets-alt --new app/src/main/assets --report /tmp/bericht.md
"""
import argparse
import collections
import json
import os
import sys

MAX_REGION_LOSS = 0.30    # Linien oder Halte einer Region
MIN_LINES_LOST = 10       # … aber nicht wegen einzelner Linien kleiner Regionen
MAX_MODE_LOSS = 0.50      # Stadtbahn, S-Bahn oder Regionalzüge einer Region
MIN_MODE_LINES = 4        # … ab so vielen bisherigen Linien
MAX_TOTAL_CHANGE = 0.10   # Linien und Halte in ganz Deutschland, nach unten und oben
MAX_EXTRAS_LOSS = 0.10    # Farben und Verläufe einer Region
WARN_REGION_CHANGE = 0.10

MODE_NAMES = {"TRAM": "Stadt-/U-Bahn", "SUBURBAN": "S-Bahn", "REGIONAL": "Regionalzüge", "BUS": "Bus", "FERRY": "Fähre"}


def mode_group(mode):
    return "TRAM" if mode == "SUBWAY" else mode  # gtfs.de wechselt gelegentlich zwischen U-Bahn und Straßenbahn


def load(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


class Assets:
    """Kennzahlen eines Ordners app/src/main/assets; Unstimmigkeiten landen in [problems]."""

    def __init__(self, path):
        self.problems = []
        self.index = {r["id"]: r for r in load(os.path.join(path, "regions", "index.json"))["regions"]}
        self.regions = {}
        files = {f[:-5] for f in os.listdir(os.path.join(path, "regions")) if f.endswith(".json") and f != "index.json"}
        for rid in sorted(files ^ self.index.keys()):
            self.problems.append(f"`{rid}`: " + ("Datei steht nicht im Index" if rid in files else "Datei fehlt"))
        for rid in sorted(files & self.index.keys()):
            region = load(os.path.join(path, "regions", f"{rid}.json"))
            self.regions[rid] = self.summary(rid, region)
        rail = load(os.path.join(path, "stops", "rail.json"))["stops"]
        bus_dir = os.path.join(path, "stops", "bus")
        self.map_stops = len(rail) + sum(len(load(os.path.join(bus_dir, f))["stops"]) for f in os.listdir(bus_dir))

    def summary(self, rid, region):
        stops, lines = region["stops"], region["lines"]
        if len(lines) != self.index[rid]["lines"]:
            self.problems.append(f"`{rid}`: Linienzahl in Index und Datei verschieden")
        if any(not 0 <= i < len(stops) for l in lines for d in l["directions"] for i in d["stops"]):
            self.problems.append(f"`{rid}`: Richtung verweist auf einen unbekannten Halt")
        if any(not l["directions"] or any(len(d["stops"]) < 2 for d in l["directions"]) for l in lines):
            self.problems.append(f"`{rid}`: Linie ohne Haltfolge")
        shapes = {(mode_group(l["mode"]), l["name"], l["place"], d["headsign"]): [stops[i][0] for i in d["stops"] if 0 <= i < len(stops)]
                  for l in lines for d in l["directions"] if d.get("shape")}
        return {"lines": len(lines), "stops": len(stops), "shapes": shapes,
                "colors": sum(1 for l in lines if l.get("color")),
                "modes": collections.Counter(mode_group(l["mode"]) for l in lines)}

    def total(self, key):
        return sum(r[key] for r in self.regions.values())


def change(old, new):
    return (new - old) / old if old else 0.0


def percent(old, new):
    return f"{change(old, new) * 100:+.0f} %".replace("-", "−")


def compare(old, new):
    """(Fehler, Hinweise) als Listen von Sätzen."""
    errors, warnings = list(new.problems), []
    totals = [("Linien", old.total("lines"), new.total("lines")), ("Halte je Region", old.total("stops"), new.total("stops")),
              ("Halte der Karte", old.map_stops, new.map_stops)]
    for label, a, b in totals:
        if abs(change(a, b)) > MAX_TOTAL_CHANGE:
            errors.append(f"Deutschland: {label} {a} → {b} ({percent(a, b)})")
    for rid in sorted(new.index.keys() - old.index.keys()):
        warnings.append(f"Neue Region: {new.index[rid]['name']} (`{rid}`)")
    for rid, entry in old.index.items():
        name = f"{entry['name']} (`{rid}`)"
        a, b = old.regions.get(rid), new.regions.get(rid)
        if a is None:
            continue
        if b is None:
            errors.append(f"{name}: Region fehlt")
            continue
        for key, label in (("lines", "Linien"), ("stops", "Halte")):
            text = f"{name}: {label} {a[key]} → {b[key]} ({percent(a[key], b[key])})"
            lost = a[key] - b[key]
            if b[key] == 0 < a[key] or (change(a[key], b[key]) < -MAX_REGION_LOSS and lost >= MIN_LINES_LOST):
                errors.append(text)
            elif abs(change(a[key], b[key])) > WARN_REGION_CHANGE:
                warnings.append(text)
        for mode in ("TRAM", "SUBURBAN", "REGIONAL"):
            x, y = a["modes"][mode], b["modes"][mode]
            text = f"{name}: {MODE_NAMES[mode]} {x} → {y} ({percent(x, y)})"
            if x >= MIN_MODE_LINES and change(x, y) < -MAX_MODE_LOSS:
                errors.append(text)
            elif x and (y == 0 or (x >= MIN_MODE_LINES and change(x, y) < -MAX_MODE_LOSS / 2)):
                warnings.append(text)
        for label, x, y in (("Farben", a["colors"], b["colors"]), ("Verläufe", len(a["shapes"]), len(b["shapes"]))):
            if y < x:
                (errors if change(x, y) < -MAX_EXTRAS_LOSS else warnings).append(f"{name}: {label} {x} → {y}")
        outdated = sorted({key[1] for key, names in b["shapes"].items() if key in a["shapes"] and a["shapes"][key] != names})
        if outdated:
            warnings.append(f"{name}: Haltfolge geändert, gespeicherter Verlauf bleibt der alte: Linie {', '.join(outdated)}")
    return errors, warnings


def report(old, new, errors, warnings):
    rows = [("Regionen", len(old.regions), len(new.regions)), ("Linien", old.total("lines"), new.total("lines"))]
    for mode, label in MODE_NAMES.items():
        rows.append((f"– {label}", *(sum(r["modes"][mode] for r in s.regions.values()) for s in (old, new))))
    rows.append(("Halte der Karte", old.map_stops, new.map_stops))
    out = [f"**Plausibilitätsprüfung: {'fehlgeschlagen' if errors else 'bestanden'}**", "",
           "| | bisher | neu | |", "|---|--:|--:|--:|"]
    out += [f"| {label} | {a} | {b} | {percent(a, b)} |" for label, a, b in rows]
    for title, items in (("Fehler", errors), ("Bitte ansehen", warnings)):
        if items:
            out += ["", f"### {title}", ""] + [f"- {i}" for i in items]
    return "\n".join(out) + "\n"


def main():
    ap = argparse.ArgumentParser(description="Neue Liniendaten mit den bisherigen vergleichen")
    ap.add_argument("--old", required=True, help="Kopie von app/src/main/assets vor dem Import")
    ap.add_argument("--new", default="app/src/main/assets")
    ap.add_argument("--report", help="Bericht als Markdown")
    args = ap.parse_args()
    old, new = Assets(args.old), Assets(args.new)
    errors, warnings = compare(old, new)
    text = report(old, new, errors, warnings)
    print(text)
    if args.report:
        with open(args.report, "w", encoding="utf-8") as f:
            f.write(text)
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
