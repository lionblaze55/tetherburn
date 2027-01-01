# Desktop preview

`:desktop` draws scenes with the real renderer and saves them as PNG files, on any Linux computer, without
a screen or a graphics card. It's the quickest way to look at a change to a model, a course or a shader.

```
./gradlew :desktop:run --args="race:neon,at=12 pilot:quill podium"
```

The pictures land in `desktop/out/`.

| Shot | Shows |
|---|---|
| `race:<course>,at=<seconds>` | A race driven by the game. Add `reverse`, `far` (the far camera), `low` (low detail) or `items`. |
| `race:<course>,feature=<set piece>` | The same, on reaching `slot`, `fork`, `jump`, `pillars`, `tunnel`, `basin`, `mover`, `geyser`, `crates` or `box` |
| `tour:<course>` | A lap in 12 small pictures (`n=16` for more). Add `reverse`, or `pack` for a full race, which also prints how much of the road ahead was hidden. |
| `pod` | A pod in the paddock. Add `seed=3` for a rival's, `species=quill`, `stand` or `yaw=1.1`. |
| `pilot:<species>` | One pilot. Add `gear=full`, `mood=cheer` or `yaw=0.4`. |
| `lineup` | All ten kinds of pilot |
| `podium` | The top three |

Races and pods take parts too, like `engine=blade` or `frame=quad`. Any shot also takes `size=1600x800`. Course and species ids are in `core/.../data/`.

It uses Mesa's software renderer (`libegl1` and `libgl1-mesa-dri` on Debian and Ubuntu).
