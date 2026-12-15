# mc-physics-sim

Minecraft Java Edition player movement, without Minecraft. It's meant for testing parkour logic headless: build a course, feed inputs tick by tick, and read back the position, velocity and ground state.

The movement code is a port of the 1.20.x client path (`LocalPlayer.aiStep` → `LivingEntity.travel` → `Entity.move`/`collide`). It includes the float32 rounding and the `Mth.sin` lookup table, so numbers match the game, not just the general feel.

## Run

```powershell
uv run pytest -q
```

```powershell
uv run python -m examples.demo
```

No dependencies besides Python 3.11+ (pytest only for the tests).

## Use

```python
from mcsim import World, Player, Inputs, run

w = World()
w.fill(-2, -1, -5, 2, -1, 0, "stone")            # same syntax as /fill and /setblock
w.set(0, 0, 4, "oak_stairs[facing=north,half=bottom]")
w.set(1, 0, 4, "oak_fence")                       # connects to neighbours automatically

p = Player(w, 0.5, 0, -4.5, yaw=0)               # yaw 0 = south (+z), 180 = north
p.tick(Inputs(forward=True, sprint=True, jump=True))   # one game tick
trace = run(p, [Inputs(forward=True)] * 20, 20)       # or a function: player -> Inputs
p.clone()                                         # copy to try "what if" without touching p
p.events                                          # ("jump", tick), ("land", tick, fall_distance, damage, block)
```

Coordinates follow Minecraft: +x east, +z south, +y up, and the player position is the bottom centre of the hitbox.

### Driving it from Java (or anything else)

`python -m mcsim.bridge` reads one JSON command per line on stdin and writes one JSON state per line. Ops: `reset` (blocks, fills, player), `set`, `tick` (inputs, n) and `state`. See the docstring in `mcsim/bridge.py`.

## What's modelled

- Walking, sprinting (including the 1-tick speed lag), sneaking, sprint-jump boost, 45° strafe, the 0.003 momentum cutoff, jump delay, and jump boost, speed, slowness and slow-falling effects
- Collision in the same axis order as the game, step-up (0.6), sneak edge protection, the 1.20 supporting-block logic (which block's friction you get on edges), and minor-collision sprint keeping
- Poses: standing 1.8, crouching 1.5, crawling 0.6, with automatic crouch/crawl under low ceilings
- Ice, packed ice and blue ice, slime (bounce and step), honey (slide, jump and speed factors), soul sand, cobweb, berry bush, powder snow, bed bounce, and fall damage
- Ladders, vines and scaffolding (climb at 2.35 m/s, sneak to hold), plus an open trapdoor over a ladder
- Water and lava movement (still fluid), jumping out of water onto ledges, and waterlogged blocks
- Sprint swimming (started with the eyes under water, in the 0.6-high pose, looking level) and bubble columns (up over soul sand, down over magma)
- Shapes: full blocks, slabs, stairs (with automatic corners), fences, gates, walls, panes, bars, trapdoors, doors, carpets, snow layers, ladders, beds, chests, heads, pots, lanterns, chains, end rods, candles, pickles, cakes, cauldrons, hoppers, anvils, composters, lecterns, dripleaf, scaffolding, soul sand/farmland/path heights, and about 30 more. Any block name not on the list collides as a full cube.

Add or override any block:

```python
w.define("my_block", boxes=[(0, 0, 0, 16, 5, 16)], friction=0.98)   # boxes in pixels, like Block.box()
```

## Checked against the game

`tests/test_physics.py` compares against known vanilla numbers: the jump height per tick (peak 1.2522), walking 4.317 m/s, sprinting 5.612, sneaking 1.295, sprint-jumping 7.127, and ladders 2.35. It also checks collision cases (slabs, fences, 1.5-block gaps, head hitters, sneak edges) and that an edge sprint-jump clears a 4-block gap but not 5. The ice and soul sand speeds in the tests come from this code, not from an outside source.

## Not modelled (yet)

- Looking up or down while swimming (pitch), flowing-water push, elytra, riptide, creative flight, and levitation
- Entity collisions (boats, shulkers), pistons, and enchantments (soul speed, depth strider, swift sneak)
- Shapes with random offsets (bamboo, pointed dripstone), bells, grindstones, chorus plants, double chests (treated as single), and dripleaf tilt timing (set `tilt=` yourself)
- Changes from 1.21.2 on (new step-up algorithm, input rework). The target is 1.20.x through 1.21.1.
