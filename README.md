# MinePather

A Fabric client mod for Minecraft 1.16.5 to 1.21.11 that finds parkour routes where there's no visible path (from a footpath onto bushes, up a tree, across to a roof) and draws them, so you can run them yourself. It's built in the style of [Baritone](https://github.com/cabaletta/baritone), but it's parkour-first, and every jump is checked with an exact copy of vanilla movement physics.

This edition only draws routes: it never presses your keys or turns your camera, so you run every route yourself. The decisions are in [docs/DECISIONS.md](docs/DECISIONS.md).

## Installing

Pick the jar for your Minecraft version. Each jar is built against the newest version in its row and claims only the versions in that row.

| Minecraft | Download |
|---|---|
| 1.21.11 | [minepather-0.5.0-mc1.21.11.jar](https://github.com/svgbml/MinePather/releases/download/v0.5.0/minepather-0.5.0-mc1.21.11.jar) |
| 1.21.9 – 1.21.10 | [minepather-0.5.0-mc1.21.10.jar](https://github.com/svgbml/MinePather/releases/download/v0.5.0/minepather-0.5.0-mc1.21.10.jar) |
| 1.21.6 – 1.21.8 | [minepather-0.5.0-mc1.21.8.jar](https://github.com/svgbml/MinePather/releases/download/v0.5.0/minepather-0.5.0-mc1.21.8.jar) |
| 1.21.5 | [minepather-0.5.0-mc1.21.5.jar](https://github.com/svgbml/MinePather/releases/download/v0.5.0/minepather-0.5.0-mc1.21.5.jar) |
| 1.21.4 | [minepather-0.5.0-mc1.21.4.jar](https://github.com/svgbml/MinePather/releases/download/v0.5.0/minepather-0.5.0-mc1.21.4.jar) |
| 1.21 – 1.21.1 | [minepather-0.5.0-mc1.21.1.jar](https://github.com/svgbml/MinePather/releases/download/v0.5.0/minepather-0.5.0-mc1.21.1.jar) |
| 1.20.5 – 1.20.6 | [minepather-0.5.0-mc1.20.6.jar](https://github.com/svgbml/MinePather/releases/download/v0.5.0/minepather-0.5.0-mc1.20.6.jar) |
| 1.20.3 – 1.20.4 | [minepather-0.5.0-mc1.20.4.jar](https://github.com/svgbml/MinePather/releases/download/v0.5.0/minepather-0.5.0-mc1.20.4.jar) |
| 1.20 – 1.20.1 | [minepather-0.5.0-mc1.20.1.jar](https://github.com/svgbml/MinePather/releases/download/v0.5.0/minepather-0.5.0-mc1.20.1.jar) |
| 1.19.4 | [minepather-0.5.0-mc1.19.4.jar](https://github.com/svgbml/MinePather/releases/download/v0.5.0/minepather-0.5.0-mc1.19.4.jar) |
| 1.19.1 – 1.19.2 | [minepather-0.5.0-mc1.19.2.jar](https://github.com/svgbml/MinePather/releases/download/v0.5.0/minepather-0.5.0-mc1.19.2.jar) |
| 1.18 – 1.18.2 | [minepather-0.5.0-mc1.18.2.jar](https://github.com/svgbml/MinePather/releases/download/v0.5.0/minepather-0.5.0-mc1.18.2.jar) |
| 1.17 – 1.17.1 | [minepather-0.5.0-mc1.17.1.jar](https://github.com/svgbml/MinePather/releases/download/v0.5.0/minepather-0.5.0-mc1.17.1.jar) |
| 1.16.4 – 1.16.5 | [minepather-0.5.0-mc1.16.5.jar](https://github.com/svgbml/MinePather/releases/download/v0.5.0/minepather-0.5.0-mc1.16.5.jar) |

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) for your Minecraft version with the official launcher (or make a Fabric instance in Prism, Modrinth App or CurseForge).
2. Download [Fabric API](https://modrinth.com/mod/fabric-api) for the same version and put it in the `mods` folder (`%APPDATA%\.minecraft\mods` for the official launcher).
3. Put the MinePather jar from the table in the same `mods` folder. Delete any older `minepather-*.jar` there first: two copies of the mod won't start.
4. Start the Fabric profile. Open any singleplayer world or join a server, then type `#help` in chat.

1.16.5 and 1.17.1 need Java 16 or newer. The official launcher starts 1.16.5 with Java 8, so set the profile's Java executable to a Java 17 install (Prism and the Modrinth App let you pick one per instance).

Not covered yet: 1.20.2, 1.21.2 – 1.21.3, Minecraft 26.x (its mods need Java 25 to build), and versions before 1.16 (Fabric API and Mojang's names don't reach back there, so 1.7.2, 1.8 and 1.12 need a separate port on Legacy Fabric or Ornithe).

To skip the launcher, `.\gradlew.bat :1.21.11:runClient` starts a test client with the mod already loaded (any version from the table works in place of 1.21.11).

## In-game commands

Type commands in chat starting with `#`, as in Baritone: `#path 10 64 -3`, `#stop`. These messages stay on your computer and are never sent to the server as chat. One exception, on 1.19.1 and 1.19.2 only: a server with chat preview turned on may get what you type while you type it, `#` commands included; set Chat Preview to Off in Options > Chat Settings there. The same commands also work as `/pk path 10 64 -3`. Typing `#` shows suggestions for the commands and their arguments, the same as for `/` commands (Tab completes).

Press **M** to open the MinePather menu. Its buttons do what the commands below do: Show a path (find the route to a block and draw it), Checkpoints (a list you can add to, remove from and clear), Waypoints (those of Xaero's Minimap and JourneyMap, to pick as goal or checkpoint), Save chunks around me, Stop route, and Settings (ignore fall damage, fall damage per drop, health to keep, show barriers, jump difficulty, how many chunks to save, colour by difficulty, coach, keys, and developer tools with the hitbox check). Hover a button to see its `#` command. The menu doesn't pause the game. While a route is searched for, its status shows in the top left; press **X** (or `#stop`) to stop it.

The settings and your checkpoints are kept in `.minecraft/config/minepather.json`, so they're still there after a restart. Checkpoints belong to a world: each singleplayer save and each server address has its own, and joining it brings them back.

A line shows the route that was found, the goal glows green and the checkpoints still to come glow yellow, as in Baritone. The line is blue where you walk, and each jump is yellow to red by how hard it is: yellow for any jump over a small gap (or none), red for one at the limit, such as a 4-block gap on flat ground or 3 blocks up onto one block higher. It goes by the gap the jump crosses with nothing under your feet, against the longest a jump with its time in the air can cross. Swimming, climbing and stepping off a ledge stay blue; Colour by difficulty in Settings turns that off. The line is hidden by blocks in front of it.

With the coach on (`#coach`, or in Settings; on by default), a path drawn with `#path` also shows, over the hotbar, the keys the plan presses where you stand (W, A, S, D, sprint, jump, sneak), which way to turn and when the next jump comes, and a see-through ghost player runs the path half a second ahead of you. It only shows: it never presses a key.

Press **B** to show barriers: barriers within 64 blocks of you (48 up and down) get a faint red box on their hitbox, without holding anything, so a map's invisible walls and ceilings show up. A barrier stays shown until you come back in range and it's gone, or you're more than 96 blocks away, so a wall you run along stays put. Press B again (or `#barriers false`) to hide them. The idea comes from the Visible Barriers mod, which doesn't exist for every version.

Look at a block and press **H** to show the path to it; **C** adds the block as a checkpoint and **Backspace** removes the last checkpoint. A run started with a key reports on screen only: its messages stay in the top-left block for a few seconds (3 for key feedback, 5 for results, 8 for failures), until you start a new one or stop. A run started with a command also reports in chat.

With the [Freecam](https://modrinth.com/mod/freecam) mod installed, these keys use the spot the free camera looks at, so you can fly over a map, pick a roof far away and press H to see the path to it, without leaving freecam.

Press **K** to save the loaded chunks around you (`#export chunks`, radius 4 unless you change it in the menu's settings). In singleplayer an export also keeps what the command blocks say, so the lab knows the map's buttons and plates. You can change the keys in the menu's settings or under Options > Controls > Key Binds > MinePather.

Version 0.1.0 didn't know `#` yet: there, a `#` message went to the server as normal chat.

| Command | What it does |
|---|---|
| `#help` | List the commands. |
| `#path <x> <y> <z>` / `#path <x> <z>` | Find the route (through the checkpoints) and draw it. Every plan is played in the physics instead of the game, so it takes as long as the planning does. The chat says how many seconds of running it is, or that it only got part of the way. The goal and checkpoints must be within 256 blocks of you, in loaded chunks. |
| `#path clear` | Hide the drawn path (`#stop` does too). |
| `#path hide` / `#path show` | Stop or start drawing the route's line, also while walking; the goal boxes stay. Saved, and in Settings as Show route. |
| `#checkpoint add <x> <y> <z>` | Add a checkpoint. A path first goes to each checkpoint in order, then to its goal. Checkpoints stay until you clear them, so a long route can be split into parts. |
| `#checkpoint here` | Add a checkpoint at the block your feet are in. |
| `#checkpoint list` / `clear` / `remove <number>` | Show, clear or remove checkpoints. |
| `#waypoints` | List the waypoints Xaero's Minimap and JourneyMap saved for this world and dimension. MinePather only reads their files. |
| `#path waypoint <name>` / `#checkpoint waypoint <name>` | Draw the path to a waypoint, or add it as a checkpoint. A waypoint without a height goes on the highest block there. |
| `#path player <name>` | Draw the path to where another player stands now. |
| `#path highest [radius]` | Draw the path to the highest spot within that many blocks. |
| `#stop` | Stop a path search and hide the path. |
| `#ignorefall <true\|false>` | Treat falls as harmless, for maps with fall damage turned off. |
| `#falldamage [0-20]` | How much fall damage one drop may cost, in half-hearts (default 0: none), so a survival route can take a shorter way down. Also a slider in Settings. |
| `#minhealth [1-20]` | Never take a drop that leaves less health than this, in half-hearts (default 12, six hearts). Also a slider in Settings. |
| `#coach [true\|false]` | Show the keys to press and a ghost runner on a path `#path` draws (without an argument it switches). |
| `#difficulty [0-10]` | How hard the jumps on a route may be (default 8, also a slider in Settings). 10 takes the fastest route however hard its jumps; lower takes a longer route with easier jumps. Without a number it shows the current setting. |
| `#barriers [true\|false]` | Show or hide the red boxes on barriers near you (same as **B**; without an argument it switches). |
| `#toggle [name] [true\|false]` | Switch what a route may use (also **Settings > Toggles**): `neos`, `headhitters` and `airturns` (jumps that steer in the air, round a corner or a wall; off turns neos off too). All on by default. Without a name it lists them; without true or false it switches. |
| `#alternative` | The route goes where you can't (an invisible border, a button or door you can't use): wall off the rest of the shown path, except near you and the goal, and find another way. Use it again to wall off more. Also **Another way** in the menu. `#path` checks a route only with its own physics, so a shown path can still go where you can't.|
| `#walls` / `#walls clear` | How many places are taken as walls here (walled off by `#alternative`), or forget them. They last until you leave the world. |
| `#forget` | Forget the routes remembered in this world (this dimension only); see Route memory below. |
| `#forget here` | Forget the remembered routes within 16 blocks of you. |
| `#export <radius>` | Save the blocks within that many blocks of you to `.minecraft/minepather/exports/` for the offline lab. |
| `#export <x1> <y1> <z1> <x2> <y2> <z2>` | Same, for the area between two corners. |
| `#export chunks [radius]` | Save whole loaded chunks around you, full height, within `radius` chunks (default 4, at most 32: as far as Minecraft loads chunks). **K** and the menu save the radius set in Settings (up to 12). Chunks your client hasn't loaded are saved as air. |
| `#hitboxes` | Check the built-in block shapes (used by tests and hand-built lab maps) against the game's own hitbox for every block state, and write the differences to `.minecraft/minepather/hitboxes.txt`. Planning in-game always uses the game's own hitboxes. |


The planner first sketches a rough route over the blocks it can stand on (the guide map), then searches real key presses along it. The sketch is hopeful about jumps, so on a decorated map it can point at a leap nobody makes. When a search gets nowhere (out of time twice, or out of moves), the mod says `can't make the step ...`, bans that step (and the same jump one block over) for the rest of the route, and sketches the next best way. When nothing connects any more, it looks further around: 48 blocks past player and goal at first, growing by 16 up to 96, and never more than 128 blocks from you, sideways or up and down (a goal further away is approached in parts; a goal within that reach keeps at least 24 blocks of room past it, so a tower climbed from its far side still fits). If even the largest area has no other way, the bans cut the only one, often a step whose search just ran out of time: the bans are lifted and that step gets four more searches. So a route can take a while to find on a new map, but it finds routes that wind far away before they come back. A search that only got as far as the bottom of a drop it can't climb back up (a pit or shaft whose one way out it couldn't find in time) doesn't drop you in: the plan stops before the drop, and that way out is banned so the next plan goes round. The sketch is kept as long as the blocks, the goal and the area stay the same, so only the first plan of a leg waits for it; the places to stand it found are kept too while the blocks and the area stay, so a new goal, a ban or a new effect there only redoes the sketch's distances (about a fifth less time). It knows that slime throws you back up about as high as you fell onto it (from any floor a jump could fall from onto it) and that a high bounce stays long enough in the air to carry you across a gap, that water and slime take a fall of any height, that a waterlogged ladder climbs like a dry one, and that you swim at about 0.19 blocks per tick.

Maps often wire buttons and pressure plates to command blocks. In singleplayer the mod reads what those command blocks say, and knows the ones that teleport you (`tp`) or change your speed, slowness, jump boost, blindness, slow falling or levitation (`effect give`, `effect clear`, and the pre-1.13 `effect @p <id> <seconds> <amplifier>` that older maps still have). It plans as if pressing such a button or stepping on such a plate were one more move: a route can lead up to a teleport button and press it (a right click on it) when the other side is where it needs to be, which means nearer the goal than the button (a map's back-to-the-lobby button is never pressed), and picks up jump boost or speed when that's what gets it up or across. Each plan ends at the trigger, and the next one is made from where it puts you, with the effects it gave; with jump boost or speed, the route sketch reckons with higher and longer jumps, with slow falling with longer glides, and with levitation with how high it lifts you before it runs out. A selector that picks players by where they are (`@p[distance=..3]`, `@a[x=..,y=..,z=..,dx=..,dy=..,dz=..]`, also in `execute as` or `execute if entity`) is followed the way the game works it out from the command block: a button whose command only picks you near its command block is pressed from there. A repeating command block that runs by itself (always active, or powered) with such a selector is an area: walking into it teleports you or gives the effect, and the planner uses that the same way. Commands with any other condition (`execute if block`, `unless`, scores, tags, game modes) or relative coordinates are left out, since they can't be judged ahead, and so are doors and bridges a button opens through redstone. On a multiplayer server the client isn't told what command blocks say, so there it doesn't know about them.

### Finding blocks: an easter egg hunt

`#find <block>` looks through every loaded chunk for a block, as for the eggs of an easter egg hunt: `#find player_head` finds the heads (on the floor and on walls), and more ids can follow (`#find diamond_ore deepslate_diamond_ore`). Each one gets a gold box and a beam that rises 64 blocks from it, so one hidden in a hedge or under the floor still shows over the hills. The top right counts them (`Find player_head: 3 / 12`) and says where the nearest one still to find is. A block counts as found once you touch it or click it, or when it vanishes while you stand next to it (a map that takes an egg away when you collect it). Found blocks get a green outline and stay found for that world, also after a restart; `#find reset` forgets them.

- `#find this`: hunt the block you look at. For a player head, only heads with the same skin count, so a map's egg heads are told apart from its decoration heads.
- `#find biome cherry_grove`: show where a biome is in the loaded chunks (a blue beam in each chunk that has it), caves included.
- `#find cluster 8 diamond_ore`: show places where at least 8 of a block sit together (at most 2 blocks apart), in orange boxes, biggest first.
- `#find entity cow`: make every cow glow through walls (any entity id, like `armor_stand` or `villager`), as far as the server sends them.
- `#find area x1 y1 z1 x2 y2 z2` keeps the hunt inside a box (`#find area here 50` for a box around you, `#find area off` to lift it). Use it for a hunt on one map, or when a common block hits the 20,000 cap.
- **N** (or `#find next`) shows the path to the nearest block still to find, or the nearest group or biome spot.`#find list` names the nearest ten and `#find off` ends the hunt.

All of this is also in the menu: **M**, then **Find…**. Its boxes grey in the rest of a block, biome or entity id as you type, and the Find button takes it. The same screen goes to a player (pick one from the list, or the nearest) and to the highest spot within a distance you set.

The client only knows the chunks it has loaded (your render distance), so walk around for eggs further away. Servers with anti-xray hide ores you can't see, so `#find` can't find those there.

### Route memory

This edition doesn't walk, so it doesn't remember anything itself, but it uses the routes MinePather+ remembered in the same game folder.

`#path` prefers remembered sections that lead toward its goal, above all the climbs that go up: their blocks count as cheaper in the rough route, but every jump is still planned and checked with the physics, so a way that no longer works is simply not used, and a section whose blocks are gone is forgotten. Once a goal is set, the sections that apply show as a faint violet line under the planned route, and the status line ends with a grey `· used memory` while the plan stands on one.

The memory is a text file per world (or server) and dimension in `.minecraft/minepather/routes/`. `#forget` clears this world's dimension and `#forget here` the sections within 16 blocks of you. The lab reads a memory file with `--routes <file>` and never writes it.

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

Other options: `--start x y z` (defaults to where you stood when exporting), `--ignore-fall`, `--fall-damage N` (take up to N fall damage per drop, as a survival player may; without it the planner takes none), `--budget <ms>`, `--via x y z` (a checkpoint; repeat it for more, visited in order), `--area x1 y1 z1 x2 y2 z2` (keep the planner inside this box, for a map whose outside is off limits) `--guide` (print the rough route the planner's guide map has in mind) and `--routes <file>` (plan with a route memory file from the game, see Route memory; the lab never writes it). With `--trials N --name "<jump type>"` the lab runs the whole thing N times, each from a start up to 0.15 blocks away from the given one (you never stand on exactly the same spot twice), and prints the success rate as `jump type | jumps attempted | jumps made | % success rate`. Like the mod, the lab plays a partial plan and plans on from its end with the time the plan's run leaves (or, for a plan too short for that, waits until the player stands still and plans again), up to 40 times.

Trial runs add their table, with the date and the code version, to that month's file in [docs/lab-log/](docs/lab-log/). [docs/LAB_LOG.md](docs/LAB_LOG.md) adds up every run's jumps attempted and made, per code version (newest first) and over all versions, and links the months; it is rebuilt after each run. A branch made before the log was split still adds its runs to LAB_LOG.md itself: after merging it (conflict markers in LAB_LOG.md included), `.\gradlew.bat :core:run --args="lablog"` moves those runs into their month files, skips any already there, and rebuilds the totals. The planner's time budget counts CPU time in the lab, so several runs side by side each get the same search, and a short warm-up that isn't counted comes first (Java's first searches are far slower).

### Plan viewer

`--json-out run.json` writes the run for the viewer: the blocks around the route, the player's position and keys at every tick, and each plan with the tick it was made at (and why it was thrown away, if it was). Open [tools/viewer/index.html](tools/viewer/index.html) in a browser and pick the file (it loads three.js from a CDN, so it needs the internet). It draws the blocks, the route and the player's hitbox; step through it tick by tick with the arrow keys or play it, and click a plan to jump to it. For the jump course's 3-block gap:

```powershell
.\gradlew.bat :core:run --args="maps/jump-course.json --start 30.5 64 -2.5 --goal 30 64 3 --area 28 61 -5 32 66 5 --json-out ../build/3b.json"
```

Paths are relative to `core/`. Every station's start, goal and area (`bounds`) are in `core/maps/jump-course-stations.json`.

### Jump course

A test course with one station for each jump in [docs/PARKOUR_JUMPS.md](docs/PARKOUR_JUMPS.md): straight jumps, ceilings, neos, thin landings, climbing, bounces, floors, long drops and eight jumps found on a real map (trapdoor strips, a window sill under a pane, a ladder top, a gap between iron trapdoors, a momentum chain, an edge jump off a slab beam), plus more database jumps (4+0.5, 5-1, 4x2, 3x3, 3bc, an ice headhitter run, staircase, gap, winged, slab and climb neos, a squeeze, a ladder launch, slabs on ice and odd landing blocks such as anvils, cauldrons, chests and lily pads), four jumps from Ascend (a 100-block drop into a small pool, a 13-block drop onto slime that bounces you 5 up, a 74-block fall onto slime that bounces you 16 up and across, and a spiral of single glowstone blocks whose steps go in diagonally past a corner), four map mechanics from Ascend, Doomsday Parkour and Parkour Limbo (the one teleport button of three, a jump boost plate before a high ledge, a speed plate before a 5-block gap, and a gap taken blinded, without a sprint), and five more map mechanics (a levitation plate up a 5-block wall, a slow falling plate before a 5-block gap, a teleport button that only picks a player near its command block, and two repeating command blocks that watch an area: one teleports, one gives jump boost). There are 114 stations, side by side, 10 blocks apart along x. Each one runs along +z, from a run-up to a goal block.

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
- `tools/viewer/` is the plan viewer (see Offline lab). `.github/workflows/` runs the core tests, `course check` and a build of three versions on every push, and the jump course 10 times a night.
- `python-sim/` is the Python reference simulator the Java physics was ported from. `make_parity.py` writes the per-tick traces that `ParityTest` checks the Java physics against.
