package io.github.svgbml.minepather.core.physics;

import io.github.svgbml.minepather.core.world.World;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Deterministic tick benchmark: seeded players on seeded worlds with seeded random inputs. Prints a hash over every
 * tick's position, velocity and flags (must not change when the physics is optimised) and the ticks per second.
 * Run: {@code java -cp <test+main classes> io.github.svgbml.minepather.core.physics.TickBench [ticksPerWorld] [reps]}.
 */
public final class TickBench {
    static long h = 1125899906842597L;

    static void mix(long v) {
        h = 31 * h + v;
        h ^= h >>> 29;
    }

    static void mix(double d) {
        mix(Double.doubleToLongBits(d));
    }

    static void hashState(PlayerSim p) {
        mix(p.x); mix(p.y); mix(p.z); mix(p.vx); mix(p.vy); mix(p.vz);
        mix((p.onGround ? 1 : 0) | (p.inWater ? 2 : 0) | (p.horizontalCollision ? 4 : 0));
    }

    /** {world, spots} pairs, built reflectively since Terrain/HardRoutes are package-private in another package. */
    static List<Object[]> worlds() throws Exception {
        Class<?> terrain = Class.forName("io.github.svgbml.minepather.core.plan.Terrain");
        Class<?> hard = Class.forName("io.github.svgbml.minepather.core.plan.HardRoutes");
        Method gen = terrain.getDeclaredMethod("generate", int.class, long.class);
        Method spots = terrain.getDeclaredMethod("spots", World.class, int.class, Random.class, int.class);
        gen.setAccessible(true);
        spots.setAccessible(true);
        List<Object[]> out = new ArrayList<>();
        for (long seed : new long[]{1, 7}) {
            World w = (World) gen.invoke(null, 384, seed);
            @SuppressWarnings("unchecked") List<int[]> sp = (List<int[]>) spots.invoke(null, w, 384, new Random(seed), 64);
            out.add(new Object[]{w, sp});
        }
        // the HardRoutes scenario worlds: players start near the scenario's start, with a little jitter
        Method all = hard.getDeclaredMethod("all");
        all.setAccessible(true);
        Random jr = new Random(99);
        for (Object sc : (List<?>) all.invoke(null)) {
            Method nm = sc.getClass().getDeclaredMethod("name"), wm = sc.getClass().getDeclaredMethod("world"),
                    sm = sc.getClass().getDeclaredMethod("start");
            nm.setAccessible(true);
            wm.setAccessible(true);
            sm.setAccessible(true);
            String name = (String) nm.invoke(sc);
            if (!java.util.Set.of("tunnel-lies", "house-to-roof", "spiral-tower", "switchbacks", "forest-200", "ravine-bridge").contains(name)) continue;
            @SuppressWarnings("unchecked") World w = ((java.util.function.Supplier<World>) wm.invoke(sc)).get();
            double[] st = (double[]) sm.invoke(sc);
            List<int[]> sp = new ArrayList<>();
            for (int i = 0; i < 16; i++) sp.add(new int[]{(int) Math.floor(st[0]) + jr.nextInt(5) - 2, (int) Math.round(st[1]), (int) Math.floor(st[2]) + jr.nextInt(5) - 2});
            out.add(new Object[]{w, sp});
        }
        return out;
    }

    /** A cheap seeded generator (java.util.Random's atomic seed update would be a quarter of the benchmark). */
    static final class Rng {
        private long s;

        Rng(long seed) {
            s = seed * 0x9E3779B97F4A7C15L + 0x632BE59BD9B4E019L;
        }

        int nextInt(int bound) {
            s ^= s << 13;
            s ^= s >>> 7;
            s ^= s << 17;
            return (int) ((s >>> 33) % bound);
        }
    }

    static Inputs randomInput(Rng r, float yaw) {
        int k = r.nextInt(100);
        boolean fwd = k < 85;
        return new Inputs(fwd, r.nextInt(40) == 0, r.nextInt(12) == 0, r.nextInt(12) == 0,
                r.nextInt(5) == 0, r.nextInt(25) == 0, r.nextInt(10) < 7, r.nextInt(60) == 0, yaw);
    }

    @SuppressWarnings("unchecked")
    static long run(List<Object[]> worlds, int ticksPerWorld, boolean time) {
        h = 1125899906842597L;
        long total = 0;
        long t0 = System.nanoTime(), lap = t0;
        int worldNo = 0;
        for (Object[] ws : worlds) {
            World w = (World) ws[0];
            List<int[]> spots = (List<int[]>) ws[1];
            Rng r = new Rng(12345);
            List<PlayerSim> live = new ArrayList<>();
            for (int[] s : spots) {
                float yaw = r.nextInt(8) * 45F;
                live.add(new PlayerSim(w, s[0] + 0.5, s[1], s[2] + 0.5, yaw));
            }
            int done = 0, i = 0;
            float[] yaws = new float[live.size()];
            while (done < ticksPerWorld) {
                int idx = i++ % live.size();
                PlayerSim p = live.get(idx);
                // like the planner: branch a copy, keep it
                PlayerSim q = p.copy();
                float yaw = r.nextInt(6) == 0 ? r.nextInt(16) * 22.5F : yaws[idx];
                yaws[idx] = yaw;
                int burst = 1 + r.nextInt(6);
                for (int b = 0; b < burst; b++) {
                    q.tick(randomInput(r, yaw));
                    hashState(q);
                    done++;
                }
                // reset players that fell out of the world or into the void
                if (q.y < w.minY + 2 || q.y > 400) {
                    int[] s = spots.get(r.nextInt(spots.size()));
                    q = new PlayerSim(w, s[0] + 0.5, s[1], s[2] + 0.5, yaw);
                }
                live.set(idx, q);
            }
            total += done;
            if (time && System.getProperty("perWorld") != null) {
                long now = System.nanoTime();
                System.out.printf("    world %d: %d ticks, %.0f ticks/s%n", worldNo, done, done * 1e9 / (now - lap));
                lap = now;
            }
            worldNo++;
        }
        long ns = System.nanoTime() - t0;
        if (time) System.out.printf("  %d ticks in %.0f ms = %.0f ticks/s%n", total, ns / 1e6, total * 1e9 / ns);
        return total;
    }

    public static void main(String[] args) throws Exception {
        int ticks = args.length > 0 ? Integer.parseInt(args[0]) : 200_000;
        int reps = args.length > 1 ? Integer.parseInt(args[1]) : 5;
        List<Object[]> worlds = worlds();
        long hash = 0;
        for (int i = 0; i < reps; i++) {
            run(worlds, ticks, true);
            if (i > 0 && hash != h) throw new AssertionError("hash differs between runs");
            hash = h;
        }
        System.out.println("HASH " + Long.toHexString(hash));
    }
}
