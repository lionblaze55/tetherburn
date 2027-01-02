# Building and testing

## What you need

- JDK 17 or newer.
- The Android SDK with platform 35 and build-tools 35. Android Studio installs these, or use the
  command-line tools. Point Gradle at the SDK with `ANDROID_HOME` or a `local.properties` file
  containing `sdk.dir=/path/to/sdk`.

Gradle itself comes with the project (`./gradlew`).

## Building

| Command | Builds |
|---|---|
| `./gradlew assembleDebug` | A debug APK in `app/build/outputs/apk/debug/` |
| `./gradlew assembleRelease` | A minified release APK in `app/build/outputs/apk/release/` ([signing](Releasing.md#signing)) |
| `./gradlew installDebug` | Builds and installs on a phone connected over USB |
| `./gradlew :pc:run` | Builds and runs the Linux version |
| `./gradlew :pc:createDistributable` | The Linux version with Java inside it, in `pc/build/compose/binaries/main/app/` |

`createDistributable` packs the Java it was built with, and that decides which systems the result runs
on. Use [Temurin](https://adoptium.net), which runs on old distributions; a distribution's own Java only runs
on that release or newer.

## Testing

`./gradlew test` runs every test. They need no phone. `./gradlew :core:test` runs only the game's own:

- **OriginalTest** checks that what came over from version 4 still is what it was. That one was written in JavaScript, and
  `core/src/test/resources/original/` holds what it made: random numbers, courses, pods, loose rocks and crates. The
  courses have been rebuilt since, so it uses the old layouts, kept in `OriginalCourses.kt`.
- **StyleTest** races the four play styles against each other, with simulated people of different skill. Each has to win its
  share and have courses it likes. Run it after changing `data/PlayStyle.kt` or anything about how pods drive.
- **CourseTest** races every course both ways and checks that rivals get round without falling much, that roads
  don't run into each other, and that mass drivers and repulsors reach the other side at any speed.
- **ClearRoadTest** checks that no scenery sticks into any road, and that nothing on the road is on top of
  anything else, by a gap or round a tight bend.
- **SkillTest** checks that driving well pays. It times simulated people who are better or worse at drifting,
  timing, steering and tricks, and races them against each other.
- **ComebackTest** checks that a decent driver can recover from a mistake, and that it still costs them. Run it
  after changing anything about speed or Burn.
- **CareerTest** does the same for money, wear, bets, debt and who turns up on the grid, and loads an old
  backup.
- **ItemsTest** checks where item boxes stand, what each item does and what it's worth in seconds, and runs
  the same races with items off and on to see that the best driver wins about as often. After changing an
  item, run it with `-Ptetherburn.races=960` and read the numbers it prints.
- **EvenTest** checks that no pod wins on parts alone when pods are even, that parts still make a difference to how one
  drives, and that there is someone to race at every difficulty.
- **RoughTest** counts how often rivals hit an ordinary driver. Run it after changing how rivals drive or what a ram does.
- **HoverTest** checks what gas, auroras, magnets and waves do to a pod, what snapping a Tetherburn is worth, and that pods
  bounce off each other.
- **VanishTest** checks that nothing pops in or out on the road, and that what one racer breaks is gone for everyone.
- **SpeedTest** races every course at each speed and checks that everyone gets round.
- **SchoolTest** puts a good pupil and a clumsy one through every lesson in flight school, and checks that each step can
  be shown and that doing nothing is safe. Run it after changing a lesson or how the game drives.
- **SoundTest** compares every effect with the original's, and drives the mixer hard to check it never clips.
- **TeamTest** checks how team races are scored, that teammates can't hurt each other, and that each bot keeps
  its own skill.
- **MirrorTest** runs a host and a guest side by side with a slow network between them.

Those first two are what keeps the handling as it is. If you change how the game drives on purpose, they'll
fail, and that's right: remove the part of the check that no longer applies.

In `pc/`, **RoomTest** and **OnlineTest** open real rooms on this computer, **UpdateTest** runs the
updater against a pretend GitHub, and **GamepadTest** covers controllers.

`./gradlew :core:test -Ptetherburn.audio=/some/folder` also writes every sound and tune there as WAV files.

## Playing by script

The Linux version can play itself, for checking a build on a machine with no screen, or for screenshots.
Set `TETHERBURN_SCRIPT` to steps separated by semicolons:

```
export TETHERBURN_SCRIPT="wait 20; tap 0.7 0.79; wait 14; shot quick.png; quit"
xvfb-run pc/build/compose/binaries/main/app/tetherburn/bin/tetherburn
```

`Script.kt` lists the steps. `drive` makes the game drive your pod. Set `XDG_DATA_HOME` to an empty folder to
leave your own save alone, and `TETHERBURN_PHONE=1` to see the layout and touch controls a phone gets.
