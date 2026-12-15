"""Player movement, ported from Java Edition 1.20.x
(LocalPlayer.aiStep -> LivingEntity.aiStep/travel -> Entity.move/collide).

Coordinates: +x east, +z south, +y up. Yaw 0 = facing south (+z), 90 = west, 180 = north, -90 = east.
One call to tick() is one game tick (1/20 s).
"""
import copy
import math
from dataclasses import dataclass

from . import blocks as B
from .mth import f32, sin, cos, DEG
from .world import Ctx, move, expand_towards, deflate, collide_axis

F = f32
F098, F091, F08, F09 = F(0.98), F(0.91), F(0.8), F(0.9)
F06, F03, F02, F015 = F(0.6), F(0.3), F(0.2), F(0.15)
F002, F0026, F004, F042, F01 = F(0.02), F(0.025999999), F(0.04), F(0.42), F(0.1)
F066, F0216 = F(0.66), F(0.21600002)
F1EM5 = F(1e-5)
OFF_MOVEMENT = F(0.500001)  # getBlockPosBelowThatAffectsMyMovement
OFF_LEGACY = F(0.2)         # getOnPosLegacy
STEP = F06                  # maxUpStep
HALF_W = F(F(0.6) / 2)
# "spin": a riptide's spin (Pose.SPIN_ATTACK, 0.6 by 0.6, eye 0.4)
HEIGHT = {"standing": F(1.8), "crouching": F(1.5), "swimming": F(0.6), "spin": F(0.6)}
EYE = {"standing": F(1.62), "crouching": F(1.27), "swimming": F(0.4), "spin": F(0.4)}


@dataclass
class Inputs:
    """Keys held during one tick. yaw=None keeps the current yaw."""
    forward: bool = False
    back: bool = False
    left: bool = False
    right: bool = False
    jump: bool = False
    sneak: bool = False
    sprint: bool = False
    use_item: bool = False
    yaw: float | None = None
    # an item tick: the hotbar slot in hand (-1: none, use_item is then a plain use key) and the aim's pitch
    # (None keeps the pitch)
    slot: int = -1
    pitch: float | None = None


def _box(x, y, z, pose):
    h = HEIGHT[pose]
    return (x - HALF_W, y, z - HALF_W, x + HALF_W, y + h, z + HALF_W)


def collide_bb(world, ctx, m, bb):
    """Entity.collideBoundingBox: y first, then the larger of x/z last."""
    dx, dy, dz = m
    boxes = world.collision_boxes(expand_towards(bb, dx, dy, dz), ctx)
    if dy != 0:
        dy = collide_axis(boxes, bb, 1, dy)
        if dy != 0:
            bb = move(bb, 0, dy, 0)
    z_first = abs(dx) < abs(dz)
    if z_first and dz != 0:
        dz = collide_axis(boxes, bb, 2, dz)
        if dz != 0:
            bb = move(bb, 0, 0, dz)
    if dx != 0:
        dx = collide_axis(boxes, bb, 0, dx)
        if not z_first and dx != 0:
            bb = move(bb, dx, 0, 0)
    if not z_first and dz != 0:
        dz = collide_axis(boxes, bb, 2, dz)
    return dx, dy, dz


def _hd2(v):
    return v[0] * v[0] + v[2] * v[2]


