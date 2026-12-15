# Parkour jump catalogue

A list of the jumps and parkour elements that Minecraft players name, what each looks like, and which inputs it takes. It's research for milestone 3, the parkour planner. How hard each jump is, and how the planner should choose between a hard jump and a detour, is in [JUMP_DIFFICULTY.md](JUMP_DIFFICULTY.md).

Most community sources describe 1.8.9: the MCPK wiki and the community nomenclature both target it. MinePather runs on 1.20.1, so every number below uses the 1.9+ value where the two differ, and section 9 lists the changes that matter. A value marked *derived* was worked out from the numbers here and from our own physics (`core/physics/PlayerSim.java`), not copied from a source.

## 1. How jumps are written

The community writes a jump as `length x width + height`.

| Notation | Meaning | Example |
|---|---|---|
| `Nb` | A straight jump over a gap N blocks long, no height change. | `4b` |
| `N x W` | Gap N blocks long and W blocks to the side (a diagonal jump). | `4x1`, `3x3` |
| `+H` / `-H` | The landing is H blocks higher or lower. | `3+1`, `5-1`, `4+0.5` |
| `Nbm` | N blocks of run-up ("block momentum") before the jump. `1bm` is 1.6 m of run-up, `2bm` is 2.6 m. | `1bm 4b` |
| `Nbc` | Ceiling N blocks above the floor you jump from. `2bc` is the same as a headhitter. `4bc` and up doesn't touch the jump. | `2bc`, `3bc` |
| `hh` / `tdhh` | Headhitter (2bc) / trapdoor headhitter (a trapdoor under the ceiling, 1.8125bc). | `1bm hh 4b` |
| `{a}2{b}` | Starts on block a and lands on block b. | `f2f` fence to fence, `s2f` slab to fence |
| `t` | One game tick, 50 ms. Physics and inputs update once per tick. | `1t` |
| `px` | A pixel, 1/16 block (0.0625). | |
| backwalled / sidewalled / frontwalled | A wall behind the run-up / beside the jump / in front of the landing. | |
| X-facing / Z-facing | The axis the jump runs along. Collisions resolve differently per axis, so some jumps only work facing one way. | |

The gap and the travel distance differ by the player's width: the player is 0.6 wide, so a 4b jump only needs 3.4 m of travel. To convert a travel distance in metres to a gap in blocks, add 0.6.

Common short names: basic (1b gap), semi (2b), tri (3b), quad (4b). "Quasi" means a diagonal, up or down version of one of these.

## 2. Core numbers for 1.20.1

- Highest jump: 1.2522 blocks (1.249 in 1.8). A block top higher than that can't be reached from flat ground.
- A flat jump spends 12 ticks in the air, a +1 jump 9 ticks, a 2bc headhitter 3 ticks. The community groups landing heights into tiers by air time: tier = 12 - ticks in the air.
- Step-up without jumping: up to 0.6 blocks (slabs, carpets, stairs).
- Sprint is 30% faster than walking. Sneaking is 70% slower and stops you from walking off an edge.
- Falls of 3 blocks or less do no damage (*derived* from the vanilla fall-damage formula already in the physics).

### Height reached on each tick of a jump, and the tier it belongs to

| Tick | Height (1.9+) | Tier |
|---|---|---|
| 6 | 1.2492 | top of the jump |
| 7 | 1.2522 | 5 |
| 8 | 1.1768 | 4 |
| 9 | 1.0244 | 3 |
| 10 | 0.7967 | 2 |
| 11 | 0.4952 | 1 |
| 12 | 0.1213 | 0 (flat) |
| 13 | -0.3235 | -1 |
| 14 | -0.8379 | -2 |
| 15 | -1.4203 | -3 |
| 16 | -2.0695 | -4 |

### Longest possible jump per tier

These are the theoretical limits with unlimited flat run-up and perfect 45° strafe, from the MCPK wiki. The margins are a fraction of a millimetre, so a bot should plan well short of them. The longest jump in most tiers is diagonal.

| Tier | Landing height | Max travel (m) | Max straight gap (b, *derived*) | Longest known jump |
|---|---|---|---|---|
| 5 | +1.171 to +1.249 | 2.686 | ~3.28 | |
| 4 | +1.016 to +1.170 | 3.021 | ~3.62 | |
| 3 | +0.786 to +1.015 | 3.352 | ~3.95 | 3.875 x 1.3125 + 1 |
| 2 | +0.481 to +0.785 | 3.679 | ~4.27 | 3.75 x 2.5 + 0.75 |
| 1 | +0.105 to +0.480 | 4.002 | ~4.60 | |
| 0 | -0.343 to +0.104 | 4.323 | ~4.92 | 4.0625 x 3.1875 |
| -1 | -0.860 to -0.344 | 4.640 | ~5.24 | |
| -2 | -1.445 to -0.861 | 4.955 | ~5.55 | |
| -3 | -2.097 to -1.446 | 5.268 | ~5.86 | |
| -4 | -2.814 to -2.098 | 5.578 | ~6.17 | |
| -5 | -3.595 to -2.815 | 5.887 | ~6.48 | |

