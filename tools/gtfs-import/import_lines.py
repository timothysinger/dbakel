#!/usr/bin/env python3
"""
Erzeugt app/src/main/assets/lines.json: Linien in Köln mit Haltestellenfolge je Richtung.

Quelle: Fahrplandaten von GTFS für Deutschland (https://gtfs.de, DELFI e.V.), Lizenz CC BY 4.0.
Linienfarben: einmalig aus Transitous-Abfahrten an großen Kölner Haltestellen.

Aufruf (aus dem Repository-Wurzelverzeichnis):
    pip install duckdb
    python3 tools/gtfs-import/import_lines.py --gtfs-dir /pfad/zu/entpacktem/latest.zip-Inhalt
oder ohne --gtfs-dir: lädt https://download.gtfs.de/germany/free/latest.zip (~350 MB) herunter.
"""
import argparse
import collections
import json
import os
import sys
import tempfile
import time
import urllib.parse
import urllib.request
import zipfile

import duckdb

GTFS_URL = "https://download.gtfs.de/germany/free/latest.zip"
TRANSITOUS = "https://api.transitous.org"
USER_AGENT = "CologneNavigator/0.1.0 (line import; +https://github.com/timothysinger/cologne-navigator; timsinger@gmx.net)"

# Haltestellen, an denen fast alle Linien vorbeikommen: dort werden die Farben eingesammelt
COLOR_STOPS = [
    "Köln Neumarkt", "Köln Hbf", "Köln Ebertplatz", "Köln Barbarossaplatz", "Köln Heumarkt",
    "Köln Rudolfplatz", "Köln Friesenplatz", "Köln Messe/Deutz Bf", "Köln Deutz Technische Hochschule",
    "Köln Kalk Post", "Köln Ehrenfeld Bf", "Köln Mülheim Wiener Platz", "Köln Chorweiler",
    "Köln Sülzgürtel", "Köln Universität", "Köln Poststr.", "Köln Reichenspergerplatz",
    "Köln Weiden Zentrum", "Köln Porz Markt", "Köln Nippes Florastr.", "Köln Ostheim",
    "Köln Bocklemünd", "Köln Dellbrück Hauptstr.", "Köln Klettenbergpark", "Köln Zollstock Südfriedhof",
    "Köln Longerich", "Köln Bayenthal Schönhauser Str.", "Köln Merheim", "Köln Höhenberg Frankfurter Str.",
    "Köln Lindenthal Dürener Str./Gürtel", "Köln Bickendorf", "Köln Junkersdorf", "Köln Rodenkirchen Bf",
    "Köln Holweide Vischeringstr.", "Köln Bilderstöckchen", "Köln Niehl Sebastianstr.", "Köln Weidenpesch Neusser Str./Gürtel",
    "Köln Ehrenfeld Venloer Str./Gürtel", "Köln West Bf", "Köln Süd Bf", "Köln Worringen Bf", "Köln Frankfurter Str.",
]


def log(*a):
    print(*a, file=sys.stderr, flush=True)


def http_json(path, params):
    url = f"{TRANSITOUS}{path}?{urllib.parse.urlencode(params)}"
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.load(r)


def fetch_colors():
    """Linienname -> (Farbe, Textfarbe) für Stadtbahn, Bus und S-Bahn der Region."""
    colors = {}
    for name in COLOR_STOPS:
        try:
            matches = http_json("/api/v1/geocode", {"text": name, "type": "STOP", "place": "50.9413,6.9583", "placeBias": 5})
            stop = next((m for m in matches if m["name"] == name), matches[0] if matches else None)
            if not stop:
                continue
            st = http_json("/api/v5/stoptimes", {"stopId": stop["id"], "n": 200})
            for x in st.get("stopTimes", []):
                key = (x.get("routeShortName") or "", x["mode"])
                if x.get("routeColor") and key not in colors:
                    colors[key] = ("#" + x["routeColor"].upper(), "#" + (x.get("routeTextColor") or "FFFFFF").upper())
        except Exception as e:  # Farben sind optional
            log(f"  Farben an {name} nicht geladen: {e}")
        time.sleep(0.5)  # Transitous schonen
    log(f"Farben für {len(colors)} Linien")
    return colors


