"""
Which LOTR slabs fall (LOTRBlockSlabFalling: sand, red sand, white sand, gravel, Mordor gravel, obsidian gravel).
Marked "falling": true in blocks.json; content/FallingSlabBlock.java makes them drop when unsupported.

Runs on the generated content (``python falling.py``); generate.py calls it after waterlog. Idempotent.
"""
import json
import os
import sys

from woodsets import OUT, write_json

NS = "lotr_port"
SLABS = ("sand_slab", "red_sand_slab", "white_sand_slab", "gravel_slab", "mordor_gravel_slab", "obsidian_gravel_slab")


def run(out=OUT):
    path = os.path.join(out, NS, "content", "blocks.json")
    blocks = json.load(open(path, encoding="utf-8"))
    for b in blocks:
        if b["id"] in SLABS:
            b["falling"] = True
        else:
            b.pop("falling", None)
    write_json(path, blocks)
    return {"falling": sum(1 for b in blocks if b.get("falling"))}


if __name__ == "__main__":
    print(json.dumps(run(sys.argv[1] if len(sys.argv) > 1 else OUT)))