class Player:
    def __init__(self, world, x, y, z, yaw=0.0, *, speed=0, slowness=0, jump_boost=0,
                 slow_falling=False, hotbar=None):
        """speed / slowness / jump_boost are effect levels (0 = none, 1 = level I). hotbar: item specs by slot, of
        which only tridents do anything here ("trident", "trident:riptide:3"); a string is slot 0 alone."""
        self.world = world
        self.x, self.y, self.z = float(x), float(y), float(z)
        self.vx = self.vy = self.vz = 0.0
        self.yaw = F(yaw)
        self.pose = "standing"
        self.speed_effect, self.slowness, self.jump_boost = speed, slowness, jump_boost
        self.slow_falling = slow_falling
        self.sprinting = self.crouching = self.jumping = self.sneak_key = False
        # sprint swimming (Entity.updateSwimming): gives the 0.6-high pose
        self.swimming = False
        self.xxa = self.zza = 0.0
        self.speed = F(self._attribute_speed())
        self.no_jump_delay = 0
        self.fall_distance = 0.0
        self.horizontal_collision = self.minor_collision = self.vertical_collision = False
        self.supporting = None
        self.on_ground_no_blocks = False
        self.stuck = None
        self.in_water = self.in_lava = self.under_water = False
        self.water_height = self.lava_height = 0.0
        self.ticks = 0
        self.events = []
        # items: the Riptide level per slot holding a trident (0: a plain one), the slot in use and for how many
        # ticks, the camera's pitch, the spin's ticks left, and the uses that did nothing
        if isinstance(hotbar, str):
            hotbar = [hotbar]
        self.tridents = {}
        for k, spec in enumerate(hotbar or []):
            if spec and spec.split(":")[0] == "trident":
                parts = spec.split(":")
                self.tridents[k] = int(parts[2]) if len(parts) == 3 and parts[1] == "riptide" else 0
        self.using, self.used_ticks = -1, 0
        self.pitch = F(0.0)
        self.spin_ticks = 0
        self.failed_uses = 0
        # start on the ground if spawned standing on something
        self.on_ground = not self._no_collision(move(self.bb, 0, -1e-6, 0))
        # the eye was in water at the last fluid check (under_water reads it a tick late); as if it had stood there
        self.eye_in_water = self._eye_in_water()
        self._check_supporting(self.on_ground, None)
        if self.on_ground:
            self.vy = -0.08 * F098  # resting velocity of a standing player (gravity every tick)

    # --- helpers -------------------------------------------------------------
    @property
    def bb(self):
        return _box(self.x, self.y, self.z, self.pose)

    @property
    def pos(self):
        return (self.x, self.y, self.z)

    def _ctx(self):
        return Ctx(self.y, self.sneak_key, self.fall_distance)

    def _no_collision(self, box):
        return self.world.no_collision(box, self._ctx())

    def _can_enter(self, pose):
        return self._no_collision(deflate(_box(self.x, self.y, self.z, pose), 1e-7))

    def _block_pos(self):
        return (math.floor(self.x), math.floor(self.y), math.floor(self.z))

    def _attribute_speed(self):
        v = F(0.1)
        if self.speed_effect:
            v *= 1 + 0.20000000298023224 * self.speed_effect
        if self.slowness:
            v *= 1 - 0.15000000596046448 * self.slowness
        if self.sprinting:
            v *= 1.30000001192092896
        return max(0.0, v)  # the attribute's minimum: slowness 7 and up stops you, it doesn't turn you round

    def clone(self):
        """Copy of the player sharing the same world (for search / what-if tests)."""
        p = copy.copy(self)
        p.events = list(self.events)
        return p

    def state(self):
        return dict(tick=self.ticks, x=self.x, y=self.y, z=self.z, vx=self.vx, vy=self.vy, vz=self.vz,
                    yaw=self.yaw, on_ground=self.on_ground, sprinting=self.sprinting, swimming=self.swimming,
                    pose=self.pose,
                    crouching=self.crouching, in_water=self.in_water, in_lava=self.in_lava,
                    climbing=self._on_climbable(), fall_distance=self.fall_distance,
                    horizontal_collision=self.horizontal_collision)

    # --- the tick ------------------------------------------------------------
    def tick(self, inp=None):
        inp = inp or Inputs()
        self.ticks += 1
        if self.spin_ticks > 0:
            self.spin_ticks -= 1
        if inp.yaw is not None:
            self.yaw = F(inp.yaw)
        if inp.pitch is not None:
            self.pitch = F(inp.pitch)
        # the item keys are handled before the tick (handleKeybinds), so a use sees the water of the tick before
        was_in_water = self.in_water
        prev_sneak = self.sneak_key
        self.sneak_key = inp.sneak
        self._update_fluids()  # Entity.baseTick
        self._update_swimming()

        # LocalPlayer.aiStep: keyboard input, sneaking, sprinting
        # LocalPlayer.aiStep decides crouching from input.shiftKeyDown *before* input.tick() reads the keys,
        # so the sneak slowdown starts (and ends) one tick after the key (checked in the 1.20.1 jar and in-game)
        self.crouching = not self.swimming and self._can_enter("crouching") and \
            (prev_sneak or not self._can_enter("standing"))
        # an item tick uses the slot's item; a plain use key slows you as an item in use
        if inp.slot >= 0:
            item = self._use_item(inp, was_in_water)
        else:
            self.using, self.used_ticks = -1, 0  # no slot named: the use key let go
            item = inp.use_item
        fwd = float(inp.forward) - float(inp.back)
        left = float(inp.left) - float(inp.right)
        if self.crouching or (self.pose == "swimming" and not self.in_water):
            fwd, left = F(fwd * F03), F(left * F03)
        if item:
            fwd, left = F(fwd * F02), F(left * F02)
        enough = fwd > F1EM5 if self.under_water else fwd >= 0.8
        if not self.sprinting and (not self.in_water or self.under_water) and enough \
                and inp.sprint and not item:
            self._set_sprinting(True)
        if self.swimming:
            # a swim isn't stopped by a wall or by coming up: only out of the water, or adrift without forward
            if (not self.on_ground and not inp.sneak and not fwd > F1EM5) or not self.in_water:
                self._set_sprinting(False)
        elif self.sprinting and (not fwd > F1EM5 or (self.horizontal_collision and not self.minor_collision)
                                 or (self.in_water and not self.under_water)):
            self._set_sprinting(False)
        if self.in_water and inp.sneak:
            self.vy -= F004

        # LivingEntity.aiStep
        if self.no_jump_delay > 0:
            self.no_jump_delay -= 1
        if abs(self.vx) < 0.003: self.vx = 0.0
        if abs(self.vy) < 0.003: self.vy = 0.0
        if abs(self.vz) < 0.003: self.vz = 0.0
        self.xxa, self.zza, self.jumping = left, fwd, inp.jump
        if self.jumping:
            d7 = self.lava_height if self.in_lava else self.water_height
            in_w = self.in_water and d7 > 0
            d8 = 0.4
            if not in_w or (self.on_ground and not d7 > d8):
                if not self.in_lava or (self.on_ground and not d7 > d8):
                    if (self.on_ground or (in_w and d7 <= d8)) and self.no_jump_delay == 0:
                        self._jump_from_ground()
                        self.no_jump_delay = 10
                else:
                    self.vy += F004
            else:
                self.vy += F004
        else:
            self.no_jump_delay = 0
        self.xxa, self.zza = F(self.xxa * F098), F(self.zza * F098)
        # Player.getSpeed() reads the speed attribute live, so a sprint started this tick counts this tick
        # (checked against the 1.20.1 jar and an in-game trace; LivingEntity's cached speed lags, Player's doesn't)
        self.speed = F(self._attribute_speed())
        self._travel()

        # Player.tick: updatePlayerPose
        if self._can_enter("swimming"):
            want = "swimming" if self.swimming else "spin" if self.spin_ticks > 0 else "crouching" if inp.sneak \
                else "standing"
            if not self._can_enter(want):
                want = "crouching" if self._can_enter("crouching") else "swimming"
            self.pose = want
        return self.state()

    # --- items: a riptide trident ---------------------------------------------
    def _use_item(self, inp, was_in_water):
        """An item tick: holds a trident (TridentItem.use: riptide only in water) and lets it go (releaseUsing).
        Returns whether an item is in use for this tick's movement."""
        slot = inp.slot
        if self.using >= 0 and self.using != slot:
            self.using, self.used_ticks = -1, 0
        level = self.tridents.get(slot)
        if not inp.use_item:
            if self.using >= 0:
                if level is not None:
                    self._release_trident(slot, level, was_in_water)
                self.using, self.used_ticks = -1, 0
            return False
        if level is None:
            self.failed_uses += 1
            return False
        if self.using < 0:
            if level > 0 and not was_in_water:  # no rain in this sim
                self.failed_uses += 1
                return False
            self.using, self.used_ticks = slot, 1
        else:
            self.used_ticks += 1
        return True

    def _release_trident(self, slot, level, was_in_water):
        """TridentItem.releaseUsing: after 10 ticks a plain trident is thrown; riptide in water pushes you along the
        look by 3(1 + k)/4, spins you for 20 ticks, and on the ground moves you 1.2 up first."""
        if self.used_ticks < 10:
            return
        if level <= 0:
            del self.tridents[slot]
            return
        if not was_in_water:
            return
        yr, xr = F(self.yaw * DEG), F(self.pitch * DEG)
        f1 = F(-sin(yr) * cos(xr))
        f2 = F(-sin(xr))
        f3 = F(cos(yr) * cos(xr))
        f4 = F(math.sqrt(F(F(F(f1 * f1) + F(f2 * f2)) + F(f3 * f3))))
        f5 = F(3.0 * F(F(1.0 + level) / 4.0))
        k = F(f5 / f4)
        f1, f2, f3 = F(f1 * k), F(f2 * k), F(f3 * k)
        self.vx += f1
        self.vy += f2
        self.vz += f3
        self.spin_ticks = 20
        if self.on_ground:
            self._move(0.0, 1.1999999284744263, 0.0)

    def _set_sprinting(self, on):
        self.sprinting = on

    def _jump_factor(self):
        w = self.world
        f = w.jump_factor(w.get(*self._block_pos()))
        return w.jump_factor(w.get(*self._on_pos(OFF_MOVEMENT))) if f == 1.0 else f

    def _jump_from_ground(self):
        power = F(F042 * self._jump_factor())
        if self.jump_boost:
            power = F(power + F(F01 * self.jump_boost))
        self.vy = power
        if self.sprinting:
            r = F(self.yaw * DEG)
            self.vx += F(-sin(r) * F02)
            self.vz += F(cos(r) * F02)
        self.events.append(("jump", self.ticks))

    # --- LivingEntity.travel -------------------------------------------------
    def _travel(self):
        # Player.travel: a swim pulls vy towards the look's y by 0.06 (looking level here: the inputs have no pitch)
        if self.swimming:
            self.vy += (0.0 - self.vy) * 0.06
        falling = self.vy <= 0
        grav = 0.01 if falling and self.slow_falling else 0.08
        if falling and self.slow_falling:
            self.fall_distance = 0.0  # LivingEntity.travel: slow falling resets it too
        if self.in_water:
            y0 = self.y
            f4 = F09 if self.sprinting else F08
            self._move_relative(F002)
            self._move(self.vx, self.vy, self.vz)
            if self.horizontal_collision and self._on_climbable():
                self.vy = 0.2
            self.vx *= f4
            self.vy *= F08
            self.vz *= f4
            self.vy = self._fluid_falling(grav, falling)
            if self.horizontal_collision and self._is_free(self.vx, self.vy + F06 - self.y + y0, self.vz):
                self.vy = F03
        elif self.in_lava:
            y0 = self.y
            self._move_relative(F002)
            self._move(self.vx, self.vy, self.vz)
            if self.lava_height <= 0.4:
                self.vx *= 0.5
                self.vy *= F08
                self.vz *= 0.5
                self.vy = self._fluid_falling(grav, falling)
            else:
                self.vx *= 0.5
                self.vy *= 0.5
                self.vz *= 0.5
            self.vy += -grav / 4.0
            if self.horizontal_collision and self._is_free(self.vx, self.vy + F06 - self.y + y0, self.vz):
                self.vy = F03
        else:
            bf = self.world.friction(self.world.get(*self._on_pos(OFF_MOVEMENT)))
            f2 = F(bf * F091) if self.on_ground else F091
            # handleRelativeFrictionAndCalculateMovement
            self._move_relative(self._friction_speed(bf))
            self._handle_climbable()
            self._move(self.vx, self.vy, self.vz)
            if (self.horizontal_collision or self.jumping) and self._on_climbable():
                self.vy = 0.2
            self.vx *= f2
            self.vy = (self.vy - grav) * F098
            self.vz *= f2

    def _fluid_falling(self, grav, falling):
        if self.sprinting:
            return self.vy
        if falling and abs(self.vy - 0.005) >= 0.003 and abs(self.vy - grav / 16.0) < 0.003:
            return -0.003
        return self.vy - grav / 16.0

    def _friction_speed(self, bf):
        if self.on_ground:
            return F(self.speed * F(F0216 / F(F(bf * bf) * bf)))
        return F0026 if self.sprinting else F002

    def _move_relative(self, amount):
        ix, iz = self.xxa, self.zza
        lsq = ix * ix + iz * iz
        if lsq < 1e-7:
            return
        if lsq > 1.0:
            ln = math.sqrt(lsq)
            ix, iz = ix / ln, iz / ln
        ix *= amount
        iz *= amount
        r = F(self.yaw * DEG)
        s, c = sin(r), cos(r)
        self.vx += ix * c - iz * s
        self.vz += iz * c + ix * s

    def _on_climbable(self):
        w = self.world
        bp = self._block_pos()
        st = w.get(*bp)
        if w.climbable(st):
            return True
        if st and st.name.endswith("_trapdoor") and st.props.get("open") == "true":
            below = w.get(bp[0], bp[1] - 1, bp[2])
            return bool(below) and below.name == "ladder" and \
                below.props.get("facing", "north") == st.props.get("facing", "north")
        return False

    def _handle_climbable(self):
        if not self._on_climbable():
            return
        self.fall_distance = 0.0
        self.vx = min(max(self.vx, -F015), F015)
        self.vz = min(max(self.vz, -F015), F015)
        self.vy = max(self.vy, -F015)
        feet = self.world.get(*self._block_pos())
        if self.vy < 0 and not (feet and feet.name == "scaffolding") and self.sneak_key:
            self.vy = 0.0

    def _is_free(self, dx, dy, dz):
        box = move(self.bb, dx, dy, dz)
        return self._no_collision(box) and not self.world.contains_liquid(box)

    # --- Entity.move ---------------------------------------------------------
    def _move(self, dx, dy, dz):
        if self.stuck:
            sx, sy, sz = self.stuck
            dx, dy, dz = dx * sx, dy * sy, dz * sz
            self.stuck = None
            self.vx = self.vy = self.vz = 0.0
        dx, dz = self._back_off_edge(dx, dy, dz)
        rx, ry, rz = self._collide(dx, dy, dz)
        if rx * rx + ry * ry + rz * rz > 1e-7:
            self.x += rx
            self.y += ry
            self.z += rz
        fx = not abs(rx - dx) < F1EM5
        fz = not abs(rz - dz) < F1EM5
        self.horizontal_collision = fx or fz
        self.vertical_collision = dy != ry
        below = self.vertical_collision and dy < 0
        self.minor_collision = self._minor(rx, rz) if self.horizontal_collision else False
        self.on_ground = below
        self._check_supporting(below, (rx, ry, rz))
        on_pos = self._on_pos(OFF_LEGACY)
        st = self.world.get(*on_pos)
        self._check_fall(ry, st)
        if fx:
            self.vx = 0.0
        if fz:
            self.vz = 0.0
        if dy != ry:
            self._after_fall_on(st)
        if self.on_ground:
            self._step_on(st)
        self._inside_blocks()
        f = self._speed_factor()
        self.vx *= f
        self.vz *= f

    def _collide(self, dx, dy, dz):
        bb, ctx, w = self.bb, self._ctx(), self.world
        m = (dx, dy, dz)
        v = m if m == (0.0, 0.0, 0.0) else collide_bb(w, ctx, m, bb)
        fx, fy, fz = dx != v[0], dy != v[1], dz != v[2]
        if (self.on_ground or (fy and dy < 0)) and (fx or fz):
            v1 = collide_bb(w, ctx, (dx, STEP, dz), bb)
            v2 = collide_bb(w, ctx, (0.0, STEP, 0.0), expand_towards(bb, dx, 0, dz))
            if v2[1] < STEP:
                t = collide_bb(w, ctx, (dx, 0.0, dz), move(bb, *v2))
                v3 = (t[0] + v2[0], t[1] + v2[1], t[2] + v2[2])
                if _hd2(v3) > _hd2(v1):
                    v1 = v3
            if _hd2(v1) > _hd2(v):
                t = collide_bb(w, ctx, (0.0, -v1[1] + dy, 0.0), move(bb, *v1))
                return (v1[0] + t[0], v1[1] + t[1], v1[2] + t[2])
        return v

    def _back_off_edge(self, dx, dy, dz):
        """Player.maybeBackOffFromEdge: sneaking stops you walking off edges."""
        if not (dy <= 0 and self.sneak_key and self._above_ground()):
            return dx, dz
        bb = self.bb

        def free(ox, oz):
            return self._no_collision(move(bb, ox, -STEP, oz))

        def step(d):
            if -0.05 <= d < 0.05:
                return 0.0
            return d - 0.05 if d > 0 else d + 0.05

        while dx != 0 and free(dx, 0):
            dx = step(dx)
        while dz != 0 and free(0, dz):
            dz = step(dz)
        while dx != 0 and dz != 0 and free(dx, dz):
            dx, dz = step(dx), step(dz)
        return dx, dz

    def _above_ground(self):
        return self.on_ground or (self.fall_distance < STEP and not self._no_collision(
            move(self.bb, 0, F(self.fall_distance - STEP), 0)))

    def _minor(self, rx, rz):
        r = F(self.yaw * DEG)
        s, c = sin(r), cos(r)
        d2 = self.xxa * c - self.zza * s
        d3 = self.zza * c + self.xxa * s
        d4 = d2 * d2 + d3 * d3
        d5 = rx * rx + rz * rz
        if d4 < F1EM5 or d5 < F1EM5:
            return False
        ratio = (d2 * rx + d3 * rz) / math.sqrt(d4 * d5)
        if abs(ratio) > 1:
            return False  # Java acos -> NaN -> false
        return math.acos(ratio) < F(0.13962634)

    # --- supporting block (1.20+) -------------------------------------------
    def _find_support(self, box):
        best, best_d = None, None
        for pos, _ in self.world.shapes_in(box, self._ctx()):
            d = (pos[0] + 0.5 - self.x) ** 2 + (pos[1] + 0.5 - self.y) ** 2 + (pos[2] + 0.5 - self.z) ** 2
            key = (pos[1], pos[2], pos[0])
            if best is None or d < best_d or (d == best_d and (best[1], best[2], best[0]) < key):
                best, best_d = pos, d
        return best

    def _check_supporting(self, on_ground, movement):
        if on_ground:
            bb = self.bb
            probe = (bb[0], bb[1] - 1e-6, bb[2], bb[3], bb[1], bb[5])
            found = self._find_support(probe)
            if found is None and not self.on_ground_no_blocks:
                if movement is not None:
                    self.supporting = self._find_support(move(probe, -movement[0], 0, -movement[2]))
            else:
                self.supporting = found
            self.on_ground_no_blocks = found is None
        else:
            self.on_ground_no_blocks = False
            self.supporting = None

    def _on_pos(self, off):
        sup = self.supporting
        if sup is not None:
            if not off > F1EM5:
                return sup
            st = self.world.get(*sup)
            n = st.name if st else ""
            if (off <= 0.5 and B.is_fence(n)) or B.is_wall(n) or B.is_gate(n):
                return sup
            return (sup[0], math.floor(self.y - off), sup[2])
        return (math.floor(self.x), math.floor(self.y - off), math.floor(self.z))

    # --- block effects -------------------------------------------------------
    def _check_fall(self, dy, st):
        if not self.in_water:
            self._update_water(deflate(self.bb, 0.001))  # Entity.checkFallDamage: water only
        if self.on_ground:
            if self.fall_distance > 0:
                n = st.name if st else "air"
                # what the block's fallOn passes on: a bed half the distance (BedBlock), powder snow nothing
                mult = 1.0
                fd = self.fall_distance
                if n == "slime_block" and not self.sneak_key:
                    mult = 0.0
                elif n in ("hay_block", "honey_block"):
                    mult = 0.2
                elif B.is_bed(n):
                    fd = F(fd * 0.5)
                elif n == "powder_snow":
                    mult = 0.0
                dmg = max(0, math.ceil(F((fd - 3.0 - self.jump_boost) * mult)))
                self.events.append(("land", self.ticks, self.fall_distance, dmg, n))
            self.fall_distance = 0.0
        elif dy < 0:
            self.fall_distance = F(self.fall_distance - F(dy))

    def _after_fall_on(self, st):
        n = st.name if st else ""
        if n == "slime_block" and not self.sneak_key:
            if self.vy < 0:
                self.vy = -self.vy
        elif B.is_bed(n) and not self.sneak_key:
            if self.vy < 0:
                self.vy = -self.vy * F066
        else:
            self.vy = 0.0

    def _step_on(self, st):
        if st and st.name == "slime_block" and not self.sneak_key:
            d0 = abs(self.vy)
            if d0 < 0.1:
                d1 = 0.4 + d0 * 0.2
                self.vx *= d1
                self.vz *= d1

    def _inside_blocks(self):
        w = self.world
        bb = self.bb
        x0, y0, z0 = (math.floor(bb[i] + 1e-7) for i in range(3))
        x1, y1, z1 = (math.floor(bb[i] - 1e-7) for i in range(3, 6))
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    st = w.get(x, y, z)
                    if st is None:
                        continue
                    n = st.name
                    if n == "bubble_column":
                        self._bubble_column(x, y, z, st.props.get("drag", "true") != "false")
                    custom = w.stuck(st)
                    if custom:
                        self._make_stuck(custom)
                    elif n == "cobweb":
                        self._make_stuck((0.25, F(0.05), 0.25))
                    elif n == "sweet_berry_bush":
                        self._make_stuck((F(0.8), 0.75, F(0.8)))
                    elif n == "powder_snow" and self._block_pos() == (x, y, z):
                        self._make_stuck((F(0.9), 1.5, F(0.9)))
                    elif n == "honey_block" and self._sliding_on_honey((x, y, z)):
                        if self.vy < -0.13:
                            k = -0.05 / self.vy
                            self.vx, self.vy, self.vz = self.vx * k, -0.05, self.vz * k
                        else:
                            self.vy = -0.05
                        self.fall_distance = 0.0

    def _bubble_column(self, x, y, z, drag):
        """BubbleColumnBlock.entityInside: the top block (air above) throws you up by 0.1 a tick to 1.8, or drags by 0.03
        to 0.9 (Entity.onAboveBubbleCol); any other lifts by 0.06 to 0.7, or drags by 0.03 to 0.3, and resets the fall
        (onInsideBubbleColumn)."""
        if self.world.get(x, y + 1, z) is None:
            self.vy = max(-0.9, self.vy - 0.03) if drag else min(1.8, self.vy + 0.1)
        else:
            self.vy = max(-0.3, self.vy - 0.03) if drag else min(0.7, self.vy + 0.06)
            self.fall_distance = 0.0

    def _make_stuck(self, mult):
        self.fall_distance = 0.0
        self.stuck = mult

    def _sliding_on_honey(self, pos):
        if self.on_ground or self.y > pos[1] + 0.9375 - 1e-7 or self.vy >= -0.08:
            return False
        d0 = abs(pos[0] + 0.5 - self.x)
        d1 = abs(pos[2] + 0.5 - self.z)
        d2 = 0.4375 + F(0.6) / 2.0
        return d0 + 1e-7 > d2 or d1 + 1e-7 > d2

    def _speed_factor(self):
        w = self.world
        st = w.get(*self._block_pos())
        f = w.speed_factor(st)
        if st and st.name in ("water", "bubble_column"):
            return f
        return w.speed_factor(w.get(*self._on_pos(OFF_MOVEMENT))) if f == 1.0 else f

    def _fluid_height(self, bb, kind):
        """(touching, height above the feet) of one fluid in the box."""
        touching, d0 = False, 0.0
        for x in range(math.floor(bb[0]), math.ceil(bb[3])):
            for y in range(math.floor(bb[1]), math.ceil(bb[4])):
                for z in range(math.floor(bb[2]), math.ceil(bb[5])):
                    h = self.world.fluid_height((x, y, z), kind)
                    if h > 0:
                        top = F(y + h)
                        if top >= bb[1]:
                            touching = True
                            d0 = max(top - bb[1], d0)
        return touching, d0

    def _update_water(self, bb):
        self.in_water, self.water_height = self._fluid_height(bb, "water")
        if self.in_water:
            self.fall_distance = 0.0

    def _eye_in_water(self):
        eye = self.y + EYE[self.pose] - F(0.11111111)
        ep = (math.floor(self.x), math.floor(eye), math.floor(self.z))
        h = self.world.fluid_height(ep, "water")
        return h > 0 and F(ep[1] + h) > eye

    def _update_swimming(self):
        """Entity.updateSwimming, after the fluid checks: a swim goes on while sprinting in water; it starts sprinting with
        the eyes under water and water in the feet's block."""
        if self.swimming:
            self.swimming = self.sprinting and self.in_water
        else:
            self.swimming = self.sprinting and self.under_water and \
                self.world.fluid(self.world.get(*self._block_pos())) == "water"

    def _update_fluids(self):
        """Entity.baseTick: water, lava and the eye."""
        bb = deflate(self.bb, 0.001)
        self._update_water(bb)
        self.lava_height = self._fluid_height(bb, "lava")[1]
        self.in_lava = self.lava_height > 0
        # updateFluidOnEyes: isUnderWater() is the eye of the check before (wasEyeInWater) and in water now
        was = self.eye_in_water
        self.eye_in_water = self._eye_in_water()
        self.under_water = was and self.in_water


def run(player, controller, ticks):
    """Run `ticks` ticks. controller: list of Inputs, or a function player -> Inputs.
    Returns the list of per-tick states."""
    trace = []
    for i in range(ticks):
        if callable(controller):
            inp = controller(player)
        else:
            inp = controller[i] if i < len(controller) else Inputs()
        trace.append(player.tick(inp))
    return trace
