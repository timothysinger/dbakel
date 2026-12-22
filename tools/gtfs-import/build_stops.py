#!/usr/bin/env python3
"""
Haltestellen ganz Deutschlands für die Karte „Ziel wählen“, aus den Regionsdateien (import_regions.py) zusammengefasst:
    app/src/main/assets/stops/rail.json          alle Halte mit Bahnverkehr
    app/src/main/assets/stops/bus/<y>_<x>.json   reine Bushalte, je Kachel von 0,25° (y = floor(lat*4), x = floor(lon*4))

Format: {"lines": [[Name, mode, Farbe?, Schriftfarbe?], …], "stops": [[Name, lat, lon, [Index in lines, …]], …]}
Halte gleichen Namens im Umkreis von 300 m sind einer (z. B. Bus und Bahn getrennt geführt); die Bahn gibt die Lage vor.

Aufruf (aus dem Repository-Wurzelverzeichnis), ohne weitere Daten; import_regions.py ruft es am Ende selbst auf:
    python3 tools/gtfs-import/build_stops.py
"""
import collections
import json
import math
import os
import shutil

ORDER = {"SUBWAY": 0, "TRAM": 1, "SUBURBAN": 2, "REGIONAL": 3, "BUS": 4}
TILES_PER_DEGREE = 4
MERGE_METERS = 300


def meters(a, b):
    dy = (a[0] - b[0]) * 111_320
    dx = (a[1] - b[1]) * 111_320 * math.cos(math.radians(a[0]))
    return math.hypot(dx, dy)


def line_key(line):
    digits = "".join(c for c in line[0] if c.isdigit())
    return (ORDER[line[1]], int(digits) if digits else 99999, line[0])


def write(path, stops):
    index, lines, out = {}, [], []
    for name, lat, lon, stop_lines in sorted(stops):
        refs = []
        for line in stop_lines:
            if line not in index:
                index[line] = len(lines)
                lines.append([x for x in line] if line[2] else [line[0], line[1]])
            refs.append(index[line])
        out.append([name, lat, lon, refs])
    with open(path, "w", encoding="utf-8") as f:
        json.dump({"lines": lines, "stops": out}, f, ensure_ascii=False, separators=(",", ":"))


def build(regions_dir="app/src/main/assets/regions", out_dir="app/src/main/assets/stops"):
    # (Name, lat, lon) -> {(mode, Linie): (Farbe, Schriftfarbe)}
    raw = collections.defaultdict(dict)
    for file in sorted(os.listdir(regions_dir)):
        if file == "index.json" or not file.endswith(".json"):
            continue
        with open(os.path.join(regions_dir, file), encoding="utf-8") as f:
            region = json.load(f)
        for line in region["lines"]:
            if line["mode"] not in ORDER:  # Fähren zeigt die App nicht
                continue
            key, colors = (line["mode"], line["name"]), (line.get("color"), line.get("textColor"))
            for i in {i for d in line["directions"] for i in d["stops"]}:
                at = raw[tuple(region["stops"][i])]
                if key not in at or (colors[0] and not at[key][0]):
                    at[key] = colors

    by_name = collections.defaultdict(list)
    for (name, lat, lon), lines in raw.items():
        by_name[name].append((min(ORDER[m] for m, _ in lines), lat, lon, lines))
    rail, tiles = [], collections.defaultdict(list)
    for name, places in by_name.items():
        merged = []
        for _, lat, lon, lines in sorted(places, key=lambda p: p[:3]):
            near = next((m for m in merged if meters(m[:2], (lat, lon)) < MERGE_METERS), None)
            if near is None:
                merged.append((lat, lon, dict(lines)))
            else:
                for key, colors in lines.items():
                    if key not in near[2] or (colors[0] and not near[2][key][0]):
                        near[2][key] = colors
        for lat, lon, lines in merged:
            stop = (name, lat, lon, sorted(((n, m, *c) for (m, n), c in lines.items()), key=line_key))
            if any(m != "BUS" for m, _ in lines):
                rail.append(stop)
            else:
                tiles[(math.floor(lat * TILES_PER_DEGREE), math.floor(lon * TILES_PER_DEGREE))].append(stop)

    shutil.rmtree(os.path.join(out_dir, "bus"), ignore_errors=True)
    os.makedirs(os.path.join(out_dir, "bus"))
    write(os.path.join(out_dir, "rail.json"), rail)
    for (y, x), stops in tiles.items():
        write(os.path.join(out_dir, "bus", f"{y}_{x}.json"), stops)
    print(f"{len(rail)} Bahnhalte, {sum(map(len, tiles.values()))} Bushalte in {len(tiles)} Kacheln")


if __name__ == "__main__":
    build()
