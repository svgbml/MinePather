# Jump difficulty index

How MinePather should rate a jump, and how it trades a hard jump against a longer, easier route. The jump types themselves are in [PARKOUR_JUMPS.md](PARKOUR_JUMPS.md). This is design for milestone 3; none of it is in the planner yet.

## What makes a jump hard for a bot

A bot presses keys on exact ticks, so "hard" doesn't mean what it means for a person. A jump is hard for MinePather when a small execution error makes it miss. The errors that happen in practice:

- The jump lands one tick early or late (server tick alignment, a lag spike).
- W is released, or a turn happens, one tick early or late.
- The player starts the run-up a little off, because the previous move ended slightly differently than planned.
- The camera is a few degrees off.

So the index is measured, not guessed: take the best input plan for a jump, replay it with every combination of those errors, and count how many still land. That share is the jump's slack.

## How the numbers below were measured

[`python-sim/examples/difficulty.py`](../python-sim/examples/difficulty.py) builds each jump in the 1.20.1 physics sim and searches a grid of input plans: which tick to jump on, and when to let go of W or press S in the air. For the plan that survives the most one-tick errors, it then tries all 81 combinations of:

| Error | Values tried |
|---|---|
| Jump tick | 1 early, on time, 1 late |
| Release (or turn) tick | 1 early, on time, 1 late |
| Start position | as planned, 0.05 further forward, 0.1 further forward |
| Yaw | -3°, 0°, +3° |

Slack is the share of the 81 that land on the target block (the first ground contact must be on it). The window is how many different jump ticks can work at all.

The courses are one block wide, the run-up starts with the player's back against a wall, and the gap counts empty blocks (a gap of 4 is MCPK's `4b`). The plans don't include 45° strafe, taps or backward momentum, so the real limits are a bit further than these tables show. Run it with:

```powershell
uv run python -m examples.difficulty straight
```

The other sections are `ceiling`, `landing`, `drop` and `neo`.

## Measurements

Each cell is slack / window. A dash means no plan in the grid landed.

### Straight sprint jumps

Rows are blocks of run-up, columns the gap.

Flat (landing at the same height):

| Run-up | 1 | 2 | 3 | 4 | 5 |
|---|---|---|---|---|---|
| 1 | 98% / 6 | 100% / 6 | 100% / 3 | - | - |
| 2 | 89% / 2 | 100% / 7 | 100% / 4 | 33% / 1 | - |
| 3 | 67% / 2 | 100% / 8 | 100% / 5 | 22% / 1 | - |
| 10 | 65% / 2 | 98% / 8 | 100% / 5 | 22% / 1 | - |

Landing one block up (+1):

| Run-up | 1 | 2 | 3 | 4 |
|---|---|---|---|---|
| 1 | 100% / 6 | 100% / 4 | 33% / 1 | - |
| 3 | 100% / 9 | 100% / 5 | 44% / 2 | - |
| 10 | 100% / 9 | 100% / 5 | 44% / 2 | - |

Landing one block down (-1):

| Run-up | 2 | 3 | 4 | 5 |
|---|---|---|---|---|
| 1 | 100% / 6 | 100% / 5 | 67% / 2 | - |
| 2 | 100% / 9 | 100% / 6 | 100% / 3 | - |
| 10 | 100% / 9 | 100% / 7 | 78% / 3 | - |

Landing two blocks down (-2): gaps up to 4 are 100% from any run-up; a 5-block gap needs 3+ run-up and has 11 to 15% slack.

What this shows:

- A 4-block flat gap needs at least 2 blocks of run-up and only works as an edge jump (one jump tick). That makes it a hard jump even though people call it standard.
- `3+1` is the hard version of an up-jump: one or two jump ticks, 33 to 56% slack.
- Fast jumps onto a single block are less forgiving than slow ones: a 1-block gap with a long run-up has 65% slack, because at full speed you overshoot unless you brake at exactly the right tick. Players on ManaCube's "hardest jump" thread also named "the 1 block jump".
- Going down a block turns a hard 4-block gap into an easy one (100% with 2 run-up).

### Ceilings over the run-up

Flat jump, run-up 3 (the other run-ups give the same pattern):

| Ceiling | Gap 2 | Gap 3 | Gap 4 |
|---|---|---|---|
| None | 100% / 8 | 100% / 5 | 22% / 1 |
| 2.5 blocks (top slab) | 78% / 3 | 78% / 3 | 22% / 1 |
| Upside-down stair, step over the back half | 78% / 3 | 78% / 3 | 22% / 1 |
| Upside-down stair, step over the front half (the edge) | 33% / 1 | 33% / 1 | 22% / 1 |
| 2 blocks (headhitter) | 33% / 1 | 33% / 1 | 22% / 1 |

