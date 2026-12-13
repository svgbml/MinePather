# Spec: route memory (and moving run messages from chat to the screen)

Status: ready to build. Terms follow [GLOSSARY.md](../GLOSSARY.md); the main design choice is in [ADR 0001](adr/0001-route-memory-biases-never-replays.md).

## Problem Statement

Every goto starts from nothing. If I climbed a tree onto a roof yesterday, today's goto to the same roof, or to the building next to it, searches the whole climb again. It may pick a different, harder way up, or fail to find one in time, even though I already know a way that works. The only record of a run is a debugging trace that the next goto overwrites.

On top of that, the mod reports everything in chat, even when I started the run with a key and never opened chat. Chat fills up with status lines, and the on-screen block in the top left disappears the moment a run ends, so a result like "reached in 14.2 s" or "no whole path found" is only in chat.

## Solution

MinePather remembers the routes I've walked. When a goto reaches its goal, the positions I actually stood on are saved for that world, split into sections: ground, climbs and platforms, numbered in walking order (ground1 → climb1 → platform1 → climb2 → top platform). A climb that goes up a tree and a climb that crosses from tree to tree are separate sections, so the climb up one tree can help me onto several different buildings.

A later goto or `#path` prefers remembered sections that lead toward its goal, above all the climbs that go up. It still plans and checks every jump with the physics, so an old route that no longer works is simply not used. Remembered sections show as a faint line when I set a goal, and a small "used memory" tag tells me when a run leaned on one.

Before that, run messages move to the screen: anything I start with a key reports only in the top-left block, which now stays up for a few seconds after a run ends. Anything I start with a typed command still answers in chat.

## User Stories

### Chat → screen

1. As a player, I want a run I started with a key (Enter or P) to report only on screen, so that chat stays free for the game and other players.
2. As a player, I want a run I started with `#goto` or `#path` to report in chat as it does now, so that the answer appears where I asked.
3. As a player, I want replies to commands I typed (`#help`, settings, `#forget`) to stay in chat, so that I can scroll back through them.
4. As a player, I want the top-left block to keep a run's result on screen for 5 seconds after it ends, so that I can see how it went without opening chat.
5. As a player, I want a failure to stay on screen for 8 seconds, so that I don't miss why a run stopped.
6. As a player, I want a new goto or `#stop` to clear the leftover result at once, so that old lines never mix with a new run.
7. As a player, I want G to show "Goal set: x y z" on screen for 3 seconds, so that I know which block it took.
8. As a player, I want C to show "Checkpoint N added" on screen for 3 seconds, so that I can count my checkpoints without chat.
9. As a player, I want Backspace to show "Checkpoint N removed" on screen for 3 seconds, so that I know it worked.
10. As a player, I want checkpoint-reached, path-found, path-failed, teleport-didn't-work and too-far messages to appear on screen for key-started runs, so that no run event is lost when chat is closed.
11. As a player, I want the on-screen block to stay hidden when F1 or F3 is open, as it is now, so that it never covers the debug screen or a clean screenshot.

### Remembering

12. As a player, I want a goto that reaches its goal to be remembered automatically, so that I don't have to save anything by hand.
13. As a player, I want a goto that fails, or that I stop, not to be remembered, so that memory only holds routes that worked.
14. As a player, I want each stretch between checkpoints saved as its own remembered route, so that "start → checkpoint 1" helps even when I never go on to checkpoint 2 again.
15. As a player on a parkour map, I want a teleport button to split the run into two remembered routes, so that a section never joins two places that aren't connected.
16. As a tester, I want `#testscen` runs never to be remembered, so that test runs don't train themselves.
17. As a player, I want memory to record where I actually stood, not the key presses, so that it still helps when I start a little to the side or the goal is elsewhere on the same roof.
18. As a player, I want walking before the first climb saved as a ground section, so that the route has a clear start.
19. As a player, I want walking that has come back down near the starting height saved as a ground section too (ground2, ground3…), so that a route over a wall and back down reads correctly.
20. As a player, I want a run of jumps that goes mostly up saved as a climb, so that "up the tree" is its own piece.
21. As a player, I want a run of jumps that goes mostly across saved as a separate climb, so that "tree to tree onto the roof" can be reused or ignored on its own.
22. As a player, I want a new climb to start when the jumps switch between mostly up and mostly across for at least three jumps, so that one tree's climb can lead to different buildings, while a jump or two the other way doesn't cut a climb in pieces.
22a. As a player, I want a single jump over a ditch or gap at the starting height to stay part of the ground, and sprint-jumping along a floor never to count as climbing, so that a walk over flat land is saved as one ground section.
23. As a player, I want going up a ladder or vines, or swimming up, to count as a climb that goes up, so that those ways up are remembered like trees.
24. As a player, I want four or more blocks of jump-free walking at height saved as a platform, so that a roof or wide treetop between climbs is its own piece.
25. As a player, I want a single step up while walking at height to stay part of the platform, so that small steps don't chop a roof into pieces.
26. As a player, I want the last platform (the one the goal stands on) called the top platform, so that I can tell where a route ends.
27. As a player, I want sections numbered per kind in walking order (ground1, climb1, platform1, climb2), so that the names match what I walked.
28. As a player, I want memory kept per world or server, so that coordinates from one world never steer a route in another.
29. As a player, I want memory kept separately per dimension, so that a Nether route never steers an Overworld one.
30. As a player, I want memory to survive restarting the game, so that yesterday's climb still helps today.

