"""Writes per-tick traces of the Python sim, so the Java port can be checked against them.

Run from python-sim/:  uv run python make_parity.py
Output: ../core/src/test/resources/parity.json
"""
import json
import pathlib

from mcsim import World, Player, Inputs

KEYS = ("forward", "back", "left", "right", "jump", "sneak", "sprint")

# name: (fills [[x1,y1,z1,x2,y2,z2,block]], sets [[x,y,z,block]], start [x,y,z,yaw], inputs [[ticks, "keys", yaw?]])
FLAT = [[-6, -1, -6, 6, -1, 120, "stone"]]
SCENARIOS = {
    "jump": (FLAT, [], [0.5, 0, 0.5, 0], [[1, "jump"], [15, ""]]),
    "sprint_jump": (FLAT, [], [0.5, 0, 0.5, 0], [[80, "forward sprint jump"]]),
    "strafe_45": (FLAT, [], [0.5, 0, 0.5, 45], [[60, "forward left sprint jump"]]),
    "turning": (FLAT, [], [0.5, 0, 0.5, 0], [[1, "forward sprint", y * 7.3 - 40] for y in range(70)]),
    "sneak_edge": ([[-3, -1, -3, 3, -1, 2, "stone"]], [], [0.5, 0, 0.5, 10], [[60, "forward sneak"], [10, "forward"]]),
    "stairs_slabs": (FLAT, [[0, 0, 3, "oak_stairs[facing=south]"], [0, 1, 4, "stone_slab"], [0, 0, 4, "stone"],
                            [0, 1, 5, "stone"], [0, 0, 5, "stone"], [0, 2, 6, "oak_stairs[facing=north,half=top]"]],
                     [0.5, 0, 0.5, 0], [[60, "forward"]]),
    "fence_jump": (FLAT, [[x, 0, 3, "oak_fence"] for x in range(-3, 4)], [0.5, 0, 0.5, 0], [[30, "forward jump"]]),
    "ladder": ([[-3, -1, -3, 3, -1, 3, "stone"], [0, 0, 1, 0, 12, 1, "stone"], [0, 0, 0, 0, 12, 0, "ladder[facing=north]"]],
               [], [0.5, 0, -1.5, 0], [[60, "forward"], [10, "forward sneak"], [20, ""]]),
    "slime": ([[-2, -1, -2, 2, -1, 2, "slime_block"]], [], [0.5, 10, 0.5, 0], [[60, ""], [10, "forward"]]),
    "water": ([[-4, -1, -4, 4, -1, 4, "stone"], [-4, 0, -4, 4, 3, 4, "water"]], [[0, 4, 3, "stone"]],
              [0.5, 6, 0.5, 0], [[20, ""], [20, "jump"], [30, "forward jump"]]),
    "ice": ([[-6, -1, -6, 6, -1, 200, "ice"]], [], [0.5, 0, 0.5, 0], [[100, "forward sprint jump"], [30, ""]]),
    "soul_honey": ([[-3, -1, -3, 3, -1, 6, "soul_sand"], [-3, -1, 7, 3, -1, 30, "honey_block"]], [],
                   [0.5, 0, 0.5, 0], [[100, "forward sprint jump"]]),
    "cobweb": (FLAT, [[0, 1, 0, "cobweb"], [0, 2, 0, "cobweb"]], [0.5, 4, 0.5, 0], [[40, ""]]),
    "head_hitter": (FLAT, [[0, 2, z, "stone"] for z in range(0, 20)], [0.5, 0, 0.5, 0], [[60, "forward sprint jump"]]),
    "crouch_gap": (FLAT, [[x, 1, z, "oak_slab[type=top]"] for x in range(-2, 3) for z in range(3, 8)],
                   [0.5, 0, 0.5, 0], [[30, "forward"], [60, "forward sneak"], [10, ""]]),
    "honey_slide": ([[-3, -1, -3, 3, -1, 3, "stone"], [0, 0, 1, 0, 9, 1, "honey_block"]], [], [0.5, 12, 0.5, 0],
                    [[40, "forward"]]),
}


def run(name, spec):
    fills, sets, start, inputs = spec
    w = World()
    for f in fills:
        w.fill(*f[:6], f[6])
    for s in sets:
        w.set(*s[:3], s[3])
    p = Player(w, *start[:3], yaw=start[3])
    trace = []
    for item in inputs:
        ticks, keys = item[0], item[1].split()
        yaw = item[2] if len(item) > 2 else None
        inp = Inputs(**{k: k in keys for k in KEYS}, yaw=yaw)
        for _ in range(ticks):
            s = p.tick(inp)
            trace.append([s["x"], s["y"], s["z"], s["vx"], s["vy"], s["vz"], s["on_ground"], s["sprinting"], s["pose"]])
    return {"fills": fills, "sets": sets, "start": start, "inputs": inputs, "trace": trace}


if __name__ == "__main__":
    out = {name: run(name, spec) for name, spec in SCENARIOS.items()}
    path = pathlib.Path(__file__).parent.parent / "core" / "src" / "test" / "resources" / "parity.json"
    path.write_text(json.dumps(out))
    print(f"wrote {sum(len(v['trace']) for v in out.values())} ticks in {len(out)} scenarios to {path}")