Under a full headhitter every jump, even a 2-block gap, has a one-tick window: only the edge jump clears it, which matches the wiki's note that hh timing has no failsafe. An upside-down stair plays like whichever ceiling is over the edge: step at the back is as easy as a 2.5-block ceiling (the edge half is open), step at the front is as hard as a headhitter.

### Thin landings

| Landing | Gap 1 | Gap 2 | Gap 3 | Gap 4 |
|---|---|---|---|---|
| Glass pane, run-up 3 | 83% / 7 | 96% / 7 | 72% / 3 | - |
| Glass pane, run-up 10 | 30% / 7 | 30% / 7 | 25% / 3 | - |
| Fence post (+0.5), run-up 3 | 78% / 6 | 100% / 5 | 33% / 1 | - |
| Fence post (+0.5), run-up 10 | 33% / 7 | 33% / 5 | 11% / 1 | - |

Jumping straight along a pane line is easier than it looks, since you only need to overlap the 0.125-wide post sideways and you're already lined up. Speed is what hurts: with a long run-up a thin landing drops to around 30%.

### Long drops

The longest gap reached for each drop, the shortest run-up that reaches it, and the fall damage of a sprint jump off that drop (in hit points; a player has 20):

| Drop | Longest gap | Run-up needed | Slack (run-up 10) | Fall damage |
|---|---|---|---|---|
| 1 | 4 | 1 | 78% | 0 |
| 2 | 5 | 3 | 11% | 0 |
| 3 | 5 | 1 | 78% | 2 |
| 5 | 6 | 2 | 7% | 3 |
| 10 | 7 | 1 | 26% | 8 |
| 20 | 9 | 1 | 26% | 18 |
| 30 | 11 | 1 | 15% | 28 (deadly) |

Holding W in the air keeps adding speed until air drag balances it at about 0.26 blocks per tick (*derived*: 0.026 air acceleration against 0.91 drag), so every extra tick of falling adds about a quarter block of distance. Falling speeds up, though, so each extra block of drop buys less: going from 20 to 30 blocks down only adds 2 blocks of gap. Past about a 10-block drop the planner should only use a drop if fall damage is off, the landing cancels it (water, slime, hay, honey) or the health rules allow it.

The jump's own rise counts toward the fall, so even a 3-block drop costs a heart.

### Neos

The grid search found no 1-block neo with a 1-block run-up, and a random search of 30,000 plans with 3 blocks of run-up found only 4 that landed. Neos need the run-up angle, the jump tick and two or three mid-air turns all right at once, which a coarse grid can't cover. Until the milestone 3 key-press search can measure them properly, rate a neo with the wiki rule: a Z-facing N-block neo is about as hard as a straight jump 1.2 blocks longer and one tier higher (a triple neo is like `4.2+0.25`). That puts a 1-block neo near a 2-block gap, a double neo near a 3+0.25, and a triple neo past what our straight-jump table can do at all.

## The hardest jumps people have done

There's no shared scale. A ranking video from 2021 says that how hard a jump is "is mostly just a matter of opinion and feeling", and servers rate whole maps, not single jumps (Minr goes from White, very easy, through Blue, Green, Yellow, Orange and Red to Black, expert, by comparing maps to a set of reference maps). Jumps players name as among the hardest:

- 1bm headhitter neos, gapped head butterfly neos, and a head-to-cobblestone-wall neo (top of one 2021 video ranking).
- `8-8` with 15 blocks of run-up (an 8-block gap landing 8 lower), and `1bmm 25-146` (a 25-block gap landing 146 lower, from 1 block of run-up). Both use a long drop to reach far, as in the drop table above.
- Pane force momentum, anvil butterfly neos, `sp2sp` (short pane to short pane), and an L-to-L cross neo with a forced landing.
- A head 1-block neo with two glass panes as the wall, said to be harder than a 5-block jump.
- A 4-block neo, which one player says a TAS proved impossible.

These have in common what the measurements show: almost no run-up, a one-tick timing, a tiny or oddly shaped landing, or several of those at once. MinePather doesn't need to reach that level; it needs to avoid it unless nothing else gets there.

## The index

