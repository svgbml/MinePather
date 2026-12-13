package io.github.svgbml.minepather.core.lab;

import com.google.gson.GsonBuilder;
import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.physics.Box;
import io.github.svgbml.minepather.core.physics.Inputs;
import io.github.svgbml.minepather.core.physics.PlayerSim;
import io.github.svgbml.minepather.core.plan.DeadEnds;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.Plan;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.plan.Planner;
import io.github.svgbml.minepather.core.world.BlockState;
import io.github.svgbml.minepather.core.world.Blocks;
import io.github.svgbml.minepather.core.world.World;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * A test course with one station per jump in docs/PARKOUR_JUMPS.md, each in its own lane along +x.
 * Every station runs along +z: a run-up ending at z = 0, then the obstacle, then a goal block.
 * <pre>
 * gradlew :core:run --args="course write maps"        writes jump-course.json, -stations.json, .mcfunction
 * gradlew :core:run --args="course run [name filter]" plans every station and replays the plan
 * </pre>
 */
public final class JumpCourse {
    static final int Y = 64;       // feet height on the run-up; run-up blocks sit at Y - 1
    static final int LANE = 10;    // blocks between stations along x

    /** One station. Coordinates are absolute. */
    public static final class Station {
        public String id, section, name, expected, notes;
        public double[] start; // x, y, z, yaw
        public int[] goal;
        public int[] bounds;   // planning area: minX, minY, minZ, maxX, maxY, maxZ
        public boolean ignoreFall;
        public int maxFallDamage;

        transient World w;
        transient int ox;

        void set(int x, int y, int z, String spec) { w.set(ox + x, Y + y, z, spec); }

        void fill(int x1, int y1, int z1, int x2, int y2, int z2, String spec) {
            w.fill(ox + x1, Y + y1, z1, ox + x2, Y + y2, z2, spec);
        }

        /** Run-up of n blocks of spec ending at z = -1, starting at its back block. */
        void runUp(int n, String spec, int y) {
            fill(0, y - 1, -n, 0, y - 1, -1, spec);
            start = new double[]{ox + 0.5, Y + y - 1 + top(spec), -n + 0.5, 0};
        }

        void runUp(int n) { runUp(n, "stone", 0); }

        /** Goal on top of the block at (x, y, z), local coordinates. */
        void goalOn(int x, int y, int z) {
            BlockState st = w.get(ox + x, Y + y, z);
            goal = new int[]{ox + x, (int) Math.floor(Y + y + top(st.toString()) + 1e-6), z};
        }

        /** A command block at (x, y, z) saying cmd: with a button or plate next to it, a map trigger (see Trigger). */
        void command(int x, int y, int z, String cmd) {
            set(x, y, z, "command_block[facing=up]");
            commands.add(new MapFile.Command(ox + x, Y + y, z, cmd));
        }

        /**
         * A repeating command block at (x, y, z) that runs cmd by itself every tick: picking players by where they are
         * (a selector's distance or dx/dy/dz), it makes an area (see Trigger).
         */
        void repeating(int x, int y, int z, String cmd) {
            set(x, y, z, "repeating_command_block[facing=up]");
            commands.add(new MapFile.Command(ox + x, Y + y, z, cmd, true));
        }

        /** A pressure plate at (x, y, z), on top of a run-up block, that runs cmd from a command block under that block. */
        void plate(int x, int y, int z, String cmd) {
            set(x, y, z, "stone_pressure_plate");
            command(x, y - 2, z, cmd);
        }

        transient List<MapFile.Command> commands;

        /** Landing block spec at (x, y, z) and the goal on top of it. */
        void land(int x, int y, int z, String spec) {
            set(x, y, z, spec);
            goalOn(x, y, z);
        }
    }

    static double top(String spec) {
        List<Box> boxes = Blocks.collision(new World(), 0, 0, 0, BlockState.parse(spec), null);
        double t = 0;
        for (Box b : boxes) t = Math.max(t, b.y1());
        return t;
    }

    final World world = new World();
    final List<Station> stations = new ArrayList<>();
    /** The command blocks of stations with map triggers. */
    final List<MapFile.Command> commands = new ArrayList<>();

    void add(String section, String id, String name, String expected, String notes, Consumer<Station> build) {
        Station s = new Station();
        s.section = section;
        s.id = String.format(Locale.ROOT, "%02d-%s", stations.size() + 1, id);
        s.name = name;
        s.expected = expected;
        s.notes = notes;
        s.w = world;
        s.commands = commands;
        s.ox = stations.size() * LANE;
        build.accept(s);
        stations.add(s);
    }

    /** Straight jump: run-up, then a landing `gap` blocks past the edge, `dx` to the side, `dy` up. */
    private Consumer<Station> straight(int run, int gap, int dx, int dy, String landing) {
        return s -> {
            s.runUp(run);
            s.land(dx, dy - 1, gap, landing);
        };
    }

    /** A partial block on top of a stone landing block. */
    private Consumer<Station> onTop(int run, int gap, String block) {
        return s -> {
            s.runUp(run);
            s.set(0, -1, gap, "stone");
            s.land(0, 0, gap, block);
        };
    }

    /** Neo: a wall `len` blocks long in the jump line, running off to -x, landing just behind it. */
    private Consumer<Station> neo(int run, int len, int dy, String wall) {
        return s -> {
            s.runUp(run);
            s.fill(-4, 0, 0, 0, 3, len - 1, wall);
            s.land(0, dy - 1, len, "stone");
        };
    }

    /** Ceiling block over the whole run-up at height y (local). */
    private Consumer<Station> ceiling(int run, int gap, String block, int y) {
        return s -> {
            s.runUp(run);
            s.fill(0, y, -run, 0, y, -1, block);
            s.land(0, -1, gap, "stone");
        };
    }

    /** Sprint jump off a ledge `drop` blocks above the landing. */
    private Consumer<Station> drop(int run, int gap, int drop, String landing) {
        return s -> {
            s.runUp(run);
            s.land(0, -1 - drop, gap, landing);
        };
    }

