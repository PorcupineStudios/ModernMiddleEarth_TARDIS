"""
LOTR's alignment rank achievements (one per faction rank: "Gondor Captain", "Reach +1000 alignment with Gondor"),
which LOTR made at run time from its faction ranks, so the reflection dump that extra.py reads never saw them.

Runs on the generated content (no LOTR jar needed), after extra.py, and can be rerun alone
(``python rank_achievements.py``). For every rank in ``data/lotr_port/faction/*.json`` it writes the advancement
``advancement/<category>/alignment_<faction>_<alignment>.json`` (the faction's achievement tab, as LOTR filed them)
and its entry ``alignment_<FACTION>_<alignment>`` in ``content/achievements.json``, which the Red Book lists and
``progress/RankAchievements`` grants. Ranks above the pledge rank say "Pledge and reach..." and need the pledge, as
LOTR's. A rerun first removes its own earlier output, so it is idempotent.
"""
import glob
import json
import os

from woodsets import OUT, write_json

NS = "lotr_port"

# the achievement tab each faction's ranks sat in (LOTR's LOTRFaction.setAchieveCategory), as advancement folders
CATEGORY = {
    "hobbit": "shire", "bree": "bree_land", "ranger_north": "eriador", "blue_mountains": "blue_mountains",
    "high_elf": "lindon", "gundabad": "eriador", "angmar": "angmar", "wood_elf": "mirkwood",
    "dol_guldur": "mirkwood", "dale": "dale", "durins_folk": "iron_hills", "lothlorien": "lothlorien",
    "dunland": "dunland", "isengard": "rohan", "fangorn": "fangorn", "rohan": "rohan", "gondor": "gondor",
    "mordor": "mordor", "dorwinion": "dorwinion", "rhudel": "rhun", "near_harad": "near_harad",
    "morwaith": "far_harad_savannah", "taurethrim": "far_harad_jungle", "half_troll": "perdorogwaith",
}
PREFIX = "alignment_"


def number(a):
    return str(int(a)) if float(a).is_integer() else str(a)


def run(out=OUT):
    data = os.path.join(out, "data", NS)
    index_path = os.path.join(out, NS, "content", "achievements.json")
    with open(index_path, encoding="utf-8") as f:
        index = json.load(f)
    # a rerun starts clean
    index = {k: v for k, v in index.items() if not k.startswith(PREFIX)}
    for old in glob.glob(os.path.join(data, "advancement", "*", PREFIX + "*.json")):
        os.remove(old)
    written = 0
    for path in sorted(glob.glob(os.path.join(data, "faction", "*.json"))):
        faction = os.path.basename(path)[:-5]
        with open(path, encoding="utf-8") as f:
            fac = json.load(f)
        ranks = sorted(fac.get("ranks", []), key=lambda r: r["alignment"])
        category = CATEGORY.get(faction)
        if not ranks or category is None:
            continue
        pledge = next((r["alignment"] for r in ranks if r["id"] == fac.get("pledge_rank")), None)
        for r in ranks:
            align = number(r["alignment"])
            needs_pledge = pledge is not None and r["alignment"] > pledge
            name = f"{PREFIX}{faction.upper()}_{align}"
            adv_id = f"{NS}:{category}/{PREFIX}{faction}_{align}"
            key = f"faction.{NS}.{faction}.achieveRank" + ("Pledge" if needs_pledge else "")
            write_json(os.path.join(data, "advancement", category, f"{PREFIX}{faction}_{align}.json"), {
                "parent": f"{NS}:{category}/root",
                "display": {
                    "icon": {"id": f"{NS}:gold_ring"},
                    "title": {"translate": f"faction.{NS}.{faction}.rank.{r['id']}.f"},
                    "description": {"translate": key, "with": ["+" + align]},
                    "frame": "challenge",
                },
                "criteria": {"lotr": {"trigger": "minecraft:impossible"}},
            })
            index[name] = {"id": adv_id, "biome": False, "faction": f"{NS}:{faction}",
                           "alignment": float(r["alignment"]), "pledge": needs_pledge}
            written += 1
    write_json(index_path, index)
    return {"rank_achievements": written}


if __name__ == "__main__":
    print(json.dumps(run()))
