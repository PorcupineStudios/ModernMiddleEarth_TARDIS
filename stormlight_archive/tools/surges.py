"""The Surges' names on screen (surge/ in the mod; their numbers are hand-kept in src/main/resources, data .../surge).

Run by export_mod_data.py, which merges LANG into en_us.json. Alone, it puts them into the generated en_us.json, so a
change to a name doesn't need the whole export: python3 stormlight_archive/tools/surges.py
"""
import json
import os

NS = "stormlight_archive"
S = f"surge.{NS}."
MODES = {
    "stick": "Full Lashing", "lash": "Basic Lashing", "pull": "Reverse Lashing", "slide": "Slide",
    "slick": "Slick ground", "unmake": "Unmake", "smelt": "Smelt", "heal": "Regrowth", "grow": "Growth",
    "sight": "True sight", "foresight": "Storm foresight", "decoy": "Double", "wall": "False wall",
    "disguise": "Disguise", "scry": "Scrying",
    "zephyr": "Zephyr (air)", "vapor": "Vapor (smoke)", "spark": "Spark (fire)", "lucentia": "Lucentia (glass)",
    "pulp": "Pulp (wood)", "blood": "Blood (liquid)", "tallow": "Tallow (oil)", "foil": "Foil (metal)",
    "talus": "Talus (stone)", "sinew": "Sinew (flesh)",
}
LANG = {
    f"key.{NS}.surge_first": "First Surge", f"key.{NS}.surge_second": "Second Surge",
    f"key.{NS}.surge_mode": "Change Surge mode (sneak: second)", f"key.{NS}.surge_stop": "Let Surges go",
    f"entity.{NS}.light_decoy": "Lightwoven Double",
    S + "hud": "[%s] %s: %s",
    **{S + n: n.title() for n in ("adhesion", "gravitation", "abrasion", "division", "progression", "illumination",
                                  "transformation")},
    **{S + "mode." + k: v for k, v in MODES.items()},
    S + "no_stormlight": "Not enough Stormlight",
    S + "division_slipping": "Division is slipping from your control",
    S + "no_storm_seen": "You see no storm coming here",
    S + "no_faces": "You have met no other people to look like",
    S + "own_face": "You wear your own face", S + "disguised": "You look like: %s",
    S + "soulcast_refused": "It will not change",
    S + "soulcast_nothing": "That Essence makes nothing of it",
    S + "soulcast_living": "The living will not be Soulcast",
    S + "soulcast_too_costly": "That would take %s Stormlight, more than you hold",
    S + "soulcast_lost": "You lost hold of it",
    S + "soulcast_failed": "It was not persuaded",
    S + "soulcast_backfire": "It refused, violently",
    S + "rhythm": "Tap %s to the rhythm",
    S + "storm_now": "The highstorm is upon you", S + "storm_days": "The stormwall comes in %s days",
    S + "storm_hours": "The stormwall comes in %s hours", S + "storm_weak": "Its strength will be spent when it comes",
    S + "storm_strong": "It will be strong", S + "storm_great": "It will come with all its fury",
    f"death.attack.{NS}.division": "%1$s was unmade",
    f"death.attack.{NS}.division.player": "%1$s was unmade by %2$s",
    f"death.attack.{NS}.scorched": "%1$s lost control of Division",
    f"death.attack.{NS}.scorched.player": "%1$s lost control of Division while fighting %2$s",
    f"death.attack.{NS}.soulcast_backfire": "%1$s reached too far while Soulcasting",
    f"death.attack.{NS}.soulcast_backfire.player": "%1$s reached too far while Soulcasting, fighting %2$s",
}

if __name__ == "__main__":
    path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "generated", "resources", "assets", NS,
                        "lang", "en_us.json")
    with open(path, encoding="utf-8") as f:
        raw = f.read()
    lang = json.loads(raw)
    lang.update(LANG)
    indent = len(raw.split("\n")[1]) - len(raw.split("\n")[1].lstrip())
    with open(path, "w", encoding="utf-8") as f:
        f.write(json.dumps(dict(sorted(lang.items())), indent=indent, ensure_ascii="\\u" in raw) + ("\n" if raw.endswith("\n") else ""))
