#!/usr/bin/env python3
"""
Tests für die Plausibilitätsprüfung und das Zusammenfassen von Linien, ohne Fahrplandaten.

Aufruf (aus dem Repository-Wurzelverzeichnis; braucht duckdb wie der Import):
    python3 tools/gtfs-import/test_import.py
"""
import collections
import copy
import json
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import check_regions as C  # noqa: E402
import import_regions as I  # noqa: E402


def line(name, mode="BUS", **extra):
    return {"name": name, "mode": mode, "place": "A", "directions": [{"headsign": "B", "stops": [0, 1]}], **extra}


def region(buses, trams=0):
    trams = [line(str(i), "TRAM", color="#E1081C", textColor="#FFFFFF") for i in range(trams)]
    for tram in trams:
        tram["directions"][0]["shape"] = "abc"
    return {"stops": [[f"Halt {i}", 50.0, 7.0] for i in range(100)], "lines": trams + [line(str(i)) for i in range(buses)]}


class CheckTest(unittest.TestCase):
    def setUp(self):
        self.old = {"vrs": region(100, trams=10), "klein": region(12), "gross": region(1000)}
        self.new = copy.deepcopy(self.old)

    def write(self, regions):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        os.makedirs(os.path.join(tmp.name, "regions"))
        os.makedirs(os.path.join(tmp.name, "stops", "bus"))
        index = [{"id": rid, "name": rid.upper(), "lines": len(r["lines"])} for rid, r in regions.items()]
        files = {"regions/index.json": {"regions": index}, "stops/rail.json": {"stops": [1] * 50},
                 "stops/bus/1_1.json": {"stops": [1] * 50}, **{f"regions/{rid}.json": r for rid, r in regions.items()}}
        for name, content in files.items():
            with open(os.path.join(tmp.name, name), "w", encoding="utf-8") as f:
                json.dump(content, f)
        return tmp.name

    def check(self):
        return C.compare(C.Assets(self.write(self.old)), C.Assets(self.write(self.new)))

    def assertFails(self, text):
        errors, _ = self.check()
        self.assertTrue(any(text in e for e in errors), errors)

    def test_unveraendert(self):
        self.assertEqual(([], []), self.check())

    def test_region_verliert_die_meisten_linien(self):
        self.new["vrs"]["lines"] = self.new["vrs"]["lines"][:40]
        self.assertFails("VRS (`vrs`): Linien 110 → 40 (−64 %)")

    def test_mittlerer_rueckgang_ist_nur_ein_hinweis(self):
        self.new["vrs"]["lines"] = self.new["vrs"]["lines"][:88]
        errors, warnings = self.check()
        self.assertEqual([], errors)
        self.assertEqual(["VRS (`vrs`): Linien 110 → 88 (−20 %)"], warnings)

    def test_einzelne_linien_kleiner_regionen_sind_kein_fehler(self):
        self.new["klein"]["lines"] = self.new["klein"]["lines"][:7]
        self.assertEqual([], self.check()[0])

    def test_leere_oder_fehlende_region(self):
        self.new["klein"]["lines"] = []
        self.assertFails("KLEIN (`klein`): Linien 12 → 0")
        del self.new["klein"]
        self.assertFails("KLEIN (`klein`): Region fehlt")

    def test_stadtbahn_verschwindet_trotz_vieler_busse(self):
        self.new["vrs"]["lines"] = self.new["vrs"]["lines"][10:] + [line(f"N{i}") for i in range(10)]
        self.assertFails("Stadt-/U-Bahn 10 → 0")

    def test_strassenbahn_wird_zur_u_bahn(self):
        for l in self.new["vrs"]["lines"][:10]:
            l["mode"] = "SUBWAY"
        self.assertEqual(([], []), self.check())

    def test_farben_und_verlaeufe_gehen_verloren(self):
        for l in self.new["vrs"]["lines"][:2]:
            del l["color"], l["directions"][0]["shape"]
        self.assertFails("Farben 10 → 8")
        self.assertFails("Verläufe 10 → 8")

    def test_geaenderte_haltfolge_mit_altem_verlauf(self):
        self.new["vrs"]["lines"][3]["directions"][0]["stops"] = [0, 2, 1]
        errors, warnings = self.check()
        self.assertEqual([], errors)
        self.assertIn("Linie 3", warnings[0])

    def test_deutschlandweit_viel_mehr_linien(self):
        self.new["gross"]["lines"] += [line(f"N{i}") for i in range(300)]
        self.assertFails("Deutschland: Linien 1122 → 1422")

    def test_unbekannter_halt(self):
        self.new["klein"]["lines"][0]["directions"][0]["stops"] = [0, 500]
        self.assertFails("unbekannten Halt")


class MergeTest(unittest.TestCase):
    def test_doppelte_linie_mit_gemeinsamen_halten_wird_eine(self):
        grouped = {("16", "TRAM"): collections.Counter({("a", "b", "c"): 9}), ("16", "SUBWAY"): collections.Counter({("b", "c"): 2})}
        I.merge_rail_modes(grouped)
        self.assertEqual({("16", "TRAM"): {("a", "b", "c"): 9, ("b", "c"): 2}}, grouped)

    def test_gleiche_nummer_in_anderer_stadt_bleibt_getrennt(self):
        grouped = {("1", "TRAM"): collections.Counter({("a", "b"): 9}), ("1", "SUBWAY"): collections.Counter({("x", "y"): 2})}
        expected = copy.deepcopy(grouped)
        I.merge_rail_modes(grouped)
        self.assertEqual(expected, grouped)


if __name__ == "__main__":
    unittest.main()