    JumpCourse build() {
        // --- straight jumps
        add("straight", "walk-1", "1-block gap", "easy", "Walk or sprint jump.", straight(3, 1, 0, 0, "stone"));
        add("straight", "2b", "2-block gap", "easy", "", straight(3, 2, 0, 0, "stone"));
        add("straight", "3b-standing", "3-block gap, no run-up", "easy", "Measured 100% slack.", straight(1, 3, 0, 0, "stone"));
        add("straight", "3b", "3-block gap", "easy", "", straight(3, 3, 0, 0, "stone"));
        add("straight", "4b", "4-block gap (quad)", "hard", "Edge jump only, 22% slack.", straight(3, 4, 0, 0, "stone"));
        add("straight", "4b-1bm", "4-block gap, backwalled 1-block run-up", "very hard",
                "Backwall right behind the run-up block.", s -> {
                    s.runUp(1);
                    s.fill(-1, 0, -2, 1, 2, -2, "stone");
                    s.land(0, -1, 4, "stone");
                });
        add("straight", "5b", "5-block gap", "impossible", "Control: not reachable on flat ground without ice.", straight(10, 5, 0, 0, "stone"));
        add("straight", "step-up", "Jump up one block", "easy", "", s -> {
            s.runUp(3);
            s.set(0, 0, 0, "stone");
            s.goalOn(0, 0, 0);
        });
        add("straight", "2+1", "2-block gap, one up", "easy", "", straight(3, 2, 0, 1, "stone"));
        add("straight", "3+1", "3-block gap, one up", "hard", "33-56% slack.", straight(3, 3, 0, 1, "stone"));
        add("straight", "3+0.5", "3-block gap onto a slab", "normal", "", straight(3, 3, 0, 1, "stone_slab[type=bottom]"));
        add("straight", "4-1", "4-block gap, one down", "easy", "100% with 2+ run-up.", straight(3, 4, 0, -1, "stone"));
        add("straight", "5-2", "5-block gap, two down", "very hard", "11-15% slack.", straight(3, 5, 0, -2, "stone"));
        add("straight", "3x1", "Diagonal 3x1", "normal", "", straight(3, 3, 1, 0, "stone"));
        add("straight", "2x2", "Diagonal 2x2", "normal", "", straight(3, 2, 2, 0, "stone"));
        add("straight", "chain", "Three 3-block jumps in a row", "easy", "", s -> {
            s.runUp(3);
            s.set(0, -1, 3, "stone");
            s.set(0, -1, 7, "stone");
            s.land(0, -1, 11, "stone");
        });

        // --- ceilings
        add("ceiling", "hh", "Headhitter (2-block ceiling), 3-block gap", "very hard", "One jump tick.", ceiling(4, 3, "stone", 2));
        add("ceiling", "tdhh", "Trapdoor headhitter (1.8125 ceiling), 2-block gap", "very hard", "",
                ceiling(4, 2, "oak_trapdoor[half=top]", 1));
        add("ceiling", "slab-ceiling", "2.5-block ceiling (top slab), 3-block gap", "normal", "",
                ceiling(4, 3, "stone_slab[type=top]", 2));
        add("ceiling", "stair-back", "Upside-down stair, step at the back, 3-block gap", "normal",
                "Edge half open: plays like the 2.5-block ceiling.", ceiling(4, 3, "stone_stairs[facing=north,half=top]", 2));
        add("ceiling", "stair-front", "Upside-down stair, step at the front, 3-block gap", "very hard",
                "Step over the edge: plays like a headhitter.", ceiling(4, 3, "stone_stairs[facing=south,half=top]", 2));
        add("ceiling", "hh-momentum", "Headhitter run-up of 8, then a 4-block gap", "hard", "Repeated hops under the ceiling.",
                ceiling(8, 4, "stone", 2));

        // --- neos
        add("neo", "neo-1", "1-block neo", "very hard", "Needs mid-air turns; the current moves can't do them.", neo(3, 1, 0, "stone"));
        add("neo", "neo-2", "Double neo", "very hard", "", neo(3, 2, 0, "stone"));
        add("neo", "neo-3", "Triple neo", "very hard", "Wiki: like a 4.2+0.25 straight jump.", neo(5, 3, 0, "stone"));
        add("neo", "neup", "1-block neo landing one up", "very hard", "", neo(3, 1, 1, "stone"));
        add("neo", "pane-neo", "1-block neo around a glass-pane wall", "very hard", "Thin wall, shorter detour.", s -> {
            s.runUp(3);
            s.fill(-4, 0, 0, 0, 3, 0, "glass_pane");
            s.land(0, -1, 1, "stone");
        });

        // --- thin and odd landings
        add("landing", "fence-up", "Onto a fence, 2-block gap, +0.5", "normal", "", straight(3, 2, 0, 0, "oak_fence"));
        add("landing", "fence-line", "Run along a fence line, 2-block gap to a fence", "normal", "", s -> {
            s.runUp(4, "oak_fence", 1);
            s.land(0, 0, 2, "oak_fence");
        });
        add("landing", "wall", "Onto a cobblestone wall, 2-block gap, +0.5", "normal", "", straight(3, 2, 0, 0, "cobblestone_wall"));
        add("landing", "pane", "Onto a glass pane, 2-block gap", "normal", "83-96% slack in line.", straight(3, 2, 0, 0, "glass_pane"));
        add("landing", "pane-line", "Run along a pane line, 2-block gap to a pane", "hard", "", s -> {
            s.runUp(4, "glass_pane", 1);
            s.land(0, 0, 2, "glass_pane");
        });
        add("landing", "bars", "Onto iron bars, 3-block gap", "normal", "", straight(3, 3, 0, 0, "iron_bars"));
        add("landing", "chain-block", "Onto a chain, 2-block gap", "normal", "", straight(3, 2, 0, 0, "chain[axis=y]"));
        add("landing", "end-rod", "Onto an end rod, 2-block gap, +1", "hard", "", onTop(3, 2, "end_rod[facing=up]"));
        add("landing", "trapdoor", "Onto a closed trapdoor, 3-block gap", "easy", "", onTop(3, 3, "oak_trapdoor[half=bottom]"));
        add("landing", "slab", "Onto a slab on a block, 2-block gap, +0.5", "easy", "", onTop(3, 2, "stone_slab[type=bottom]"));
        add("landing", "too-high", "Onto a slab on two blocks, 1-block gap, +1.5", "impossible", "Control: higher than a jump.", s -> {
            s.runUp(3);
            s.fill(0, -1, 1, 0, 0, 1, "stone");
            s.land(0, 1, 1, "stone_slab[type=bottom]");
        });
        add("landing", "stairs", "Onto stairs, 3-block gap", "normal", "", straight(3, 3, 0, 1, "stone_stairs[facing=north]"));
        add("landing", "carpet", "Onto a carpet, 3-block gap", "easy", "", onTop(3, 3, "white_carpet"));
        add("landing", "snow-4", "Onto 4 snow layers, 3-block gap", "easy", "", onTop(3, 3, "snow[layers=4]"));
        add("landing", "snow-1", "Onto 1 snow layer (no hitbox), 3-block gap", "easy", "Lands on the block under it.",
                onTop(3, 3, "snow[layers=1]"));
        add("landing", "snow-8", "Onto 8 snow layers, 2-block gap", "normal", "", onTop(3, 2, "snow[layers=8]"));
        add("landing", "head", "Onto a mob head, 2-block gap", "hard", "", onTop(3, 2, "skeleton_skull"));
        add("landing", "lantern", "Onto a lantern, 2-block gap", "hard", "", onTop(3, 2, "lantern"));
        add("landing", "flower-pot", "Onto a flower pot, 2-block gap", "hard", "", onTop(3, 2, "flower_pot"));
        add("landing", "candle", "Onto a single candle, 1-block gap", "very hard", "2 pixels wide.", onTop(3, 1, "candle[candles=1]"));
        add("landing", "bed", "Onto a bed, 3-block gap", "easy", "Beds bounce you a little.", s -> {
            s.runUp(3);
            s.fill(0, -1, 3, 0, -1, 4, "stone");
            s.set(0, 0, 4, "red_bed[facing=south,part=head]");
            s.land(0, 0, 3, "red_bed[facing=south,part=foot]");
        });

        // --- climbing
        add("climb", "ladder-jump", "Jump onto a ladder and climb to the top", "normal", "Sneak on arrival is not in the moves yet.", s -> {
            s.runUp(3);
            s.fill(0, -1, 3, 0, 2, 3, "stone");
            s.fill(0, 0, 2, 0, 2, 2, "ladder[facing=north]");
            s.goalOn(0, 2, 3);
        });
        add("climb", "vine-jump", "Jump onto vines and climb to the top", "normal", "", s -> {
            s.runUp(3);
            s.fill(0, -1, 3, 0, 2, 3, "stone");
            s.fill(0, 0, 2, 0, 2, 2, "vine[south=true]");
            s.goalOn(0, 2, 3);
        });
        add("climb", "ladder", "Climb a ladder from the ground", "easy", "", s -> {
            s.runUp(3);
            s.fill(0, -1, 1, 0, 3, 1, "stone");
            s.fill(0, 0, 0, 0, 3, 0, "ladder[facing=north]");
            s.set(0, -1, 0, "stone");
            s.goalOn(0, 3, 1);
        });
        add("climb", "glowstone-spiral", "Climb a spiral of single blocks, each step a pocket walled on three sides", "normal",
                "Ascend 38: the 1-up steps go in diagonally past a corner.", s -> {
            s.runUp(3);
            s.fill(-1, -1, 0, 1, -1, 3, "stone");
            int[][] spiral = {{0, 0, 2}, {0, 1, 1}, {-1, 1, 2}, {0, 1, 3}, {-1, 2, 2}, {-1, 3, 1}, {-2, 3, 2}, {-1, 3, 3}};
            for (int[] b : spiral) s.set(b[0], b[1], b[2], "glowstone");
            s.fill(-3, 4, -2, -2, 4, 3, "glowstone");
            s.goalOn(-3, 4, -2);
        });
        add("climb", "scaffolding", "Climb a scaffolding tower", "easy", "", s -> {
            s.runUp(3);
            s.fill(0, 0, 0, 0, 3, 0, "scaffolding");
            s.set(0, -1, 0, "stone");
            s.land(0, 3, 1, "stone");
        });

        // --- bounces and soft landings
        add("bounce", "slime", "Drop 4 onto slime and bounce onto a +1 block", "unknown", "", s -> {
            s.runUp(3, "stone", 4);
            s.fill(0, -1, 1, 0, -1, 3, "slime_block");
            s.land(0, 0, 6, "stone");
        });
        add("bounce", "water-drop", "Jump off a 20-block ledge into water and swim out", "easy", "Water cancels fall damage.", s -> {
            s.runUp(3, "stone", 20);
            s.fill(-1, -3, 1, 1, -3, 5, "stone");
            s.fill(-2, -3, 0, 2, -1, 5, "stone");
            s.fill(-1, -2, 1, 1, -1, 4, "water");
            s.land(0, -1, 5, "stone");
        });
        add("bounce", "water-drop-100", "Walk off a 100-block ledge into a small pool", "easy",
                "Ascend's droppers: water takes any fall.", s -> {
            s.runUp(3, "stone", 100);
            s.fill(-1, -3, 1, 1, -3, 5, "stone");
            s.fill(-2, -3, 0, 2, -1, 5, "stone");
            s.fill(-1, -2, 1, 1, -1, 4, "water");
            s.land(0, -1, 5, "stone");
        });
        add("bounce", "slime-pit", "Drop 13 onto slime and bounce onto a ledge 5 up across a 1-block gap", "normal",
                "Ascend 40.", s -> {
            s.runUp(3, "stone", 14);
            s.fill(-1, -1, 1, 1, -1, 3, "slime_block");
            s.fill(-1, 4, 5, 1, 4, 7, "stone");
            s.goalOn(0, 4, 6);
        });
        add("bounce", "slime-long-fall", "Fall 74 onto slime 12 out, bounce onto a ledge 16 up and 4 across", "hard",
                "Ascend 42: the bounce gives back the long fall, and its long time in the air carries you across.", s -> {
            s.runUp(3, "stone", 75);
            s.fill(-2, -1, 12, 2, -1, 20, "slime_block");
            s.fill(-2, 15, 24, 2, 15, 28, "stone");
            s.goalOn(0, 15, 26);
            s.ignoreFall = true;
        });
        add("bounce", "hay", "Drop 10 onto a hay bale", "normal", "Hay cuts fall damage to 20%; allowed 3 hearts.", s -> {
            s.runUp(3, "stone", 10);
            s.land(0, -1, 2, "hay_block");
            s.maxFallDamage = 6;
        });
        add("bounce", "cobweb", "Drop 10 into a cobweb", "normal", "Cobweb stops the fall.", s -> {
            s.runUp(3, "stone", 10);
            s.set(0, -1, 2, "stone");
            s.set(0, 0, 2, "cobweb");
            s.goal = new int[]{s.ox, Y, 2};
        });

        // --- floors
        add("floor", "ice-5b", "5-block gap after a packed-ice run-up", "unknown", "", s -> {
            s.runUp(10, "packed_ice", 0);
            s.land(0, -1, 5, "stone");
        });
        add("floor", "blue-ice-5b", "5-block gap after a blue-ice run-up", "unknown", "", s -> {
            s.runUp(10, "blue_ice", 0);
            s.land(0, -1, 5, "stone");
        });
        add("floor", "soul-sand", "2-block gap after a soul-sand run-up", "normal", "", s -> {
            s.runUp(3, "soul_sand", 0);
            s.land(0, -1, 2, "stone");
        });
        add("floor", "honey", "1-block gap after a honey run-up", "normal", "Honey halves the jump.", s -> {
            s.runUp(3, "honey_block", 0);
            s.land(0, -1, 1, "stone");
        });

        // --- long drops
        add("drop", "6-5", "6-block gap, 5 down", "very hard", "7% slack; 3 HP of fall damage.", s -> {
            drop(5, 6, 5, "stone").accept(s);
            s.ignoreFall = true;
        });
        add("drop", "7-10", "7-block gap, 10 down", "hard", "8 HP of fall damage.", s -> {
            drop(5, 7, 10, "stone").accept(s);
            s.ignoreFall = true;
        });
        add("drop", "9-20", "9-block gap, 20 down", "hard", "18 HP of fall damage.", s -> {
            drop(5, 9, 20, "stone").accept(s);
            s.ignoreFall = true;
        });
        add("drop", "11-30", "11-block gap, 30 down", "very hard", "Deadly without water; fall damage off here.", s -> {
            drop(5, 11, 30, "stone").accept(s);
            s.ignoreFall = true;
        });

        // --- momentum
        add("momentum", "stairs-up", "Run up stairs, then a 3-block gap", "normal", "", s -> {
            s.runUp(4);
            s.set(0, 0, -2, "stone_stairs[facing=south]");
            s.set(0, 0, -1, "stone");
            s.land(0, 0, 3, "stone");
        });
        add("momentum", "backwall-3b", "Backwalled 1-block run-up, 3-block gap", "easy", "", s -> {
            s.runUp(1);
            s.fill(-1, 0, -2, 1, 2, -2, "stone");
            s.land(0, -1, 3, "stone");
        });

        // --- found on a real map (a Christmas parkour, December 2026)
        add("map", "trapdoor-strip", "Onto an open trapdoor against a wall, 2-block gap, +1", "hard",
                "Only the 0.1875 strip of the open trapdoor carries you; the wall behind it stops you sliding off.", s -> {
                    s.runUp(3);
                    s.fill(0, 0, 3, 0, 2, 3, "bookshelf");
                    s.land(0, 0, 2, "oak_trapdoor[facing=north,half=top,open=true]");
                });
        add("map", "strip-jump", "Off an open-trapdoor strip, 1-block gap, +1 onto stairs", "hard",
                "No run-up: you stand on a 0.1875 strip with a wall at your back.", s -> {
                    s.fill(0, -1, -2, 0, 2, -2, "bookshelf");
                    s.set(0, 0, -1, "oak_trapdoor[facing=south,half=top,open=true]");
                    s.start = new double[]{s.ox + 0.5, Y + 1, -0.62, 0};
                    s.land(0, 0, 1, "spruce_stairs[facing=north,half=bottom]");
                });
        add("map", "window-sill", "Onto a window sill under a pane, 2-block gap, +1", "hard",
                "A pane sits over the sill: you can only stand on its front edge with your body sticking out.", s -> {
                    s.runUp(3);
                    s.fill(-2, -1, 3, 2, 4, 3, "stone");
                    s.set(0, 0, 3, "mangrove_stairs[facing=north,half=bottom]");
                    s.fill(0, 1, 3, 0, 3, 3, "black_stained_glass_pane[east=true,west=true]");
                    s.set(0, 4, 3, "mangrove_stairs[facing=north,half=top]");
                    s.goal = new int[]{s.ox, Y + 1, 2};
                });
        add("map", "ladder-top-slab", "Climb a 2-block ladder, then onto a slab half a block above its top", "normal",
                "From the top of the ladder you step or jump onto the slab.", s -> {
                    s.runUp(3);
                    s.fill(0, -1, 0, 0, -1, 1, "stone");
                    s.fill(0, 0, 2, 0, 1, 2, "barrel[facing=up]");
                    s.fill(0, 0, 1, 0, 1, 1, "ladder[facing=north]");
                    s.land(0, 2, 2, "spruce_slab[type=bottom]");
                });
        add("map", "trapdoor-gap", "Drop off a ledge into a 2.6-block-high gap between two iron trapdoors", "hard",
                "You fall against the wall above the gap and can only move in once your head is below it.", s -> {
                    s.runUp(3, "stone", 2);
                    s.fill(-2, -6, 0, 2, -6, 0, "stone"); // a pit too deep to come back from
                    s.fill(-2, -5, 1, 2, -2, 1, "bricks");
                    s.fill(-2, -1, 1, -1, 4, 1, "bricks");
                    s.fill(1, -1, 1, 2, 4, 1, "bricks");
                    s.set(0, -1, 1, "iron_trapdoor[half=bottom]");
                    s.set(0, 1, 1, "iron_trapdoor[half=top]");
                    s.fill(0, 2, 1, 0, 4, 1, "bricks");
                    s.fill(0, -1, 2, 0, 3, 2, "bricks"); // back of the gap
                    s.goal = new int[]{s.ox, Y - 1, 1};
                });
        add("map", "momentum-chain", "3-block gap onto a lone block, then straight on over a 4-block gap", "hard",
                "No run-up on the lone block: the 4-block gap needs the speed of the first jump.", s -> {
                    s.runUp(3);
                    s.set(0, -1, 3, "stone");
                    s.land(0, -1, 8, "stone");
                });
        add("map", "trapdoor-stack", "Open trapdoors stacked on a wall are no ladder", "impossible",
                "Control: standing on one strip puts you inside the trapdoor above it.", s -> {
                    s.runUp(3);
                    s.fill(0, -1, 0, 0, -1, 1, "stone");
                    s.fill(0, 0, 2, 0, 5, 2, "stone");
                    s.fill(0, 0, 1, 0, 4, 1, "oak_trapdoor[facing=north,half=bottom,open=true]");
                    s.goal = new int[]{s.ox, Y + 6, 2};
                });

        add("map", "beam-edge-jump", "Off a 1-wide slab beam sideways onto a stair one up, 2 blocks over", "hard",
                "Run along the beam, turn hard for the last ticks and jump only once you hang over its edge.", s -> {
                    s.fill(0, -1, -8, 0, -1, 0, "smooth_stone_slab[type=bottom]");
                    s.start = new double[]{s.ox + 0.5, Y - 0.5, -7.5, 0};
                    s.fill(-1, 0, 1, 2, 0, 1, "spruce_planks"); // platform edge, 1.5 above the beam
                    s.fill(-1, 1, 1, 2, 1, 1, "dark_oak_fence[east=true,west=true]");
                    s.set(3, 0, 1, "spruce_stairs[facing=south,half=bottom]");
                    s.set(4, 0, 1, "spruce_stairs[facing=south,half=bottom]");
                    s.fill(-1, 0, 2, 4, 0, 3, "spruce_planks");
                    s.goal = new int[]{s.ox + 2, Y + 1, 2};
                });

        // --- more from docs/PARKOUR_JUMPS.md
        add("straight", "4+0.5", "4-block gap onto a slab half a block up, 5-block run-up", "hard",
                "Like a flat jump one tier shorter. With a 3-block run-up it depends on hundredths of a block of start spot.",
                straight(5, 4, 0, 1, "stone_slab[type=bottom]"));
        add("straight", "5-1", "5-block gap, landing one lower, 10-block run-up", "hard",
                "Needs the speed of sprint jumps on the run-up: a 3-block run-up falls 0.26 short.",
                straight(10, 5, 0, -1, "stone"));
        add("straight", "4x2", "Diagonal 4x2", "hard", "", straight(3, 4, 2, 0, "stone"));
        add("straight", "3x3", "Diagonal 3x3", "hard", "", straight(3, 3, 3, 0, "stone"));
        add("ceiling", "3bc", "3-block ceiling, 4-block gap", "hard", "A 3-block ceiling still shortens the jump a little.",
                ceiling(4, 4, "stone", 3));
        add("ceiling", "ice-hh", "Headhitter run on ice, then a 5-block gap", "hard", "Ice keeps the speed between hops.", s -> {
            s.runUp(8, "ice", 0);
            s.fill(0, 2, -8, 0, 2, -1, "stone");
            s.land(0, -1, 5, "stone");
        });
        add("neo", "staircase-neo", "Two neups in a row, like a staircase", "very hard", "", s -> {
            s.runUp(3);
            s.fill(-4, 0, 0, 0, 3, 0, "stone");
            s.set(0, 0, 1, "stone");
            s.fill(-4, 1, 2, 0, 4, 2, "stone");
            s.land(0, 1, 3, "stone");
        });
        add("neo", "gap-neo", "Neo with an air gap before and after the wall", "very hard", "", s -> {
            s.runUp(3);
            s.fill(-4, 0, 1, 0, 3, 1, "stone");
            s.land(0, -1, 3, "stone");
        });
        add("neo", "winged-neo", "Neo with a trapdoor on the wall overhanging the path", "very hard", "You can hit your head on it.", s -> {
            s.runUp(3);
            s.fill(-4, 0, 0, 0, 1, 0, "stone");
            s.set(1, 2, 0, "oak_trapdoor[half=top]");
            s.land(0, -1, 1, "stone");
        });
        add("neo", "slab-neo", "Neo from a full block onto a slab", "very hard", "", s -> {
            s.runUp(3);
            s.fill(-4, 0, 0, 0, 3, 0, "stone");
            s.land(0, -1, 1, "stone_slab[type=bottom]");
        });
        add("neo", "climb-neo", "Neo onto a ladder, then climb it", "very hard", "", s -> {
            s.runUp(3);
            s.fill(-4, 0, 0, 0, 3, 0, "stone");
            s.fill(0, -1, 2, 0, 3, 2, "stone");
            s.fill(0, -1, 1, 0, 3, 1, "ladder[facing=north]");
            s.goalOn(0, 3, 2);
        });
        add("straight", "squeeze", "3-block gap through a 1-wide corridor", "normal", "", s -> {
            s.runUp(3);
            s.fill(-1, 0, -3, -1, 2, 3, "stone");
            s.fill(1, 0, -3, 1, 2, 3, "stone");
            s.land(0, -1, 3, "stone");
        });
        add("landing", "fence-gate", "Onto a closed fence gate, 2-block gap, +0.5", "normal", "1 x 0.25, 1.5 tall.",
                straight(3, 2, 0, 0, "oak_fence_gate[facing=north,open=false]"));
        add("landing", "repeater", "Onto a repeater, 3-block gap", "easy", "0.125 tall.", onTop(3, 3, "repeater"));
        add("landing", "lily-pad", "Onto a lily pad, 3-block gap", "easy", "0.09375 tall.", onTop(3, 3, "lily_pad"));
        add("landing", "anvil", "Onto an anvil, 2-block gap", "normal", "", onTop(3, 2, "anvil[facing=north]"));
        add("landing", "cauldron", "Onto a cauldron rim, 2-block gap", "normal", "Hollow top.", onTop(3, 2, "cauldron"));
        add("landing", "chest", "Onto a chest, 2-block gap", "normal", "0.875 wide and tall.", onTop(3, 2, "chest[facing=north]"));
        add("landing", "enchanting-table", "Onto an enchanting table, 2-block gap", "normal", "0.75 tall.", onTop(3, 2, "enchanting_table"));
        add("landing", "end-portal-frame", "Onto an end portal frame, 2-block gap", "normal", "0.8125 tall.",
                onTop(3, 2, "end_portal_frame[facing=north,eye=false]"));
        add("landing", "cake", "Onto a cake, 2-block gap", "normal", "0.5 tall, inset.", onTop(3, 2, "cake"));
        add("landing", "hopper", "Onto a hopper rim, 2-block gap", "normal", "Hollow top.", onTop(3, 2, "hopper"));
        add("landing", "leaves", "Onto leaves, 3-block gap", "easy", "The bushes case.", straight(3, 3, 0, 0, "oak_leaves"));
        add("landing", "azalea", "Onto an azalea bush, 2-block gap", "normal", "", onTop(3, 2, "azalea"));
        add("climb", "ladder-launch", "Climb a ladder, then jump 3 blocks off its top", "normal", "", s -> {
            s.runUp(3);
            s.fill(0, -1, 1, 0, 3, 1, "stone");
            s.fill(0, 0, 0, 0, 3, 0, "ladder[facing=north]");
            s.set(0, -1, 0, "stone");
            s.land(0, 3, 5, "stone");
        });
        add("climb", "trapdoor-ladder", "A ladder with an open trapdoor on top of it", "normal",
                "The trapdoor counts as climbable.", s -> {
                    s.runUp(3);
                    s.fill(0, -1, 1, 0, 2, 1, "stone");
                    s.fill(0, 0, 0, 0, 1, 0, "ladder[facing=north]");
                    s.set(0, 2, 0, "oak_trapdoor[facing=north,half=bottom,open=true]");
                    s.set(0, -1, 0, "stone");
                    s.goalOn(0, 2, 1);
                });
        add("floor", "slab-on-ice", "Run on slabs laid on ice, then a 5-block gap", "hard",
                "Since 1.15 a slab takes the slipperiness of the ice below it.", s -> {
                    s.fill(0, -2, -8, 0, -2, -1, "ice");
                    s.fill(0, -1, -8, 0, -1, -1, "stone_slab[type=bottom]");
                    s.start = new double[]{s.ox + 0.5, Y - 0.5, -7.5, 0};
                    s.land(0, -2, 5, "stone_slab[type=bottom]");
                });

        // --- map mechanics from Ascend, Doomsday Parkour and Parkour Limbo: buttons and plates wired to command blocks
        add("trigger", "button-teleport", "Press the one button of three that teleports you to an island", "normal",
                "Ascend's tomb: the left button blinds you, the middle one only talks, the right one teleports.", s -> {
                    s.runUp(3);
                    s.fill(-2, -1, -3, 2, -1, 0, "stone");
                    s.fill(-2, 0, 1, 2, 2, 1, "stone"); // the wall the buttons are on, command blocks behind it
                    s.set(-2, 1, 0, "stone_button[face=wall,facing=north]");
                    s.command(-2, 1, 2, "effect give @p minecraft:blindness 3 1");
                    s.set(0, 1, 0, "stone_button[face=wall,facing=north]");
                    s.command(0, 1, 2, "tellraw @p \"Nothing here!\"");
                    s.set(2, 1, 0, "stone_button[face=wall,facing=north]");
                    s.command(2, 1, 2, "tp @p " + (s.ox + 1) + " " + (Y + 9) + " 7");
                    s.fill(-1, 8, 5, 2, 8, 8, "stone");
                    s.goalOn(0, 8, 8);
                });
        add("trigger", "jump-boost-plate", "Step on a jump boost plate, then onto a ledge 3 blocks up", "normal",
                "Ascend and Doomsday hand out jump boost; without it the ledge is too high.", s -> {
                    s.runUp(4);
                    s.plate(0, 0, -2, "effect give @p minecraft:jump_boost 10 2");
                    s.fill(-1, 0, 1, 1, 2, 3, "stone");
                    s.goalOn(0, 2, 2);
                });
        add("trigger", "speed-plate", "Step on a speed plate, then a 5-block gap", "hard",
                "Doomsday gives speed for whole stages; a 5-block gap is too far without it.", s -> {
                    s.runUp(8);
                    s.plate(0, 0, -8, "effect give @p minecraft:speed 10 2");
                    s.land(0, -1, 5, "stone");
                });
        add("trigger", "blind-2b", "Blinded on the run-up (no sprinting), then a 2-block gap", "normal",
                "Blindness stops you starting a sprint (one you're already in carries on, in 1.20.1 as here); a walking jump clears two.", s -> {
                    s.runUp(4);
                    s.plate(0, 0, -4, "effect give @p minecraft:blindness 10 0");
                    s.land(0, -1, 2, "stone");
                });

        add("trigger", "levitation-plate", "Step on a levitation plate and float up beside a 5-block wall onto it", "hard",
                "Levitation pulls you up instead of gravity while it lasts; then you fall back onto the top.", s -> {
                    s.runUp(4);
                    s.plate(0, 0, -2, "effect give @p minecraft:levitation 3 2");
                    s.fill(-1, 0, 0, 1, 4, 2, "stone");
                    s.goalOn(0, 4, 1);
                });
        add("trigger", "slow-falling-5b", "Step on a slow falling plate, then a 5-block gap", "hard",
                "Slow falling: an eighth of gravity on the way down, so a sprint jump glides about 1.4 blocks further (5b is a control without it).", s -> {
                    s.runUp(10);
                    s.plate(0, 0, -10, "effect give @p minecraft:slow_falling 10 0");
                    s.land(0, -1, 5, "stone");
                });
        add("trigger", "button-distance", "A teleport button that only picks a player within 2.6 blocks of its command block", "normal",
                "tp @p[distance=..2.6]: from the back of the button's reach the button clicks and nothing happens.", s -> {
                    s.runUp(3);
                    s.fill(-1, -1, -3, 1, -1, 0, "stone");
                    s.fill(-1, 0, 1, 1, 2, 1, "stone");
                    s.set(0, 1, 0, "stone_button[face=wall,facing=north]");
                    s.command(0, 1, 2, "tp @p[distance=..2.6] " + (s.ox + 1) + " " + (Y + 9) + " 7");
                    s.fill(-1, 8, 5, 2, 8, 8, "stone");
                    s.goalOn(0, 8, 8);
                });
        add("trigger", "zone-teleport", "Walk into a spot a repeating command block watches (dx/dy/dz): it teleports you to an island", "normal",
                "execute as @a[x=..,dx=0,dy=1,dz=0] run tp @s ...: a map's always-on area check instead of a button.", s -> {
                    s.runUp(6);
                    s.repeating(1, -3, -6, "execute as @a[x=" + s.ox + ",y=" + Y + ",z=-2,dx=0,dy=1,dz=0] run tp @s "
                            + (s.ox + 1) + " " + (Y + 9) + " 7");
                    s.fill(-1, 8, 5, 2, 8, 8, "stone");
                    s.goalOn(0, 8, 8);
                });
        add("trigger", "zone-jump-boost", "Stand by a command block under the floor (distance=..2) for jump boost, then a ledge 3 up", "normal",
                "effect give @p[distance=..2] from a repeating block: only near it, unlike a plate's whole-map reach.", s -> {
                    s.runUp(5);
                    s.repeating(0, -2, -4, "effect give @p[distance=..2] minecraft:jump_boost 10 2");
                    s.fill(-1, 0, 1, 1, 2, 3, "stone");
                    s.goalOn(0, 2, 2);
                });

        MapFile.addTriggers(world, commands);
        resolveConnections();
        for (Station s : stations) s.bounds = areaOf(s);
        return this;
    }

