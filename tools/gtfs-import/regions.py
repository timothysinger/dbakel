#!/usr/bin/env python3
"""
Regionen der App: ordnet alle Linien aus gtfs.de den Regionen aus regions.json zu.
Als Skript aufgerufen schreibt es einen Bericht (docs/regionen-entwurf.md); import_regions.py nutzt es als Bibliothek.

Kreis einer Haltestelle: aus dem Zentralen Haltestellenverzeichnis (ZHV, DELFI e.V.) über die nächste ZHV-Haltestelle;
deren DHID (z. B. de:05315:11111) enthält den Kreisschlüssel. gtfs.de selbst hat nur gekürzte Haltestellen-IDs.
ZHV als JSON: npm-Paket zhv-json (Stand 2021, MIT), Kreisnamen: npm-Paket landkreise-deutschland (Destatis, CC BY 4.0).

Zuordnung einer Linie: Bus, Straßen-/Stadtbahn und U-Bahn gehören zu einer Region, wenn mindestens zwei ihrer Halte
(bei kürzeren Linien alle) in Kreisen der Region liegen; Züge (S-Bahn, RE, RB …) schon mit einem Halt.
Kreise, die in keiner Region stehen, werden je eine eigene Region („Landkreis …“). Fernverkehr und Ausland fehlen.

Aufruf (aus dem Repository-Wurzelverzeichnis):
    pip install duckdb
    python3 tools/gtfs-import/regions.py --gtfs-dir /pfad/zu/gtfs --work-dir /tmp/regionen --label 14.12.2026
"""
import argparse
import collections
import csv
import io
import json
import math
import os
import re
import tarfile
import urllib.request

import duckdb

HERE = os.path.dirname(os.path.abspath(__file__))
ZHV_URL = "https://registry.npmjs.org/zhv-json/-/zhv-json-1.0.1.tgz"
DISTRICTS_URL = "https://registry.npmjs.org/landkreise-deutschland/-/landkreise-deutschland-3.0.0.tgz"
MAX_MATCH_M = 1500

LAND = {"01": "SH", "02": "HH", "03": "NI", "04": "HB", "05": "NW", "06": "HE", "07": "RP", "08": "BW",
        "09": "BY", "10": "SL", "11": "BE", "12": "BB", "13": "MV", "14": "SN", "15": "ST", "16": "TH"}

# Fernverkehr und Nachtzüge: gehören in keine Region (in der Suche ohnehin standardmäßig aus)
LONG_DISTANCE = re.compile(r"^(ICE|IC|EC|ECE|EN|NJ|RJ|RJX|TGV|FLX|ES|EST|THA|D|CNL|Nachtzug)\b")
LONG_DISTANCE_AGENCIES = {"DB Fernverkehr AG", "DB Fernverkehr (Codesharing)", "Flixbus", "Flixtrain", "EUROSTAR",
                          "European Sleeper", "WESTbahn", "LEO Express", "Nachtzug", "SNCF", "Trenitalia", "PKP Intercity"}


def file_from_npm(url, member, work):
    """Lädt eine Datei aus einem npm-Paket (einmal, danach aus dem Arbeitsverzeichnis)."""
    target = os.path.join(work, os.path.basename(member))
    if not os.path.exists(target):
        print(f"Lade {url} …")
        data = urllib.request.urlopen(url, timeout=300).read()
        with tarfile.open(fileobj=io.BytesIO(data)) as tar:
            with open(target, "wb") as f:
                f.write(tar.extractfile(member).read())
    return target


def kreis_names(path):
    names = {}
    with open(path, encoding="utf-8") as f:
        for r in csv.DictReader(f, delimiter=";"):
            name = r["name"].split(",")[0]
            names[r["AGS"]] = name + (" (Stadt)" if "Kreisfreie" in r["type"] else "")
    return names


def mode_of(route_type, short_name, agency):
    t = int(route_type)
    if agency in LONG_DISTANCE_AGENCIES or (t in (2, 100, 101, 102) and LONG_DISTANCE.match(short_name or "")):
        return None
    if t in (0, 5, 6, 7, 900) or 1300 <= t < 1500:  # auch Schwebe-, Seil- und Standseilbahnen
        return "TRAM"
    if t in (1, 400):
        return "SUBWAY"
    if t in (3, 700) or 700 <= t < 800:
        return "BUS"
    if t == 4 or t == 1200:
        return "FERRY"
    if t == 2 or 100 <= t < 200:
        return "SUBURBAN" if re.match(r"^S\s?\d", short_name or "") else "REGIONAL"
    return None


