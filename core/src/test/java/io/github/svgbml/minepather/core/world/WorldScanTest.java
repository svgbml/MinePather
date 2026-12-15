package io.github.svgbml.minepather.core.world;

import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.Mth;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The collision scans against a plain reference scan of every block in the region grown by one, over random worlds. */
class WorldScanTest {
    private static final String[] SPECS = {"stone", "stone", "stone", "oak_fence", "oak_stairs[facing=east,half=bottom]",
            "oak_slab[type=top]", "scaffolding[distance=0,bottom=false]", "water", "cobweb", "lily_pad", "oak_wall_sign",
            "cobblestone_wall", "oak_fence_gate[facing=north,open=false]", "powder_snow"};

    private static World world(Random r, boolean tall) {
        World w = new World();
        for (int x = -20; x < 40; x++)
            for (int y = 58; y < 70; y++)
                for (int z = -20; z < 40; z++)
                    if (r.nextInt(5) == 0) w.set(x, y, z, SPECS[r.nextInt(SPECS.length)]);
        if (tall) w.set(5, 63, 5, new BlockState("tall_thing", null, List.of(new Box(-0.5, 0, 0, 1.5, 3, 1))));
        return w;
    }

    private static List<Box> reference(World w, Box region, Ctx ctx) {
        List<Box> out = new ArrayList<>();
        int x0 = Mth.floor(region.x0() - World.EPS) - 1, x1 = Mth.floor(region.x1() + World.EPS) + 1;
        int y0 = Mth.floor(region.y0() - World.EPS) - 1, y1 = Mth.floor(region.y1() + World.EPS) + 1;
        int z0 = Mth.floor(region.z0() - World.EPS) - 1, z1 = Mth.floor(region.z1() + World.EPS) + 1;
        for (int x = x0; x <= x1; x++)
            for (int y = y0; y <= y1; y++)
                for (int z = z0; z <= z1; z++) {
                    BlockState st = w.get(x, y, z);
                    if (st == null) continue;
                    List<Box> local = Blocks.collision(w, x, y, z, st, ctx);
                    boolean touches = false;
                    for (Box b : local) touches |= b.move(x, y, z).intersects(region);
                    if (touches) for (Box b : local) out.add(b.move(x, y, z));
                }
        return out;
    }

    @Test
    void scansMatchReference() {
        for (boolean tall : new boolean[]{false, true}) {
            Random r = new Random(tall ? 7 : 3);
            World w = world(r, tall);
            for (int i = 0; i < 4000; i++) {
                double x = r.nextDouble() * 40 - 10, y = 58 + r.nextDouble() * 10, z = r.nextDouble() * 40 - 10;
                double wd = 0.6 * r.nextDouble() + 0.01, h = r.nextDouble() * 2.5 + 0.01;
                if (r.nextInt(4) == 0) { // on block edges
                    x = Math.floor(x);
                    y = Math.floor(y);
                    z = Math.floor(z);
                }
                Box b = new Box(x - wd, y, z - wd, x + wd, y + h, z + wd);
                if (r.nextInt(3) == 0) b = b.expandTowards(r.nextDouble() * 2 - 1, r.nextDouble() * 4 - 3, r.nextDouble() * 2 - 1);
                Ctx ctx = new Ctx(y, r.nextBoolean(), (float) (r.nextDouble() * 5));
                List<Box> want = reference(w, b, ctx);
                assertEquals(want, w.collisionBoxes(b, ctx), "boxes " + b);
                assertEquals(want.isEmpty(), w.noCollision(b, ctx), "noCollision " + b);
                // the supporting block: nearest centre among the blocks World.shapesIn finds
                int[] best = null;
                double bestD = 0;
                for (World.Hit h2 : w.shapesIn(b, ctx)) {
                    double ex = h2.x() + 0.5 - x, ey = h2.y() + 0.5 - y, ez = h2.z() + 0.5 - z;
                    double d = ex * ex + ey * ey + ez * ez;
                    boolean later = best != null && (best[1] != h2.y() ? best[1] < h2.y() : best[2] != h2.z() ? best[2] < h2.z() : best[0] < h2.x());
                    if (best == null || d < bestD || (d == bestD && later)) {
                        best = new int[]{h2.x(), h2.y(), h2.z()};
                        bestD = d;
                    }
                }
                int[] got = w.nearestTouching(b, ctx, x, y, z);
                assertEquals(best == null ? null : List.of(best[0], best[1], best[2]), got == null ? null : List.of(got[0], got[1], got[2]));
            }
            // edits after queries: the caches follow
            w.set(10, 63, 10, "stone");
            Box b = new Box(9.7, 63, 9.7, 10.3, 64.8, 10.3);
            assertEquals(reference(w, b, null), w.collisionBoxes(b, null));
            w.set(10, 63, 10, (BlockState) null);
            assertEquals(reference(w, b, null), w.collisionBoxes(b, null));
        }
    }

    /**
     * An entity's box (a boat, 1.375 by 0.5625 in 1.20.1) blocks a player as a block of that shape would: the
     * collision scans and noCollision see it (Entity.collide, CollisionGetter.noCollision: getEntityCollisions), the
     * supporting-block search doesn't (it looks for blocks). Setting the boxes is an edit: the version changes.
     */
    @Test
    void anEntityBoxBlocksLikeABlock() {
        World w = new World().fill(-3, -1, -3, 3, -1, 3, "stone");
        int v = w.version();
        long key = w.contentKey = 42;
        Box boat = new Box(0, 0, 0, 1.375, 0.5625, 1.375);
        w.entityBoxes(List.of(boat));
        assertNotEquals(v, w.version());
        assertNotEquals(key, w.contentKey);
        Box body = new Box(0.2, 0.3, 0.2, 0.8, 2.1, 0.8);
        assertFalse(w.noCollision(body, null));
        assertEquals(List.of(boat), w.collisionBoxes(body, null));
        Box beside = new Box(1.5, 0, 1.5, 2.1, 1.8, 2.1);
        assertTrue(w.noCollision(beside, null));
        assertEquals(List.of(), w.collisionBoxes(beside, null));
        assertEquals(List.of(0, -1, 0), toList(w.nearestTouching(new Box(0.2, -1e-6, 0.2, 0.8, 0.5, 0.8), null, 0.5, 0, 0.5)));
        // a player dropped onto it stands on it
        io.github.svgbml.minepather.core.physics.PlayerSim p = new io.github.svgbml.minepather.core.physics.PlayerSim(w, 0.5, 2, 0.5, 0);
        for (int t = 0; t < 30; t++) p.tick(io.github.svgbml.minepather.core.physics.Inputs.none(0));
        assertEquals(0.5625, p.y, 1e-9);
        assertTrue(p.onGround);
        w.entityBoxes(List.of());
        assertTrue(w.noCollision(body, null));
    }

    private static List<Integer> toList(int[] a) {
        return a == null ? null : List.of(a[0], a[1], a[2]);
    }
}
