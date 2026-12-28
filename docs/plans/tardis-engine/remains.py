"""A second concept for the dangers, as data: every place is the flattened remains of something, and leaves something aboard. See ../tardis-dangers-flat.md;
remains_test.py checks and flies it. Nothing here is approved."""

# remains: what comes aboard; where it goes; what it can do to the machine (names from dangers.FAULTS); by hand; the clever way; what it is good for;
# which current it settles in (names from vortex_places.PLACES); which other remains get rid of it
REMAINS = {
    "nanite swarm": dict(leaves="nanites", wants="hull blocks", faults=("hole in the wall", "torn fin"), hand="scrape them off", clever="fly into a pressed star",
                         use="sealed in a tank, they turn scrap into ingots", lies=("fast stream", "seam between currents"), cured=("pressed star",)),
    "pressed star": dict(leaves="heat", wants="the coldest room next to it", faults=("hot spot", "steam lock", "burst pipe", "cracked chamber", "flash"), hand="throttle down and open doors to spread it",
                         clever="flood the hot room with sea water", use="burns off passengers; free heat for a turbine", lies=("pressed together",), cured=("drowned sea", "long winter")),
    "drowned sea": dict(leaves="water", wants="the lowest room", faults=("flooded chamber", "tripped machine"), hand="shut the door and pump", clever="let a pressed star boil it off, with a vent open",
                        use="coolant for nothing", lies=("middle of a big loop", "pressed together"), cured=("pressed star",)),
    "long winter": dict(leaves="frost", wants="pipes that stand still", faults=("crusted fins", "stiff valve", "clogged pipe", "flame-out"), hand="chip it off, or keep things moving",
                        clever="send the engine's own heat there", use="stops anything that grows or ticks", lies=("pulled apart",), cured=("pressed star",)),
    "battlefield": dict(leaves="mines on the hull that tick", wants="hull blocks", faults=("hole in the wall", "dented pipe", "knocked off heading"), hand="pry them off and throw them out before a minute is up",
                        clever="freeze the fuse", use="a mine you can drop behind you", lies=("seam between currents", "fast stream"), cured=("long winter",)),
    "dead power station": dict(leaves="charge", wants="whatever stores the most power", faults=("arcing cell", "blind gauge", "overcharged cell", "tripped machine"), hand="touch it with an earthing rod",
                               clever="keep an empty cell ready and soak it up", use="power for nothing", lies=("small tight whirl", "pulled apart"), cured=("scrapyard",)),
    "overgrown forest": dict(leaves="spores that become vines", wants="warm, wet pipes", faults=("clogged pipe", "power leech", "nest in the tank"), hand="cut them back",
                             clever="run that line dry until they wither", use="air and food", lies=("middle of a big loop",), cured=("pressed star", "long winter")),
    "scrapyard": dict(leaves="iron filings", wants="running motors and live cables", faults=("reversed pump", "blocked drive", "jammed vent", "drive out of step"), hand="switch the machine off and sweep",
                      clever="a live cable to nowhere, as bait", use="iron", lies=("fast stream", "pressed together"), cured=("drowned sea",)),
    "endless broadcast": dict(leaves="a song in the wires", wants="signal wires", faults=("repeating valve", "late gauge"), hand="unplug what obeys it", clever="feed the wire the opposite of the song",
                              use="somebody sent it: it hides a heading", lies=("small tight whirl",), cured=("dead power station",)),
    "lost yesterday": dict(leaves="ten minutes ago", wants="the room that changed the most since", faults=("late gauge", "repeating valve", "surging fuel"), hand="set everything in that room again",
                           clever="write the settings down in Memory and put them back", use="a room broken since then is whole again", lies=("small tight whirl", "middle of a big loop"), cured=()),
    "undecided place": dict(leaves="doubt", wants="machines nobody watches", faults=("surging fuel", "drifting gauge", "reversed pump"), hand="go and look at it",
                            clever="a gauge on every machine that matters: that counts as looking", use="two tanks nobody watches share their fuel without a pipe", lies=("pulled apart", "seam between currents"), cured=()),
    "gallery": dict(leaves="living pictures that crawl on walls and floors", wants="power", faults=("power leech", "tripped machine"), hand="they can't cross a gap, so lift a floor block",
                    clever="a jolt of charge turns a painted machine solid again", use="a painted machine weighs nothing", lies=("middle of a big loop", "seam between currents"), cured=("dead power station",)),
    "desert of hours": dict(leaves="time sand", wants="wherever the air moves", faults=("loose joint", "cracked pipe", "split tank"), hand="sweep it up",
                            clever="wet it, then pump out the mud", use="ripens crops and ores in minutes", lies=("fast stream", "pulled apart"), cured=("drowned sea",)),
    "ship graveyard": dict(leaves="a stowaway", wants="the kitchen, then the engine room", faults=("dented pipe", "torn fin", "knocked off heading"), hand="find it",
                           clever="shut doors behind it until it is where you want it", use="salvage, and sometimes a passenger worth keeping", lies=("middle of a big loop", "fast stream"), cured=()),
}

# When two of them meet in one room.
MEET = {
    ("heat", "nanites"): "the nanites die", ("heat", "frost"): "it melts into water", ("heat", "water"): "steam: open a vent or something bursts", ("heat", "vines"): "they burn, and so may spilled fuel",
    ("heat", "sand"): "glass: a window's worth, and it stops aging things", ("water", "charge"): "every machine standing in the water gets the shock", ("water", "vines"): "they grow twice as fast",
    ("water", "sand"): "mud, which a pump can move", ("water", "frost"): "ice: a flooded room is sealed", ("water", "filings"): "rust: harmless, and gone", ("frost", "mines"): "the fuse stops",
    ("frost", "vines"): "they die back", ("frost", "nanites"): "they sleep until it thaws", ("charge", "filings"): "the charge runs off along them", ("charge", "song"): "the song is drowned out",
    ("charge", "pictures"): "painted things turn solid, and the pictures feed", ("charge", "mines"): "they go off at once", ("sand", "vines"): "a jungle in a minute", ("sand", "nanites"): "they wear out",
    ("sand", "mines"): "the minute is over sooner", ("vines", "stowaway"): "it has food and stays put", ("song", "stowaway"): "it comes to listen", ("yesterday", "vines"): "not there yet",
    ("yesterday", "water"): "dry again", ("doubt", "stowaway"): "it is in two rooms until you find it", ("pictures", "stowaway"): "one more picture",
}