    /**
     * Saves fence, pane and wall connections as explicit states. /setblock doesn't connect a block to the
     * ones placed before it, so without this the real-world build would differ from the map.
     */
    void resolveConnections() {
        Map<Long, BlockState> fixed = new java.util.HashMap<>();
        for (Map.Entry<Long, BlockState> e : world.blocks().entrySet()) {
            BlockState st = e.getValue();
            String n = st.name;
            boolean fence = Blocks.isFence(n), pane = Blocks.isPane(n), wall = Blocks.isWall(n);
            if (!(fence || pane || wall) || st.props.containsKey("north")) continue;
            int x = World.keyX(e.getKey()), y = World.keyY(e.getKey()), z = World.keyZ(e.getKey());
            Map<String, String> props = new java.util.LinkedHashMap<>(st.props);
            boolean[] on = new boolean[4];
            String[] dirs = {"north", "east", "south", "west"};
            int[][] off = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
            for (int i = 0; i < 4; i++) {
                BlockState nb = world.get(x + off[i][0], y, z + off[i][1]);
                if (nb == null) continue;
                boolean full = Blocks.collision(world, x + off[i][0], y, z + off[i][1], nb, null).equals(Blocks.FULL);
                on[i] = full || (fence ? Blocks.isFence(nb.name) : Blocks.isPane(nb.name) || Blocks.isWall(nb.name));
                }
            for (int i = 0; i < 4; i++) props.put(dirs[i], wall ? (on[i] ? "low" : "none") : String.valueOf(on[i]));
            if (wall) props.put("up", String.valueOf(!((on[0] && on[2] && !on[1] && !on[3]) || (on[1] && on[3] && !on[0] && !on[2]))));
            fixed.put(e.getKey(), new BlockState(n, props, null));
        }
        fixed.forEach((k, st) -> world.set(World.keyX(k), World.keyY(k), World.keyZ(k), st));
    }

