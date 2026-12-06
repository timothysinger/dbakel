#!/usr/bin/env python3
"""
Ergänzt app/src/main/assets/lines.json um die Streckenverläufe (Feld "shape" je Richtung).

Die Fahrplandaten von gtfs.de enthalten keine shapes.txt. Für jede Linie und Richtung sucht das Skript
deshalb bei Transitous eine typische Fahrt (nächster Werktag, 10 Uhr) und übernimmt deren Verlauf,
vereinfacht (Douglas-Peucker, ca. 5 m) und als Google-Polyline mit Genauigkeit 5 gespeichert.

Aufruf (aus dem Repository-Wurzelverzeichnis), nach import_lines.py:
    python3 tools/gtfs-import/fetch_shapes.py [--only-missing]
Mit --only-missing bleiben vorhandene Verläufe erhalten. Richtungen ohne passende Fahrt behalten keinen Verlauf; die App verbindet dort die Halte geradlinig.
"""
import datetime
import json
import math
import sys
import time
import urllib.parse
import urllib.request
import zoneinfo

TRANSITOUS = "https://api.transitous.org"
USER_AGENT = "CologneNavigator/0.1.0 (line import; +https://github.com/timothysinger/cologne-navigator; timsinger@gmx.net)"
LINES_FILE = "app/src/main/assets/lines.json"
PAUSE_S = 0.25
SIMPLIFY_M = 5.0

MODES = {
    "TRAM": {"TRAM", "SUBWAY"},
    "SUBURBAN": {"SUBURBAN", "RAIL", "REGIONAL_RAIL"},
    "BUS": {"BUS", "COACH"},
}


def get(path, **params):
    url = f"{TRANSITOUS}{path}?{urllib.parse.urlencode(params)}"
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    for attempt in range(3):
        try:
            with urllib.request.urlopen(req, timeout=30) as resp:
                time.sleep(PAUSE_S)
                return json.load(resp)
        except Exception as e:  # noqa: BLE001 – Netzwerkfehler: kurz warten, erneut versuchen
            if attempt == 2:
                print(f"  Fehler {path}: {e}", file=sys.stderr)
                return None
            time.sleep(2 * (attempt + 1))


def decode(points, precision):
    factor = 10 ** precision
    coords, index, lat, lon = [], 0, 0, 0
    while index < len(points):
        for is_lon in (False, True):
            shift, result = 0, 0
            while True:
                b = ord(points[index]) - 63
                index += 1
                result |= (b & 0x1F) << shift
                shift += 5
                if b < 0x20:
                    break
            delta = ~(result >> 1) if result & 1 else result >> 1
            if is_lon:
                lon += delta
            else:
                lat += delta
        coords.append((lat / factor, lon / factor))
    return coords


def encode(coords, precision=5):
    factor = 10 ** precision
    out, prev_lat, prev_lon = [], 0, 0
    for lat, lon in coords:
        ilat, ilon = round(lat * factor), round(lon * factor)
        for delta in (ilat - prev_lat, ilon - prev_lon):
            v = ~(delta << 1) if delta < 0 else delta << 1
            while v >= 0x20:
                out.append(chr((0x20 | (v & 0x1F)) + 63))
                v >>= 5
            out.append(chr(v + 63))
        prev_lat, prev_lon = ilat, ilon
    return "".join(out)


def meters(a, b):
    lat = math.radians((a[0] + b[0]) / 2)
    dx = math.radians(b[1] - a[1]) * math.cos(lat) * 6371000
    dy = math.radians(b[0] - a[0]) * 6371000
    return math.hypot(dx, dy)


def point_line_distance(p, a, b):
    """Abstand von p zur Strecke a–b in Metern (lokal eben genähert)."""
    lat = math.radians(a[0])
    def xy(q):
        return (math.radians(q[1]) * math.cos(lat) * 6371000, math.radians(q[0]) * 6371000)
    (px, py), (ax, ay), (bx, by) = xy(p), xy(a), xy(b)
    dx, dy = bx - ax, by - ay
    if dx == dy == 0:
        return math.hypot(px - ax, py - ay)
    t = max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)))
    return math.hypot(px - (ax + t * dx), py - (ay + t * dy))


