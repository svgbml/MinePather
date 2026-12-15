"""Checks against known vanilla Java Edition numbers (minecraft.wiki / parkour community values)."""
import json
import math

import pytest

from mcsim import World, Player, Inputs, run
from mcsim.bridge import handle

FWD = Inputs(forward=True)
SPRINT = Inputs(forward=True, sprint=True)


def flat(size=400):
    return World().fill(-5, -1, -5, 5, -1, size, "stone")


def speed_mps(trace):
    return (trace[-1]["z"] - trace[-2]["z"]) * 20


# --- movement numbers --------------------------------------------------------

def test_jump_heights_per_tick():
    p = Player(flat(), 0.5, 0, 0.5)
    ys = [s["y"] for s in run(p, [Inputs(jump=True)], 12)]
    expected = [0.41999998688698, 0.7531999805212, 1.00133597911214, 1.16610926093821,
                1.24918707874468, 1.25220334025373, 1.17675927506424, 1.02442408821369,
                0.79673560066871, 0.49520087700592, 0.1212968405392, 0.0]
    assert ys == pytest.approx(expected, abs=1e-9)
    assert max(ys) == pytest.approx(1.2522, abs=1e-4)


@pytest.mark.parametrize("inp,mps", [(FWD, 4.317), (SPRINT, 5.612),
                                     (Inputs(forward=True, sneak=True), 1.295)])
def test_ground_speeds(inp, mps):
    p = Player(flat(), 0.5, 0, 0.5)
    assert speed_mps(run(p, [inp] * 100, 100)) == pytest.approx(mps, abs=0.001)


def test_sprint_jump_average_speed():
    p = Player(flat(), 0.5, 0, 0.5)
    tr = run(p, [Inputs(forward=True, sprint=True, jump=True)] * 400, 400)
    assert (tr[-1]["z"] - tr[-301]["z"]) / 300 * 20 == pytest.approx(7.127, abs=0.01)


def test_45_strafe_is_faster():
    def dist(inp, yaw):
        p = Player(flat(), 0.5, 0, 0.5, yaw=yaw)
        run(p, [inp] * 60, 60)
        return math.hypot(p.x - 0.5, p.z - 0.5)
    plain = dist(SPRINT, 0)
    strafe = dist(Inputs(forward=True, left=True, sprint=True), 45)  # left+forward at yaw 45 runs south
    assert strafe > plain * 1.015


def test_ladder_climb_speed():
    w = flat().fill(0, 0, 1, 0, 20, 1, "stone").fill(0, 0, 0, 0, 20, 0, "ladder[facing=north]")
    p = Player(w, 0.5, 0, 0.5)
    tr = run(p, [FWD] * 60, 60)
    assert (tr[-1]["y"] - tr[-2]["y"]) * 20 == pytest.approx(2.35, abs=0.01)


# --- collision ---------------------------------------------------------------

def test_walks_up_slab_but_not_full_block():
    w = flat().fill(-5, 0, 2, 5, 0, 40, "stone_slab")
    p = Player(w, 0.5, 0, 0.5)
    run(p, [FWD] * 30, 30)
    assert p.y == pytest.approx(0.5) and p.z > 2.5
    w = flat().fill(-5, 0, 2, 5, 0, 40, "stone")
    p = Player(w, 0.5, 0, 0.5)
    run(p, [FWD] * 30, 30)
    assert p.y == 0 and p.z == pytest.approx(2 - 0.3, abs=1e-6)


def test_jump_onto_block_but_not_fence():
    hop = [Inputs(forward=True, jump=True)] * 3 + [FWD] * 30
    w = flat().fill(-5, 0, 2, 5, 0, 40, "stone")
    p = Player(w, 0.5, 0, 1.0)
    run(p, hop, 33)
    assert p.y == pytest.approx(1.0)
    w = flat().fill(-5, 0, 2, 5, 0, 2, "oak_fence")
    p = Player(w, 0.5, 0, 1.0)
    run(p, hop, 33)
    assert p.y < 1.0 and p.z == pytest.approx(2.375 - 0.3, abs=1e-6)  # stopped by the 1.5-tall fence


