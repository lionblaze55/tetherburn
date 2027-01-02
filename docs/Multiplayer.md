# Multiplayer

Up to six people can race together, with bots to fill the grid to eight if you want them. Phones and computers can share a room. Everyone needs the same version of the game.

## With a room code

One person taps **Host a room** and gets a five-character code. Everyone else types it in and taps **Join**.

A public server (PeerJS's) introduces the players, then the game talks directly between them. If your
networks don't allow that, it goes through a public relay instead, which adds a little delay.

## On the same Wi-Fi

**Host on this network** opens a room that works with no internet at all. It shows up by itself on the
others' Multiplayer screens. If it doesn't, type the address from the host's screen.

## In the lobby

**Racers** lists everyone who will race. A new room starts with two bots, and the host can change that:

- **Add a bot** adds one more, as good as the last one, until there are eight racers.
- Tap a bot to set how good it is, from Relaxed to Brutal. Each bot has its own setting. Better bots drive
  better, and have better parts if pods aren't even.
- Tap a bot or a player to find the button that removes them from the room.

If someone joins when all eight places are taken, a bot leaves to make room.

Under **Match settings** the host picks the course, speed, laps, whether wrecking and items are on, and
whether pods are [even](Modes-and-courses.md#quick-race), which they are unless the host turns it off. Changing the settings asks everyone to say
they're ready again; changing the bots doesn't. The race starts when all are ready and the host says so.

You can go to the Workshop from the lobby; the room sees your changes.

## Cups

Turn on **Race a whole cup** under Match settings to race all four courses of a cup, with points for every
place. The lobby shows how many points everyone has between races. After the fourth, the first three get extra
prize money. Changing the cup starts the points again. In a team cup, the teams' points add up too.

## Teams

The host can turn on **Teams**, which splits the racers into Blue and Orange. The host can move any player or
bot to the other team, and players can move themselves. Each team needs at least one racer, but the sizes
don't have to match.

Every place is worth points: 10, 8, 6, 5, 4, 3, 2, 1. The team with the most wins, and if it's a tie, the
winner's team does. When one team is bigger, only its best finishers count, as many as the smaller team has.
The score so far is in the corner during the race.

Teammates can't wreck each other, and harpoons and mines leave them alone. Tethers and engine glow are in
the team's colour, so you can tell who's who. Everyone on the winning team gets an extra 200 cr.

## During a race

The host's device runs the race, so the host should be whoever has the best connection. The game makes up for
the time messages take, so a guest sees pods where they really are, and perfectly timed kicks and snaps count just
as they do for the host. On a very slow connection (more than about 200 ms) others can still seem to slide a little.

Everyone drives with the steering help from their own settings, whatever the host has.

Pausing isn't possible; the pause button opens a menu to leave. If someone drops out, the game drives their pod to the end.
If the host leaves, the room closes.

Prize money counts, at a lower rate than quick races.

## Running your own server

Room codes go through `0.peerjs.com`. If you run your own
[PeerJS server](https://github.com/peers/peerjs-server), put its address in
**Settings › Multiplayer connection** on every device.
