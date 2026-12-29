# Troubleshooting

**It's choppy.** Try Settings › Picture › Fast, then Shadows and scenery › Lower. Battery saver
modes also slow games down.

**Tilt steering doesn't respond.** If the phone gives no tilt readings the game says so and goes back to
thumb steering. If it steers the wrong way, turn on Flip tilt in Settings › Steering.

**"The host has Tetherburn …"** The two of you have different versions. Whoever is named needs to update.

**Room codes don't connect.** Both sides need internet. Some school, work and mobile networks block direct
connections; try the same Wi-Fi with **Host on this network**.

**A room on the same Wi-Fi doesn't show up.** Guest networks often keep devices apart. Type the address
from the host's screen, or use a phone's hotspot. On Linux, see [the ports](Linux.md#playing-with-others).

**The update won't install on Android.** Android must be allowed to install apps from Tetherburn: it asks
the first time. If it says the app conflicts with another, the copy you have was signed by someone else. Save
a backup, uninstall it, install the new one and load the backup.

**Linux: "Couldn't make an OpenGL ES 3.0 window".** Update your graphics driver (Mesa, or NVIDIA's own).

**Linux: no sound.** Start the game from a terminal and look for a line starting "No sound". It plays
through ALSA, which PipeWire and PulseAudio provide on nearly every desktop.

**Something else.** [Open an issue](https://github.com/lionblaze55/tetherburn/issues) with your device,
the version from Settings, and what happened. On Linux, include what the terminal prints.
