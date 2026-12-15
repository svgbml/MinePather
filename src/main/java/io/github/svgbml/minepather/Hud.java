package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.view.Compass;
import io.github.svgbml.minepather.core.view.FallWarning;
import io.github.svgbml.minepather.core.view.Jumps;
import io.github.svgbml.minepather.core.view.LandingPredictor;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Which overlays show (#hud, Settings > HUD…, the config file's "hud" object): one switch per part instead of a
 * command each. Parts that show only with a route are on by default; parts that show in free play are off.
 */
final class Hud {
    private Hud() {
    }

    /** One overlay: its #hud name, its label in the HUD screen, what it shows, and whether it is on by default. */
    record Part(String name, String label, String what, boolean byDefault) {
    }

    static final List<Part> PARTS = new ArrayList<>();
    static {
        PARTS.add(new Part("keys", "Key display", "under the coach's keys, the keys you hold now; a key the coach wants that you don't hold is outlined", true));
        PARTS.add(new Part("compass", "Compass", "a bar at the top with the goal, the next checkpoint and #find's blocks"
                + ", and how far the nearest is", true));
        PARTS.add(new Part("falls", "Fall warning", "at a ledge within half a block, under the crosshair, the hearts a fall there costs (deadly in red)", false));
        PARTS.add(new Part("stats", "Parkour stats", "top right, your speed and the last jump's take-off and landing offsets, angle, air time and margin", false));
        PARTS.add(new Part("card", "Jump card", "top right, the next jump on the route by name (4b, 3+1, neo, headhitter…), how hard it is and how far", true));
        PARTS.add(new Part("profile", "Height profile", "over the coach's rows, the route's height from start to end, where you are, and its hard jumps in red", true));
        PARTS.add(new Part("trial", "Trial timer", "under the compass bar, the time trial's clock and what is next; a split or the finish in green or red with the gap to your best", true));
        PARTS.add(new Part("landing", "Landing predictor", "in the air, an outline on the block your jump will land on with the keys you hold: green when safe, red when it falls or hurts", false));
    }

    /** The parts switched away from their default; game thread only. */
    private static final Map<String, Boolean> set = new HashMap<>();

    static Part part(String name) {
        for (Part p : PARTS) if (p.name().equals(name)) return p;
        return null;
    }

    static boolean on(String name) {
        Boolean b = set.get(name);
        if (b != null) return b;
        Part p = part(name);
        return p != null && p.byDefault();
    }

    static void set(String name, boolean on) {
        set.put(name, on);
    }

    /**
     * Every frame, after the coach: each part that is on draws itself. F1 hides them all. (The key display draws in
     * Coach.hud, beside the coach's keys.)
     */
    static void draw(Gfx g, Minecraft mc) {
        if (mc.options.hideGui || mc.player == null) return;
        if (on("compass")) compass(g, mc);
        if (on("falls")) falls(g, mc);
        int right = 2; // the top right: the jump card, then the stats under it
        if (on("card")) right = JumpCard.draw(g, mc, right);
        if (on("stats")) StatsPanel.draw(g, mc, right);
        if (on("profile")) HeightProfile.draw(g, mc);
        if (on("trial")) Trials.hud(g, mc);
    }

    /** Every tick, after NearWorld's: what the parts that run the physics show. */
    static void tick(Minecraft mc) {
        fallDamage = on("falls") ? fallDamage(mc) : 0;
        if (on("stats")) StatsPanel.tick(mc);
        // the landing zone (in the world, with the route) also needs the step and the next jump
        step = on("card") || on("profile") || PathRender.showRoute ? step(mc) : -1;
        JumpCard.tick(mc, on("card"));
        landing = on("landing") ? landing(mc) : null;
    }

    // ---- where you are on the drawn route (the jump card, the height profile)

    /** The point of the drawn route you are at, worked out each tick while a part reads it; -1 with none. */
    private static int step = -1;
    /** The route {@link #step} was found on. */
    private static List<double[]> stepOn;

    static int step() {
        return step;
    }

    /**
     * The point of the drawn route you are at: during a goto the plan's (Driver.pathFrom); on a #path route the
     * coach's step while it shows, else the point nearest your feet, looked for near the one of the tick before
     * (along the whole route when you are more than Coach.OFF from it).
     */
    private static int step(Minecraft mc) {
        Driver d = MinePatherClient.DRIVER;
        List<double[]> path = d.pathToDraw();
        if (path == null || path.size() < 2 || mc.player == null) return -1;
        if (path != d.shownPath()) return d.pathFrom();
        int c = Coach.step();
        if (c >= 0) return c;
        double x = mc.player.getX(), y = mc.player.getY(), z = mc.player.getZ();
        boolean near = path == stepOn && step >= 0;
        int at = nearest(path, x, y, z, near ? Math.max(0, step - 20) : 0, near ? Math.min(path.size(), step + 100) : path.size());
        double[] q = path.get(at);
        if (near && Math.hypot(Math.hypot(q[0] - x, q[1] - y), q[2] - z) > Coach.OFF) at = nearest(path, x, y, z, 0, path.size());
        stepOn = path;
        return at;
    }

    /** The point from..to - 1 of {@code path} nearest (x, y, z). */
    private static int nearest(List<double[]> path, double x, double y, double z, int from, int to) {
        int best = from;
        double bd = Double.MAX_VALUE;
        for (int i = from; i < to; i++) {
            double[] q = path.get(i);
            double dx = q[0] - x, dy = q[1] - y, dz = q[2] - z, d = dx * dx + dy * dy + dz * dz;
            if (d < bd) {
                bd = d;
                best = i;
            }
        }
        return best;
    }

    // ---- landing predictor

    /** Ticks a jump is played ahead at most to find its landing. */
    static final int LANDING_TICKS = 40;
    /** Where the jump under way comes down, {x, y, z} of the block under it and 1 when it is safe; null for none. */
    private static int[] landing;
    /** The feet's height the last tick on the ground, in water or on a climbable. */
    private static double takeoffY;

    /** The block the jump under way lands on, {x, y, z, safe (1 or 0)}; null when there is none to show (or F1 is on). */
    static int[] landing() {
        return Minecraft.getInstance().options.hideGui ? null : landing;
    }

    /**
     * In the air, when no goto runs: the player (in the copy of the blocks around them, NearWorld) played on with
     * the keys held now until they land, and the block under the landing. Safe is floor (not water or a climbable)
     * no more than a block below the take-off, with no fall damage.
     */
    private static int[] landing(Minecraft mc) {
        var p = mc.player;
        var near = NearWorld.world();
        if (p == null || near == null) return null;
        if (Compat.onGround(p) || p.isInWater() || p.onClimbable()) {
            takeoffY = p.getY();
            return null;
        }
        if (MinePatherClient.DRIVER.active() || Compat.flying(p)) return null;
        var o = mc.options;
        Inputs held = new Inputs(o.keyUp.isDown(), o.keyDown.isDown(), o.keyLeft.isDown(), o.keyRight.isDown(),
                o.keyJump.isDown(), o.keyShift.isDown(), o.keySprint.isDown() || p.isSprinting(), false, Compat.yaw(p));
        double[] at = LandingPredictor.land(PlayerState.toSim(near, p), held, LANDING_TICKS);
        if (at == null) return null;
        Jumps.Ground g = Jumps.ground(near);
        boolean floor = !g.fluid(at[0], at[1], at[2]) && !g.climbable(at[0], at[1], at[2]);
        boolean safe = floor && at[1] >= takeoffY - 1 - 1e-6 && at[3] == 0;
        return new int[]{(int) Math.floor(at[0]), (int) Math.floor(at[1] - 0.01), (int) Math.floor(at[2]), safe ? 1 : 0};
    }

    // ---- fall warning

    /** The fall damage of the ledge near the player (half-hearts), worked out each tick; 0 for none. */
    private static int fallDamage;

    /**
     * In survival or adventure, standing: the deepest ledge within half a block of the player's box (in the copy of
     * the blocks around them, NearWorld), and the fall damage of stepping off there by the physics' own rules, for the
     * player as they are (effects, enchantments, boots).
     */
    private static int fallDamage(Minecraft mc) {
        var p = mc.player;
        var near = NearWorld.world();
        if (p == null || near == null || Compat.mayFly(p) || !Compat.onGround(p)) return 0;
        var sim = PlayerState.toSim(near, p);
        double[] at = FallWarning.ledge(near, sim, 0.5);
        return at == null ? 0 : FallWarning.damageBelow(near, at[0], at[1], at[2], sim);
    }

    /** Under the crosshair: "−1.5 ♥" in yellow, or "deadly" in red when the fall would take all your health. */
    private static void falls(Gfx g, Minecraft mc) {
        if (fallDamage <= 0) return;
        int w = Compat.guiWidth(mc), h = mc.getWindow().getGuiScaledHeight();
        boolean deadly = fallDamage >= Math.ceil(mc.player.getHealth());
        String s = deadly ? "deadly" : "−" + (fallDamage % 2 == 0 ? String.valueOf(fallDamage / 2) : fallDamage / 2 + ".5") + " ♥";
        g.centered(mc.font, s, w / 2, h / 2 + 10, deadly ? Screens.RED : Screens.YELLOW);
    }

    // ---- compass

    /** The compass bar's width in GUI pixels (the boss bar's), spanning 90° either side of the way you face. */
    static final int COMPASS_W = 182;
    static final int GOAL = 0xFF55FF55, CHECKPOINT = 0xFFFFFF55, FOUND = 0xFFFFAA00, PLAYER = 0xFFFF55FF;
    /** At most this many of #find's blocks get a mark, the nearest. */
    static final int FIND_MARKS = 16;

    /**
     * A bar at the top centre, below any boss bars: the goal (green), the next checkpoint (yellow) and #find's
     * nearest blocks (gold) as marks where they lie left or right of the camera's way, a mark behind you as an arrow
     * at the end it is nearer; and the distance to the nearest in the middle. Hidden with F3, and when there are no
     * marks.
     */
    private static void compass(Gfx g, Minecraft mc) {
        if (Compat.debugShown(mc)) return;
        List<double[]> marks = new ArrayList<>(); // {x, z, colour}
        List<Goal> goals = MinePatherClient.DRIVER.goalsToDraw();
        if (goals != null && !goals.isEmpty()) {
            mark(marks, goals.get(goals.size() - 1), GOAL, mc);
            if (goals.size() > 1) mark(marks, goals.get(0), CHECKPOINT, mc);
        }
        List<int[]> found = Finder.shownLeft;
        for (int k = 0; k < Math.min(FIND_MARKS, found.size()); k++)
            marks.add(new double[]{found.get(k)[0] + 0.5, found.get(k)[2] + 0.5, FOUND});
        if (marks.isEmpty()) return;
        int w = Compat.guiWidth(mc), x0 = w / 2 - COMPASS_W / 2, mid = w / 2, y = 2 + 19 * Compat.bossBars(mc);
        g.panel(x0 - 1, y - 1, x0 + COMPASS_W + 1, y + 11);
        g.fill(mid, y, mid + 1, y + 2, Gfx.ACCENT);
        Vec3 cam = Compat.camera(mc);
        float yaw = Compat.cameraYaw(mc);
        double nearest = Double.MAX_VALUE;
        for (double[] m : marks) {
            int colour = (int) m[2];
            float o = Compass.offset(yaw, m[0] - cam.x, m[1] - cam.z);
            if (o > 90) g.text(mc.font, ">", x0 + COMPASS_W - 6, y + 1, colour);
            else if (o < -90) g.text(mc.font, "<", x0 + 1, y + 1, colour);
            else {
                int x = mid + Math.round(o / 90 * (COMPASS_W / 2 - 1));
                g.fill(x - 1, y, x + 1, y + 10, colour);
            }
            nearest = Math.min(nearest, Math.hypot(m[0] - mc.player.getX(), m[1] - mc.player.getZ()));
        }
        g.centered(mc.font, Math.round(nearest) + " blocks", mid, y + 1, Screens.WHITE);
    }

    /** A mark for goal g, where it has a spot: a height or the surface is everywhere, so it gets none. */
    private static void mark(List<double[]> marks, Goal g, int colour, Minecraft mc) {
        if (g instanceof Goal.Height || g instanceof Goal.Surface) return;
        Goal.Block b = g.nearest(null, Compat.blockX(mc.player), Compat.blockY(mc.player), Compat.blockZ(mc.player));
        marks.add(new double[]{b.x() + 0.5, b.z() + 0.5, colour});
    }

}
