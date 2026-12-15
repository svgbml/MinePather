"""Block collision shapes and block behaviour, using Java Edition 1.20.x values.

Shapes are lists of boxes (x0, y0, z0, x1, y1, z1) in block units, local to the block.
Unknown block names collide as a full cube. Add anything missing with World.define().
"""
from .mth import f32


def P(x0, y0, z0, x1, y1, z1):
    """Box in pixels (0-16), like Minecraft's Block.box()."""
    return (x0 / 16, y0 / 16, z0 / 16, x1 / 16, y1 / 16, z1 / 16)


FULL = (0.0, 0.0, 0.0, 1.0, 1.0, 1.0)
ORDER = ["north", "east", "south", "west"]
DIRS = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
CW = {"north": "east", "east": "south", "south": "west", "west": "north"}
CCW = {v: k for k, v in CW.items()}
OPP = {"north": "south", "south": "north", "east": "west", "west": "east"}
AXIS = {"north": "z", "south": "z", "east": "x", "west": "x", "up": "y", "down": "y"}


def rot_cw(b):
    x0, y0, z0, x1, y1, z1 = b
    return (1 - z1, y0, x0, 1 - z0, y1, x1)


def face(boxes, facing):
    """Rotate boxes drawn for facing=north to the given facing."""
    boxes = list(boxes)
    for _ in range(ORDER.index(facing)):
        boxes = [rot_cw(b) for b in boxes]
    return boxes


def flip(boxes):
    return [(x0, 1 - y1, z0, x1, 1 - y0, z1) for x0, y0, z0, x1, y1, z1 in boxes]


def along(axis, boxes):
    """Turn boxes drawn along the y axis to lie along x or z."""
    if axis == "x":
        return [(y0, x0, z0, y1, x1, z1) for x0, y0, z0, x1, y1, z1 in boxes]
    if axis == "z":
        return [(x0, z0, y0, x1, z1, y1) for x0, y0, z0, x1, y1, z1 in boxes]
    return list(boxes)


def bowl(floor, wall=2):
    """A container: floor up to `floor` px, walls `wall` px thick up to the top."""
    w = 16 - wall
    return [P(0, 0, 0, 16, floor, 16), P(0, floor, 0, 16, 16, wall), P(0, floor, w, 16, 16, 16),
            P(0, floor, wall, wall, 16, w), P(w, floor, wall, 16, 16, w)]


# --- behaviour tables -------------------------------------------------------

AIR = {"air", "cave_air", "void_air"}
F06 = f32(0.6)
FRICTION = {"ice": f32(0.98), "packed_ice": f32(0.98), "frosted_ice": f32(0.98),
            "blue_ice": f32(0.989), "slime_block": f32(0.8)}
SPEED_FACTOR = {"soul_sand": f32(0.4), "honey_block": f32(0.4)}
JUMP_FACTOR = {"honey_block": f32(0.5)}
CLIMBABLE = {"ladder", "vine", "scaffolding", "twisting_vines", "twisting_vines_plant",
             "weeping_vines", "weeping_vines_plant", "cave_vines", "cave_vines_plant"}
WATER_BLOCKS = {"water", "bubble_column", "kelp", "kelp_plant", "seagrass", "tall_seagrass"}

NO_COLLISION = AIR | WATER_BLOCKS | CLIMBABLE - {"ladder", "scaffolding"} | {
    "lava", "light", "structure_void", "fire", "soul_fire", "short_grass", "grass", "tall_grass",
    "fern", "large_fern", "dead_bush", "sugar_cane", "dandelion", "poppy", "blue_orchid", "allium",
    "azure_bluet", "oxeye_daisy", "cornflower", "lily_of_the_valley", "wither_rose", "sunflower",
    "lilac", "rose_bush", "peony", "torchflower", "pitcher_plant", "pink_petals", "wheat", "carrots",
    "potatoes", "beetroots", "nether_wart", "melon_stem", "pumpkin_stem", "attached_melon_stem",
    "attached_pumpkin_stem", "cobweb", "sweet_berry_bush", "glow_lichen", "sculk_vein",
    "hanging_roots", "spore_blossom", "nether_sprouts", "lever", "tripwire", "tripwire_hook",
    # by name: mangrove_roots and muddy_mangrove_roots are full blocks
    "crimson_roots", "warped_roots", "redstone_wire", "nether_portal", "end_portal", "end_gateway", "small_dripleaf",
    "big_dripleaf_stem", "mangrove_propagule", "frogspawn", "torch", "soul_torch", "redstone_torch",
    "rail", "powered_rail", "detector_rail", "activator_rail"}
