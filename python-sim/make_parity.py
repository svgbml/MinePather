"""Writes per-tick traces of the Python sim, so the Java port can be checked against them.

Run from python-sim/:  uv run python make_parity.py
Output: ../core/src/test/resources/parity.json
"""
import json
import pathlib

from mcsim import World, Player, Inputs

KEYS = ("forward", "back", "left", "right", "jump", "sneak", "sprint")

# name: (fills [[x1,y1,z1,x2,y2,z2,block]], sets [[x,y,z,block]], start [x,y,z,yaw], inputs [[ticks, "keys", yaw?]],
#        effects {speed, slowness, jump_boost: level; slow_falling: true}, optional)
# keys: the KEYS above, and "use" for holding the use key (an item in use: 0.2 of the input, no sprint start)
# an input may end with {"slot": n, "pitch": p} after its yaw: an item tick of that hotbar slot, aimed at that pitch;
# a scenario may end with {"hotbar": "<item spec>"} after its effects: that item in slot 0
RIP = {"slot": 0, "pitch": -30}
DEEP = [[-4, -1, -4, 4, -1, 40, "stone"], [-4, 0, -4, 4, 4, 40, "water"]]
FLAT = [[-6, -1, -6, 6, -1, 120, "stone"]]
POOL = [[-4, -1, -4, 4, -1, 40, "stone"], [-4, 0, -4, 4, 4, 40, "water"], [-4, 2, 10, 4, 4, 14, "stone"]]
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
    "walk_back_right": (FLAT, [], [0.5, 0, 0.5, 30], [[40, "back right"], [20, "back right sneak"], [10, ""]]),
    "use_item": (FLAT, [], [0.5, 0, 0.5, 0], [[30, "forward use"], [20, "forward sprint use"], [30, "forward sprint jump"],
                                              [20, "forward sprint jump use"]]),
    "speed_jump": (FLAT, [], [0.5, 0, 0.5, 0], [[80, "forward sprint jump"], [10, ""]], {"speed": 2, "jump_boost": 2}),
    "slowness_walk": (FLAT, [], [0.5, 0, 0.5, 0], [[40, "forward"], [40, "forward sprint jump"]], {"slowness": 2}),
    "slow_falling": (FLAT, [], [0.5, 12, 0.5, 0], [[30, "forward"], [60, "forward sprint jump"]], {"slow_falling": True}),
    "lava": ([[-4, -1, -4, 4, -1, 4, "stone"], [-4, 0, -4, 4, 2, 4, "lava"]], [[0, 3, 3, "stone"]],
             [0.5, 5, 0.5, 0], [[20, ""], [20, "jump"], [40, "forward jump"]]),
    "bed_bounce": (FLAT, [[0, 0, 0, "red_bed[facing=south,part=foot]"], [0, 0, 1, "red_bed[facing=south,part=head]"]],
                   [0.5, 6, 0.5, 0], [[50, ""], [20, "forward"]]),
    "bed_fall": (FLAT, [[0, 0, 0, "white_bed[facing=north,part=head]"], [0, 0, 1, "white_bed[facing=north,part=foot]"]],
                 [0.5, 12, 0.7, 0], [[40, "sneak"], [30, "forward"]]),
    "scaffolding": (FLAT + [[0, 0, 2, 0, 5, 2, "stone"], [0, 0, 1, 0, 5, 1, "scaffolding"]], [], [0.5, 0, -1.5, 0],
                    [[65, "forward jump"], [12, "back"], [30, "sneak"], [20, ""], [20, "back"]]),
    "powder_snow": (FLAT, [[x, 0, z, "powder_snow"] for x in range(-1, 2) for z in range(-1, 3)],
                    [0.5, 6, 0.5, 0], [[30, ""], [40, "forward jump"], [20, "forward"]]),
    "panes": (FLAT, [[x, 0, 4, "glass_pane"] for x in range(-4, 5)] + [[2, 0, z, "iron_bars"] for z in range(5, 9)],
              [0.5, 0, 0.5, 20], [[30, "forward sprint jump"], [30, "forward left"], [20, "back", 160]]),
    "walls": (FLAT, [[x, 0, 4, "cobblestone_wall"] for x in range(-4, 5)] + [[4, 0, z, "cobblestone_wall"] for z in range(5, 8)]
              + [[0, 0, 3, "stone_brick_wall"]], [0.5, 0, 0.5, -25], [[40, "forward sprint jump"], [30, "left", 0]]),
    "doors": (FLAT, [[0, 0, 3, "oak_door[facing=north,half=lower]"], [0, 1, 3, "oak_door[facing=north,half=upper]"],
                     [1, 0, 3, "spruce_door[facing=north,half=lower,open=true,hinge=right]"],
                     [1, 1, 3, "spruce_door[facing=north,half=upper,open=true,hinge=right]"],
                     [-1, 0, 3, "iron_door[facing=east,half=lower,open=true,hinge=left]"],
                     [-1, 1, 3, "iron_door[facing=east,half=upper,open=true,hinge=left]"]],
              [0.5, 0, 0.5, 10], [[30, "forward"], [25, "forward right"], [25, "forward left", -15]]),
    "negative_x": ([[-70, -1, -6, 6, -1, 6, "stone"]], [[-25, 0, 0, "oak_stairs[facing=east]"], [-26, 0, 0, "stone"],
                                                       [-26, 1, 0, "oak_slab"], [-40, 0, -1, "oak_fence"]],
                   [-0.5, 0, 0.5, 90], [[80, "forward sprint jump"], [20, "forward sprint jump", 100]]),
    "sprint_swim": (POOL, [], [0.5, 1, 0.5, 0], [[15, ""], [70, "forward sprint"], [10, "forward"], [15, ""]]),
    "bubble_up": ([[-4, -1, -4, 4, -1, 12, "stone"], [-1, 0, -1, 1, 8, 1, "glass"], [0, -1, 0, 0, -1, 0, "soul_sand"],
                   [0, 0, 0, 0, 8, 0, "bubble_column[drag=false]"]], [], [0.5, 0, 0.5, 0], [[40, ""], [40, "forward"]]),
    "bubble_down": ([[-2, -1, -2, 2, -1, 2, "stone"], [-1, 0, -1, 1, 8, 1, "glass"], [0, -1, 0, 0, -1, 0, "magma_block"],
                     [0, 0, 0, 0, 8, 0, "bubble_column[drag=true]"]], [], [0.5, 11, 0.5, 0], [[60, ""], [20, "jump"]]),
    # a riptide III trident: held 9 ticks and let go (too short), then 10 and let go, afloat in deep water
    "riptide_in_water": (DEEP, [], [0.5, 2, 0.5, 0],
                         [[10, ""], [1, "", 0, RIP], [9, "use", 0, RIP], [1, "", 0, RIP], [1, "", 0, RIP],
                          [10, "use", 0, RIP], [1, "", 0, RIP], [40, ""]], {}, {"hotbar": "trident:riptide:3"}),
    # standing on the floor of a pool one deep: the release moves 1.2 up first; pitch -60, then a sprint after it
    "riptide_on_the_pool_floor": ([[-4, -1, -4, 4, -1, 40, "stone"], [-4, 0, -4, 4, 0, 40, "water"]], [],
                                  [0.5, 0, 0.5, 0],
                                  [[10, ""], [1, "", 0, {"slot": 0, "pitch": -60}], [10, "use", 0, {"slot": 0, "pitch": -60}],
                                   [1, "", 0, {"slot": 0, "pitch": -60}], [30, "forward sprint"]], {},
                                  {"hotbar": "trident:riptide:2"}),
}


