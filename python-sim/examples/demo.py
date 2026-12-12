"""Small course: sprint, edge-jump a 3-block gap, climb a ladder.

Run from the project folder: uv run python -m examples.demo
"""
from mcsim import World, Player, Inputs, run

w = World()
w.fill(-2, -1, -5, 2, -1, 0, "stone")                       # run-up
w.fill(-2, -1, 4, 2, -1, 12, "stone")                       # landing after a 3-block gap
w.set(0, 0, 13, "stone").fill(0, 1, 13, 0, 4, 13, "stone")  # wall with a ladder on it
w.fill(0, 0, 12, 0, 3, 12, "ladder[facing=north]")


def bot(p):
    """Sprint south; jump at the last moment before the edge; hold forward on the ladder."""
    inp = Inputs(forward=True, sprint=True, yaw=0)
    probe = p.clone()
    probe.tick(inp)
    inp.jump = p.on_ground and not probe.on_ground
    return inp


for s in run(Player(w, 0.5, 0, -4.5), bot, 80):
    print(f"t={s['tick']:3} x={s['x']:.3f} y={s['y']:.3f} z={s['z']:.3f} "
          f"ground={s['on_ground']!s:5} sprint={s['sprinting']!s:5} climb={s['climbing']}")
