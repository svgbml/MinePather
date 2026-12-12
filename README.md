# MinePather

A Fabric client mod for Minecraft 1.16.5 to 1.21.11 that finds parkour routes where there's no visible path (from a footpath onto bushes, up a tree, across to a roof) and draws them, so you can run them yourself. It's built in the style of [Baritone](https://github.com/cabaletta/baritone), but it's parkour-first, and every jump is checked with an exact copy of vanilla movement physics.

This edition only draws routes: it never presses your keys or turns your camera, so you run every route yourself. The decisions are in [docs/DECISIONS.md](docs/DECISIONS.md).

## Installing

Pick the jar for your Minecraft version. Each jar is built against the newest version in its row and claims only the versions in that row.

| Minecraft | Download |
|---|---|
| 1.21.11 | [minepather-0.3.0-mc1.21.11.jar](https://github.com/svgbml/MinePather/releases/download/v0.3.0/minepather-0.3.0-mc1.21.11.jar) |
| 1.21.9 – 1.21.10 | [minepather-0.3.0-mc1.21.10.jar](https://github.com/svgbml/MinePather/releases/download/v0.3.0/minepather-0.3.0-mc1.21.10.jar) |
| 1.21.6 – 1.21.8 | [minepather-0.3.0-mc1.21.8.jar](https://github.com/svgbml/MinePather/releases/download/v0.3.0/minepather-0.3.0-mc1.21.8.jar) |
| 1.21.5 | [minepather-0.3.0-mc1.21.5.jar](https://github.com/svgbml/MinePather/releases/download/v0.3.0/minepather-0.3.0-mc1.21.5.jar) |
| 1.21.4 | [minepather-0.3.0-mc1.21.4.jar](https://github.com/svgbml/MinePather/releases/download/v0.3.0/minepather-0.3.0-mc1.21.4.jar) |
| 1.21 – 1.21.1 | [minepather-0.3.0-mc1.21.1.jar](https://github.com/svgbml/MinePather/releases/download/v0.3.0/minepather-0.3.0-mc1.21.1.jar) |
| 1.20.5 – 1.20.6 | [minepather-0.3.0-mc1.20.6.jar](https://github.com/svgbml/MinePather/releases/download/v0.3.0/minepather-0.3.0-mc1.20.6.jar) |
| 1.20.3 – 1.20.4 | [minepather-0.3.0-mc1.20.4.jar](https://github.com/svgbml/MinePather/releases/download/v0.3.0/minepather-0.3.0-mc1.20.4.jar) |
| 1.20 – 1.20.1 | [minepather-0.3.0-mc1.20.1.jar](https://github.com/svgbml/MinePather/releases/download/v0.3.0/minepather-0.3.0-mc1.20.1.jar) |
| 1.19.4 | [minepather-0.3.0-mc1.19.4.jar](https://github.com/svgbml/MinePather/releases/download/v0.3.0/minepather-0.3.0-mc1.19.4.jar) |
| 1.19.1 – 1.19.2 | [minepather-0.3.0-mc1.19.2.jar](https://github.com/svgbml/MinePather/releases/download/v0.3.0/minepather-0.3.0-mc1.19.2.jar) |
| 1.18 – 1.18.2 | [minepather-0.3.0-mc1.18.2.jar](https://github.com/svgbml/MinePather/releases/download/v0.3.0/minepather-0.3.0-mc1.18.2.jar) |
| 1.17 – 1.17.1 | [minepather-0.3.0-mc1.17.1.jar](https://github.com/svgbml/MinePather/releases/download/v0.3.0/minepather-0.3.0-mc1.17.1.jar) |
| 1.16.4 – 1.16.5 | [minepather-0.3.0-mc1.16.5.jar](https://github.com/svgbml/MinePather/releases/download/v0.3.0/minepather-0.3.0-mc1.16.5.jar) |

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) for your Minecraft version with the official launcher (or make a Fabric instance in Prism, Modrinth App or CurseForge).
2. Download [Fabric API](https://modrinth.com/mod/fabric-api) for the same version and put it in the `mods` folder (`%APPDATA%\.minecraft\mods` for the official launcher).
3. Put the MinePather jar from the table in the same `mods` folder. Delete any older `minepather-*.jar` there first: two copies of the mod won't start.
4. Start the Fabric profile. Open any singleplayer world or join a server, then type `#help` in chat.

1.16.5 and 1.17.1 need Java 16 or newer. The official launcher starts 1.16.5 with Java 8, so set the profile's Java executable to a Java 17 install (Prism and the Modrinth App let you pick one per instance).

Not covered yet: 1.20.2, 1.21.2 – 1.21.3, Minecraft 26.x (its mods need Java 25 to build), and versions before 1.16 (Fabric API and Mojang's names don't reach back there, so 1.7.2, 1.8 and 1.12 need a separate port on Legacy Fabric or Ornithe).

To skip the launcher, `.\gradlew.bat :1.21.11:runClient` starts a test client with the mod already loaded (any version from the table works in place of 1.21.11).

## In-game commands

Type commands in chat starting with `#`, as in Baritone: `#path 10 64 -3`, `#stop`. These messages stay on your computer and are never sent to the server. The same commands also work as `/pk path 10 64 -3`. Typing `#` shows suggestions for the commands and their arguments, the same as for `/` commands (Tab completes).

Press **M** to open the MinePather menu. Its buttons do what the commands below do: Show a path (find the route to a block and draw it), Checkpoints (a list you can add to, remove from and clear), Save chunks around me, Stop route, and Settings (ignore fall damage, show barriers, jump difficulty, how many chunks to save, key binds, and developer tools with the hitbox check). Hover a button to see its `#` command. The menu doesn't pause the game. While a route is searched for, its status shows in the top left; press **X** (or `#stop`) to stop it.

A blue line shows the route that was found, the goal glows green and the checkpoints still to come glow yellow, as in Baritone. The line is hidden by blocks in front of it.

Press **B** to show barriers: barriers, light blocks and structure voids within 24 blocks of you get the marker the game shows when you hold a barrier in creative (the icon in the middle of the block), without holding anything, and barriers also get a faint red box on their hitbox, so a map's invisible walls and ceilings show up. Before 1.18 the game has no structure void marker, so those versions show barriers and light blocks only (light blocks exist from 1.17). Press B again (or `#barriers false`) to hide them. The idea comes from the Visible Barriers mod, which doesn't exist for every version.

Press **K** to save the loaded chunks around you (`#export chunks`, radius 4 unless you change it in the menu's settings). In singleplayer an export also keeps what the command blocks say, so the lab knows the map's buttons and plates. You can change the keys in the menu's settings or under Options > Controls > Key Binds > MinePather.

Version 0.1.0 didn't know `#` yet: there, a `#` message went to the server as normal chat.

| Command | What it does |
|---|---|
| `#help` | List the commands. |
| `#path <x> <y> <z>` / `#path <x> <z>` | Find the route (through the checkpoints) and draw it. Every plan is played in the physics instead of the game, so it takes as long as the planning does. The chat says how many seconds of running it is, or that it only got part of the way. |
| `#path clear` | Hide the drawn path (`#stop` does too). |
| `#checkpoint add <x> <y> <z>` | Add a checkpoint. A path first goes to each checkpoint in order, then to its goal. Checkpoints stay until you clear them, so a long route can be split into parts. |
| `#checkpoint here` | Add a checkpoint at the block your feet are in. |
| `#checkpoint list` / `clear` / `remove <number>` | Show, clear or remove checkpoints. |
| `#stop` | Stop a path search and hide the path. |
| `#ignorefall <true\|false>` | Treat falls as harmless, for maps with fall damage turned off. |
| `#difficulty [0-10]` | How hard the jumps on a route may be (default 8, also a slider in Settings). 10 takes the fastest route however hard its jumps; lower takes a longer route with easier jumps. Without a number it shows the current setting. |
| `#barriers [true\|false]` | Show or hide barriers, light blocks and structure voids near you (same as **B**; without an argument it switches). |
| `#export <radius>` | Save the blocks within that many blocks of you to `.minecraft/minepather/exports/` for the offline lab. |
| `#export <x1> <y1> <z1> <x2> <y2> <z2>` | Same, for the area between two corners. |
| `#export chunks [radius]` | Save whole loaded chunks around you, full height, within `radius` chunks (default 4, at most 12). Chunks your client hasn't loaded are saved as air. |
| `#hitboxes` | Check the built-in block shapes (used by tests and hand-built lab maps) against the game's own hitbox for every block state, and write the differences to `.minecraft/minepather/hitboxes.txt`. Planning in-game always uses the game's own hitboxes. |


The planner first sketches a rough route over the blocks it can stand on (the guide map), then searches real key presses along it. The sketch is hopeful about jumps, so on a decorated map it can point at a leap nobody makes. When a search gets nowhere (out of time twice, or out of moves), the mod says `can't make the step ...`, bans that step (and the same jump one block over) for the rest of the route, and sketches the next best way. When nothing connects any more, it looks further around: 48 blocks past player and goal at first, growing by 16 up to 96, and never more than 128 blocks from you, sideways or up and down (a goal further away is approached in parts; a goal within that reach keeps at least 24 blocks of room past it, so a tower climbed from its far side still fits). If even the largest area has no other way, the bans cut the only one, often a step whose search just ran out of time: the bans are lifted and that step gets four more searches. So a route can take a while to find on a new map, but it finds routes that wind far away before they come back. The sketch is kept as long as the blocks, the goal and the area stay the same, so only the first plan of a leg waits for it. It knows that slime throws you back up about as high as you fell onto it (from any floor a jump could fall from onto it) and that a high bounce stays long enough in the air to carry you across a gap, that water and slime take a fall of any height, that a waterlogged ladder climbs like a dry one, and that you swim at about 0.19 blocks per tick.

Maps often wire buttons and pressure plates to command blocks. In singleplayer the mod reads what those command blocks say, and knows the ones that teleport you (`tp`) or change your speed, slowness, jump boost or blindness (`effect give`, `effect clear`, and the pre-1.13 `effect @p <id> <seconds> <amplifier>` that older maps still have). It plans as if pressing such a button or stepping on such a plate were one more move: a route can lead up to a teleport button and press it (a right click on it) when the other side is where it needs to be, which means nearer the goal than the button (a map's back-to-the-lobby button is never pressed), and picks up jump boost or speed when that's what gets it up or across. Each plan ends at the trigger, and the next one is made from where it puts you, with the effects it gave; with jump boost or speed, the route sketch reckons with higher and longer jumps. Commands with a condition (`execute if ...`), a selector filter (`@a[...]`) or relative coordinates are left out, since they can't be judged ahead. On a multiplayer server the client isn't told what command blocks say, so there it doesn't know about them.

### Multiplayer

Everything runs on your client, so it works the same on a server as in singleplayer. It only sees chunks your client has loaded (your render distance), and it can't use a map's buttons and plates (see above). This edition never moves you: it only draws the route.

To test a server's parkour offline, stand near it and run `#export chunks 4`, then load the file in the lab:

```powershell
.\gradlew.bat :core:run --args="C:\path\to\map-20261211-153000.json --goal 10 64 -3 --trace"
```

## Building

You need JDK 21. Loom is pinned to 1.17 and [Stonecutter](https://stonecutter.kikugie.dev/) to 0.9.8 because their newer versions need Java 25.

One source tree in `src/` serves every Minecraft version. Lines that differ between versions sit behind Stonecutter comments such as `//? if >=1.21 {`, and each version builds in `versions/<version>/` with its own `gradle.properties` (Minecraft version, Fabric API version, the versions the jar claims). Version-specific calls are gathered in `Compat.java` and `Gfx.java` where possible.

Player movement also changes between versions. The physics in `core/` is a copy of 1.20.1, and `MoveRules` switches in what each other version does differently, found by comparing the game's own movement code of every supported version with 1.20.1. These differences include:
- no supporting block before 1.20, so friction at an edge comes from the block under your centre
- a one-tick sprint lag in the air before 1.19.4
- the new step-up from 1.21
- the input and fall-damage changes of 1.21.2 and 1.21.5

The mod picks the rules of the version it runs in. The lab uses 1.20.1, or another version with `-Dminepather.mc=1.21.4`.

```powershell
.\gradlew.bat assemble
```

That builds every version; the jars end up in `versions/<version>/build/libs/minepather-<version>+<minecraft>.jar`. One version only:

```powershell
.\gradlew.bat :1.21.11:build
```

To add a version, add it to the `versions` list in `settings.gradle`, give it a `versions/<version>/gradle.properties`, and fix what doesn't compile with `//?` conditions. The source in `src/` is kept in the 1.20.1 state (`stonecutter.gradle`); don't edit the generated copies under `versions/*/build/`.

## Offline lab

Plan a route on an exported map without opening Minecraft, then replay it in the physics to check that it really arrives:

```powershell
.\gradlew.bat :core:run --args="C:\path\to\map.json --goal 10 64 -3 --trace"
```

Other options: `--start x y z` (defaults to where you stood when exporting), `--ignore-fall`, `--fall-damage N` (take up to N fall damage per drop, as a survival player may; without it the planner takes none), `--budget <ms>`, `--via x y z` (a checkpoint; repeat it for more, visited in order), `--area x1 y1 z1 x2 y2 z2` (keep the planner inside this box, for a map whose outside is off limits) and `--guide` (print the rough route the planner's guide map has in mind). With `--trials N --name "<jump type>"` the lab runs the whole thing N times, each from a start up to 0.15 blocks away from the given one (you never stand on exactly the same spot twice), and prints the success rate as `jump type | jumps attempted | jumps made | % success rate`. Like the mod, the lab plays a partial plan and plans on from its end with the time the plan's run leaves (or, for a plan too short for that, waits until the player stands still and plans again), up to 40 times.

Trial runs append their table, with the date and the code version, to [docs/LAB_LOG.md](docs/LAB_LOG.md). The log's top section adds up every run's jumps attempted and made, per code version (newest first) and over all versions; it is rebuilt after each run, or by hand with `java -cp <core jar> io.github.svgbml.minepather.core.lab.LabLogTotals`. The planner's time budget counts CPU time in the lab, so several runs side by side each get the same search, and a short warm-up that isn't counted comes first (Java's first searches are far slower).

### Jump course

A test course with one station for each jump in [docs/PARKOUR_JUMPS.md](docs/PARKOUR_JUMPS.md): straight jumps, ceilings, neos, thin landings, climbing, bounces, floors, long drops and eight jumps found on a real map (trapdoor strips, a window sill under a pane, a ladder top, a gap between iron trapdoors, a momentum chain, an edge jump off a slab beam), plus more database jumps (4+0.5, 5-1, 4x2, 3x3, 3bc, an ice headhitter run, staircase, gap, winged, slab and climb neos, a squeeze, a ladder launch, slabs on ice and odd landing blocks such as anvils, cauldrons, chests and lily pads), four jumps from Ascend (a 100-block drop into a small pool, a 13-block drop onto slime that bounces you 5 up, a 74-block fall onto slime that bounces you 16 up and across, and a spiral of single glowstone blocks whose steps go in diagonally past a corner), and four map mechanics from Ascend, Doomsday Parkour and Parkour Limbo (the one teleport button of three, a jump boost plate before a high ledge, a speed plate before a 5-block gap, and a gap taken blinded, without a sprint). There are 109 stations, side by side, 10 blocks apart along x. Each one runs along +z, from a run-up to a goal block.

```powershell
.\gradlew.bat :core:run --args="course write maps"
```

This writes three files to `core/maps/`:

- `jump-course.json`: the whole course as a map file.
- `jump-course-stations.json`: each station's name, start, goal, planning area and expected difficulty.
- `jump_course.mcfunction`: `setblock` commands that build the course in a real world, command blocks with their commands (put it in a datapack and run `/function`).

```powershell
.\gradlew.bat :core:run --args="course run"
```

```powershell
.\gradlew.bat :core:run --args="course check"
```

`course run` plans every station and replays the plan in the physics. Add `--trials N` to attempt every station N times from slightly different start spots, spread over the processor's cores, and get the success rate per jump type plus why attempts failed; `--early-stop` stops a station after 20 failed attempts in a row without a success, and `--budget <ms>` sets the planner's time per plan (2000 by default). Each attempt works like the mod: after a partial plan it plans on from its end, or stops first when the plan was too short to plan past. Course attempts ignore fall damage: they test whether a jump is made, not what it costs. `course check` skips the planner: it tries sprinting straight at the goal with every jump and let-go tick, which proves a station possible in the physics. Both take a filter, either a station name such as `4b` or a section such as `neo`.

Three stations are controls that must fail: `5b` (a 5-block gap on flat ground), `too-high` (+1.5 blocks) and `trapdoor-stack` (open trapdoors stacked on a wall). They get a table of their own after the results and stay out of the success rate, which counts only jumps that can be made; a control that gets made shows up there as a bug.

## Layout

- `core/` is plain Java without Minecraft: the movement physics, the block shapes, the route planner, the map file format and the lab. Everything is tested here.
- `src/` is the Fabric mod: commands, the world snapshot, the driver that finds routes and draws them, and show barriers. It builds for every Minecraft version in `versions/` (see Building).
- `python-sim/` is the Python reference simulator the Java physics was ported from. `make_parity.py` writes the per-tick traces that `ParityTest` checks the Java physics against.
