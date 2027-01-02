# Architecture

Kotlin throughout, with no game engine. The renderer talks to OpenGL ES 3 through a small interface, and
the menus are Jetpack Compose on Android and Compose Multiplatform on Linux.

## Modules

| Where | What |
|---|---|
| `core/` | The game: driving, rivals, courses, renderer, sound, saves. Plain Kotlin with no Android in it, so it builds and tests anywhere. |
| `shared/` | The race loop, networking and every screen. A folder of source, not a module: `:app` and `:pc` each compile it against their own Compose. |
| `app/` | Android: the activity, sensors, sound output, files and installer. |
| `pc/` | Linux: the window, keyboard, controllers, sound output, files and self-updater. |
| `desktop/` | [Desktop preview](Desktop-preview.md), and the OpenGL calls `pc/` uses too. |

If something could go in `core/`, it goes there. If it needs Compose or the network, `shared/`. `app/` and
`pc/` only hold what really differs, behind `shared/.../platform/Platform.kt`.

## core

| Package | What |
|---|---|
| `data` | Parts, species, courses, leagues, the story, and how a build adds up to stats (`Stats.kt`) |
| `sim` | `Track` builds a course from its control points. `Race` steps every `Racer` 60 times a second. |
| `sim/Powers.kt` | Items: what the boxes hold, what each does, and how rivals use them. Races without items skip it. |
| `sim/Pieces.kt` | The set pieces that give a course its character: loops, mass drivers, mag lanes, waves, traffic. `Field` is what each one does to a pod |
| `sim/Team.kt` | Team races: the two sides and how they're scored |
| `race` | What surrounds a race: who's on the grid (`RaceSetup`), goals, points in a cup (`Standings`), and what it pays (`Payout`) |
| `race/School.kt` | Flight school: watches what you do, stops the clock, shows steps. The lessons are in `Lessons.kt`. |
| `gfx` | `Renderer`, meshes for pods and pilots, `RaceView` (camera, particles) and `Paddock` (behind the menus) |
| `gfx/world` | Each course's scenery |
| `audio` | Everything you hear is synthesised. `Effect` has the recipes, `Synth` mixes. |
| `save` | Characters and settings, and the JSON they're saved as |
| `net` | The messages in a room (`Wire`), and a guest's side of the race (`Mirror`, `Reins`) |
| `input` | `Hands` turns thumbs, keys, tilt and controllers into steering |

Numbers that decide how driving feels are in `sim/Race.kt` and `data/Stats.kt`. Parts and prices are in
`data/Parts.kt`.

## A frame

`shared/.../game/Engine.kt` runs on the thread that draws: GLSurfaceView's on Android, the main thread on
Linux. Each frame it

1. runs commands the menus posted;
2. reads `Hands` and steps the race as many times as needed to catch up, 1/60 s at a time;
3. updates the camera and particles, tells the synth how fast the engine is going, and fills in a new `HudFrame`;
4. draws.

Events in a race (a near miss, a wall, a takedown) go through `RaceListener` to `Cues.kt`, which decides
on the sound, the words and the buzz, and to `RaceView.kt` for the sparks.

The UI thread never touches a running race. It posts commands with `engine.post { }`, and reads
`engine.hud`. A finished race is handed back to it for the results.

## Drawing

Everything is drawn with flat colours into two pictures, colour and a "which surface is this" picture. A
second pass finds the edges between surfaces and inks them, which gives the comic look, and a third
smooths and stretches the result to the screen. Shaders are in `core/src/main/resources/shaders/`.

Drawing happens at a lower resolution than the screen's, set by Render sharpness, and `Engine.keepUp`
lowers it further if frames come slowly.

## Screens

`AppModel` holds what's going on: the stack of screens, the character being played, the race or room.
`Root.kt` shows the screen on top of the stack. `AppModel.stage()` says what to show behind each one.

The save is plain Kotlin objects. After changing one, call `app.changed()`: it refreshes whatever is on
screen and writes the file a moment later.

## Courses

A course in `data/Courses.kt` is a loop of corner points and a list of set pieces. `Track` turns the points into a
road, with every bend eased in and out and no corner tighter than a pod can sweep round, and gives each piece its
share of the lap: straight pieces go where the road bends least. If that crowds two together or leaves one in a
tight bend, it looks for the best arrangement over the whole lap. `Pieces.kt` fills them in. Anything that moves is
worked out from the race time alone, so every player in a room sees the same thing without it being sent.

A loop is only drawn bent over. To the driving it's a straight road, which is why nobody falls off one.

To add a set piece:

1. Give it a name and a length in `Feature`, and a road width in `widthOf`.
2. Say what's in it in `furnish`: obstacles, zones, pads, cells.
3. If rivals need to know about it, that's `think` in `Race.kt`. They already steer round every obstacle and
   choose the best ground.
4. Draw what stands still in `gfx/world/WorldPieces.kt` and what moves in `gfx/RaceView.kt`.

After changing a road that's already out, raise its `layout`, so best laps on the old one stop counting.

## Rooms

The host runs the whole race and sends everyone's position 20 times a second. By the time that arrives it is
old, and whatever a guest does takes as long again to get back. So a guest's race (`Mirror`) runs ahead by both:
it drives its own pod straight away, moves everyone else on to where they will be, and eases both towards what
the host says. Each move a guest sends says which moment of the race it is for, and the host plays it back at
that moment (`Reins`), so a well-timed tap counts the same for everyone. Laps, damage, wrecks and items are only
ever decided by the host. `GuestTest` checks that a guest wins about as often as someone just as good at the
host.

`Room.kt` is the lobby. Bots are members like everyone else, except that they have a `skill`. The room doesn't
know how messages travel: `Online.kt` (WebRTC, introduced by PeerJS) and `Lan.kt` (TCP, found by UDP broadcast)
both implement `Transport.kt`.

If a change makes two versions disagree about driving or messages, nothing extra is needed: rooms only
accept the same version.
