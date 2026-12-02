"""
Grasses and ground covers drop themselves only when cut (issue #165, 2026-12-02: before, every LOTR plant dropped
itself to a bare hand, and to the block under it being broken).

As in LOTR (the blocks were IShearable there):
- GRASSES (LOTR's tall grass and arid grass) drop like vanilla's short grass: themselves with shears or silk touch,
  otherwise a wheat seed now and then (SEED_CHANCE, fortune adds as vanilla's does).
- NOTHING_UNCUT (Mordor scrub and thorn, dead marsh plant, withered moss, every fallen leaves block) drop themselves
  with shears or silk touch and nothing otherwise.

Flowers, saplings and crops still drop themselves, as LOTR's did. Runs on top of the generated content; rerun alone
with ``python plant_drops.py``; rewrites those loot tables every run.
"""
import json
import os
import sys

from leaf_drops import shears_or_silk
from renames import NS, OUT

GRASSES = ["short_grass", "flowery_grass", "wheatgrass", "thistle", "nettles", "jungle_sprout", "arid_grass"]
NOTHING_UNCUT = ["mordor_scrub", "stabbing_thorn", "dead_marsh_plant", "withered_moss"]
FALLEN_LEAVES = ("fallen_", "_leaves")  # every fallen leaves block
SEED = "minecraft:wheat_seeds"
SEED_CHANCE = 0.125  # vanilla short grass


def table(bid, seeds):
    children = [{"type": "minecraft:item", "name": f"{NS}:{bid}", "conditions": [shears_or_silk()]}]
    if seeds:
        children.append({"type": "minecraft:item", "name": SEED,
                         "conditions": [{"condition": "minecraft:random_chance", "chance": SEED_CHANCE}],
                         "functions": [{"function": "minecraft:apply_bonus", "enchantment": "minecraft:fortune",
                                        "formula": "minecraft:uniform_bonus_count",
                                        "parameters": {"bonusMultiplier": 2}},
                                       {"function": "minecraft:explosion_decay"}]})
    return {"type": "minecraft:block",
            "pools": [{"rolls": 1, "bonus_rolls": 0,
                       "entries": [{"type": "minecraft:alternatives", "children": children}]}],
            "random_sequence": f"{NS}:blocks/{bid}"}


def run(out=OUT):
    with open(os.path.join(out, NS, "content", "blocks.json"), encoding="utf-8") as f:
        blocks = {b["id"] for b in json.load(f)}
    loot = os.path.join(out, "data", NS, "loot_table", "blocks")
    plan = {b: True for b in GRASSES}
    plan.update({b: False for b in NOTHING_UNCUT})
    plan.update({b: False for b in blocks if b.startswith(FALLEN_LEAVES[0]) and b.endswith(FALLEN_LEAVES[1])})
    written, missing = 0, []
    for bid, seeds in sorted(plan.items()):
        if bid not in blocks:
            missing.append(bid)
            continue
        with open(os.path.join(loot, bid + ".json"), "w", encoding="utf-8") as f:
            json.dump(table(bid, seeds), f, indent=2)
            f.write("\n")
        written += 1
    return {"plants": written, "missing": missing}


if __name__ == "__main__":
    print(json.dumps(run(sys.argv[1] if len(sys.argv) > 1 else OUT)))