    /** The blocks of one lane, plus room around them. */
    int[] areaOf(Station s) {
        int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (Map.Entry<Long, BlockState> e : world.blocks().entrySet()) {
            int x = World.keyX(e.getKey());
            if (x < s.ox - LANE / 2 || x >= s.ox + LANE / 2) continue;
            int y = World.keyY(e.getKey()), z = World.keyZ(e.getKey());
            b[0] = Math.min(b[0], x); b[1] = Math.min(b[1], y); b[2] = Math.min(b[2], z);
            b[3] = Math.max(b[3], x); b[4] = Math.max(b[4], y); b[5] = Math.max(b[5], z);
        }
        return new int[]{b[0] - 2, b[1] - 2, b[2] - 2, b[3] + 2, b[4] + 3, b[5] + 2};
    }

    void write(Path dir) throws IOException {
        Files.createDirectories(dir);
        int[] b = world.bounds();
        MapFile m = MapFile.of(world, b[0], b[1], b[2], b[3], b[4], b[5]);
        Station first = stations.get(0);
        m.player = first.start;
        m.goal = first.goal;
        m.commands = commands;
        m.write(dir.resolve("jump-course.json"));
        Files.writeString(dir.resolve("jump-course-stations.json"),
                new GsonBuilder().setPrettyPrinting().create().toJson(stations));

        // build it in a real world: full blocks first, so attached blocks (ladders, vines, lanterns) have support
        List<String> full = new ArrayList<>(), rest = new ArrayList<>();
        for (Map.Entry<Long, BlockState> e : world.blocks().entrySet()) {
            long k = e.getKey();
            String cmd = String.format(Locale.ROOT, "setblock %d %d %d %s", World.keyX(k), World.keyY(k), World.keyZ(k),
                    mc(e.getValue()));
            for (MapFile.Command c : commands)
                if (World.key(c.x, c.y, c.z) == k)
                    cmd += "{Command:\"" + c.command.replace("\\", "\\\\").replace("\"", "\\\"") + "\"" + (c.running ? ",auto:1b" : "") + "}";
            (Blocks.collision(world, World.keyX(k), World.keyY(k), World.keyZ(k), e.getValue(), null).equals(Blocks.FULL)
                    ? full : rest).add(cmd);
        }
        List<String> lines = new ArrayList<>();
        lines.add("# MinePather jump course: " + stations.size() + " stations. Station list: jump-course-stations.json");
        lines.addAll(full);
        lines.addAll(rest);
        Files.write(dir.resolve("jump_course.mcfunction"), lines);
    }

