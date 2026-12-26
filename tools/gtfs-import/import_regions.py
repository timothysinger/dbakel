#!/usr/bin/env python3
"""
Erzeugt die Liniendateien der App, eine je Region: app/src/main/assets/regions/<id>.json und index.json.

Quelle: Fahrplandaten von GTFS für Deutschland (https://gtfs.de, DELFI e.V.), Lizenz CC BY 4.0.
Regionen und Zuordnung der Linien: regions.py (Verbünde als Kreislisten in regions.json, Kreis je Halt über das ZHV).
Streckenverläufe enthält die Datei nicht (gtfs.de hat keine); die App lädt sie bei Bedarf von Transitous.
Farben und Verläufe aus den bisherigen Regionsdateien bleiben erhalten (gleiche Linie und Richtung), damit z. B.
die einmalig geholten Kölner Verläufe beim Neuerzeugen nicht verloren gehen.

Format einer Regionsdatei (kompakt, Halte nur einmal):
    {"id", "name", "generated", "source",
     "stops": [[name, lat, lon], …],
     "lines": [{"name", "mode", "place", "color", "textColor",
                "directions": [{"headsign", "stops": [Index in stops, …], "shape": Polyline5?}]}]}
mode: TRAM, SUBWAY, SUBURBAN, REGIONAL, BUS, FERRY. place: häufigster Ort der Linie, um gleichnamige Linien
einer Region zu unterscheiden (z. B. Bus 1 in Essen und in Wuppertal).

Aufruf (aus dem Repository-Wurzelverzeichnis):
    pip install duckdb
    python3 tools/gtfs-import/import_regions.py --gtfs-dir /pfad/zu/gtfs --work-dir /tmp/regionen
"""
import argparse
import collections
import json
import os
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_stops  # noqa: E402
import regions as R  # noqa: E402

MODE_ORDER = {"SUBWAY": 0, "TRAM": 1, "SUBURBAN": 2, "REGIONAL": 3, "BUS": 4, "FERRY": 5}
# Mehrteilige Ortsnamen am Anfang eines Haltestellennamens
TOWN_PREFIXES = {"Bad", "St.", "Sankt", "Neustadt", "Frankfurt", "Halle", "Brandenburg", "Mülheim", "Freiburg",
                 "Kempten", "Landsberg", "Rheda-Wiedenbrück", "Schwäbisch", "Hann.", "Hansestadt", "Lutherstadt"}


def log(*a):
    print(*a, file=sys.stderr, flush=True)


def town(name):
    words = name.split()
    if not words:
        return ""
    t = words[0]
    if t in TOWN_PREFIXES and len(words) > 1:
        t += " " + words[1]
    return t.rstrip(",")


def route_patterns(con):
    """route_id -> Counter(tuple(station_id, …)): Haltfolgen aller Fahrten, gleiche Folgen gezählt."""
    rows = con.execute("""
        with seqs as (
            select t.route_id, st.trip_id,
                   list(s.station_id order by cast(st.stop_sequence as int)) as seq
            from stop_times st join trips t using (trip_id) join station s using (stop_id)
            group by t.route_id, st.trip_id)
        select route_id, seq, count(*) from seqs group by route_id, seq""").fetchall()
    result = collections.defaultdict(collections.Counter)
    for route_id, seq, n in sorted(rows):
        clean = tuple(s for i, s in enumerate(seq) if i == 0 or s != seq[i - 1])  # Steigwechsel zusammenfassen
        if len(clean) >= 2:
            result[route_id][clean] += n
    return result


def main_variant(counter, candidates=None, share=0.25):
    """Unter den häufig gefahrenen Varianten (mindestens [share] der häufigsten) die längste."""
    items = sorted(((p, n) for p, n in counter.items() if candidates is None or p in candidates), key=lambda pn: (-pn[1], pn[0]))
    if not items:
        return None
    top = items[0][1]
    frequent = [(p, n) for p, n in items if n >= share * top]
    return max(frequent, key=lambda pn: (len(pn[0]), pn[1]))[0]


