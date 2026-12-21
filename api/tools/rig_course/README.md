# Rig obstacle course (offline video)

`Course.java` walks a rig through a block obstacle course with the API's own rig code (`RigState`, `RigPose`) and
software-renders it to PNG frames, no game needed. The creature's motion is scripted the way its AI moves it
(steering, crawling, climbing); the legs, feet, body and tilt are the real rig code. The chasmfiend course shows its walk,
ledges, a turn, bracing in a narrow chasm, the sideways wall crawl over a rockfall, the sideways climb, and its four sizes.

Build and run (needs JOML and DataFixerUpper on the classpath; outside Gradle):

    javac -d out -cp <joml+dfu+gson jars> api/src/main/java/com/porcupinestudios/ringbearer/api/rig/*.java api/tools/rig_course/Course.java
    java -Djava.awt.headless=true -cp out:<jars> Course <rig json> <skin png> frames/
    ffmpeg -framerate 40 -i frames/f%05d.png -c:v libx264 -pix_fmt yuv420p course.mp4

(`RigDriver`, `RigHost`, `RigPart` and `Rigs` need Minecraft; compile only the pure classes: `RigDef`, `RigSkeleton`,
`RigState`, `RigPose`, `Ik`, `RigVoxels`, `SecondOrder`.)

## A real Shattered Plains chasm (`Plains.java`)

`plains/Carve.java` voxelises a patch of the Shattered Plains with the Stormlight mod's own `ShatteredPlains` (its
`sample` and `density`, interpolated over 4 x 4 x 4 cells as the `roshar` noise settings do, loose rock removed as
`LooseRock` does), from the bundled map (`data/stormlight_archive/map/`). It compiles the real `ShatteredPlains.java`
against small stand-ins in `plains/stub/` for the Minecraft classes it uses (`Mth`, `RandomSource`, `SimplexNoise`,
`ResourceLocation`) and for `RosharMap` (the map JSON and height image only; the map's small hill noise is left out).
`Overview.java` draws a top view to pick a spot.

    javac -d sp -cp <jars> plains/stub/**/*.java stormlight_archive/.../world/ShatteredPlains.java plains/*.java
    java -cp sp:<jars> Carve <map dir> 11240 11300 160 120 76 64 patch.bin   # x z width depth ymin height
    java -Djava.awt.headless=true -cp out:<jars> Plains <rig json> <skin png> frames/ patch.bin

`Plains.java` climbs the chasm wall head first (pitched 85 degrees, as `Chasmfiend.climbUp`). Settings by environment:
`METRICS=1` prints, per shot, knee and foot jumps and snaps (changes of speed between drawn frames, in the body's frame)
instead of drawing; `SNAPLOG=1` lists each snap; `TRACE=<leg>` with `TRACE_SHOT=<title start>` prints one foot's path;
`FROM`/`UPTO` draw only those frames; METRICS also counts frames with the head or tail inside a block; `CAMV=x,y,z` moves the climbing shot's camera.
`FALL=1` walks off the cliff edge (a 27-block fall to the chasm floor) instead of climbing down it ("Off the edge",
"After the landing"); `FALLDBG=1` prints the height, tilt and each foot's height over the fall.
`ROUTE=curve` walks a bending chasm instead, seen from above (`Carve <map> 11160 11120 140 180 76 64 curve.bin`;
`CURVE_CUT` is the height the rock above is cut at, `CURVE_TITLE`/`CURVE_SUB` the captions).