def station_kreise(con, zhv_path, aliases):
    """station_id -> Kreisschlüssel über die nächste ZHV-Haltestelle (Raster ~2 km)."""
    with open(zhv_path, encoding="utf-8") as f:
        zhv = json.load(f)
    grid = collections.defaultdict(list)
    for dhid, v in zhv.items():
        c = v.get("c")
        parts = dhid.split(":")
        if not c or c[0] is None or len(parts) < 2 or not (47 < c[0] < 55.5):
            continue
        kreis = aliases.get(parts[1], parts[1])
        grid[(round(c[0] * 50), round(c[1] * 30))].append((c[0], c[1], kreis))
    stations = con.execute("""
        select stop_id, cast(stop_lat as double), cast(stop_lon as double) from stops
        where stop_id in (select station_id from route_station)""").fetchall()
    result = {}
    for sid, lat, lon in stations:
        gi, gj = round(lat * 50), round(lon * 30)
        best = None
        for di in (-1, 0, 1):
            for dj in (-1, 0, 1):
                for a, b, k in grid.get((gi + di, gj + dj), ()):
                    d = (a - lat) ** 2 + ((b - lon) * math.cos(math.radians(lat))) ** 2
                    if best is None or d < best[0]:
                        best = (d, k)
        if best and math.sqrt(best[0]) * 111_000 <= MAX_MATCH_M:
            result[sid] = best[1]
    return result


def load_gtfs(con, gtfs):
    for t in ["agency", "routes", "trips", "stops"]:
        con.execute(f"create or replace table {t} as select * from read_csv('{gtfs}/{t}.txt', all_varchar=true, header=true)")
    con.execute(f"""create or replace table stop_times as
        select trip_id, stop_id, stop_sequence from read_csv('{gtfs}/stop_times.txt', all_varchar=true, header=true)""")
    con.execute("create or replace table station as select stop_id, coalesce(nullif(parent_station, ''), stop_id) station_id from stops")
    con.execute("""create or replace table route_station as
        select distinct t.route_id, s.station_id from stop_times st join trips t using (trip_id) join station s using (stop_id)""")


def build_regions(config, names, kreis_of):
    """Regionen aus regions.json plus je eine Region für Kreise ohne Verbund."""
    regions = [dict(r) for r in config["regions"]]
    used = {k for r in regions for k in r["kreise"]}
    seen = set(kreis_of.values())
    # Kreise ohne Verbund: eigene Region; kreisfreie Stadt mit dem gleichnamigen Landkreis bzw. laut fallback_groups
    group_of = {}
    for group in config.get("fallback_groups", []):
        for k in group:
            group_of[k] = group[0]
    free = sorted(k for k in seen if k not in used and k in names)
    by_name = {names[k]: k for k in free}
    for k in free:
        city = names[k].removesuffix(" (Stadt)")
        if names[k].endswith(" (Stadt)") and city in by_name and k not in group_of:
            group_of[k] = by_name[city]
    fallback = collections.defaultdict(list)
    for k in free:
        fallback[group_of.get(k, k)].append(k)
    for main_kreis, members in fallback.items():
        regions.append({"id": f"kreis-{main_kreis}", "name": names[main_kreis].removesuffix(" (Stadt)"),
                        "land": LAND.get(main_kreis[:2], "?"), "kreise": sorted(members), "fallback": True})
    return regions


