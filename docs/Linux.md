# Linux

The same game as on Android, with the same characters, courses and rooms.

## Running it

Get `Tetherburn-<version>-linux-x64.tar.gz` from the
[download page](https://lionblaze55.github.io/tetherburn/download.html), unpack it and run
`tetherburn/bin/tetherburn`. Java comes with it, so there's nothing to install.

It needs a 64-bit Intel or AMD computer whose graphics can do OpenGL ES 3.0, which covers Intel graphics
from about 2012 on. On a Wayland desktop it runs through XWayland, which nearly every desktop includes.

The keys and controller buttons are in [Controls](Controls.md). F11 is full screen.

## Updating

When a new version comes out, the game shows what changed and offers to update. It downloads it, closes, and
starts again as the new version. For that the game has to be in a folder you can write to, such as one in
your home folder. Otherwise, unpack the new version over the old one.

## Your save

It's `~/.local/share/tetherburn/save.json` (or wherever `XDG_DATA_HOME` points). It's the same format as
a backup file.

Saving and loading backups opens your desktop's own file window, through `zenity` or `kdialog`. If you
have neither, use **Copy backup text** in Settings, or copy the save itself.

## Playing with others

If others can't find your room on the network, your firewall may be blocking TCP port 47740 or UDP port
47741.