def fetch_missing_colors(lines, colors):
    """Zweiter Durchgang: für Linien ohne Farbe die Abfahrten an einem Halt in der Mitte ihres Weges abfragen."""
    found = 0
    for line in lines:
        key = (line["name"], line["mode"])
        if key in colors or not line["directions"]:
            continue
        stops = line["directions"][0]["stops"]
        middle = stops[len(stops) // 2]
        try:
            matches = http_json("/api/v1/reverse-geocode", {"place": f'{middle["lat"]},{middle["lon"]}', "type": "STOP"})
            stop = next((m for m in matches if m["name"] == middle["name"]), matches[0] if matches else None)
            if stop:
                st = http_json("/api/v5/stoptimes", {"stopId": stop["id"], "n": 100})
                for x in st.get("stopTimes", []):
                    k = (x.get("routeShortName") or "", x["mode"])
                    if x.get("routeColor") and k not in colors:
                        colors[k] = ("#" + x["routeColor"].upper(), "#" + (x.get("routeTextColor") or "FFFFFF").upper())
                if key in colors:
                    found += 1
        except Exception as e:
            log(f"  Farbe für {line['name']} nicht geladen: {e}")
        time.sleep(0.5)
    log(f"Zweiter Durchgang: {found} weitere Farben")


def ensure_gtfs(gtfs_dir):
    if gtfs_dir:
        return gtfs_dir
    tmp = tempfile.mkdtemp(prefix="gtfs-")
    zip_path = os.path.join(tmp, "latest.zip")
    log(f"Lade {GTFS_URL} …")
    urllib.request.urlretrieve(GTFS_URL, zip_path)
    with zipfile.ZipFile(zip_path) as z:
        z.extractall(tmp)
    return tmp


def load(con, gtfs_dir):
    for t in ["agency", "routes", "trips", "stops", "stop_times"]:
        con.execute(
            f"create or replace table {t} as select * from read_csv('{os.path.join(gtfs_dir, t + '.txt')}', header=true, all_varchar=true)"
        )


def select_routes(con):
    """Stadtbahn und Bus des VRS sowie S-Bahn mit mindestens einem Halt in Köln."""
    con.execute("""
        create or replace table station as
        select s.stop_id,
               coalesce(nullif(s.parent_station, ''), s.stop_id) as station_id
        from stops s""")
    con.execute("""
        create or replace table station_info as
        select stop_id as station_id, stop_name as name,
               cast(stop_lat as double) as lat, cast(stop_lon as double) as lon
        from stops where coalesce(parent_station, '') = ''""")
    con.execute("""
        create or replace table koeln_stops as
        select stop_id from stops where stop_name like 'Köln %'""")
    return con.execute("""
        select distinct r.route_id, r.route_short_name,
               case when r.route_type = '0' then 'TRAM' when r.route_type = '3' then 'BUS' else 'SUBURBAN' end as mode
        from routes r join agency a using (agency_id)
        where r.route_id in (
            select distinct t.route_id from stop_times st join koeln_stops using (stop_id) join trips t using (trip_id))
          and (
            (a.agency_name = 'Verkehrsverbund Rhein-Sieg' and r.route_type in ('0', '3'))
            or (r.route_type = '2' and regexp_matches(r.route_short_name, '^S[0-9]+$'))
          )
          and r.route_short_name <> ''
    """).fetchall()


def patterns_for(con, route_ids):
    """route_id -> Counter(tuple(station_id, …)) über alle Fahrten."""
    con.execute("create or replace table sel as select unnest(?) as route_id", [route_ids])
    rows = con.execute("""
        select t.route_id, st.trip_id, list(s.station_id order by cast(st.stop_sequence as int)) as seq
        from trips t join sel using (route_id)
        join stop_times st using (trip_id)
        join station s using (stop_id)
        group by t.route_id, st.trip_id
    """).fetchall()
    result = collections.defaultdict(collections.Counter)
    for route_id, _, seq in rows:
        # direkt aufeinanderfolgende gleiche Stationen (Steigwechsel) zusammenfassen
        clean = [s for i, s in enumerate(seq) if i == 0 or s != seq[i - 1]]
        if len(clean) >= 2:
            result[route_id][tuple(clean)] += 1
    return result


def main_variant(counter, candidates=None, share=0.25):
    """
    Unter den häufig gefahrenen Varianten (mindestens [share] der häufigsten) die längste.
    So gewinnt die volle Linie gegen häufige Kurzläufer (z. B. Linie 18 bis Reichenspergerplatz).
    """
    items = [(p, n) for p, n in counter.most_common() if candidates is None or p in candidates]
    if not items:
        return None
    top = items[0][1]
    frequent = [(p, n) for p, n in items if n >= share * top]
    return max(frequent, key=lambda pn: (len(pn[0]), pn[1]))[0]


def is_reverse(pattern, main, names):
    """
    Gegenrichtung, wenn die gemeinsamen Halte überwiegend rückwärts zur Hauptvariante liegen
    und genug Halte gemeinsam sind. Robust gegen einzelne abweichende Halte.
    """
    pos = {}
    for i, s in enumerate(main):
        pos.setdefault(names[s], i)
    shared = [pos[names[s]] for s in pattern if names[s] in pos]
    if len(shared) < max(2, 0.4 * len(main)):
        return False
    steps = list(zip(shared, shared[1:]))
    backwards = sum(1 for a, b in steps if b < a)
    return backwards >= 0.8 * len(steps)


def two_directions(counter, names):
    """Hauptvariante plus Hauptvariante in Gegenrichtung."""
    first = main_variant(counter)
    candidates = {p for p in counter if p != first and is_reverse(p, first, names)}
    second = main_variant(counter, candidates) if candidates else None
    return [first] + ([second] if second else [])


def sort_key(name):
    digits = "".join(c for c in name if c.isdigit())
    return (int(digits) if digits else 9999, name)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--gtfs-dir", help="Verzeichnis mit entpacktem GTFS (sonst Download)")
    ap.add_argument("--db", default=":memory:", help="DuckDB-Datei (zum Wiederverwenden)")
    ap.add_argument("--out", default="app/src/main/assets/lines.json")
    ap.add_argument("--no-colors", action="store_true", help="Farben nicht von Transitous laden")
    args = ap.parse_args()

    con = duckdb.connect(args.db)
    if not con.execute("select count(*) from information_schema.tables where table_name = 'stop_times'").fetchone()[0]:
        load(con, ensure_gtfs(args.gtfs_dir))
    routes = select_routes(con)
    log(f"{len(routes)} Linienvarianten (route_id) ausgewählt")
    names = {sid: (n, lat, lon) for sid, n, lat, lon in con.execute("select * from station_info").fetchall()}
    station_name = {sid: v[0] for sid, v in names.items()}
    pats = patterns_for(con, [r[0] for r in routes])
    colors = {} if args.no_colors else fetch_colors()

    # Mehrere route_ids mit gleichem Namen und Verkehrsmittel zusammenfassen (z. B. Teilbetreiber)
    grouped = collections.defaultdict(collections.Counter)
    for route_id, short, mode in routes:
        grouped[(short, mode)].update(pats.get(route_id, {}))

    lines = []
    for (short, mode), counter in grouped.items():
        if not counter:
            continue
        directions = []
        for pattern in two_directions(counter, station_name):
            stops = [{"name": names[s][0], "lat": round(names[s][1], 6), "lon": round(names[s][2], 6)} for s in pattern]
            directions.append({"headsign": stops[-1]["name"], "stops": stops})
        color, text = colors.get((short, mode), (None, None))
        lines.append({
            "name": short,
            "mode": mode,
            "color": color,
            "textColor": text,
            "directions": directions,
        })
    if not args.no_colors:
        fetch_missing_colors(lines, colors)
        for line in lines:
            if not line["color"]:
                line["color"], line["textColor"] = colors.get((line["name"], line["mode"]), (None, None))
    order = {"TRAM": 0, "SUBURBAN": 1, "BUS": 2}
    lines.sort(key=lambda l: (order[l["mode"]], sort_key(l["name"])))

    feed_date = time.strftime("%Y-%m-%d")
    out = {"source": "GTFS für Deutschland (gtfs.de), DELFI e.V.", "generated": feed_date, "lines": lines}
    os.makedirs(os.path.dirname(args.out), exist_ok=True)
    with open(args.out, "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, separators=(",", ":"))
    by_mode = collections.Counter(l["mode"] for l in lines)
    log(f"{len(lines)} Linien geschrieben nach {args.out} ({dict(by_mode)}), {os.path.getsize(args.out) // 1024} KB")


if __name__ == "__main__":
    main()