What players can do in practice: a sprint jump with no run-up clears 3b. 4b needs run-up (`1bm 4b` works with the right timing). 5b on flat ground needs ice or Speed. Landing one block lower (`5-1`) buys about half a block of length.

## 3. Straight jumps

| Name | Looks like | Inputs |
|---|---|---|
| Walk jump | 1b gap, or step up a full block. | Walk and jump. Without sprint the longest gap is 2b. |
| Sprint jump (3b) | 3b gap, same height. | Sprint and jump near the edge. No run-up needed. |
| 4b ("quad") | 4b gap, same height. | Sprint with run-up, jump at the edge. With only 1bm: tap back to the rear of the block, run, jump 7 ticks later. Backwalled 1bm: 5 ticks. |
| 4b+ / 1bm 4.375b | Gap past 4b, e.g. `4+0.4375` on carpet. | Run-up plus 45° strafe in the air (section 7), or backward momentum. |
| +1 jumps (`3+1`, `2+1`) | Landing one block higher. Up to 3b gap. | Sprint jump. `1bm 3+1` works from the back of the block with a 7-tick timing. With 45° sneak, `3+1` works even with no run-up. |
| +0.5 jumps (`4+0.5`) | Landing on a slab or stair one half block up. | Same as a flat jump of one tier shorter (tier 1). |
| -1 / -2 jumps (`5-1`) | Landing lower. Longer gaps possible. | Sprint jump. The extra fall time adds distance. |
| Diagonal jump (`3x1`, `4x2`, `3x3`) | Landing block offset to the side. | Face the landing corner, sprint jump. Diagonal jumps can cut a corner, so the max is often longer than the straight version (see the tier table). |
| Chained jumps | Several jumps in a row without stopping. | Keep sprint and jump held. Speed carries from one jump into the next. |

## 4. Ceiling jumps

| Name | Looks like | Inputs |
|---|---|---|
| Headhitter (`hh`, `2bc`) | A block directly above the take-off spot with one block of air between, so you hit your head right after jumping. | Use the `hh` timing (section 7): start running, jump one tick later. The jump only lasts 3 ticks, so it has to start at the very edge. Variants: pessi hh, a7hh, burst hh. |
| Trapdoor headhitter (`tdhh`) | As above, with a closed trapdoor on the underside of the ceiling: 1.8125 blocks of space, the lowest ceiling you can walk under standing up. | Same, but each jump lasts only 2 ticks. |
| Headhitter momentum | A run-up under a 2bc ceiling, often ending in a long jump. | Press jump every 3 ticks while sprinting (every 2 ticks under a trapdoor). Each short hop adds the sprint-jump speed boost, so you reach a higher speed than running. |
| 3bc jump | Ceiling 3 blocks up. | Still shortens the jump a little. Some backward-momentum setups use it. |
| Ice headhitter (*derived*) | Ice or blue ice floor under a 2bc or tdhh ceiling. | Repeated headhitter jumps on ice. Ice keeps almost all speed between hops, so this is the fastest way to travel on foot. |
| Upside-down stair headhitter (*derived*) | The ceiling is an upside-down stair, so its height changes halfway across the block: 2bc under the half where the step hangs down, 2.5bc under the other half. | Only works from the edge of the block. See below. |

#### Upside-down stair headhitter

An upside-down stair is a top slab (the upper half of the block) with a step hanging down under one half. Put one with its bottom 2 blocks above the floor and the ceiling is 2bc on the step's half of the block and 2.5bc on the open half. The player is 0.6 wide and the open half is only 0.5, so in the middle of the block the player's box is always partly under the low step. The only place it clears the step is at the edge of the block on the open side, where the box can hang up to 0.3 past the block. Jump from there and you rise under the higher ceiling; jump anywhere else and you hit your head on the step on the first tick (the step is only 0.2 above your head).

To get to that spot, sneak to the edge (sneaking stops you with just under 0.3 hanging over), then release sneak and jump on the same tick or one tick later (burst, section 7). Sprinting there works only if you jump on the last tick before the box leaves the block, which is a one-tick window. Corner stairs change the shape: an outer corner leaves three quarters of the block open, an inner corner only one quarter (so you take off from that corner). Both still need the edge, because no 0.6-wide spot inside one block clears the step.

This catalogue's sources don't name this jump; the numbers come from the stair's collision box in `Blocks.java`. For the planner it means the take-off spot inside a block matters, so the state cells it merges must be small enough to tell the edge from the middle of the block.

## 5. Neos (jumping around a wall)

A neo is a jump around the end of a wall that blocks the straight path. You jump with the wall beside you, swing around its end in the air, and land behind it. A Z-facing neo is about as hard as a straight jump 1.2 blocks longer and one tier higher (a triple neo is like `4.2+0.25`). X-facing neos have no straight equivalent, and some (2bm triple neo) only work X-facing.

