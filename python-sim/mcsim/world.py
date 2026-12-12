"""Block storage, collision queries and fluids."""
import math
from . import blocks as B
from .mth import f32

EPS = 1e-7


# --- boxes are tuples (x0, y0, z0, x1, y1, z1) -------------------------------

def move(b, dx, dy, dz):
    return (b[0] + dx, b[1] + dy, b[2] + dz, b[3] + dx, b[4] + dy, b[5] + dz)


def expand_towards(b, dx, dy, dz):
    x0, y0, z0, x1, y1, z1 = b
    if dx < 0: x0 += dx
    elif dx > 0: x1 += dx
    if dy < 0: y0 += dy
    elif dy > 0: y1 += dy
    if dz < 0: z0 += dz
    elif dz > 0: z1 += dz
    return (x0, y0, z0, x1, y1, z1)


def deflate(b, d):
    return (b[0] + d, b[1] + d, b[2] + d, b[3] - d, b[4] - d, b[5] - d)


def intersects(a, b):
    return a[0] < b[3] and a[3] > b[0] and a[1] < b[4] and a[4] > b[1] and a[2] < b[5] and a[5] > b[2]


_OTHER = {0: (1, 2), 1: (0, 2), 2: (0, 1)}


def collide_axis(boxes, bb, ax, d):
    """Shapes.collide: how far bb can move along axis `ax` (0=x,1=y,2=z) before hitting boxes."""
    o1, o2 = _OTHER[ax]
    for b in boxes:
        if abs(d) < EPS:
            return 0.0
        if b[o1 + 3] <= bb[o1] + EPS or b[o1] >= bb[o1 + 3] - EPS:
            continue
        if b[o2 + 3] <= bb[o2] + EPS or b[o2] >= bb[o2 + 3] - EPS:
            continue
        if d > 0:
            if b[ax] >= bb[ax + 3] - EPS:
                d = min(d, b[ax] - bb[ax + 3])
        elif b[ax + 3] <= bb[ax] + EPS:
            d = max(d, b[ax + 3] - bb[ax])
    return 0.0 if abs(d) < EPS else d


class Ctx:
    """What a context-dependent block (scaffolding, powder snow) needs to know about the player."""
    __slots__ = ("bottom", "descending", "fall_distance")

    def __init__(self, bottom, descending, fall_distance):
        self.bottom, self.descending, self.fall_distance = bottom, descending, fall_distance


class BlockState:
    __slots__ = ("name", "props")

    def __init__(self, name, props=None):
        self.name = name.removeprefix("minecraft:")
        self.props = props or {}

    @classmethod
    def parse(cls, spec):
        """'oak_stairs[facing=north,half=top]' -> BlockState (same syntax as /setblock)."""
        spec = spec.strip()
        if "[" not in spec:
            return cls(spec)
        name, rest = spec.split("[", 1)
        props = {}
        for kv in rest.rstrip("]").split(","):
            if kv.strip():
                k, v = kv.split("=")
                props[k.strip()] = v.strip()
        return cls(name, props)

    def __repr__(self):
        if not self.props:
            return self.name
        return f"{self.name}[{','.join(f'{k}={v}' for k, v in self.props.items())}]"