    private static String mc(BlockState st) {
        if (st.props.isEmpty()) return "minecraft:" + st.name;
        StringBuilder sb = new StringBuilder("minecraft:" + st.name + "[");
        st.props.forEach((k, v) -> sb.append(k).append('=').append(v).append(','));
        sb.setLength(sb.length() - 1);
        return sb.append(']').toString();
    }

    /** Plans every station (matching the filter) and replays the plan in the physics. */
    void run(String filter, long budgetMs) {
        int solved = 0, tried = 0;
        System.out.printf("%-22s %-10s %-11s %s%n", "station", "expected", "result", "detail");
        for (Station s : stations) {
            if (filter != null && !s.id.contains(filter) && !s.section.equals(filter)) continue;
            tried++;
            PlayerSim p = new PlayerSim(world, s.start[0], s.start[1], s.start[2], (float) s.start[3]);
            Attempt a = attempt(world, s, p, budgetMs);
            if (a.ok) solved++;
            System.out.printf("%-22s %-10s %-11s %s%n", s.id, s.expected, a.ok ? "solved" : "not solved",
                    a.ok ? a.ticks + " ticks, " + a.fallDamage + " fall damage"
                            : a.plan.status() + ", " + a.plan.nodesExpanded() + " nodes");
        }
        System.out.printf("%d of %d stations solved%n", solved, tried);
    }

