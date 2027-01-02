# Tetherburn

A podracing game for Android and Linux. You ride in a small cockpit, dragged behind two or more very large
engines, around 24 courses full of loops, mass drivers, lava, traffic and other racers.

**[Website](https://joshfaber.com/tetherburn/)** ·
**[Download](https://joshfaber.com/tetherburn/download.html)** ·
**[Wiki](https://joshfaber.com/tetherburn/wiki/)**

![A race through Undercity Loop](site/assets/shots/neon.webp)
![A loop in Somersault Canyon](site/assets/shots/loop.webp)

## Features

- **Flight school:** seven short lessons that teach you to steer, drift, boost and fight while you fly.
- **Fill your Burn** by drifting, jumping and shaving past rocks, then spend it a little at a time or all
  at once in a Tetherburn that goes straight through things.
- **Wreck your rivals.** Swerve into them hard enough and they come apart. They'll try the same.
- **24 courses in six cups**, from a frontier arena to a road through space, each with tricks of its own. Race
  them forwards or in reverse, as cups, single races, knockouts or time trials against your own ghost.
- **Items:** harpoons, mines, seekers, ion pulses, patch kits and Burn, in quick races and rooms. Turn them off if you'd rather
  not.
- **Even pods**, so that quick races and rooms come down to driving.
- **A story** in twelve chapters, with a choice that changes how it ends.
- **A career you can lose:** entry fees, repairs, worn parts, bets, pink slips and a loan office that takes
  your engines.
- **Four play styles:** All-round, Fast, Heavy and Nimble, all free to try.
- **A deep workshop:** 70 parts, shape, twenty patterns, decals, flames, trails and engine sounds.
- **Ten kinds of pilot** to be, from humans to stone-skinned Golvar.
- **Multiplayer** for up to six, with room codes over the internet or on the same Wi-Fi with no internet at
  all. Phones and computers can play together. Add bots, or race in teams.
- **Touch, tilt, keyboard and controllers.**
- **Backups** of everything in one file, to keep or move to another device.
- **Updates itself** from GitHub releases, if you want it to.
- Free and open source, no ads, no accounts, no tracking.

## Install

Both versions are on the [download page](https://joshfaber.com/tetherburn/download.html) and in
the [releases](https://github.com/lionblaze55/tetherburn/releases/latest).

- **Android** (8.0 or newer): download the APK on your phone and open it.
- **Linux** (64-bit Intel or AMD): unpack the `linux-x64.tar.gz` and run `tetherburn/bin/tetherburn`.

Played version 4? See [how to bring your characters along](docs/Getting-started.md#coming-from-version-4).

## Building

```
./gradlew assembleDebug     # the APK
./gradlew :pc:run           # the Linux version
./gradlew test              # the tests
```

See [Building and testing](docs/Building-and-testing.md) and [Architecture](docs/Architecture.md).
The whole wiki is in [docs/](docs/Home.md).

## Support

If you enjoy Tetherburn, you can support its development on [Ko-fi](https://ko-fi.com/lionblaze55).

## License

GPL-3.0. See [LICENSE](LICENSE). The fonts are Dela Gothic One and Barlow Condensed, both under the SIL Open Font
License: see [shared/src/main/assets/fonts](shared/src/main/assets/fonts).
