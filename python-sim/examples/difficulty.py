"""Measure how forgiving parkour jumps are, for the jump difficulty index (docs/JUMP_DIFFICULTY.md).

For each jump it searches a grid of input plans (when to jump, when to let go of W or brake, how to
turn in the air), keeps the plans that land, and then checks how many small execution errors the best
plan survives: jumping a tick early or late, letting go a tick early or late, starting up to 0.1 m
further forward, and a yaw error of 3 degrees. The share that still lands is the jump's slack.

    uv run python -m examples.difficulty [straight|ceiling|landing|neo]
"""
import itertools
import sys

from mcsim import World, Player, Inputs

MAX_AIR = 120


def course(run, gap, dh, landing="stone", ceiling=None, wall=0):
    """Run-up of `run` blocks along +z ending at z=0 (edge at z=0), back wall behind it.
    Landing block `gap` blocks past the edge, its top `dh` above the run-up.
    wall > 0 makes a neo: a wall `wall` blocks long stands in the jump line right after the edge (and runs
    off to the -x side, so you go around its +x end); the landing is the block just behind it."""
    w = World()
    w.fill(0, -1, -run, 0, -1, -1, "stone")
    w.fill(-1, 0, -run - 1, 1, 3, -run - 1, "stone")  # back wall
    if ceiling:
        for z in range(-run, 0):
            w.set(0, 2, z, ceiling)
    if wall:
        w.fill(-4, 0, 0, 0, 3, wall - 1, "stone")
        w.set(0, -1, wall, "stone")
        return w, (0, 1, wall, wall + 1, 0.0)
    if dh == int(dh):
        w.set(0, int(dh) - 1, gap, landing)
    else:  # half-block landings
        w.set(0, int(dh // 1), gap, "stone_slab[type=bottom]")
    top = {"oak_fence": 0.5}.get(landing, dh)
    return w, (0, 1, gap, gap + 1, top)


def lands(p, target):
    """True if the player's first ground contact is on the target block's top."""
    x0, x1, z0, z1, top = target
    return (p.on_ground and abs(p.y - top) < 1e-3
            and p.x + 0.3 > x0 and p.x - 0.3 < x1 and p.z + 0.3 > z0 and p.z - 0.3 < z1)


def attempt(w, target, run, plan, dt=0, dk=0, dz=0.0, dyaw=0.0):
    """Play one plan with the given execution errors.
    plan = (jump tick, list of (air tick, inputs)[, yaw while running and jumping])."""
    t, phases = plan[:2]
    a0 = (plan[2] if len(plan) > 2 else 0.0) + dyaw
    p = Player(w, 0.5, 0, -run + 0.3 + dz, yaw=a0)
    t += dt
    if t < 0:
        return False
    for _ in range(t):
        p.tick(Inputs(forward=True, sprint=True, yaw=a0))
        if not p.on_ground:
            return False  # walked off before jumping
    p.tick(Inputs(forward=True, sprint=True, jump=True, yaw=a0))
    if p.on_ground:
        return False
    cur = Inputs(forward=True, sprint=True, yaw=a0)
    sched = {max(1, k + dk) if k else k: inp for k, inp in phases}
    for i in range(1, MAX_AIR):
        if i in sched:
            s = sched[i]
            cur = Inputs(**{**s.__dict__, "yaw": None if s.yaw is None else s.yaw + dyaw})
        p.tick(cur)
        if p.on_ground or p.y < target[4] - 3:
            return lands(p, target)
    return False


def walk_off_tick(w, run):
    p = Player(w, 0.5, 0, -run + 0.3)
    for i in range(200):
        p.tick(Inputs(forward=True, sprint=True))
        if not p.on_ground:
            return i
    return 200


def straight_plans(off):
    let_go = [None] + list(range(2, 14))
    for t in range(max(0, off - 8), off + 1):
        for k in let_go:
            if k is None:
                yield (t, [])
            else:
                yield (t, [(k, Inputs())])
                yield (t, [(k, Inputs(back=True))])


def neo_plans(off):
    """Run and jump at yaw a0 (out to the +x side of the wall), turn to a1 at air tick k1 (forward past
    the wall) and to a2 at air tick k2 (back in, toward -x, onto the landing)."""
    go = lambda a: Inputs(forward=True, sprint=True, yaw=a)
    for t in range(0, min(off, 40) + 1):
        for a0, k1, a1, k2, a2 in itertools.product((-30, -45, -60, -75, -90), (1, 2, 3, 4, 6), (0, -15, -30),
                                                    (4, 6, 8, 10), (20, 45, 70)):
            if k2 > k1:
                yield (t, [(k1, go(a1)), (k2, go(a2))], a0)


def measure(run, gap, dh, plans, **kw):
    w, target = course(run, gap, dh, **kw)
    off = walk_off_tick(w, run)
    good = [pl for pl in plans(off) if attempt(w, target, run, pl)]
    if not good:
        return None

    def near(pl):  # quick robustness: jump tick and let-go tick off by one
        return sum(attempt(w, target, run, pl, dt, dk) for dt in (-1, 0, 1) for dk in (-1, 0, 1))

    best = max(good[::max(1, len(good) // 40)], key=near)
    errs = list(itertools.product((-1, 0, 1), (-1, 0, 1), (0.0, 0.05, 0.1), (-3.0, 0.0, 3.0)))
    slack = sum(attempt(w, target, run, best, *e) for e in errs) / len(errs)
    window = len({pl[0] for pl in good})
    return slack, window, best


def fmt(r):
    return "  -  " if r is None else f"{r[0] * 100:3.0f}%/{r[1]}"


def table(title, rows, cols, fn):
    print(f"\n{title}  (slack % / number of jump ticks that can work)")
    print("         " + "".join(f"{c:>10}" for c in cols))
    for r in rows:
        print(f"{r:>9}" + "".join(f"{fmt(fn(r, c)):>10}" for c in cols), flush=True)


def main(which):
    runs = (1, 2, 3, 5, 10)
    if which in ("straight", "all"):
        for dh in (1, 0.5, 0, -1, -2):
            table(f"Straight sprint jump, landing {dh:+g}, rows = run-up blocks, cols = gap",
                  runs, (1, 2, 3, 4, 5), lambda r, g: measure(r, g, dh, straight_plans))
    if which in ("ceiling", "all"):
        for name, ceil in (("2.5bc (top slab)", "stone_slab[type=top]"), ("2bc headhitter", "stone"),
                           ("upside-down stair, step at back", "stone_stairs[facing=north,half=top]"),
                           ("upside-down stair, step at front", "stone_stairs[facing=south,half=top]")):
            table(f"Flat jump under a {name} over the run-up, rows = run-up, cols = gap",
                  runs, (2, 3, 4, 5), lambda r, g: measure(r, g, 0, straight_plans, ceiling=ceil))
    if which in ("landing", "all"):
        for name, block, dh in (("glass pane (top 0)", "glass_pane", 0), ("fence post (top +0.5)", "oak_fence", 0)):
            table(f"Landing on a {name}, rows = run-up, cols = gap",
                  runs, (1, 2, 3, 4), lambda r, g: measure(r, g, dh, straight_plans, landing=block))
    if which in ("drop", "all"):
        print("\nLongest gap per drop (any run-up up to 10), with its slack and the shortest run-up that reaches it")
        for dh in (-1, -2, -3, -5, -10, -20, -30):
            best = None
            for g in range(3, 16):
                hits = [(r, measure(r, g, dh, straight_plans)) for r in (1, 2, 3, 5, 10)]
                hits = [(r, m) for r, m in hits if m]
                if not hits:
                    break
                best = (g, hits[0][0], hits[-1][1][0])
            print(f"  drop {-dh:>3}: longest gap {best[0]} (run-up {best[1]}+, slack {best[2] * 100:.0f}% with 10 run-up)", flush=True)
    if which in ("neo", "all"):
        table("Neo around a wall, rows = run-up, cols = wall width", runs, (1, 2, 3),
              lambda r, n: measure(r, 0, 0, neo_plans, wall=n))


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "all")
