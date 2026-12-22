# Changelog: LOTR Port

All notable changes to this mod. Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/); versions follow
[semantic versioning](https://semver.org/) and are tagged `lotr-v<version>` (see the root `CLAUDE.md`).

## [Unreleased]
First release (0.1.0) in development. Nothing has been released yet.

### Added
- Middle-earth as its own dimension, generated from the map, with weather, seasons and temperature.
- Factions, NPCs, mounts, structures, Moria and Goblin Town, the map and quests, the One Ring and palantíri.
- The Grey Wanderer comes to new players in Middle-earth (and again every 10 minutes until his quest is done); his
  welcome quest gives the Red Book and three small pouches.

### Changed
- Player races and the palantíri's seeing now run on the shared API. Races moved from `data/<ns>/player_race/` to
  `data/<ns>/ringbearer/races/` (`model` takes a namespace: `lotr_port:dwarf`) and skin rules from
  `assets/<ns>/race_skin/` to `assets/<ns>/ringbearer/race_skin/`; data and resource packs that change them must move
  their files. Players' races, sizes and admins' tunes carry over. The client settings `race.skins` and `race.ownSkins`
  moved to `ringbearer_api-race-client.toml` and start from their defaults.

### Fixed
- Undyed pouches are light brown again, as in LOTR, instead of white.