Every neo takes the same inputs: sprint jump at an angle away from the wall, then strafe (A or D) toward the landing and turn the camera around the wall's end while in the air. With little run-up, use the `jump 1t` (a7) timing. The planner does neos with one turn in the air: it jumps off at an angle away from the wall and, from a chosen tick on, steers straight at the landing block. That's enough for the neo, double neo, neup and pane neo (100% in the jump course). The triple neo needs one more trick, the edge hop (see section 10): 95% in the jump course.

| Name | Looks like |
|---|---|
| Neo / `1b neo` | A wall 1 block wide between start and landing. Max 3 blocks on the Minecraft wiki. |
| Double neo (`2b neo`) | Wall 2 blocks wide. |
| Triple neo ("trip") | Wall 3 blocks wide. Needs a lot of run-up, often backward momentum. A chained triple neo is two in a row without stopping. |
| Neup | A neo whose landing is one block higher. |
| Staircase neo | Neups on a 2bc staircase. |
| Gap neo | Air gaps between the wall and the run-up or landing blocks. |
| L neo | An L-shaped version. "Semi L" is the 2-block version, called very hard. |
| Cross neo | A diagonal neo: jump around a corner rather than a straight wall. |
| Winged neo | The wall sticks out further. In server slang, trapdoors on top of the wall that overhang the path, so you can hit your head. "Double winged" has them on both sides. |
| Nix neo | Wall and landing both extend outwards. No course station: a brute force over 2.3 million inputs (straight, 45° strafe, a turn in the air, homing) found no way round a 6-block wall with a 3-block run-up. |
| Reverse (inverse) Nix neo | Wall and run-up both extend outwards. No course station, for the same reason (3 million inputs tried). |
| Butterfly neo | A neo with glass panes on the sides you jump around. Usually done with sidestep (section 7). |
| Algebra / calculus / geometry neo | Server slang: closed trapdoors on the side of the wall / at the start / at the end. Names combine ("triple calculus geometry algebra neo"). |
| Pane neo / iron bar neo | A neo around a stack of single panes or bars. In 1.9+ panes are a thin pole, so this plays very differently from 1.8. |
| Slab neo | Full block to slab around a wall. Inverted slab neo: slab to slab. |
| Trapdoor neo | A trapdoor in front of or behind the wall ("trapdoor blockage"). |
| Climb neo | A neo that lands on a ladder or vine. |
| Squeeze jump | Not a neo, but close: a jump through a narrow gap, such as between two walls or under a low ceiling. |

Named in the community nomenclature with no public description that I could find: Waza, Moth, S neo, Nedown, Qawn, Lightning, Kyroh, Tyrone. Don't build these from guesses; the key-press search planned for milestone 3 may find them on its own.

## 6. Jumps on and off special blocks

### Thin and odd-shaped blocks ("thins")

| Element | Shape in 1.20.1 | How it plays |
|---|---|---|
| Fence (`f`) | Post 0.25 wide, 1.5 tall. | Taller than a jump, so you can't jump onto one from flat ground. You need a start at least 0.25 higher (*derived*: 1.5 - 1.2522), such as a slab or two snow layers. Fence to fence max 3 blocks. Landing area is tiny: center the jump on the post. |
| Cobblestone wall (`cw`) | Post 0.5 wide, 1.5 tall. | Like a fence with a wider landing. |
| Fence gate (`fg`) | 1 x 0.25, 1.5 tall when closed. | No collision when open. |
| Glass pane / iron bars (`p`) | Single: 2x2 px pole (0.125 wide), 1 tall. Connected: arms 0.125 thick. | Max 3 blocks. Landing needs the box to overlap a 0.125-wide top, so the jump has to be precise. Paneup is pane to pane +1 on pane towers. |
| Chain | 0.1875 x 0.1875, 1 tall. | Like a pane. Max 3 blocks on the Minecraft wiki. |
| End rod | 0.25 x 0.25, 1 tall. | Like a chain. |
| Trapdoor (`td`) | Closed: full width, 0.1875 tall. Open: 0.1875 thick wall. | Closed: a low step and the trapdoor headhitter ceiling. Open: a thin wall or ladder extension. Jump onto a trapdoor: max 4 blocks. |
| Ladder (`ld`) as a block | 0.1875 thick (0.125 in 1.8). | You can stand on the top edge of a ladder, which makes thin-jump landings. |
| Slab, stair | 0.5 tall, or 0.5 base plus a 0.5 step. | Stepped onto without jumping. A good start for fence jumps. |
| Carpet, snow layers, repeater, lily pad | 0.0625 / 0.125 per layer / 0.125 / 0.09375 tall. | Change the landing height a little and so the tier. A single snow layer has no collision since 1.13. |
| Head, flower pot, anvil, cauldron, hopper, chest, enchanting table, end portal frame, bed, dragon egg, cake, cactus | Odd boxes: chest 0.875 wide and tall, bed 0.5625 tall, enchanting table 0.75, end portal frame 0.8125, head 0.5 cube, flower pot 0.375 cube, cauldron and hopper have hollow tops. | Each changes the landing height or width. Cactus hurts. The physics needs the exact box for each. |
| Leaves, azalea, mangrove roots | Full or near-full blocks. | Normal landings. This is the "bushes" case the mod is built for. |