    record Attempt(boolean ok, Plan plan, int fallDamage, int ticks) {}

    /** Course attempts ignore fall damage: they test whether the jump is made, not what it costs. */
    static final boolean IGNORE_FALL = true;

    /** Plans per attempt at most: a station is one jump, so a few partial plans are plenty. */
    static final int ROUNDS = 5;

    /**
     * Like the mod: plan from p and play the plan; plan on from where a partial plan ends, with the budget left while
     * it plays (or after letting go and standing still when it's too short), up to {@link #ROUNDS} plans; after a
     * "no progress" plan look again the way DeadEnds says.
     */
    static Attempt attempt(World world, Station s, PlayerSim p, long budgetMs) {
        PlanSettings ps = new PlanSettings();
        ps.ignoreFallDamage = s.ignoreFall || IGNORE_FALL;
        ps.maxFallDamagePerJump = s.maxFallDamage;
        ps.timeBudgetMs = budgetMs;
        ps.cpuTimeBudget = true; // the same search however many runs share the computer
        DeadEnds dead = new DeadEnds();
        ps.deadEnds = dead.banned();
        Goal g = new Goal(s.goal[0], s.goal[1], s.goal[2]);
        PlayerSim replay = p.copy();
        Plan plan = null;
        int ticks = 0;
        long budget = budgetMs;
        for (int round = 0; round < ROUNDS; round++) {
            if (budget == 0) ticks = Lab.settle(replay, ticks);
            PlanSettings rs = ps.copy();
            if (budget > 0) rs.timeBudgetMs = budget;
            budget = 0;
            plan = new Planner(world, s.bounds, g, rs, 20).plan(replay.copy());
            if (dead.retry(plan)) {
                round--;
                continue;
            }
            for (Inputs in : plan.inputs()) replay.tick(in);
            ticks += plan.ticks();
            if (plan.complete() || plan.ticks() == 0 || g.reached(replay)) break;
            // in the air the plan stops for good, unless a teleport put you there: the mod plans on from where it lands you
            if (!replay.onGround && !replay.inWater && !plan.status().equals("teleported")) break;
            budget = ps.aheadBudget(plan.ticks());
        }
        boolean ok = g.reached(replay) && (ps.ignoreFallDamage || replay.totalFallDamage <= s.maxFallDamage);
        return new Attempt(ok, plan, replay.totalFallDamage, ticks);
    }

