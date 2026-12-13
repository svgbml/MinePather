# MinePather

A client-side Minecraft mod that plans parkour routes with the game's own movement physics and walks them the way a player would.

## Route memory

**Route memory**:
The routes a player has walked to a goal before, kept per world or server so a later goto can lean on them.
_Avoid_: Route cache, history, log

**Remembered route**:
One stretch of a goto that reached its end (the goal, or the next checkpoint or teleport button), stored as the positions the player actually stood on, split into sections.
_Avoid_: Saved path, recording, replay

**Section**:
A stretch of a remembered route with one kind of movement: ground, a climb or a platform. Sections are numbered per kind in walking order (ground1, climb1, platform1, climb2, ground2).
_Avoid_: Leg, segment, part

**Ground**:
A section of walking before the route starts to climb, or after it has come back down near the height it started at.
_Avoid_: Approach, floor

**Climb**:
A section made of a run of jumps that goes mostly up (such as up a tree) or mostly across (such as from tree to tree onto a roof). When the jumps switch between up and across, a new climb starts. Going up a ladder or vines, or swimming up, is also a climb that goes up.
_Avoid_: Parkour section, ascent

**Platform**:
A section of walking at height between two climbs, such as a roof or a wide treetop, possibly with a small step up along the way.
_Avoid_: Landing, ledge, roof

**Top platform**:
The last platform of a remembered route, the one the goal stands on.
_Avoid_: Final stretch, finish, top