def run(name, spec):
    fills, sets, start, inputs = spec[:4]
    effects = spec[4] if len(spec) > 4 else {}
    extra = spec[5] if len(spec) > 5 else {}
    w = World()
    for f in fills:
        w.fill(*f[:6], f[6])
    for s in sets:
        w.set(*s[:3], s[3])
    p = Player(w, *start[:3], yaw=start[3], hotbar=extra.get("hotbar"), **effects)
    trace = []
    for item in inputs:
        ticks, keys = item[0], item[1].split()
        yaw = item[2] if len(item) > 2 else None
        use = item[3] if len(item) > 3 else {}
        inp = Inputs(**{k: k in keys for k in KEYS}, use_item="use" in keys, yaw=yaw,
                     slot=use.get("slot", -1), pitch=use.get("pitch"))
        for _ in range(ticks):
            s = p.tick(inp)
            trace.append([s["x"], s["y"], s["z"], s["vx"], s["vy"], s["vz"], s["on_ground"], s["sprinting"], s["pose"]])
    out = {"fills": fills, "sets": sets, "start": start, "inputs": inputs, "effects": effects, "trace": trace}
    if "hotbar" in extra:
        out["hotbar"] = extra["hotbar"]
    return out


if __name__ == "__main__":
    out = {name: run(name, spec) for name, spec in SCENARIOS.items()}
    path = pathlib.Path(__file__).parent.parent / "core" / "src" / "test" / "resources" / "parity.json"
    path.write_text(json.dumps(out))
    print(f"wrote {sum(len(v['trace']) for v in out.values())} ticks in {len(out)} scenarios to {path}")