class Data:
    """gtfs.de geladen, Halte mit Kreis, Regionen und Linien (route_id) mit Verkehrsmittel und Regionen."""

    def __init__(self, gtfs_dir, work_dir):
        os.makedirs(work_dir, exist_ok=True)
        with open(os.path.join(HERE, "regions.json"), encoding="utf-8") as f:
            self.config = json.load(f)
        self.kreis_names = kreis_names(file_from_npm(DISTRICTS_URL, "package/data/districts.csv", work_dir))
        zhv = file_from_npm(ZHV_URL, "package/refineddata/stations.json", work_dir)
        self.con = duckdb.connect(os.path.join(work_dir, "gtfs.duckdb"))
        load_gtfs(self.con, gtfs_dir)
        self.kreis_of = station_kreise(self.con, zhv, self.config.get("aliases", {}))
        self.regions = build_regions(self.config, self.kreis_names, self.kreis_of)
        region_of_kreis = collections.defaultdict(list)
        for r in self.regions:
            for k in r["kreise"]:
                region_of_kreis[k].append(r["id"])

        rows = self.con.execute("""
            select r.route_id, r.route_short_name, r.route_type, a.agency_name, list(rs.station_id)
            from routes r join agency a using (agency_id) join route_station rs using (route_id)
            group by all order by r.route_id""").fetchall()
        self.routes = {}  # route_id -> (short, mode, agency, [region ids])
        self.skipped = 0
        self.unassigned = 0
        for route_id, short, rtype, agency, stations in rows:
            mode = mode_of(rtype, short, agency)
            if mode is None or not (short or "").strip():
                self.skipped += 1
                continue
            per_region = collections.Counter()
            for s in stations:
                for rid in region_of_kreis.get(self.kreis_of.get(s), ()):
                    per_region[rid] += 1
            need = 1 if mode in ("SUBURBAN", "REGIONAL") else min(2, len(stations))
            hits = sorted(rid for rid, n in per_region.items() if n >= need)
            if not hits:
                self.unassigned += 1
            self.routes[route_id] = (short.strip(), mode, agency, hits)


def report(data, out_path, source_label):
    lines = collections.defaultdict(lambda: collections.defaultdict(set))  # region -> mode -> {agency|name}
    for short, mode, agency, hits in data.routes.values():
        for rid in hits:
            lines[rid][mode].add(f"{agency}|{short}")
    names = data.kreis_names
    out = ["# Regionen – Entwurf", "",
           f"Quelle: gtfs.de ({source_label}), Kreise über das ZHV. Linien je Region nach Verkehrsmittel; "
           "eine Linie kann in mehreren Regionen stehen. ⚠ = Kreis unsicher zugeordnet, bitte prüfen.", "",
           f"Halte mit Kreis: {len(data.kreis_of)} · Linien ohne Region: {data.unassigned} · "
           f"ausgelassen (Fernverkehr, Sonstiges): {data.skipped}", ""]
    modes = ["SUBWAY", "TRAM", "SUBURBAN", "REGIONAL", "BUS", "FERRY"]
    header = "| Region | Kreise | U-Bahn | Tram/Stadtbahn | S-Bahn | RE/RB | Bus | Fähre | gesamt |"
    for fallback in (False, True):
        out += ["", "## Kreise ohne Verbund (eigene Region)" if fallback else "## Verbünde", "", header,
                "|---|---|--:|--:|--:|--:|--:|--:|--:|"]
        for r in sorted((r for r in data.regions if bool(r.get("fallback")) == fallback), key=lambda r: (r["land"], r["name"])):
            m = lines[r["id"]]
            unsure = set(r.get("unsicher", []))
            kreise = ", ".join(("⚠ " if k in unsure else "") + names.get(k, k) for k in r["kreise"])
            counts = [len(m[x]) for x in modes]
            out.append(f"| {r['name']} ({r['land']}) | {kreise} | " + " | ".join(str(c or "") for c in counts)
                       + f" | {sum(counts)} |")
    with open(out_path, "w", encoding="utf-8") as f:
        f.write("\n".join(out) + "\n")


def main():
    ap = argparse.ArgumentParser(description="Bericht: Linien je Region")
    ap.add_argument("--gtfs-dir", required=True, help="entpackte gtfs.de-Daten (latest.zip)")
    ap.add_argument("--work-dir", required=True, help="Zwischendateien (DuckDB, ZHV)")
    ap.add_argument("--label", default="", help="Stand der Daten für den Bericht, z. B. 14.12.2026")
    ap.add_argument("--out", default="docs/regionen-entwurf.md")
    args = ap.parse_args()
    data = Data(args.gtfs_dir, args.work_dir)
    report(data, args.out, args.label or args.gtfs_dir)
    print(f"{len(data.regions)} Regionen, davon {sum(1 for r in data.regions if r.get('fallback'))} "
          f"Kreise ohne Verbund → {args.out}")


if __name__ == "__main__":
    main()
