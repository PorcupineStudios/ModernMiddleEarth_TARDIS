# Contributing

Thanks for wanting to help with TARDIS: Ring Bearer.

## Reporting bugs and ideas
Open an [issue](../../issues/new/choose) and pick a template. For a bug, include the Minecraft, NeoForge and mod
versions, the other mods installed, steps to reproduce, and the log (`logs/latest.log`) or crash report.

## Pull requests
1. Fork on GitHub, make your change on a branch, and open a pull request against `main`.
2. Build with JDK 21: `./gradlew build`. CI builds every branch and runs the GameTests.
3. Read the `CLAUDE.md` at the root and in the folder you change: they hold the project's rules (data files over
   Java constants, configs editable in game, GameTests for new features, and so on).
4. Never commit files from the original LOTR mod (textures, sounds, text, the map, decompiled code) or other mods'
   jars. CI fails if one is tracked.

## License of contributions
This project is **All Rights Reserved**, not open source. By submitting a contribution you confirm you have the right
to submit it and grant PorcupineStudios the license in section 3 of [LICENSE](LICENSE): PorcupineStudios may use,
change and distribute your contribution as part of the project. Your fork exists only to propose changes back here;
it may not be published or distributed as a separate project.
