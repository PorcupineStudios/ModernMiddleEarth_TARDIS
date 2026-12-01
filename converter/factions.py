"""
LOTR's factions (factions.json from the exporter) as faction data for the port:

  lotr/src/generated/resources/data/lotr_port/faction/<id>.json   colour, region, types, ranks, pledge rank, map
                                                                    area, control zones, default relations
  lang: faction.lotr_port.<id>, .entity, .subtitle, .rank.<rank> (and every other key LOTR has under the faction)
"""
import os

from assets import NS, write_json


def faction_id(code):
    return code.lower()


# How far past the edge of its land (the border map) each faction's word reaches, in map pixels of 128 blocks: kills
# there still count with it, fading out by this distance (lotr/docs/factions-npcs-races.md). Our own numbers, not
# LOTR's (LOTR faded 50 pixels round every faction's control zones, none for its isolationists): homebodies care little
# for the world outside, the Rangers roam the whole North, Sauron's eye sees far. Fixed-alignment factions have none.
INFLUENCE_RANGE = {
    "HOBBIT": 8, "BREE": 15, "RANGER_NORTH": 150, "BLUE_MOUNTAINS": 40, "HIGH_ELF": 60, "GUNDABAD": 50,
    "ANGMAR": 50, "WOOD_ELF": 30, "DOL_GULDUR": 50, "DALE": 35, "DURINS_FOLK": 45, "LOTHLORIEN": 20,
    "DUNLAND": 35, "ISENGARD": 60, "FANGORN": 5, "ROHAN": 50, "GONDOR": 60, "MORDOR": 80, "DORWINION": 25,
    "RHUDEL": 50, "NEAR_HARAD": 50, "MORWAITH": 35, "TAURETHRIM": 20, "HALF_TROLL": 40, "DARK_HUORN": 5,
    "RUFFIAN": 20,
}

# LOTR factions without a lang name (creatures and the faction-less)
INTERNAL_NAMES = {"DARK_HUORN": "Dark Huorns", "HOSTILE": "Hostile", "RUFFIAN": "Ruffians",
                  "UNALIGNED": "Unaligned"}


class FactionData:
    def __init__(self, gen, export, data_dir, jar):
        self.gen = gen
        self.export = export
        self.data = data_dir
        self.jar = jar

    def faction(self, f, ids):
        fields = f.get("fields", {})
        ranks = [{"id": r["name"], "alignment": r["alignment"], **({"gendered": True} if r.get("isGendered") else {})}
                 for r in f.get("ranks", []) if r.get("name")]
        out = {
            "color": f.get("color", 0xFFFFFF) & 0xFFFFFF,
            "region": (f.get("region") or "none").lower(),
            "types": sorted(t.lower().removeprefix("type_") for t in f.get("types", [])),
            "playable": bool(fields.get("allowPlayer", True)),
        }
        if fields.get("hasFixedAlignment"):
            out["fixed_alignment"] = float(fields.get("fixedAlignment", 0))
        if fields.get("isolationist"):
            out["isolationist"] = True
        if fields.get("approvesWarCrimes"):
            out["approves_war_crimes"] = True
        if ranks:
            out["ranks"] = ranks
        pledge = (f.get("pledgeRank") or {}).get("name")
        if pledge and any(r["id"] == pledge for r in ranks):
            out["pledge_rank"] = pledge
        m = f.get("map")
        if m:
            out["map"] = {"x": m.get("mapX", 0), "z": m.get("mapY", 0), "radius": m.get("radius", 0)}
        zones = [{"x": z.get("mapX", 0), "z": z.get("mapY", 0), "radius": z.get("radius", 0)}
                 for z in f.get("controlZones", [])]
        if zones:
            out["control_zones"] = zones
        relations = {}
        for other, rel in sorted((f.get("relations") or {}).items()):
            if rel and rel != "NEUTRAL" and other in ids:
                relations[f"{NS}:{faction_id(other)}"] = rel.lower()
        if relations:
            out["relations"] = relations
        if f["code"] in INFLUENCE_RANGE:
            out["influence_range"] = INFLUENCE_RANGE[f["code"]]
        return out

    def lang(self, codes):
        for code_lang in self.jar.langs():
            src = self.jar.lang(code_lang)
            dst = self.gen.lang[code_lang.lower()]
            for code in codes:
                prefix = f"lotr.faction.{code}."
                new = f"faction.{NS}.{faction_id(code)}"
                for key, text in src.items():
                    if not key.startswith(prefix):
                        continue
                    rest = key[len(prefix):]
                    dst[new if rest == "name" else f"{new}.{rest}"] = text
            if code_lang == "en_US":
                for code in codes:
                    key = f"faction.{NS}.{faction_id(code)}"
                    if key not in dst:
                        # LOTR's internal factions have no lang entry: name them in plain English
                        dst[key] = INTERNAL_NAMES.get(code, code.replace("_", " ").title())
                        if code not in INTERNAL_NAMES:
                            self.gen.report["untranslated_factions"].append(code)

    def run(self):
        factions = [f for f in self.export if f.get("code")]
        ids = {f["code"] for f in factions}
        for f in factions:
            write_json(os.path.join(self.data, NS, "faction", faction_id(f["code"]) + ".json"),
                       self.faction(f, ids))
        self.lang(sorted(ids))
        return {"factions": len(factions)}


def patch_influence(faction_dir):
    """Writes INFLUENCE_RANGE into the faction files already generated (when the export isn't at hand):
    python3 converter/factions.py"""
    import json
    n = 0
    for code, rng in INFLUENCE_RANGE.items():
        path = os.path.join(faction_dir, faction_id(code) + ".json")
        if not os.path.exists(path):
            continue
        with open(path, encoding="utf-8") as fh:
            data = json.load(fh)
        data["influence_range"] = rng
        write_json(path, data)
        n += 1
    return n


if __name__ == "__main__":
    root = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
    print("patched", patch_influence(os.path.join(root, "lotr", "src", "generated", "resources", "data", NS,
                                                  "faction")), "factions")