| Level | Name | Slack | Meaning for the bot |
|---|---|---|---|
| D0 | Free | 100%, window 4+ | Almost any timing works. Walking-speed obstacles. |
| D1 | Easy | 90% or more | A one-tick slip rarely matters. |
| D2 | Normal | 60% or more | Most slips still land. |
| D3 | Hard | 30% or more | Edge jumps, `3+1`, fast single-block landings. |
| D4 | Very hard | more than 0% | One working jump tick. 4-block gaps, headhitters, neos. |
| D5 | Exact | 0% | Only the exact plan works. The "skip exact one-tick jumps" setting removes these. |
| X | Not found | | No plan landed. Try fine-tuning (below) before giving up on it. |

## Choosing between a hard jump and a detour

Each jump edge costs its time plus a penalty for what a miss would cost:

```
cost = ticks + level_penalty[D] * prefer_easy + p_miss * miss_cost
p_miss = (1 - slack) * error_rate
```

- `ticks` is what the planner already counts.
- `level_penalty` is a taste term in ticks so the bot prefers easy jumps even when missing is cheap. Starting values: D0 0, D1 2, D2 8, D3 20, D4 50, D5 120. One block of sprinting is about 3.6 ticks, so D4 means "take a hard jump only if it saves 14 blocks or more of running". `prefer_easy` is a slider in the GUI (milestone 2), default 1.
- `error_rate` is how often one of the measured errors happens on a jump. Start at 0.1 and tune it from real runs: log each jump's predicted slack and whether it landed.
- `miss_cost` comes from simulating the misses. The failed error combinations from the slack test show where the player ends up. If that spot can still reach the goal, the cost is the extra distance the guide map gives from there plus about 20 ticks to replan. If the miss means fall damage over the limit, lava or the void, the jump is only allowed at D2 or easier (a setting).

Your example, a triple neo against a detour over 1-gap jumps: the neo is at least D4 (+50 ticks) with a high miss chance, and the 1-gap jumps are D0 to D1. The planner takes the detour unless it's more than about 14 blocks longer, and never takes the neo over the void.

### Where the slack comes from during the search

Measuring 81 replays for every edge the search tries is too slow, so it works in three layers:

1. A jump table generated offline (already planned in DECISIONS.md), keyed by gap, height, run-up, ceiling over the take-off, landing shape and facing. The tables above are the first rows of it. The search looks up the slack there.
2. For a jump that isn't in the table, replay only the 9 one-tick timing errors and use that.
3. Measure the full 81 on the final path, during fine-tuning.

## Fine-tuning a rough path

The search works on 0.25-block cells with a handful of fixed yaws and timings, so it misses jumps that need a precise take-off spot: an edge jump under an upside-down stair, a slightly diagonal line, a landing that needs the run-up 0.1 further back. Once the rough path is found, a fine-tune pass works on each jump separately:

1. **Nudge the take-off.** Shift the take-off point by 0.1 along and across the jump, up to the 0.3 edge overhang, then try smaller steps (0.05, 0.025) around the best one.
2. **Nudge the line.** Turn the run-up and jump yaw by 1° to 10° either way, which tries the slightly diagonal versions.
3. **Nudge the timing.** Jump tick, release tick and any mid-air turn ticks, by one tick.
4. Keep a change if the jump still lands and its slack goes up, or if it lands just as safely in fewer ticks. Then replay the whole path from the start, because moving one take-off changes everything after it.

To reach a nudged take-off point the bot adds an approach: sneak-walk to it (sneaking moves about 0.065 blocks per tick, fine enough for 0.1 steps), or sneak to the edge, which stops at the overhang every time. Sprinting moves about 0.28 blocks a tick, so a sprinting approach can't hit a point finer than that; the fine-tune has to pick the run-up length to match.

The same pass rescues jumps the rough search gave up on. While searching, record the closest misses: jumps that came down within half a block of a block the guide map wants. If the search fails or ends early, fine-tune those near misses; if one lands, add it and search on from there.

## Sources

- [Hard Minecraft jumps list (harder than triple neo), Hypixel forums](https://hypixel.net/threads/hard-minecraft-jumps-list-harder-than-triple-neo.3605658/)
- [The hardest jump on Parkour, ManaCube forums](https://manacube.com/threads/the-hardest-jump-on-parkour.81694/)
- [Difficulty Changes, Minr forums](https://forums.minr.org/threads/difficulty-changes.3214/)
- [Top 10 Hardest Jumps, Minecraft Parkour (YouTube)](https://www.youtube.com/watch?v=G5kb0oqg9qE) and [Minecraft Parkour's Hardest Jumps (YouTube)](https://www.youtube.com/watch?v=wRat43up2E4)
- [Timings](https://www.mcpk.wiki/wiki/Timings), [Collisions](https://www.mcpk.wiki/wiki/Collisions) and [Longest Jumps](https://www.mcpk.wiki/wiki/Longest_Jumps), MCPK wiki