NO_COLLISION_SUFFIX = ("_sapling", "_sign", "_banner", "_button", "_pressure_plate", "_torch",
                       "_tulip", "_mushroom", "_fungus", "_coral", "_coral_fan")
NO_CONNECT = {"barrier", "carved_pumpkin", "jack_o_lantern", "melon", "pumpkin"}


def no_collision(n):
    return n in NO_COLLISION or n.endswith(NO_COLLISION_SUFFIX)


def is_stairs(n): return n.endswith("_stairs")
def is_gate(n): return n.endswith("_fence_gate")
def is_fence(n): return n.endswith("_fence")
def is_wall(n): return n.endswith("_wall")
def is_pane(n): return n.endswith("_pane") or n == "iron_bars"


def is_bed(n): return n.endswith("_bed")


STATIC = {
    "soul_sand": [P(0, 0, 0, 16, 14, 16)], "mud": [P(0, 0, 0, 16, 14, 16)],
    "farmland": [P(0, 0, 0, 16, 15, 16)], "dirt_path": [P(0, 0, 0, 16, 15, 16)],
    "repeater": [P(0, 0, 0, 16, 2, 16)], "comparator": [P(0, 0, 0, 16, 2, 16)],
    "honey_block": [P(1, 0, 1, 15, 15, 15)],
    "chest": [P(1, 0, 1, 15, 14, 15)], "trapped_chest": [P(1, 0, 1, 15, 14, 15)],
    "ender_chest": [P(1, 0, 1, 15, 14, 15)],
    "enchanting_table": [P(0, 0, 0, 16, 12, 16)], "daylight_detector": [P(0, 0, 0, 16, 6, 16)],
    "cactus": [P(1, 0, 1, 15, 15, 15)], "flower_pot": [P(5, 0, 5, 11, 6, 11)],
    "lily_pad": [P(1, 0, 1, 15, 1.5, 15)], "stonecutter": [P(0, 0, 0, 16, 9, 16)],
    "campfire": [P(0, 0, 0, 16, 7, 16)], "soul_campfire": [P(0, 0, 0, 16, 7, 16)],
    "lectern": [P(0, 0, 0, 16, 2, 16), P(4, 2, 4, 12, 14, 12)],
    "brewing_stand": [P(1, 0, 1, 15, 2, 15), P(7, 0, 7, 9, 14, 9)],
    "conduit": [P(5, 5, 5, 11, 11, 11)], "dragon_egg": [P(1, 0, 1, 15, 16, 15)],
    "decorated_pot": [P(1, 0, 1, 15, 16, 15)], "heavy_core": [P(4, 0, 4, 12, 8, 12)],
    "sculk_sensor": [P(0, 0, 0, 16, 8, 16)], "calibrated_sculk_sensor": [P(0, 0, 0, 16, 8, 16)],
    "sculk_shrieker": [P(0, 0, 0, 16, 8, 16)],
    "azalea": [P(0, 8, 0, 16, 16, 16), P(6, 0, 6, 10, 8, 10)],
    "flowering_azalea": [P(0, 8, 0, 16, 16, 16), P(6, 0, 6, 10, 8, 10)],
    "candle_cake": [P(1, 0, 1, 15, 8, 15), P(7, 8, 7, 9, 14, 9)],
    "piglin_head": [P(3, 0, 3, 13, 8, 13)],
}
# floor at 3-4 px, 2 px walls, legs in the corners (real legs are L-shaped; 4x4 here)
_CAULDRON = [P(0, 3, 0, 16, 4, 16), P(0, 4, 0, 16, 16, 2), P(0, 4, 14, 16, 16, 16),
             P(0, 4, 2, 2, 16, 14), P(14, 4, 2, 16, 16, 14)] + \
            [P(x, 0, z, x + 4, 3, z + 4) for x in (0, 12) for z in (0, 12)]