def is_reverse(pattern, main, names):
    """Gegenrichtung: gemeinsame Halte liegen überwiegend rückwärts zur Hauptvariante."""
    pos = {}
    for i, s in enumerate(main):
        pos.setdefault(names[s], i)
    shared = [pos[names[s]] for s in pattern if names[s] in pos]
    if len(shared) < max(2, 0.4 * len(main)):
        return False
    steps = list(zip(shared, shared[1:]))
    return sum(1 for a, b in steps if b < a) >= 0.8 * len(steps)


def two_directions(counter, names):
    first = main_variant(counter)
    candidates = {p for p in counter if p != first and is_reverse(p, first, names)}
    second = main_variant(counter, candidates) if candidates else None
    return [first] + ([second] if second else [])


def clusters(counter):
    """Zerlegt die Haltfolgen gleichnamiger Linien in zusammenhängende Gruppen (gemeinsame Halte)."""
    parent = {}

    def find(x):
        while parent.setdefault(x, x) != x:
            parent[x] = parent[parent[x]]
            x = parent[x]
        return x

    for pattern in counter:
        for s in pattern[1:]:
            parent[find(s)] = find(pattern[0])
    groups = collections.defaultdict(collections.Counter)
    for pattern, n in counter.items():
        groups[find(pattern[0])][pattern] = n
    return list(groups.values())


def merge_rail_modes(grouped):
    """
    Manche Linien stehen bei gtfs.de doppelt, als U-Bahn und als Straßenbahn (z. B. KVB 16 und 18 seit 12/2026).
    Haben beide gemeinsame Halte, ist es eine Linie: zusammen als TRAM. Sonst (andere Stadt) bleiben sie getrennt.
    """
    for short in [name for name, mode in grouped if mode == "SUBWAY" and (name, "TRAM") in grouped]:
        subway, tram = grouped[(short, "SUBWAY")], grouped[(short, "TRAM")]
        tram_stops = {s for p in tram for s in p}
        for part in clusters(subway):
            if any(s in tram_stops for p in part for s in p):
                tram.update(part)
                for p in part:
                    del subway[p]
        if not subway:
            del grouped[(short, "SUBWAY")]


def rail_key(mode):
    """U-Bahn und Straßenbahn gelten beim Wiederfinden einer Linie als gleich (gtfs.de wechselt gelegentlich)."""
    return "TRAM" if mode == "SUBWAY" else mode


def sort_key(line):
    digits = "".join(c for c in line["name"] if c.isdigit())
    return (MODE_ORDER[line["mode"]], int(digits) if digits else 99999, line["name"], line["place"])


