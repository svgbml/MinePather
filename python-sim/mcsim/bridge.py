"""JSON-lines bridge, so a bot written in another language (e.g. the mod's Java logic) can drive the sim.

Run:  python -m mcsim.bridge
Send one JSON object per line on stdin, get one JSON object per line back:
  {"op": "reset", "blocks": [[x, y, z, "oak_stairs[facing=north]"], ...],
   "fills": [[x1, y1, z1, x2, y2, z2, "stone"], ...],
   "player": {"pos": [0.5, 1, 0.5], "yaw": 0, "speed": 0, "jump_boost": 0}}
  {"op": "set", "x": 0, "y": 1, "z": 3, "block": "stone"}
  {"op": "tick", "inputs": {"forward": true, "sprint": true, "jump": false, "yaw": 180}, "n": 1}
  {"op": "state"}
"""
import json
import sys

from .player import Player, Inputs
from .world import World


def handle(msg, env):
    op = msg["op"]
    if op == "reset":
        w = World()
        for f in msg.get("fills", []):
            w.fill(*f[:6], f[6])
        for b in msg.get("blocks", []):
            w.set(*b[:3], b[3])
        p = dict(msg.get("player", {}))
        pos = p.pop("pos", [0.5, 0, 0.5])
        env["player"] = Player(w, *pos, **p)
        return env["player"].state()
    player = env["player"]
    if op == "set":
        player.world.set(msg["x"], msg["y"], msg["z"], msg["block"])
        return {"ok": True}
    if op == "tick":
        inp = Inputs(**msg.get("inputs", {}))
        for _ in range(msg.get("n", 1)):
            out = player.tick(inp)
        out["events"] = player.events[-5:]
        return out
    if op == "state":
        return player.state()
    raise ValueError(f"unknown op {op!r}")


def main():
    env = {}
    for line in sys.stdin:
        if not line.strip():
            continue
        try:
            out = handle(json.loads(line), env)
        except Exception as e:  # report errors back to the caller instead of dying
            out = {"error": f"{type(e).__name__}: {e}"}
        print(json.dumps(out), flush=True)


if __name__ == "__main__":
    main()