### Climbing

| Element | Looks like | Inputs |
|---|---|---|
| Ladder jump | A gap with a ladder on the far wall instead of a floor. Max 5 blocks. | Sprint jump into the ladder. Sneak at the end of the jump: too late and you slide past, too early and you lose speed before reaching it. Once on, hold jump (1.14+) or push into the wall to climb about 0.12 blocks per tick; sneak to hold still. |
| Ladder catch | A ladder on a wall edge that you grab mid-fall. | Steer into the ladder's block while falling; climbing stops the fall and resets fall damage. |
| Ladder launch | Jumping off the top or side of a ladder toward the next platform. | Climb to the top, then sprint jump with W held. A backwalled ladder start uses the `2t` timing. |
| Vine | Vines have no collision box. | Same as a ladder, but you only climb while inside the vine's block. Since 1.14 vines climb without a supporting block. Twisting, weeping and cave vines work the same way. |
| Scaffolding | Climbable block with a solid top. | Climb like a ladder. Sneak to drop through it. |
| Trapdoor on a ladder | An open trapdoor directly above a ladder, facing the same way. | Counts as climbable (the physics already handles this). |

### Bouncing and soft landings

| Element | What it does | Inputs |
|---|---|---|
| Slime bounce | Landing on a slime block reverses your downward speed, so you bounce back up. Bounce from a higher platform to reach a far one. No fall damage. | Don't sneak when you land. Sneaking cancels the bounce. Slime is also slippery on the ground (0.8). |
| Bed | Bounces you at 66% of your downward speed and halves fall damage. Not in our physics yet. | Same as slime. |
| Hay bale, honey block | Fall damage cut to 20%. | Land on them. Honey also slows you, halves jump height (0.383 high) and lets you slide down its sides slowly. |
| Water drop | Water stops all fall damage, so any height is safe. | Land in water. Since 1.13 you can jump out of water if the edge is low enough; hold jump to swim up. |
| Cobweb | No collision. Inside, horizontal speed is quartered and vertical speed divided by 20 every tick. Stops fall damage. | Walking through is very slow. Used as a safe landing. |
| Powder snow | You sink into it and move slowly. Slows falls. | Avoid unless the route needs it. |

### Fast and slow floors

| Floor | Effect | Use |
|---|---|---|
| Ice, packed ice | Slipperiness 0.98 (normal is 0.6). Keeps speed, accelerates slowly. | 5b jumps after a run-up on ice. Hard to stop. |
| Blue ice | Slipperiness 0.989. | Faster still. |
| Slab or trapdoor on ice | Since 1.15, blocks up to 0.5 tall take the slipperiness of the ice below. | Ice runs with low ceilings. |
| Soul sand | 0.875 tall; speed times 0.4 each tick you touch its inner surface. | Avoid. Its outer 0.3 edge acts like a normal block since 1.15. "Soul-ice" (ice under soul sand) is an old 1.8 trick that no longer works. |
| Honey block | Slow, halves jump height. | Avoid for jumps. |
| Magma, campfire | Damages unless sneaking (magma) or unlit (campfire). | The planner already treats these as hazards. |

### Found on a real map

These came up on a Christmas parkour map (December 2026); with them the planner runs that map from start to finish. Each one has a station in the jump course (`JumpCourse.java`, section `map`).

| Name | Looks like | What makes it hard |
|---|---|---|
| Trapdoor strip | A 2-block gap onto an open trapdoor standing against a wall, one up | Only the 0.1875-block strip of the open trapdoor carries you; the wall behind stops you sliding off |
| Strip jump | From that strip, over a 1-block gap onto stairs one up | No run-up: you stand on the strip with the wall at your back |
| Window sill | A 2-block gap onto a stair under a glass pane, one up | The pane leaves no room over the middle of the sill: you stand on its front edge with your body sticking out |
| Ladder top to slab | Climb a 2-block ladder, then step onto a slab half a block above its top | The ladder's top is no floor; you have to step off it at the right moment |
| Trapdoor gap | Drop off a ledge into a 2.6-block-high opening between two iron trapdoors | You fall against the wall above the opening and can only move in once your head is below it |
| Momentum chain | A 3-block gap onto a lone block, then straight on over a 4-block gap | No run-up on the lone block: the second jump needs the speed of the first |
| Beam edge jump | From a 1-wide slab beam sideways onto a stair one up, 2 blocks over | Run along the beam, turn hard for the last ticks and jump on the last tick you still stand (your body already over the edge). The planner's edge jump does this |
| Trapdoor stack (control) | Open trapdoors stacked on a wall | Not a ladder: standing on one strip puts your head inside the trapdoor above. Impossible on purpose |

These came up on Ascend (December 2026), each with a station in the jump course:

| Name | Looks like | What makes it hard |
|---|---|---|
| Dropper into a pool | Walk off a ledge 100 blocks above a 3x4 pool | Nothing but the aim: water takes a fall of any height (section `bounce`, `water-drop-100`) |
| Slime pit | Drop 13 onto slime, bounce onto a ledge 5 up across a 1-block gap | The bounce must come from the fall: no jump reaches 5 up (`slime-pit`) |
| Long slime fall | Jump off a tower, fall 74 blocks onto slime 12 blocks out, bounce onto a ledge 16 up and 4 across | The long fall gives a bounce of about 27 blocks, and it stays long enough in the air to carry you across (`slime-long-fall`) |
| Glowstone spiral | A spiral of single blocks up a pillar, each step a pocket walled on three sides by the next steps | Every 1-up step goes in diagonally past a corner block (section `climb`, `glowstone-spiral`) |

## 7. Input techniques

These are the building blocks the planner's moves must be able to produce. All assume sprint unless noted.

### Jump timings

| Name | Inputs | Used for |
|---|---|---|
| Jam (`0t`) | Press W, sprint and jump on the same tick. | Starting momentum; the basic jump. |
| hh (`1t`) | Hold W, jump one tick later. | Headhitters, and jumps with no run-up. Only a 1-tick window. |
| `2t` | Hold W, jump two ticks later. | Very short run-ups such as a backwalled ladder. |
| `Nt` run | Run for N ticks before jumping. | Picking where on the block you jump from. Examples: 1bm 4b uses 7t, backwalled 1bm 4b uses 5t. |
| Jump jam (jump `0t`) | Hold jump, press W on the landing tick. | Same distance as a jam; easier timing. |
| a7 / jump `1t` | Hold jump, press W one tick before landing (11 ticks after jumping with no ceiling). | X-facing neos with very little run-up. |
| Pessi (`-1t`, `-2t`) | Hold jump at the back of the block, press W one or two ticks later. | 1bm headhitters. More forgiving than hh. |
| Burst (`burst 0t`, `burst 1t`) | Sneak to the edge with W held, release sneak and jump on the same tick or one tick later. | Jumps from a block edge with no run-up. With 45° strafe, a no-run-up 3+1 becomes possible. |
| Force momentum (`fmm`) | Jam without sprint, press sprint one tick later, keep holding jump. | 4b and 1bm jumps from the back of the block. |
| Carpet 4.5 (`c4.5`) | As fmm but press sprint 4 ticks later, then run 1 tick before the next jump. | The 1bm 4+0.4375 jump it's named after. |
| Semi hh, reverse hh, backwards hh, backwards burst | Variations on the above. Definitions conflict between sources. | |

### Direction and strafe

| Name | Inputs | Effect |
|---|---|---|
| Strafe | A or D while moving. | Curving the jump, needed for neos. |
| 45° strafe | Turn the camera 45° one way and strafe the other way (turn left plus D, or turn right plus A), within ±11.5° and in under a tick. | About 2% faster than plain forward. Needed for the longest jumps, e.g. 1bm 4.375b. |
| Double / triple 45 | Two or three 45° flicks in one jump. | Squeezes out more distance. |
| 45° sneak | Sneak while 45° strafing. | About 41% faster than plain sneaking. Used for jumps with no run-up. |
| Sidestep (WAD / WDWA) | Start running with W+A or W+D, switch the strafe key on the jump tick (WDWA) or one tick after (WAD). | More consistent turning; common for 1bm butterfly neos. |
| Tap / shift tap | Press W or S (often while sneaking) for 1 or 2 ticks. | Fine positioning before a jump, e.g. tap to the back of the block first. |

### Momentum setups