def test_head_hitter_cuts_jump():
    w = flat().set(0, 2, 0, "stone")
    p = Player(w, 0.5, 0, 0.5)
    tr = run(p, [Inputs(jump=True)], 2)
    assert tr[0]["y"] == pytest.approx(0.2) and tr[0]["vy"] < 0


def test_1_5_gap_needs_crouching():
    w = flat().fill(-5, 1, 3, 5, 1, 20, "oak_slab[type=top]")  # ceiling at y=1.5
    p = Player(w, 0.5, 0, 0.5)
    run(p, [FWD] * 60, 60)
    assert p.z == pytest.approx(3 - 0.3, abs=1e-6)  # standing: head bumps
    run(p, [Inputs(forward=True, sneak=True)] * 60, 60)
    assert p.z > 5 and p.pose == "crouching"
    run(p, [Inputs()] * 5, 5)
    assert p.pose == "crouching"  # can't stand up under it


def test_sneak_stops_at_edge():
    w = World().fill(-5, -1, -5, 5, -1, 1, "stone")
    p = Player(w, 0.5, 0, 0.5)
    run(p, [Inputs(forward=True, sneak=True)] * 100, 100)
    assert p.y == 0 and 2.0 < p.z < 2.0 + 0.3 + 1e-9


def test_stairs_auto_corner():
    w = World().set(0, 0, 0, "oak_stairs[facing=north]").set(0, 0, -1, "oak_stairs[facing=west]")
    boxes = w.shape((0, 0, 0), w.get(0, 0, 0))
    assert len(boxes) == 2 and boxes[1] == (0.0, 0.5, 0.0, 0.5, 1.0, 0.5)  # outer_left: NW quarter


def test_fence_connects_to_neighbors():
    w = World().set(0, 0, 0, "oak_fence").set(1, 0, 0, "oak_fence").set(0, 0, 1, "stone")
    assert len(w.shape((0, 0, 0), w.get(0, 0, 0))) == 3  # post + east + south


# --- special blocks ------------------------------------------------------------

def test_slime_bounce():
    w = World().fill(-2, -1, -2, 2, -1, 2, "slime_block")
    p = Player(w, 0.5, 10, 0.5)
    tr = run(p, [Inputs()] * 60, 60)
    land = next(i for i, s in enumerate(tr) if s["y"] < 1e-6)
    assert max(s["y"] for s in tr[land:]) > 6
    assert [e for e in p.events if e[0] == "land"][0][3] == 0  # no fall damage


def test_fall_damage():
    p = Player(flat(), 0.5, 10, 0.5)
    run(p, [Inputs()] * 40, 40)
    assert [e for e in p.events if e[0] == "land"][0][3] == 7


def test_bed_halves_the_fall_distance():
    # BedBlock.fallOn passes fallDistance * 0.5 on, before the 3 safe blocks come off: 12 blocks do 3, 16 do 5
    for drop, damage in ((12, 3), (16, 5)):
        p = Player(flat().set(0, 0, 0, "red_bed[facing=south,part=foot]"), 0.5, 0.5625 + drop, 0.5)
        run(p, [Inputs()] * 80, 80)
        assert [e for e in p.events if e[0] == "land"][0][3] == damage


def test_powder_snow_catches_any_fall():
    p = Player(flat().set(0, 0, 0, "powder_snow"), 0.5, 30.9, 0.5)
    run(p, [Inputs()] * 80, 80)
    land = [e for e in p.events if e[0] == "land"][0]
    assert land[2] > 25 and land[3] == 0