    /**
     * Every station (matching the filter) {@code trials} times, each from a slightly different start spot, spread
     * over the processor's cores; prints the success rate per jump type, why attempts failed, and logs the table to
     * docs/LAB_LOG.md. With {@code earlyStop} a station that fails its first 20 attempts without one success stops there.
     */
    void trials(String filter, long budgetMs, int trials, boolean earlyStop, int threads) throws InterruptedException {
        List<Station> picked = stations.stream()
                .filter(s -> filter == null || s.id.contains(filter) || s.section.equals(filter)).toList();
        int[] attempted = new int[picked.size()], made = new int[picked.size()];
        List<Map<String, Integer>> why = new ArrayList<>();
        for (int k = 0; k < picked.size(); k++) why.add(new java.util.TreeMap<>());
        // the world caches block shapes as it goes, so every thread gets its own copy of the course
        ThreadLocal<World> worlds = ThreadLocal.withInitial(() -> new JumpCourse().build().world);
        if (threads <= 0) threads = Math.max(1, Runtime.getRuntime().availableProcessors() / 2);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(threads);
        // warm-up, not counted: the first searches run before Java has compiled the planner and get far fewer nodes
        System.out.println("warming up...");
        long end = System.currentTimeMillis() + 8000;
        for (int k = 0; System.currentTimeMillis() < end; k = (k + 1) % picked.size()) {
            Station s = picked.get(k);
            attempt(world, s, new PlayerSim(world, s.start[0], s.start[1], s.start[2], (float) s.start[3]), budgetMs);
        }
        System.out.printf("%d stations x %d attempts on %d threads...%n", picked.size(), trials, threads);
        long t0 = System.currentTimeMillis();
        for (int k = 0; k < picked.size(); k++) {
            Station s = picked.get(k);
            int station = k;
            for (double[] start : Trials.starts(world, s.start, trials, s.id.hashCode())) {
                pool.submit(() -> {
                    synchronized (made) {
                        if (earlyStop && attempted[station] >= EARLY_STOP && made[station] == 0) return;
                    }
                    String error = null;
                    Attempt a = null;
                    // the pool keeps what a task throws in a future nobody reads: catch it here, so it counts as failed
                    try {
                        World w = worlds.get();
                        a = attempt(w, s, new PlayerSim(w, start[0], start[1], start[2], (float) start[3]), budgetMs);
                    } catch (RuntimeException | Error e) {
                        error = "threw " + e.getClass().getSimpleName();
                        synchronized (System.out) {
                            System.out.println("  " + s.id + " from " + java.util.Arrays.toString(start) + ": " + e);
                            e.printStackTrace(System.out);
                        }
                    }
                    synchronized (made) {
                        attempted[station]++;
                        if (a != null && a.ok) made[station]++;
                        else why.get(station).merge(a == null ? error : failure(a), 1, Integer::sum);
                    }
                });
            }
        }
        pool.shutdown();
        pool.awaitTermination(1, java.util.concurrent.TimeUnit.DAYS);
        List<Trials.Row> rows = new ArrayList<>();
        for (int k = 0; k < picked.size(); k++) {
            Station s = picked.get(k);
            rows.add(new Trials.Row(s.id, attempted[k], made[k], s.expected.equals("impossible")));
        }
        System.out.printf("%nwhy attempts failed (%.0f s):%n", (System.currentTimeMillis() - t0) / 1000.0);
        for (int k = 0; k < picked.size(); k++)
            if (!why.get(k).isEmpty()) System.out.println("  " + picked.get(k).id + ": " + why.get(k));
        Trials.report(String.format(Locale.ROOT, "jump course%s, %d attempts per jump%s, budget %d ms",
                filter == null ? "" : " (" + filter + ")", trials,
                earlyStop ? " (fewer when the first " + EARLY_STOP + " all failed)" : "", budgetMs)
                + (IGNORE_FALL ? ", fall damage ignored" : ""), rows);
    }

