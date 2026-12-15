package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.lab.JumpCheck;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Builder assist (#builder): in creative, each block you place that you could stand on gets a mark over it saying
 * whether a jump from the last one reaches it and how hard ({@link JumpCheck}, on the tools' thread). A block within
 * one block across of the last one, at its height, is more of the same platform: it becomes the last one, unchecked.
 * Only the newest check waiting runs; older ones are dropped.
 */
final class BuilderAssist {
    private BuilderAssist() {
    }

    /** Marks kept; labels drawn this near. */
    static final int KEEP = 32, LABEL_REACH = 32;
    /** Ticks to wait for a placed block to show up. */
    private static final int WAIT = 5;

    static boolean on;

    /** A checked block: the jump from the last one onto it was made or not, how hard, of what kind. */
    record Mark(int x, int y, int z, boolean made, double hardness, String kind) {
    }

    /** The last {@link #KEEP} marks, oldest first; the game thread's. */
    static final List<Mark> marks = new ArrayList<>();

    private static ClientLevel level;
    /** The two spots a click may place a block in, and their states before it. */
    private static BlockPos spotA, spotB;
    private static BlockState wasA, wasB;
    private static int waited;
    /** The last block counted, or null. */
    private static BlockPos last;
    private static boolean checking;
    /** The newest check waiting while one runs. */
    private static Runnable queued;

    /** From the use-block callback: the clicked block and the one next to it on that face, as they are now. */
    static void placed(BlockPos clicked, Direction face, ClientLevel lvl) {
        Minecraft mc = Minecraft.getInstance();
        if (!on || mc.player == null || !mc.player.isCreative()) return;
        spotA = clicked.immutable();
        spotB = clicked.relative(face).immutable();
        wasA = lvl.getBlockState(spotA);
        wasB = lvl.getBlockState(spotB);
        waited = 0;
    }

    static void clear() {
        marks.clear();
        last = null;
        spotA = spotB = null;
        queued = null;
    }

    /** Every tick: a world change clears the marks; a placed block found counts, or not, and may start a check. */
    static void tick(Minecraft mc) {
        if (mc.level != level) {
            level = mc.level;
            clear();
        }
        if (spotA == null || mc.level == null || mc.player == null) return;
        ClientLevel lvl = mc.level;
        BlockPos got = null;
        if (lvl.getBlockState(spotB) != wasB && standable(lvl, spotB)) got = spotB;
        else if (lvl.getBlockState(spotA) != wasA && standable(lvl, spotA)) got = spotA;
        if (got == null) {
            if (++waited > WAIT) spotA = spotB = null;
            return;
        }
        spotA = spotB = null;
        BlockPos from = last;
        last = got;
        if (from == null || from.getY() == got.getY() && Math.abs(from.getX() - got.getX()) <= 1 && Math.abs(from.getZ() - got.getZ()) <= 1)
            return; // the first one, or the same platform
        check(mc, lvl, from, got);
    }

    /** A block with a top to stand on and room for a player over it. */
    private static boolean standable(ClientLevel lvl, BlockPos p) {
        if (lvl.getBlockState(p).getCollisionShape(lvl, p).isEmpty()) return false;
        double top = top(lvl, p);
        for (int dy = 1; dy <= 2; dy++) {
            BlockPos q = p.above(dy);
            var shape = lvl.getBlockState(q).getCollisionShape(lvl, q);
            if (!shape.isEmpty() && shape.min(Direction.Axis.Y) + dy < top + 1.8) return false;
        }
        return true;
    }

    /** How high the block's collision reaches over its bottom (1 for a full block, 0.5 for a slab). */
    private static double top(ClientLevel lvl, BlockPos p) {
        return lvl.getBlockState(p).getCollisionShape(lvl, p).max(Direction.Axis.Y);
    }

    /** The jump from standing on from's top, facing to, onto to's top; queued behind a running one. */
    private static void check(Minecraft mc, ClientLevel lvl, BlockPos from, BlockPos to) {
        double fromTop = from.getY() + top(lvl, from), toTop = to.getY() + top(lvl, to);
        Goal.Block goal = new Goal.Block(to.getX(), (int) Math.floor(toTop + 1e-6), to.getZ());
        int m = JumpCheck.MARGIN;
        int[] box = {Math.min(from.getX(), to.getX()) - m, Math.max(Math.min(from.getY(), to.getY()) - m, Compat.minY(lvl)),
                Math.min(from.getZ(), to.getZ()) - m, Math.max(from.getX(), to.getX()) + m,
                Math.min(Math.max(from.getY(), to.getY()) + m, Compat.maxY(lvl)), Math.max(from.getZ(), to.getZ()) + m};
        Snapshot snap = MinePatherClient.DRIVER.toolSnapshot(lvl, box);
        PlanSettings s = MinePatherClient.DRIVER.settings.copy();
        double dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        Runnable job = () -> {
            Mark mark;
            try {
                PlayerSim sim = new PlayerSim(snap.world, from.getX() + 0.5, fromTop, from.getZ() + 0.5, yaw);
                JumpCheck.Result r = JumpCheck.check(snap.world, sim, goal, s);
                mark = new Mark(to.getX(), to.getY(), to.getZ(), r.made(), r.hardness(), r.made() ? r.kind() : "");
            } catch (RuntimeException e) {
                mark = new Mark(to.getX(), to.getY(), to.getZ(), false, -1, "");
            }
            Mark done = mark;
            mc.execute(() -> {
                checking = false;
                if (mc.level == lvl) {
                    marks.removeIf(k -> k.x() == done.x() && k.y() == done.y() && k.z() == done.z());
                    marks.add(done);
                    while (marks.size() > KEEP) marks.remove(0);
                }
                Runnable next = queued;
                queued = null;
                if (next != null) next.run();
            });
        };
        Runnable start = () -> {
            checking = true;
            MinePatherClient.TOOLS.execute(job);
        };
        if (checking) queued = start;
        else start.run();
    }

    /** The words over a mark: {@code 3+1 · 62%}, {@code walk}, or {@code can't jump here}. */
    static String label(Mark k) {
        if (!k.made()) return "can't jump here";
        return k.hardness() < 0 ? k.kind() : k.kind() + " · " + Math.round(k.hardness() * 100) + "%";
    }
}
