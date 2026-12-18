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