    /** A station stops after this many attempts in a row without a success, with early stop on. */
    static final int EARLY_STOP = 20;

    /** Short reason for a failed attempt: the last plan's status, without its numbers. */
    static String failure(Attempt a) {
        String st = a.plan == null ? "no plan" : a.plan.status();
        if (a.plan != null && a.plan.complete()) st = a.fallDamage > 0 ? "found, but fall damage" : "found, but missed in replay";
        return st.replaceAll(" ?\\(.*\\)", "").trim();
    }

    /**
     * Planner-free check: tries sprinting straight at the goal, jumping at tick t (once or held), and letting go
     * of forward at tick r. Proves a station possible in the physics; a miss proves nothing (turns aren't tried).
     */
    static int[] reachable(World w, Station s) {
        float yaw = (float) Math.toDegrees(Math.atan2(-(s.goal[0] + 0.5 - s.start[0]), s.goal[2] + 0.5 - s.start[2]));
        Goal g = new Goal(s.goal[0], s.goal[1], s.goal[2]);
        for (int t = 0; t <= 60; t++)
            for (int r = t; r <= t + 120; r++)
                for (int held = 0; held < 2; held++) {
                    PlayerSim p = new PlayerSim(w, s.start[0], s.start[1], s.start[2], yaw);
                    for (int i = 0; i < 400; i++) {
                        boolean jump = held == 1 ? i >= t : i == t;
                        p.tick(new Inputs(i < r, false, false, false, jump, false, i < r, false, yaw));
                        if (g.reached(p) && (s.ignoreFall || p.totalFallDamage <= s.maxFallDamage)) return new int[]{t, r, held, i + 1};
                        if (p.y < s.goal[1] - 40) break;
                    }
                }
        return null;
    }

    void check(String filter) {
        System.out.printf("%-22s %-10s %s%n", "station", "expected", "straight-line physics check");
        for (Station s : stations) {
            if (filter != null && !s.id.contains(filter) && !s.section.equals(filter)) continue;
            int[] r = reachable(world, s);
            System.out.printf("%-22s %-10s %s%n", s.id, s.expected, r == null ? "no simple input works"
                    : String.format(Locale.ROOT, "possible: jump%s at tick %d, let go at %d, goal at tick %d",
                    r[2] == 1 ? " held" : "", r[0], r[1], r[3]));
        }
    }

    public static void main(String[] args) throws IOException, InterruptedException {
        JumpCourse c = new JumpCourse().build();
        String cmd = args.length > 0 ? args[0] : "run";
        switch (cmd) {
            case "write" -> {
                Path dir = Path.of(args.length > 1 ? args[1] : "maps");
                c.write(dir);
                System.out.println("wrote " + c.stations.size() + " stations to " + dir.toAbsolutePath());
            }
            case "run" -> {
                String filter = null;
                int trials = 0;
                boolean earlyStop = false;
                long budget = 2000;
                int threads = 0;
                for (int i = 1; i < args.length; i++) {
                    if (args[i].equals("--trials")) trials = Integer.parseInt(args[++i]);
                    else if (args[i].equals("--early-stop")) earlyStop = true;
                    else if (args[i].equals("--budget")) budget = Long.parseLong(args[++i]);
                    else if (args[i].equals("--threads")) threads = Integer.parseInt(args[++i]);
                    else filter = args[i];
                }
                if (trials > 0) c.trials(filter, budget, trials, earlyStop, threads);
                else c.run(filter, budget);
            }
            case "check" -> c.check(args.length > 1 ? args[1] : null);
            default -> {
                System.out.println("usage: course write [dir] | course run [filter] [--trials N [--early-stop] [--threads N]] | course check [filter]");
                System.exit(2);
            }
        }
    }
}
