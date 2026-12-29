# Multiplayer

Up to six people can race together, with the game's own racers filling the grid to eight if you want
them. Phones and computers can share a room. Everyone needs the same version of the game.

## With a room code

One person taps **Host a room** and gets a five-character code. Everyone else types it in and taps **Join**.

A public server (PeerJS's) introduces the players, then the game talks directly between them. If your
networks don't allow that, it goes through a public relay instead, which adds a little delay.

## On the same Wi-Fi

**Host on this network** opens a room that works with no internet at all. It shows up by itself on the
others' Multiplayer screens. If it doesn't, type the address from the host's screen.

## In the lobby

Under **Match settings** the host picks the course, speed, laps, computer racers, whether wrecking and items are on, and whether everyone races
their own parts or the same stock ones. Changing anything asks everyone to say they're ready again. The
race starts when all are ready and the host says so.

You can go to the Workshop from the lobby; the room sees your changes.

## During a race

The host's device runs the race, so the host should be whoever has the best connection. Pausing isn't
possible; the pause button opens a menu to leave. If someone drops out, the game drives their pod to the end.
If the host leaves, the room closes.

Prize money counts, at a lower rate than quick races.

## Running your own server

Room codes go through `0.peerjs.com`. If you run your own
[PeerJS server](https://github.com/peers/peerjs-server), put its address in
**Settings › Multiplayer connection** on every device.