def test_ice_faster_soul_sand_slower():
    def top_speed(block):
        w = World().fill(-5, -1, -5, 5, -1, 300, block)
        return speed_mps(run(Player(w, 0.5, 0, 0.5), [SPRINT] * 150, 150))
    stone = top_speed("stone")
    assert top_speed("ice") == pytest.approx(5.404, abs=0.001)  # ice only pays off when jumping
    assert top_speed("soul_sand") == pytest.approx(3.260, abs=0.001)

    def jump_speed(block):
        w = World().fill(-5, -1, -5, 5, -1, 300, block)
        tr = run(Player(w, 0.5, 0, 0.5), [Inputs(forward=True, sprint=True, jump=True)] * 240, 240)
        return (tr[-1]["z"] - tr[-121]["z"]) / 120 * 20
    assert jump_speed("ice") > jump_speed("stone") * 1.2


def test_cobweb_slows_falls():
    w = flat().fill(0, 0, 0, 0, 5, 0, "cobweb")
    p = Player(w, 0.5, 5, 0.5)
    run(p, [Inputs()] * 20, 20)
    assert p.y > 3


def test_water_sinks_slowly_and_jump_swims_up():
    w = World().fill(-3, -1, -3, 3, -1, 3, "stone").fill(-3, 0, -3, 3, 5, 3, "water")
    p = Player(w, 0.5, 4, 0.5)
    run(p, [Inputs()] * 20, 20)
    assert p.in_water and p.y > 1
    y = p.y
    run(p, [Inputs(jump=True)] * 20, 20)
    assert p.y > y


def test_slow_falling_lands_without_damage():
    p = Player(flat(), 0.5, 30, 0.5, slow_falling=True)
    run(p, [Inputs()] * 2000, 2000)
    assert p.on_ground and all(e[3] == 0 for e in p.events if e[0] == "land")


@pytest.mark.parametrize("level", [7, 10, 256])
def test_slowness_stops_you_but_never_turns_you_round(level):
    p = Player(flat(), 0.5, 0, 0.5, slowness=level)
    run(p, [FWD] * 20, 20)
    assert p.z == 0.5


def test_under_water_is_one_tick_behind_the_eye():
    p = Player(flat().fill(-2, 0, -2, 2, 3, 2, "water"), 0.5, 5, 0.5)
    eye = under = None
    for t in range(1, 401):
        p.tick(Inputs())
        if eye is None and p.eye_in_water:
            eye = t
        if p.under_water:
            under = t
            break
    assert eye is not None and under == eye + 1


def test_lava_is_noticed_at_the_start_of_the_next_tick():
    # checkFallDamage looks at water again mid-move, not lava: in lava means where the tick started
    w = flat().fill(-2, 0, -2, 2, 0, 2, "lava")
    top = w.fluid_height((0, 0, 0), "lava")
    p = Player(w, 0.5, 1.5, 0.5)
    before = p.y
    for _ in range(40):
        if p.in_lava:
            break
        before = p.y
        p.tick(Inputs())
    assert p.in_lava and before + 0.001 <= top


def test_hanging_scaffolding_has_its_bottom_for_anyone_above_its_base():
    from mcsim.blocks import collision
    from mcsim.world import Ctx
    w = World()
    st = w.set(0, 0, 0, "scaffolding[distance=1,bottom=true]").get(0, 0, 0)
    assert collision(w, (0, 0, 0), st, Ctx(0.05, False, 0.0))
    assert collision(w, (0, 0, 0), st, Ctx(0.0, False, 0.0))
    assert not collision(w, (0, 0, 0), st, Ctx(-0.5, False, 0.0))


def test_repeater_is_a_two_pixel_step_and_only_plant_roots_are_passable():
    from mcsim.blocks import no_collision
    p = Player(flat().set(0, 0, 0, "repeater"), 0.5, 0.5, 0.5)
    run(p, [Inputs()] * 10, 10)
    assert p.on_ground and p.y == pytest.approx(2 / 16)
    assert all(no_collision(n) for n in ("crimson_roots", "warped_roots", "hanging_roots"))
    assert not any(no_collision(n) for n in ("mangrove_roots", "muddy_mangrove_roots"))


# --- parkour -----------------------------------------------------------------

def edge_jumper(inp):
    """Sprint forward; jump on the last tick before walking off."""
    def ctl(player):
        probe = player.clone()
        probe.tick(inp)
        return Inputs(**{**inp.__dict__, "jump": player.on_ground and not probe.on_ground})
    return ctl