def simplify(coords, tolerance):
    if len(coords) < 3:
        return coords
    keep = [False] * len(coords)
    keep[0] = keep[-1] = True
    stack = [(0, len(coords) - 1)]
    while stack:
        start, end = stack.pop()
        best, index = 0.0, None
        for i in range(start + 1, end):
            d = point_line_distance(coords[i], coords[start], coords[end])
            if d > best:
                best, index = d, i
        if index is not None and best > tolerance:
            keep[index] = True
            stack += [(start, index), (index, end)]
    return [c for c, k in zip(coords, keep) if k]


def in_order_matches(wanted, trip_names):
    """Wie viele Namen aus [wanted] in derselben Reihenfolge in [trip_names] vorkommen (gierig)."""
    pos, count = 0, 0
    for name in wanted:
        try:
            pos = trip_names.index(name, pos) + 1
            count += 1
        except ValueError:
            continue
    return count


def query_time():
    """Nächster Werktag 10:00 Kölner Zeit, als UTC-Zeitstempel."""
    tz = zoneinfo.ZoneInfo("Europe/Berlin")
    day = datetime.datetime.now(tz).date() + datetime.timedelta(days=1)
    while day.weekday() >= 5:
        day += datetime.timedelta(days=1)
    local = datetime.datetime.combine(day, datetime.time(10, 0), tz)
    return local.astimezone(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def resolve_stop(stop):
    found = get("/api/v1/reverse-geocode", place=f"{stop['lat']},{stop['lon']}", type="STOP") or []
    same = [s for s in found if s.get("name") == stop["name"]]
    best = same or sorted(found, key=lambda s: meters((s["lat"], s["lon"]), (stop["lat"], stop["lon"])))
    for s in best:
        if meters((s["lat"], s["lon"]), (stop["lat"], stop["lon"])) < 400:
            return s["id"]
    return None


def trip_shape(line, direction, when):
    names = [s["name"] for s in direction["stops"]]
    modes = MODES.get(line["mode"], set())
    best = None  # (score, coords)
    tried = set()
    for stop in direction["stops"][:3]:
        stop_id = resolve_stop(stop)
        if not stop_id:
            continue
        times = (get("/api/v5/stoptimes", stopId=stop_id, n=80, time=when) or {}).get("stopTimes", [])
        candidates = [
            t for t in times
            if (t.get("displayName") or t.get("routeShortName")) == line["name"] and t.get("mode") in modes
        ]
        # Fahrten zur Endhaltestelle dieser Richtung zuerst
        candidates.sort(key=lambda t: t.get("headsign") != direction["headsign"])
        for t in candidates:
            if t["tripId"] in tried or len(tried) >= 6:
                continue
            tried.add(t["tripId"])
            trip = get("/api/v5/trip", tripId=t["tripId"])
            if not trip:
                continue
            legs = [l for l in trip.get("legs", []) if l.get("legGeometry")]
            if not legs:
                continue
            leg = legs[0]
            trip_names = [leg["from"]["name"]] + [s["name"] for s in leg.get("intermediateStops", [])] + [leg["to"]["name"]]
            # Gleiche Richtung: Halte der Richtung der Reihe nach in der Fahrt wiederfinden (Schleifen erlaubt);
            # Bewertung = Anzahl so gefundener Halte
            score = in_order_matches(names, trip_names)
            if score < max(2, len(names) // 2):
                continue
            coords = decode(leg["legGeometry"]["points"], leg["legGeometry"].get("precision", 6))
            if best is None or score > best[0]:
                best = (score, coords)
            if score >= len(names):
                return best[1]
        if best and best[0] >= len(names) * 0.8:
            break
    return best[1] if best else None


def main():
    only_missing = "--only-missing" in sys.argv
    with open(LINES_FILE, encoding="utf-8") as f:
        data = json.load(f)
    when = query_time()
    print(f"Fahrten am {when} (UTC)")
    missing = []
    for line in data["lines"]:
        for direction in line["directions"]:
            if only_missing and direction.get("shape"):
                continue
            coords = trip_shape(line, direction, when)
            label = f"{line['mode']} {line['name']} → {direction['headsign']}"
            if coords:
                simple = simplify(coords, SIMPLIFY_M)
                direction["shape"] = encode(simple)
                print(f"{label}: {len(coords)} → {len(simple)} Punkte")
            else:
                direction.pop("shape", None)
                missing.append(label)
                print(f"{label}: kein Verlauf")
    data["shapes"] = f"Transitous, Fahrten am {when}"
    with open(LINES_FILE, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, separators=(",", ":"))
    print(f"Fertig. Ohne Verlauf: {len(missing)}")
    for m in missing:
        print("  " + m)


if __name__ == "__main__":
    main()