for _n in ("cauldron", "water_cauldron", "lava_cauldron", "powder_snow_cauldron"):
    STATIC[_n] = _CAULDRON

SCAFFOLD_STABLE = [P(0, 14, 0, 16, 16, 16), P(0, 0, 0, 2, 16, 2), P(14, 0, 0, 16, 16, 2),
                   P(0, 0, 14, 2, 16, 16), P(14, 0, 14, 16, 16, 16)]
F1EM5 = f32(1e-5)


def _neighbor(world, pos, d):
    dx, dz = DIRS[d]
    return world.get(pos[0] + dx, pos[1], pos[2] + dz)


def _sturdy(world, pos, d, nb):
    """Rough 'full face' test used for fence/pane/wall connections."""
    n = nb.name
    if n in NO_CONNECT or n.endswith("_leaves") or n.endswith("shulker_box"):
        return False
    if is_stairs(n) or is_fence(n) or is_pane(n) or is_wall(n):
        return False
    dx, dz = DIRS[d]
    return collision(world, (pos[0] + dx, pos[1], pos[2] + dz), nb, None) == [FULL]


def _gate_lines_up(nb, d):
    return AXIS[nb.props.get("facing", "north")] == AXIS[CW[d]]


def fence_connects(world, pos, st, d):
    nb = _neighbor(world, pos, d)
    if nb is None:
        return False
    if is_fence(nb.name):
        return (nb.name == "nether_brick_fence") == (st.name == "nether_brick_fence")
    if is_gate(nb.name):
        return _gate_lines_up(nb, d)
    return _sturdy(world, pos, d, nb)


def pane_connects(world, pos, st, d):
    nb = _neighbor(world, pos, d)
    if nb is None:
        return False
    return is_pane(nb.name) or is_wall(nb.name) or _sturdy(world, pos, d, nb)


def wall_connects(world, pos, st, d):
    nb = _neighbor(world, pos, d)
    if nb is None:
        return False
    if is_wall(nb.name) or is_pane(nb.name):
        return True
    if is_gate(nb.name):
        return _gate_lines_up(nb, d)
    return _sturdy(world, pos, d, nb)


def _arms(world, pos, st, lo, hi, h, connects):
    arm = {"north": P(lo, 0, 0, hi, h, hi), "south": P(lo, 0, lo, hi, h, 16),
           "west": P(0, 0, lo, hi, h, hi), "east": P(lo, 0, lo, 16, h, hi)}
    out = {}
    for d, b in arm.items():
        v = st.props.get(d)
        out[d] = (v not in ("false", "none")) if v is not None else connects(world, pos, st, d)
    return [arm[d] for d in arm if out[d]], out


def stair_shape(world, pos, st):
    f = st.props.get("facing", "north")
    half = st.props.get("half", "bottom")

    def stairs_at(d):
        nb = _neighbor(world, pos, d)
        if nb and is_stairs(nb.name) and nb.props.get("half", "bottom") == half:
            return nb.props.get("facing", "north")
        return None

    def can_take(d):
        nb = _neighbor(world, pos, d)
        return not (nb and is_stairs(nb.name)) or nb.props.get("facing", "north") != f \
            or nb.props.get("half", "bottom") != half

    d1 = stairs_at(f)
    if d1 and AXIS[d1] != AXIS[f] and can_take(OPP[d1]):
        return "outer_left" if d1 == CCW[f] else "outer_right"
    d2 = stairs_at(OPP[f])
    if d2 and AXIS[d2] != AXIS[f] and can_take(d2):
        return "inner_left" if d2 == CCW[f] else "inner_right"
    return "straight"