class World:
    def __init__(self):
        self.blocks = {}
        self.custom = {}

    # --- editing ---
    def set(self, x, y, z, block, **props):
        st = block if isinstance(block, BlockState) else BlockState.parse(block)
        if props:
            st = BlockState(st.name, {**st.props, **{k: str(v).lower() for k, v in props.items()}})
        key = (int(x), int(y), int(z))
        if st.name in B.AIR:
            self.blocks.pop(key, None)
        else:
            self.blocks[key] = st
        return self

    def fill(self, x1, y1, z1, x2, y2, z2, block, **props):
        """Inclusive box, like /fill."""
        for x in range(min(x1, x2), max(x1, x2) + 1):
            for y in range(min(y1, y2), max(y1, y2) + 1):
                for z in range(min(z1, z2), max(z1, z2) + 1):
                    self.set(x, y, z, block, **props)
        return self

    def get(self, x, y, z):
        return self.blocks.get((x, y, z))

    def define(self, name, *, boxes=None, friction=None, speed_factor=None, jump_factor=None,
               climbable=None, fluid=None, stuck=None):
        """Add or override a block. boxes: list of (x0,y0,z0,x1,y1,z1) in pixels (0-16),
        or a function (world, pos, state, ctx) -> boxes in block units."""
        if boxes is not None and not callable(boxes):
            boxes = [B.P(*b) for b in boxes]
        self.custom[name.removeprefix("minecraft:")] = dict(
            boxes=boxes, friction=friction, speed_factor=speed_factor, jump_factor=jump_factor,
            climbable=climbable, fluid=fluid, stuck=stuck)
        return self

    def _c(self, st, key):
        c = self.custom.get(st.name) if st else None
        return None if c is None else c.get(key)

    # --- block behaviour ---
    def friction(self, st):
        v = self._c(st, "friction")
        if v is not None:
            return f32(v)
        return B.FRICTION.get(st.name, B.F06) if st else B.F06

    def speed_factor(self, st):
        v = self._c(st, "speed_factor")
        if v is not None:
            return f32(v)
        return B.SPEED_FACTOR.get(st.name, 1.0) if st else 1.0

    def jump_factor(self, st):
        v = self._c(st, "jump_factor")
        if v is not None:
            return f32(v)
        return B.JUMP_FACTOR.get(st.name, 1.0) if st else 1.0

    def climbable(self, st):
        v = self._c(st, "climbable")
        if v is not None:
            return v
        return bool(st) and st.name in B.CLIMBABLE

    def stuck(self, st):
        return self._c(st, "stuck")

    def fluid(self, st):
        """'water', 'lava' or None."""
        if st is None:
            return None
        v = self._c(st, "fluid")
        if v is not None:
            return v
        if st.name in B.WATER_BLOCKS or st.props.get("waterlogged") == "true":
            return "water"
        if st.name == "lava":
            return "lava"
        return None

    def fluid_height(self, pos, kind):
        st = self.get(*pos)
        if self.fluid(st) != kind:
            return 0.0
        if self.fluid(self.get(pos[0], pos[1] + 1, pos[2])) == kind:
            return 1.0
        level = int(st.props.get("level", 0)) if st.name in ("water", "lava") else 0
        amount = 8 if level >= 8 else 8 - level
        return f32(amount / 9.0)

    def contains_liquid(self, box):
        for x in range(math.floor(box[0]), math.ceil(box[3])):
            for y in range(math.floor(box[1]), math.ceil(box[4])):
                for z in range(math.floor(box[2]), math.ceil(box[5])):
                    if self.fluid(self.get(x, y, z)):
                        return True
        return False

    # --- collision ---
    def shape(self, pos, st, ctx=None):
        return B.collision(self, pos, st, ctx)

    def shapes_in(self, region, ctx):
        """Yield (pos, [world boxes]) for every block whose collision shape touches `region`."""
        x0, x1 = math.floor(region[0] - EPS) - 1, math.floor(region[3] + EPS) + 1
        y0, y1 = math.floor(region[1] - EPS) - 1, math.floor(region[4] + EPS) + 1
        z0, z1 = math.floor(region[2] - EPS) - 1, math.floor(region[5] + EPS) + 1
        get = self.blocks.get
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    st = get((x, y, z))
                    if st is None:
                        continue
                    local = B.collision(self, (x, y, z), st, ctx)
                    if not local:
                        continue
                    boxes = [move(b, x, y, z) for b in local]
                    if any(intersects(b, region) for b in boxes):
                        yield (x, y, z), boxes

    def collision_boxes(self, region, ctx):
        return [b for _, boxes in self.shapes_in(region, ctx) for b in boxes]

    def no_collision(self, box, ctx):
        for _, boxes in self.shapes_in(box, ctx):
            if any(intersects(b, box) for b in boxes):
                return False
        return True