### Reusing

31. As a player, I want a goto to prefer remembered sections that lead toward its goal, so that it takes the way up I know works.
32. As a player, I want a remembered climb up a tree to help even when today's goal is on a different building, so that one known way up serves the whole area.
33. As a player, I want sections that lead away from today's goal ignored, so that memory never drags me somewhere I'm not going.
34. As a player, I want climbs that go up to get the strongest preference, so that memory helps most where the search finds it hardest.
35. As a player, I want climbs that go across and platforms to get a light preference, so that they help without forcing an old line.
36. As a player, I want ground sections to get no preference, so that new routes aren't dragged onto old footpaths.
37. As a player, I want every jump on a remembered section still checked by the physics, so that a broken old route can never make me fall.
38. As a player, I want a goto with memory never to fail where it would have worked without it, so that memory can only help.
39. As a player, I want `#path` to use memory too, so that the preview shows the route `#goto` would walk.
40. As a player, I want memory to work while replanning mid-run, so that a replan after a missed jump still heads for the known way up.

### Seeing it

41. As a player, I want remembered sections that lead toward my goal drawn as a faint line in their own colour once I set a goal, so that I can see the known way before I plan.
42. As a player, I want the planned route drawn over that faint line as usual, so that I can tell the plan from the memory.
43. As a player, I want a small grey "used memory" tag on the status line while a run leans on memory, so that I know where the route came from without being interrupted.
44. As a player, I want the result line to say "remembered (climb1, climb2)" when a run was saved, so that I know it was kept.
45. As a public-edition player, I want the faint line and the tags too, so that I can follow a known way up myself.

### Keeping it tidy

46. As a player, I want walking the same tree twice to keep one section, not two, so that memory doesn't fill with copies.
47. As a player, I want the newer section to win when two overlap, so that memory follows the way I go now.
48. As a player, I want a section whose blocks are gone (a cut-down tree) dropped automatically, so that it stops pulling the search.
49. As a player, I want `#forget` to clear this world's memory, so that I can start fresh.
50. As a player, I want `#forget here` to drop the sections within 16 blocks of me, so that I can remove one bad route and keep the rest.
51. As a player, I want `#forget` to answer in chat with what it removed, so that I know it worked.

### Testing

52. As a developer, I want the lab runner to load a memory file with `--routes <file>`, so that I can test reuse on exported maps without the game.
53. As a developer, I want the lab never to write memory, so that benchmark runs stay repeatable.

## Implementation Decisions

### Order of work

- **First, chat → screen, as its own commit.** The "used memory" tag needs the top-left block to keep lines after a run, which it can't do today.
- **Then route memory**, in this order: sectioning, storage, recording in the mod, the guide bias, the faint line and tags, `#forget`, and the lab's `--routes`.

### Chat → screen

- The mod's message helper gets a **source**: command or key. A run remembers how it was started and passes that to every message it sends for the rest of the run. A command-started run sends each message to chat and to the screen; a key-started run sends it to the screen only.
- The top-left block gets a short list of **timed lines** next to the live status it draws now. Each line carries a colour and an expiry: 3 s for key feedback, 5 s for results, 8 s for failures. The block draws while a run is active or any timed line is still live. Starting a goto or `#stop` clears the timed lines.
- Replies to typed commands that aren't runs (`#help`, settings, `#forget`) keep going to chat unchanged.

### Route memory: a core module with no Minecraft classes

- A new **route memory** module in the core, next to the planner, owns sectioning, the stored sections, overlap and staleness rules, and the "which sections apply to this goal" query. It takes plain positions and world blocks, so it runs in tests and in the lab.
- **Input to sectioning:** the stood-on positions in walking order, one entry per tick the player was on the ground, climbing or in water, each tagged with how it got there (walk, jump, climb or swim) and its block position. The mod already logs this per tick for its trace; recording collects the same facts into a list.
- **Sectioning rules:**
  - Ground: walking before the first climb, or walking within 2 blocks of the route's starting height after a climb.
  - Climb: a run of jumps, or ladder, vine or swim-up movement. Its direction is judged over the last ~3 jumps from the height gained against the distance across. When the direction switches between mostly up and mostly across, a new climb starts. Ladders, vines and swimming up always count as up.
  - Platform: at least 4 blocks of walking with no jump, at height (not ground). A single step up inside it doesn't end it.
  - Top platform: the last platform, when the route ends on one.
  - Numbering is per kind, in walking order.