def collision(world, pos, st, ctx):
    """Collision boxes of block `st` at `pos` (local coords). ctx: the moving player (or None)."""
    n, p = st.name, st.props
    custom = world.custom.get(n) if world else None
    if custom and custom.get("boxes") is not None:
        b = custom["boxes"]
        return b(world, pos, st, ctx) if callable(b) else b
    if no_collision(n):
        return []
    if n in STATIC:
        return STATIC[n]
    facing = p.get("facing", "north")

    if is_stairs(n):
        shape = p.get("shape") or stair_shape(world, pos, st)
        N, NW, NE = P(0, 8, 0, 16, 16, 8), P(0, 8, 0, 8, 16, 8), P(8, 8, 0, 16, 16, 8)
        top = {"straight": [N], "outer_left": [NW], "outer_right": [NE],
               "inner_left": [N, P(0, 8, 8, 8, 16, 16)], "inner_right": [N, P(8, 8, 8, 16, 16, 16)]}
        boxes = [P(0, 0, 0, 16, 8, 16)] + face(top[shape], facing)
        return flip(boxes) if p.get("half", "bottom") == "top" else boxes
    if n.endswith("_slab"):
        t = p.get("type", "bottom")
        return [FULL] if t == "double" else [P(0, 8, 0, 16, 16, 16)] if t == "top" else [P(0, 0, 0, 16, 8, 16)]
    if is_gate(n):
        if p.get("open") == "true":
            return []
        return [P(0, 0, 6, 16, 24, 10)] if AXIS[facing] == "z" else [P(6, 0, 0, 10, 24, 16)]
    if is_fence(n):
        return [P(6, 0, 6, 10, 24, 10)] + _arms(world, pos, st, 6, 10, 24, fence_connects)[0]
    if is_pane(n):
        return [P(7, 0, 7, 9, 16, 9)] + _arms(world, pos, st, 7, 9, 16, pane_connects)[0]
    if is_wall(n):
        arms, c = _arms(world, pos, st, 5, 11, 24, wall_connects)
        up = p.get("up")
        straight = (c["north"] and c["south"] and not c["east"] and not c["west"]) or \
                   (c["east"] and c["west"] and not c["north"] and not c["south"])
        up = (up == "true") if up is not None else not straight
        return ([P(4, 0, 4, 12, 24, 12)] if up else []) + arms
    if n.endswith("_trapdoor"):
        if p.get("open") == "true":
            return face([P(0, 0, 13, 16, 16, 16)], facing)
        return [P(0, 13, 0, 16, 16, 16)] if p.get("half", "bottom") == "top" else [P(0, 0, 0, 16, 3, 16)]
    if n.endswith("_door"):
        d = facing
        if p.get("open") == "true":
            d = CCW[facing] if p.get("hinge", "left") == "right" else CW[facing]
        return face([P(0, 0, 13, 16, 16, 16)], d)
    if n.endswith("_carpet"):
        return [P(0, 0, 0, 16, 1, 16)]
    if is_bed(n):
        return [P(0, 0, 0, 16, 9, 16)]
    if n == "snow":
        layers = int(p.get("layers", 1))
        return [] if layers <= 1 else [P(0, 0, 0, 16, (layers - 1) * 2, 16)]
    if n == "ladder":
        return face([P(0, 0, 13, 16, 16, 16)], facing)
    if n == "cake":
        return [P(1 + 2 * int(p.get("bites", 0)), 0, 1, 15, 8, 15)]
    if n == "candle" or n.endswith("_candle"):
        return [[P(7, 0, 7, 9, 6, 9)], [P(5, 0, 6, 11, 6, 9)], [P(5, 0, 6, 10, 6, 11)],
                [P(5, 0, 5, 11, 6, 10)]][int(p.get("candles", 1)) - 1]
    if n == "sea_pickle":
        return [[P(6, 0, 6, 10, 6, 10)], [P(3, 0, 3, 13, 6, 13)], [P(2, 0, 2, 14, 6, 14)],
                [P(2, 0, 2, 14, 7, 14)]][int(p.get("pickles", 1)) - 1]
    if n == "turtle_egg":
        return [P(3, 0, 3, 12, 7, 12)] if int(p.get("eggs", 1)) == 1 else [P(1, 0, 1, 15, 7, 15)]
    if n in ("lantern", "soul_lantern"):
        if p.get("hanging") == "true":
            return [P(5, 1, 5, 11, 8, 11), P(6, 8, 6, 10, 10, 10)]
        return [P(5, 0, 5, 11, 7, 11), P(6, 7, 6, 10, 9, 10)]
    if n == "chain":
        return along(p.get("axis", "y"), [P(6.5, 0, 6.5, 9.5, 16, 9.5)])
    if n in ("end_rod", "lightning_rod"):
        return along(AXIS[p.get("facing", "up")], [P(6, 0, 6, 10, 16, 10)])
    if n.startswith("potted_"):
        return [P(5, 0, 5, 11, 6, 11)]
    if n == "end_portal_frame":
        return [P(0, 0, 0, 16, 13, 16)] + ([P(4, 13, 4, 12, 16, 12)] if p.get("eye") == "true" else [])
    if n.endswith("_wall_head") or n.endswith("_wall_skull"):
        return face([P(4, 4, 8, 12, 12, 16)], facing)
    if n.endswith("_head") or n.endswith("_skull"):
        return [P(4, 0, 4, 12, 8, 12)]
    if n == "composter":
        inner = max(2, 1 + int(p.get("level", 0)) * 2)
        return [FULL] if inner >= 16 else bowl(inner)
    if n == "hopper":
        spout = {"down": P(6, 0, 6, 10, 4, 10), "north": P(6, 4, 0, 10, 8, 4),
                 "south": P(6, 4, 12, 10, 8, 16), "west": P(0, 4, 6, 4, 8, 10),
                 "east": P(12, 4, 6, 16, 8, 10)}[p.get("facing", "down")]
        top = [P(0, 10, 0, 16, 11, 16), P(0, 11, 0, 16, 16, 2), P(0, 11, 14, 16, 16, 16),
               P(0, 11, 2, 2, 16, 14), P(14, 11, 2, 16, 16, 14)]
        return top + [P(4, 4, 4, 12, 10, 12), spout]
    if n in ("anvil", "chipped_anvil", "damaged_anvil"):
        if AXIS[facing] == "x":
            return [P(2, 0, 2, 14, 4, 14), P(3, 4, 4, 13, 5, 12), P(4, 5, 6, 12, 10, 10), P(0, 10, 3, 16, 16, 13)]
        return [P(2, 0, 2, 14, 4, 14), P(4, 4, 3, 12, 5, 13), P(6, 5, 4, 10, 10, 12), P(3, 10, 0, 13, 16, 16)]
    if n == "scaffolding":
        if ctx is not None and ctx.bottom > pos[1] + 1 - F1EM5 and not ctx.descending:
            return SCAFFOLD_STABLE
        # ScaffoldingBlock: the bottom plate is there for anyone above the block's base (isAbove BELOW_BLOCK)
        if ctx is not None and p.get("distance", "0") != "0" and p.get("bottom") == "true" \
                and ctx.bottom > pos[1] - F1EM5:
            return [P(0, 0, 0, 16, 2, 16)]
        return []
    if n == "big_dripleaf":
        tilt = p.get("tilt", "none")
        return {"none": [P(0, 11, 0, 16, 15, 16)], "unstable": [P(0, 11, 0, 16, 15, 16)],
                "partial": [P(0, 11, 0, 16, 13, 16)], "full": []}[tilt]
    if n == "powder_snow":
        # PowderSnowBlock.FALLING_COLLISION_SHAPE: 0.9F high (0.8999999761581421), not 14.4 / 16
        return [(0.0, 0.0, 0.0, 1.0, f32(0.9), 1.0)] if ctx is not None and ctx.fall_distance > 2.5 else []
    return [FULL]
