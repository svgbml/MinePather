# MinePather decisions

## Platform
- Fabric, client-side only, for Minecraft 1.16.5 to 1.21.11 (16 versions from one source tree with Stonecutter; the source is kept in its 1.20.1 state). Two editions come from it: MinePather+ walks routes, the public edition only draws them.
- A standalone mod. It follows Baritone's design (a planner that outputs a list of movements, an executor that plays them, and commands), but uses none of Baritone's code.

## Physics
- The vanilla movement physics (`python-sim/`) is ported to Java and becomes the mod's physics core. The Python version stays until the Java tests give the same numbers, then it's deleted.
- The Java physics and planner don't depend on Minecraft classes, so they run without the game.

## Control
- MinePather plans a route and runs it the way a player would: movement keys, jump, sprint, sneak, and turning. It never sets position or velocity directly.
- Singleplayer comes first, but nothing depends on it: the mod is client-only, so it also runs on servers (for testing and for exporting chunks to the lab). Nothing it does should be impossible for a real player.

## Milestones (in order, all three done)
1. **Done. Walking goto:** `goto x y z` over easy terrain (walk, sprint, step up slabs and stairs, 1-block jump-up, drop down within the fall limit, ladders and vines, still water).
2. **Done. GUI and keybinds:** set the goal and checkpoints (ordered points the route must pass through), plan, preview, go and stop. Planner settings live in the GUI.
3. **Done. Parkour planner:** gap, neo and momentum jumps, plus routes over leaves, fences, trees and roofs, every one checked with the physics.

## Keybinds (defaults, all rebindable in Minecraft's Controls menu)
| Key | Action |
|---|---|
| H | Find and show the path to the looked-at block |
| C | Add a checkpoint on the looked-at block |
| Backspace | Remove the last checkpoint |
| X | Stop and clear |
| M | Open the menu |
| K | Save the loaded chunks around you for the lab |
| B | Show barriers |
| N | The nearest `#find` block still to find |
| Z | Zoom, held |
| V | Freecam |

## Planner rules (each one toggleable)
- Avoid fall damage, or allow up to N hearts per jump (default 0).
- Never drop below N hearts (default 6).
- Ignore fall damage entirely, for maps that turn it off.
- Avoid lava, fire and cactus.
- Skip jumps that only work with exact one-tick timing.
- Replan from the current position after drifting off the route or failing a jump.
- Aim: plan a route of about 50 blocks in about 2 seconds; plan longer routes in pieces.

## Maps and offline testing
- **In-game export:** mark two corners (or use a radius around the player), then `#pk export` writes the blocks to `.minecraft/minepather/exports/`.
- **Lab runner:** a command-line tool that plans on exported maps without starting Minecraft, used to benchmark and tune the planner.
- **Later:** machine learning (a policy, or a learned heuristic that guides the search), trained locally and kept independent of Claude. The physics stays deterministic and headless with a reset/step/observe interface for this.

## Pathfinding (layered)
- **Core:** Hybrid A* over player states (position, velocity, on-ground, yaw). Each edge is a short input sequence (walk, sprint, jump, sprint jump at an angle, neo strafe, run-up, sneak to the edge, a drop that takes damage) run through the physics. An edge is kept only if the physics says it lands. States in the same small cell with similar velocity are merged.
- **Guide:** before searching, a backward search from the goal over the block grid (ignoring physics) gives every standable block a distance to the goal. The forward search uses it as its heuristic, and if nothing connects to the goal it fails immediately.
- **Search code borrowed from Baritone's design:** a time budget, returning the best partial path on timeout, planning the next segment while walking, and a lower cost on the previous path so replans stay close to it.
- **Milestone 3 additions:** a jump table generated offline from the physics, used to sharpen the heuristic and try known-good jumps first; and a key-press search (beam search) for single hard jumps the standard moves miss.
- **Jump difficulty and fine-tuning:** each jump gets a difficulty level from its measured slack (how many one-tick, 0.1-block and 3° errors it survives) and costs extra ticks by level, so an easy detour beats a hard jump unless the detour is much longer. After the rough search, a fine-tune pass nudges take-off points by 0.1 blocks, yaws by a few degrees and timings by a tick, and also tries to rescue near misses. Details in [JUMP_DIFFICULTY.md](JUMP_DIFFICULTY.md).
- **Replanning:** a fresh search from the current state, preferring moves that still land when the start is slightly off.
- **Not used:** two-sided (bidirectional) search, because physics can't run backwards and states with velocity almost never meet; RRT; end-to-end RL.
- **Later:** a learned hint model that orders moves and guides the heuristic, trained locally on exported maps.
- Research notes and sources: ghast-pathfinder (physics-checked A*), the SwarmBot write-up (Hybrid A* as the promising direction), Dolgov et al. (Hybrid A*), Baritone's source (1.20.1 branch).