- **A section stores:** its kind (ground, up-climb, across-climb, platform, top platform), its number, the block positions in order, the block most stood on (for display), and the date it was walked.
- **A remembered route** is one stretch: from the start or a checkpoint to the next checkpoint or the goal, or cut at a teleport. Only stretches that reach their end are saved.
- **Overlap:** a new section that has more than 70% of its positions within 1 block of an old section of the same kind replaces it.
- **Staleness:** when the guide map is built, a remembered position that is no longer standable marks its section stale, and the section is dropped from memory.

### Reuse through the guide map

- The guide map (the backward search from the goal that gives the forward search its heuristic) takes the applicable sections and makes their blocks **cheaper**: up-climbs strongly, across-climbs and platforms lightly, ground not at all. The exact discounts are tuning values, set in the lab.
- **Which sections apply:** every section inside the planning area whose end is closer to the goal than its start, by the guide map's own distance with no discount. This is computed per goal, so the same climb can apply to many goals.
- The forward search is unchanged. Every jump is still found and checked by the physics. The planning cache counts the applicable sections as part of its key, so a guide map built with memory is never reused for a goal without it, or the other way round.
- `#goto`, `#path` and replans all read memory. Only a `#goto` that reaches its end writes it.
- The route a `#path` found joins the memory unsaved (`RouteMemory.addShown`), so the `#goto` after it plans along it. The next `#path` replaces it, walking it replaces it with the walked sections, and it is gone when the world is left.

### Storage

- One file per world or server and dimension, under the mod's folder in the game directory, named from the singleplayer save name or the server address. It's a small text format the core reads and writes, so the lab can load it.
- It's written when a remembered route is added and when `#forget` runs, never every tick.

### Commands

- `#forget`: clears this world's memory for the current dimension and replies in chat with how many sections were removed.
- `#forget here`: removes the sections with any position within 16 blocks of the player.

### On screen

- When a goal is set, the sections that apply are drawn as a faint line in their own colour, under the planned route.
- While a run uses an applicable section, the status line ends with a grey "· used memory".
- The result line of a saved run ends with "· remembered (climb1, climb2)", listing the climbs and platforms that were saved.
- The faint line and tags are in both editions. The public edition doesn't walk, but it draws and labels the same way.

### Lab

- The lab runner gets `--routes <file>` to load a memory file for its planner. It never writes one.

## Testing Decisions

- **Good tests check behaviour you could see in a run, not internals:** which sections a walk is split into, which way a plan goes, what a file reads back as. They don't assert discount values or private fields.
- **Seam 1: sectioning, in the route memory module.** Feed it walks built by hand (positions with walk, jump, climb or swim tags) and check the sections that come out: ground → up-climb → across-climb → top platform for a tree-to-roof walk, a ladder as an up-climb, a single step up staying inside a platform, a walk over a wall giving ground1 and ground2, and a teleport cut giving two routes. Prior art: DeadEndsTest and HardnessTest, small worlds and lists built in code.
- **Seam 2: reuse, at the planner.** Build a world in code (like GuideHazardTest and TerrainRoutesTest): one tree next to two roofs, plus a second, harder way up. With no memory, check which way the plan goes. With a remembered up-climb on the tree, check that plans to both roofs go up that tree. Also check that a section leading away from the goal changes nothing, that a stale section (tree removed) is dropped and the plan still succeeds, and that the planning cache doesn't mix plans with and without memory (prior art: GuideCacheTest).
- **Seam 3: storage round trip.** Write a memory, read it back and compare, including overlap replacement and `#forget here`. Prior art: MapFileTest.
- **The mod side** (chat → screen, recording, drawing) has no unit tests, the same as the rest of the mod. It's checked in game on the dev client, following the usual in-game test routine.
- **Lab check:** on an exported map with trees and roofs, run with and without `--routes` and compare plan times and success in the lab log.

## Out of Scope

- A memory page in the K screen with a list and delete buttons (planned for later).
- Remembering failed runs or failed jumps across sessions (DeadEnds already covers a single run).
- Replaying stored key presses (see ADR 0001).
- Sharing memory between worlds, servers or players.
- Moving command replies (`#help`, settings) off chat.
- KnownCourse stays hand-written. Route memory doesn't replace it.

## Further Notes

- The existing per-tick trace keeps being written for debugging. Route memory doesn't read the trace file; it collects its own list during the run.
- The discount strengths and the "~3 jumps" window for a climb's direction will need tuning in the lab. Start conservative, since a discount that's too strong pulls routes onto old lines that a fresh search would beat.
- DECISIONS.md already plans a lower cost on the previous path during replans. That mechanism and this one should share the same discount code in the guide map.