| Name | Looks like | Inputs |
|---|---|---|
| Flat momentum | Flat run-up. 12-tick jump cycle. | Chained sprint jumps. |
| Elevation momentum | Run-up made of steps going up (+0.125, +1 or +1.1875 per step). | Jump up each step; the shorter air time (11, 9, 7 ticks) gives more boosts. |
| hh / tdhh momentum | Run-up under a 2bc or 1.8125bc ceiling. | Jump every 3 or 2 ticks. The fastest setups. |
| Backward momentum (`bwmm`) | Run-up too short to reach full speed. | Walk off the back of the block, then jump forward. Variants: Rex, Cyn, 45° bwmm, 3bc bwmm. Needed for jumps like 2bm triple neo. |
| Loop momentum | As backward momentum, but turning around. | Turn back and forth. |
| Slab boost (jump cancel on stairs) | A staircase or slab steps. | Jump every 2 ticks while stepping up; still works in 1.20 (it's the step-height jump cancel, which is intended). |
| Grinding (ceiling jump cancel) | A ceiling between 1.8 and 2.22 blocks. | Repeated jump cancels into the ceiling. Patched in 1.14, so it does nothing in 1.20.1. |

## 8. Glitches

| Name | What it was | Status in 1.20.1 |
|---|---|---|
| Blip | Landing between two blocks of different heights; stepping applied to a fall. | Plain blip still exists. |
| Blip-up, wall blip | Land next to a low block or under a ceiling and get extra height. Could be chained. | Patched in 1.14. |
| Blip-down | Glitch on block edges added in 1.14. | Exists, not documented in detail. |
| Blip cancels fall damage | 1.15 only. | Fixed in 1.16. |
| Sneak-in-block speed | 1.15 bug: moving faster inside a block while sneaking. | No source says whether it was fixed; check against the physics. |

## 9. Version differences that matter for 1.20.1

| Change | Version |
|---|---|
| Jump height 1.249 → 1.2522; momentum threshold 0.005 → 0.003 | 1.9 |
| Ladders 0.125 → 0.1875 thick | 1.9 |
| Single panes and bars changed from a cross to a 2x2 px pole | 1.9 |
| Sneak height 1.8 → 1.65 → 1.5 | 1.9 / 1.14 |
| Sneaking stops you at a 0.6 drop (was 1) | 1.11 |
| Water physics rewritten: swimming, sprint-swimming, jumping out of shallow water | 1.13 |
| Single snow layer has no collision; walls and anvils match their models | 1.13 |
| Collision order depends on which way you move fastest | 1.14 |
| Jump climbs ladders and vines; vines need no support; scaffolding added | 1.14 |
| Ceilings under 1.8 force sneaking, under 1.5 force crawling | 1.14 |
| Blip-up, wall blip and ceiling jump cancel patched | 1.14 |
| Slipperiness read 0.5 below the player; soul sand rules changed; honey added | 1.15 |
| Chains added; sneaking no longer drops you down a step | 1.16 |
| Powder snow added | 1.17 |

The MCPK wiki has no notes for 1.18 to 1.20. Our physics was ported from the game itself, so it's the reference for anything after 1.17.

## 10. What the planner can do now, and what milestone 3 needs

Milestone 1's moves (`Planner.java`): run 4 ticks at a fixed yaw, sprint jump held at a fixed yaw until landing, sneak-walk 3 ticks, keep steering in the air, swim/climb with jump held, and stand still. Each move uses a single yaw, except two. The edge jump runs at one yaw and jumps on the last tick the player still stands, one tick before they would leave the edge (the latest take-off, often with the body already over the edge). The neo jump: where the guide map's route goes around the end of a wall, the planner adds jumps that take off at an angle and turn toward the landing block from a chosen tick on. The edge neo combines the two: run slanting to the side edge of the run-up, jump off its last bit, then turn in. A narrow landing right behind the wall's end (the climb neo's ladder, where your feet must end up in the ladder's own block) needs it. The edge hop is for the triple neo: run 0 to 3 ticks, hop at a slant onto the run-up's side edge so the landing tick carries you past it, and jump again on the next tick (a jump jam) into the neo. It brakes in the air by facing further out, just enough to land clear of the wall. That's enough for straight and diagonal jumps, ups and drops, chained jumps and headhitter momentum, if the physics allows them. It also covers water, slime and ladder routes where you can walk or jump straight into them.

| Needed input | Jumps that need it | In milestone 1? |
|---|---|---|
| Sprint jump at a fixed yaw | Flat, +1, -1, diagonal, chained, slime, water drops | Yes |
| Jump on a chosen tick (`0t`, `1t`, `2t`, `Nt` run) | Headhitters, 1bm 4b, ladder launch | Partly (runs come in 4-tick steps; the edge hop runs 0 to 3 ticks) |
| Strafe or turn in the air | Every neo, cross neo, squeeze jump | Partly: one turn in the air toward the landing block (neo, double neo, neup, pane neo; triple neo after an edge hop) |
| 45° strafe | Longest jumps, 45° sneak, burst 3+1 | No |
| Release sneak then jump (burst) | Edge jumps with no run-up, upside-down stair headhitters | Partly: a jump after a sneak-walk is a burst 0t. Burst 1t isn't a move: no station needed it (IDEAS.md 27) |
| Sneak at the end of a jump | Ladder jumps | Not as a move of its own: the usual moves climb (jump held) and sneak on a ladder, and no station needed the hang (IDEAS.md 28) |
| Hold jump / W only on some ticks (jump jam, a7, pessi, fmm) | Neos with little run-up, 1bm hh | Partly: a jump jam after the edge hop (triple neo); jump on every second tick up stairs (the stair boost, 4 or 8 ticks). Pessi and fmm: no station needed them (IDEAS.md 29) |
| Walk backwards then jump forward | Backward momentum, triple neos | No. No station needed it: the planner makes the 2bm 4x2 and 5-2 without (IDEAS.md 30) |
| Don't sneak on landing | Slime and bed bounces | Yes (no sneak by default) |

The block shapes in section 6 also need to be in `Blocks.java` for these jumps to be planned. Slipperiness, soul sand, honey, slime, cobweb, powder snow, ladders, vines, scaffolding and water already are.

## 11. Failing real-map stages

Stages of the real maps (`maps run`, see the README's "Real maps") that fail every attempt, and why. The maps are other people's work and never committed, so a failing stage becomes a built-in station of the same jump type in the jump course, like the Ascend ones in section 6, or gets a line saying why it can't be done: a physics limit, a server mechanic the client can't see, or a technique from section 7 the planner doesn't have.

The list starts with the last run of each map on 11 December 2026 (`docs/lab-log/2026-12.md`, every stage once, `--fall-damage 10`, code `2f8673b`):

- Ascend made all 63 stages it ran (stage 59 wasn't in that run), so it has no rows.
- Doomsday Parkour made 12 of 23 (stages 3 and 4 weren't in the run): 11 rows.
- Parkour Limbo made 20 of 88 (levels 8 to 10, 20, 21, 49, 50, 70, 71, 82, 83 and 100 weren't in the run): 68 rows.

Those runs logged only made or missed per stage, so none of the rows has a cause or jump type yet.

| Map | Stage | Cause | Jump type | Station, or why it can't be done |
|---|---|---|---|---|
| Doomsday Parkour | stage 2 | not rerun yet | - | - |
| Doomsday Parkour | stage 11 | not rerun yet | - | - |
| Doomsday Parkour | stage 12 | not rerun yet | - | - |
| Doomsday Parkour | stage 13 | not rerun yet | - | - |
| Doomsday Parkour | stage 14 | not rerun yet | - | - |
| Doomsday Parkour | stage 15 | not rerun yet | - | - |
| Doomsday Parkour | stage 16 | not rerun yet | - | - |
| Doomsday Parkour | stage 19 | not rerun yet | - | - |
| Doomsday Parkour | stage 21 | not rerun yet | - | - |
| Doomsday Parkour | stage 24 | not rerun yet | - | - |
| Doomsday Parkour | stage 25 | not rerun yet | - | - |
| Parkour Limbo | stage 4 | not rerun yet | - | - |
| Parkour Limbo | stage 5 | not rerun yet | - | - |
| Parkour Limbo | stage 6 | not rerun yet | - | - |
| Parkour Limbo | stage 7 | not rerun yet | - | - |
| Parkour Limbo | stage 11 | not rerun yet | - | - |
| Parkour Limbo | stage 12 | not rerun yet | - | - |
| Parkour Limbo | stage 13 | not rerun yet | - | - |
| Parkour Limbo | stage 14 | not rerun yet | - | - |
| Parkour Limbo | stage 17 | not rerun yet | - | - |
| Parkour Limbo | stage 22 | not rerun yet | - | - |
| Parkour Limbo | stage 23 | not rerun yet | - | - |
| Parkour Limbo | stage 24 | not rerun yet | - | - |
| Parkour Limbo | stage 25 | not rerun yet | - | - |
| Parkour Limbo | stage 26 | not rerun yet | - | - |
| Parkour Limbo | stage 27 | not rerun yet | - | - |
| Parkour Limbo | stage 28 | not rerun yet | - | - |
| Parkour Limbo | stage 29 | not rerun yet | - | - |
| Parkour Limbo | stage 30 | not rerun yet | - | - |
| Parkour Limbo | stage 31 | not rerun yet | - | - |
| Parkour Limbo | stage 32 | not rerun yet | - | - |
| Parkour Limbo | stage 33 | not rerun yet | - | - |
| Parkour Limbo | stage 34 | not rerun yet | - | - |
| Parkour Limbo | stage 35 | not rerun yet | - | - |
| Parkour Limbo | stage 39 | not rerun yet | - | - |
| Parkour Limbo | stage 40 | not rerun yet | - | - |
| Parkour Limbo | stage 41 | not rerun yet | - | - |
| Parkour Limbo | stage 43 | not rerun yet | - | - |
| Parkour Limbo | stage 45 | not rerun yet | - | - |
| Parkour Limbo | stage 46 | not rerun yet | - | - |
| Parkour Limbo | stage 47 | not rerun yet | - | - |
| Parkour Limbo | stage 48 | not rerun yet | - | - |
| Parkour Limbo | stage 54 | not rerun yet | - | - |
| Parkour Limbo | stage 55 | not rerun yet | - | - |
| Parkour Limbo | stage 57 | not rerun yet | - | - |
| Parkour Limbo | stage 58 | not rerun yet | - | - |
| Parkour Limbo | stage 59 | not rerun yet | - | - |
| Parkour Limbo | stage 60 | not rerun yet | - | - |
| Parkour Limbo | stage 61 | not rerun yet | - | - |
| Parkour Limbo | stage 62 | not rerun yet | - | - |
| Parkour Limbo | stage 63 | not rerun yet | - | - |
| Parkour Limbo | stage 64 | not rerun yet | - | - |
| Parkour Limbo | stage 65 | not rerun yet | - | - |
| Parkour Limbo | stage 66 | not rerun yet | - | - |
| Parkour Limbo | stage 67 | not rerun yet | - | - |
| Parkour Limbo | stage 68 | not rerun yet | - | - |
| Parkour Limbo | stage 69 | not rerun yet | - | - |
| Parkour Limbo | stage 72 | not rerun yet | - | - |
| Parkour Limbo | stage 73 | not rerun yet | - | - |
| Parkour Limbo | stage 74 | not rerun yet | - | - |
| Parkour Limbo | stage 75 | not rerun yet | - | - |
| Parkour Limbo | stage 76 | not rerun yet | - | - |
| Parkour Limbo | stage 77 | not rerun yet | - | - |
| Parkour Limbo | stage 78 | not rerun yet | - | - |
| Parkour Limbo | stage 79 | not rerun yet | - | - |
| Parkour Limbo | stage 81 | not rerun yet | - | - |
| Parkour Limbo | stage 84 | not rerun yet | - | - |
| Parkour Limbo | stage 86 | not rerun yet | - | - |
| Parkour Limbo | stage 87 | not rerun yet | - | - |
| Parkour Limbo | stage 88 | not rerun yet | - | - |
| Parkour Limbo | stage 89 | not rerun yet | - | - |
| Parkour Limbo | stage 90 | not rerun yet | - | - |
| Parkour Limbo | stage 91 | not rerun yet | - | - |
| Parkour Limbo | stage 92 | not rerun yet | - | - |
| Parkour Limbo | stage 94 | not rerun yet | - | - |
| Parkour Limbo | stage 95 | not rerun yet | - | - |
| Parkour Limbo | stage 97 | not rerun yet | - | - |
| Parkour Limbo | stage 98 | not rerun yet | - | - |
| Parkour Limbo | stage 99 | not rerun yet | - | - |

### How to fill this

Put the map exports and their `.stages.json` files in `core/maps/real/` (README, "Real maps"), then:

```
./gradlew -p core run --args="maps run --trials 1 --failed failed.txt"
```

`core/failed.txt` gets a line per stage that failed its attempt: map, stage, the last plan's status and text, the guide step a search was stuck on, the closest spot to the goal it stood on, and the guide's next step from there. The status and stuck step go in the Cause column; the closest spot and the guide's next step point at the jump it couldn't make. To watch that jump, replay the stage tick by tick with `./gradlew -p core run --args="maps run --trials 1 --stage 'stage 11' --trace"`, (every map's stage of that name), or save the jump in the game with `#station`, copy the file to the gitignored `core/maps/real/stations/` and run it with `course run --extra maps/real/stations`. Then, per row: name the jump type (sections 3 to 6), and either build a station of that type in `JumpCourse` and name it in the last column, or say there why it can't be done. A stage that the rerun makes leaves the table.

## Sources

- [Parkour Nomenclature, MCPK wiki](https://www.mcpk.wiki/wiki/Parkour_Nomenclature)
- [Timings, MCPK wiki](https://www.mcpk.wiki/wiki/Timings)
- [45 Strafe, MCPK wiki](https://www.mcpk.wiki/wiki/45_Strafe)
- [Tiers, MCPK wiki](https://www.mcpk.wiki/wiki/Tiers)
- [Longest Jumps, MCPK wiki](https://www.mcpk.wiki/wiki/Longest_Jumps)
- [Blip, MCPK wiki](https://www.mcpk.wiki/wiki/Blip) and [Jump Cancel](https://www.mcpk.wiki/wiki/Jump_Cancel)
- [Backward Momentum, MCPK wiki](https://www.mcpk.wiki/wiki/Backward_Momentum)
- [Collisions](https://www.mcpk.wiki/wiki/Collisions), [Stepping](https://www.mcpk.wiki/wiki/Stepping), [Blocks](https://www.mcpk.wiki/wiki/Blocks), [Slipperiness](https://www.mcpk.wiki/wiki/Slipperiness), [Ladders and Vines](https://www.mcpk.wiki/wiki/Ladders_and_Vines), [Soulsand](https://www.mcpk.wiki/wiki/Soulsand), [Cobweb](https://www.mcpk.wiki/wiki/Cobweb), [Momentum Threshold](https://www.mcpk.wiki/wiki/Momentum_Threshold), [Version Differences](https://www.mcpk.wiki/wiki/Version_Differences), MCPK wiki
- [Tutorial:Parkour, Minecraft Wiki](https://minecraft.wiki/w/Tutorial:Parkour)
- [MCPK_Nomenclature, drakou111 on GitHub](https://github.com/drakou111/MCPK_Nomenclature)
- [Parkour Terms and Strats, ManaCube forums](https://manacube.com/threads/parkour-terms-and-strats.63047/) ([page 2](https://manacube.com/threads/parkour-terms-and-strats.63047/page-2))
- [List of Minecraft parkour jumps, Hypixel forums](https://hypixel.net/threads/list-of-minecraft-parkour-jumps.2393254/)
- [Tips and Tricks to Success in Parkour, ManaCube forums](https://manacube.com/threads/tips-and-tricks-to-success-in-parkour.2963/)