def gap_course(gap):
    return World().fill(-2, -1, -12, 2, -1, 0, "stone").fill(-2, -1, gap + 1, 2, -1, gap + 6, "stone")


def test_sprint_jump_clears_3_gap_not_5():
    for gap, ok in ((3, True), (5, False)):
        p = Player(gap_course(gap), 0.5, 0, -11.5)
        run(p, edge_jumper(SPRINT), 80)
        assert (p.y > -0.5) == ok, gap


# --- bridge --------------------------------------------------------------------

def test_bridge_roundtrip():
    env = {}
    handle({"op": "reset", "fills": [[-2, -1, -2, 2, -1, 20, "stone"]],
            "player": {"pos": [0.5, 0, 0.5]}}, env)
    out = handle({"op": "tick", "inputs": {"forward": True, "sprint": True}, "n": 10}, env)
    json.dumps(out)
    assert out["z"] > 2 and out["sprinting"]


def test_sprint_counts_on_its_first_tick_in_game_trace():
    """Recorded in the 1.20.1 client: standing still under a 2-block ceiling, then W + sprint + jump.
    Player.getSpeed() reads the attribute live, so tick 1 already moves at sprint speed (0.98 * 0.13 + 0.2)."""
    w = World().fill(-1, -1, -6, 1, -1, 0, "stone").fill(-1, 2, -6, 1, 2, 0, "stone")
    p = Player(w, 0.5, 0, -3.5)
    real_z = [-3.1726, -2.9684, -2.7570]
    real_y = [0.2000, 0.1216, 0.0000]
    p.tick(Inputs(forward=True, sprint=True, jump=True))
    for i, (z, y) in enumerate(zip(real_z, real_y)):
        if i:
            p.tick(Inputs(forward=True, sprint=True))
        assert p.z == pytest.approx(z, abs=1e-4)
        assert p.y == pytest.approx(y, abs=1e-4)


def test_sneak_slows_one_tick_after_the_key():
    """LocalPlayer.aiStep reads last tick's sneak key for crouching; an in-game trace showed full sprint
    acceleration on the first W+sneak tick."""
    def run_up():
        p = Player(flat(), 0.5, 0, 0.5)
        for _ in range(20):
            p.tick(SPRINT)
        return p
    a, b = run_up(), run_up()
    a.tick(Inputs(forward=True, sneak=True))
    b.tick(Inputs(forward=True))
    assert a.z == pytest.approx(b.z, abs=1e-9)
    a.tick(Inputs(forward=True, sneak=True))
    b.tick(Inputs(forward=True))
    assert a.z < b.z - 0.05


def test_riptide_push():
    """A riptide III trident held 10 ticks in deep water, let go looking straight up: the motion gains 3 up, the
    spin pose comes for 20 ticks; held 9 ticks it does nothing, and on dry land it can't even start."""
    w = World()
    w.fill(-4, -1, -4, 4, -1, 4, "stone")
    w.fill(-4, 0, -4, 4, 4, 4, "water")
    p = Player(w, 0.5, 2, 0.5, hotbar="trident:riptide:3")
    for _ in range(10):
        p.tick(Inputs())
    up = dict(slot=0, pitch=-90.0)
    for _ in range(9):
        p.tick(Inputs(use_item=True, **up))
    vy = p.vy
    p.tick(Inputs(**up))
    assert p.spin_ticks == 0 and abs(p.vy - vy) < 0.1
    for _ in range(10):
        p.tick(Inputs(use_item=True, **up))
    before = p.vy
    p.tick(Inputs(**up))
    assert p.spin_ticks == 20 and p.pose == "spin"
    assert p.vy > before + 2.0
    dry = World()
    dry.fill(-4, -1, -4, 4, -1, 4, "stone")
    q = Player(dry, 0.5, 0, 0.5, hotbar="trident:riptide:3")
    for _ in range(11):
        q.tick(Inputs(use_item=True, **up))
    assert q.failed_uses == 11 and q.using == -1
