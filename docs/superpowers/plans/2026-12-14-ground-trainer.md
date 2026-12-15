# Ground Trainer Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** a parkour trainer that copies real jumps as client-side blocks on flat ground. You practise them where you stand, without real blocks, without falling, and on any server.

The idea comes from the 0.6 feedback: "make them render clientside blocks and train to do it on ground level instead of the air". The user chose these answers:
- the jump is drawn as client-side blocks on flat ground;
- the trainer judges from your own movement whether you would have made it;
- the server sees only flat ground, so there are no setbacks and no fall damage.

## What already exists

- **Stations.** The jump course stations (`core/maps/jump-course-stations.json`, `lab/StationFile`) are small builds, one per jump kind (2b, 3b, 4b, 3+1, neo, headhitter, ladder, ...), and `lab/Build` holds their blocks.
- **Lessons.** `#school` (`lab/Lessons`, 26 lessons) builds a lesson's station with real blocks, in creative singleplayer only. `#generate` builds a row of stations the same way. Both build at the height you stand at, so the jump hangs in the air next to the ground.
- **Practice.** `#practice` (phase 7) coaches one jump of a shown path, counts tries, and in singleplayer with cheats teleports you back.
- **Coaching.** `view/JumpGrade` ("jumped 2 ticks late · landed 0.3 short"), `Coach.Ghost` and `Gfx.ghost` (a ghost in your skin), and `lab/JumpCheck` (the keys that make a jump).
- **The physics.** `PlayerSim` takes a tick's `Inputs` (keys, yaw, pitch) and moves the player in a core `World`.

## How it works

1. **Placing the station.** `#train <kind or lesson>` takes the lesson's station and places it in front of you, turned to face where you look. The top of its take-off block lines up with the ground you stand on, so you run up on real ground. The station's blocks are drawn as **ghost blocks**: block models, see-through, client-only. Nothing is placed in the world.
2. **The gap.** Where the station has air below take-off height, the real ground is still there. That ground is marked red and see-through, so you can see where you would fall.
3. **The trial.** Every tick the client records your real inputs (keys, yaw, pitch, sprint). The same inputs drive a `PlayerSim` in a *virtual* world: the station's blocks, and nothing where the gap is. The sim starts where you stand, with your speed.
   - The sim's player is drawn as the ghost in your skin, so you see where you would really be.
   - The real you runs on flat ground and the ghost jumps the real jump.
4. **The verdict:**
   - **Made:** the sim lands on the landing block.
   - **Missed:** the sim falls more than 0.6 below take-off height, or hits a wall it can't climb.
   - **Grade:** the line uses JumpGrade's words ("jumped 2 ticks late · landed 0.3 short").
   - **Count:** the coach line counts tries and makes, like `#practice`.
   - **Next try:** once you walk back behind the take-off, the next try starts. No teleport is needed, because you never left the ground.
5. **Where the real you and the ghost part.** Once the sim is in the air over the gap, the real you lands on the ground earlier. From then on only the sim counts. The real you's position keeps feeding the sim only through the inputs, never the position.
6. **Ending.** `#train stop`, `#stop`, or walking more than 16 blocks from the station ends it. Ghost blocks never collide, so nothing in the real world changes.

**Both editions.** It only reads keys and draws, so it is in the public edition too: nothing is pressed for you.

## Tasks

### Task 1: The virtual trial in core
- New `core/.../view/GroundTrial` (or `lab/`). It is built from a station's `Build`, its placement (origin, quarter turns), the take-off height, and the player's start (position, motion, food, effects).
  - `step(Inputs)` advances one tick and returns the sim's feet position and state.
  - `verdict()` returns null while running, else MADE or MISSED with the JumpGrade numbers.
- Tests:
  - `aSprintJumpScriptMakesThe3b`: the JumpCheck keys for 3b, fed through, give MADE.
  - `jumpingThreeTicksLateMisses4b`.
  - `standingStillNeverEnds`.
  - `theGapHasNoFloor`: walking straight in falls.
  - `headhitterCeilingStopsTheJump`.
  - `turnedStationsJudgeTheSame`: all four quarter turns give the same verdicts.
  - `followsYourStartSpeed`.
- TickBench and the guide digests must not move: this task only adds classes.

### Task 2: Ghost blocks
- Client `GhostBlocks` draws a list of `(pos, BlockState)` with the game's block renderer at 60% alpha, plus outlines. It never touches the level.
  - It needs `BlockRenderDispatcher.renderSingleBlock` and a translucent buffer.
  - Check with `javap` on 1.16.5, 1.20.1, 1.21.1, 1.21.4, 1.21.5 and 1.21.11; the render API changed around 1.21.2 to 1.21.5.
- If a version can't draw block models simply, the fallback is see-through coloured boxes in the block's map colour.
- The gap is drawn as a red see-through layer 0.02 over the real ground.
- **Cap:** 4096 ghost blocks, drawn from a vertex buffer built once per station.

### Task 3: `#train`
- **Commands:**
  - `#train <kind>`, where kind is any lesson kind (2b, 3b, 4b, 3+1, 4+1, neo, headhitter, ladder, ...) or a lesson number;
  - `#train next` (the next lesson not passed);
  - `#train stop`;
  - `#train list`.
- **Training screen:** a **Ground trainer…** button.
- **Placing:**
  - the station is placed 2 blocks ahead of you, its run-up on your ground;
  - it is refused with a message if the ground over the station's run-up and landing isn't flat within 0.5 (a slope makes the inputs mean something else);
  - "stand on flat ground" says why.
- **Each tick:**
  - the inputs are read from the player's real key state and turn, after the game's;
  - the trial steps;
  - the ghost is drawn at the sim's position;
  - the coach line shows `train 4b · 3/7 · jumped 1 tick late`.
- **Lessons:** a made jump counts as a pass for the `#school` lesson of that kind.
- **Saved:** passes per kind per world, as `#school` keeps them.
- README rows; help lines.

### Task 4: Check and PR
- Course run (nothing in the planner changes, so it should match the last run), TickBench, all builds, and the export check.
- In-game checks: 2b, 4b, neo, headhitter and ladder on a server and in singleplayer.

## Review focus

- **Ghost blocks never collide or change the level.** No client `setBlock`, so the server and anti-cheats see nothing.
- **The verdict is from the physics, not the real position.** A test feeds a made script while the "real" start is on flat ground.
- **Old files:** the lesson passes file is unchanged; a new key is added only if needed.