def previous_lines(path):
    """(mode, name, place) -> Linie aus der bisherigen Regionsdatei, mit Haltnamen statt Indizes."""
    if not os.path.exists(path):
        return {}
    with open(path, encoding="utf-8") as f:
        old = json.load(f)
    # Linien mit Farbe zuletzt: Sie gewinnen, falls U-Bahn und Straßenbahn gleich heißen
    return {(rail_key(l["mode"]), l["name"], l.get("place", "")): l
            for l in sorted(old["lines"], key=lambda l: bool(l.get("color")))}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--gtfs-dir", required=True, help="entpackte gtfs.de-Daten (latest.zip)")
    ap.add_argument("--work-dir", required=True, help="Zwischendateien (DuckDB, ZHV)")
    ap.add_argument("--out-dir", default="app/src/main/assets/regions")
    ap.add_argument("--report", default="docs/regionen-entwurf.md")
    ap.add_argument("--label", default="", help="Stand der Daten, z. B. 14.12.2026")
    args = ap.parse_args()

    data = R.Data(args.gtfs_dir, args.work_dir)
    R.report(data, args.report, args.label or args.gtfs_dir)
    con = data.con
    stations = {sid: (n, float(lat), float(lon)) for sid, n, lat, lon in con.execute(
        "select stop_id, stop_name, stop_lat, stop_lon from stops where coalesce(parent_station, '') = ''").fetchall()}
    station_name = {sid: v[0] for sid, v in stations.items()}
    log("Haltfolgen …")
    patterns = route_patterns(con)
    os.makedirs(args.out_dir, exist_ok=True)
    generated = time.strftime("%Y-%m-%d")

    by_region = collections.defaultdict(list)
    for route_id, (short, mode, agency, hits) in data.routes.items():
        for rid in hits:
            by_region[rid].append(route_id)

    index = []
    for region in data.regions:
        rid = region["id"]
        kreise = set(region["kreise"])
        # Gleiche Nummer und Verkehrsmittel zusammenfassen (mehrere route_ids, Teilbetreiber), dann räumlich trennen
        grouped = collections.defaultdict(collections.Counter)
        for route_id in by_region.get(rid, []):
            short, mode, _, _ = data.routes[route_id]
            grouped[(short, mode)].update(patterns.get(route_id, {}))
        merge_rail_modes(grouped)
        previous = previous_lines(os.path.join(args.out_dir, f"{rid}.json"))
        stop_index, stop_list, lines = {}, [], []

        def idx(sid):
            if sid not in stop_index:
                n, lat, lon = stations[sid]
                stop_index[sid] = len(stop_list)
                stop_list.append([n, round(lat, 5), round(lon, 5)])
            return stop_index[sid]

        for (short, mode), counter in sorted(grouped.items()):
            for part in sorted(clusters(counter), key=lambda c: min(c)):
                # Teile, die nicht in der Region halten (anderes Gebiet mit gleicher Nummer), weglassen
                inside = sum(1 for p in part for s in p if data.kreis_of.get(s) in kreise)
                if inside == 0:
                    continue
                directions = []
                for pattern in two_directions(part, station_name):
                    directions.append({"headsign": station_name[pattern[-1]], "stops": [idx(s) for s in pattern]})
                towns = collections.Counter(town(station_name[s]) for p in part for s in p)
                place = min(towns.items(), key=lambda tn: (-tn[1], tn[0]))[0]
                line = {"name": short, "mode": mode, "place": place, "directions": directions}
                old = previous.get((rail_key(mode), short, line["place"]))
                if old:
                    if old.get("color"):
                        line["color"], line["textColor"] = old["color"], old.get("textColor")
                    shapes = {d["headsign"]: d.get("shape") for d in old["directions"]}
                    for d in directions:
                        if shapes.get(d["headsign"]):
                            d["shape"] = shapes[d["headsign"]]
                lines.append(line)
        lines.sort(key=sort_key)
        # Mittelpunkt der Region (Median der Halte in ihren Kreisen), z. B. für die Karte ohne Standort
        inside_stops = [stop_list[i] for sid, i in stop_index.items() if data.kreis_of.get(sid) in kreise] or stop_list
        lats = sorted(s[1] for s in inside_stops)
        lons = sorted(s[2] for s in inside_stops)
        out = {"id": rid, "name": region["name"], "generated": generated,
               "source": "GTFS für Deutschland (gtfs.de), DELFI e.V., CC BY 4.0",
               "stops": stop_list, "lines": lines}
        path = os.path.join(args.out_dir, f"{rid}.json")
        with open(path, "w", encoding="utf-8") as f:
            json.dump(out, f, ensure_ascii=False, separators=(",", ":"))
        entry = {"id": rid, "name": region["name"], "land": region["land"], "fallback": bool(region.get("fallback")),
                 "lines": len(lines), "bytes": os.path.getsize(path)}
        if lats:
            entry["center"] = [round(lats[len(lats) // 2], 4), round(lons[len(lons) // 2], 4)]
        index.append(entry)
        log(f"{rid}: {len(lines)} Linien, {len(stop_list)} Halte, {os.path.getsize(path) // 1024} KB")

    index.sort(key=lambda e: (e["land"], e["fallback"], e["name"]))
    with open(os.path.join(args.out_dir, "index.json"), "w", encoding="utf-8") as f:
        json.dump({"generated": generated, "regions": index}, f, ensure_ascii=False, indent=1)
    total = sum(e["bytes"] for e in index)
    log(f"{len(index)} Regionen, zusammen {total // 1024 // 1024} MB")
    # Haltestellen für die Karte „Ziel wählen“ aus denselben Daten
    build_stops.build(args.out_dir, os.path.join(os.path.dirname(os.path.normpath(args.out_dir)), "stops"))


if __name__ == "__main__":
    main()
