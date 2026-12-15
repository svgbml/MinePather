package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.KnownCourse;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Course packs (core KnownCourse): parkour maps players saved with #course save, one JSON file each in
 * .minecraft/minepather/courses/; MinePather ships none. Joining a world starts a watch: for a minute, every two
 * seconds, each pack's marker blocks are looked at, and the first pack whose markers all match is offered with a
 * [load] click. Loading one sets its checkpoints and fall rule, and keeps every route search inside its area.
 */
final class Courses {
    /** At most this many packs are read. */
    static final int MAX = 64;
    /** The watch after joining: a try every 40 ticks for 60 s. */
    static final int WATCH_EVERY = 40, WATCH_TICKS = 60 * 20;
    /** The markers #course save picks. */
    static final int MARKERS = 6;
    /** How far round the start #course save looks for markers (and counts how rare each block is), across. */
    static final int MARKER_BOX = 64;

    private Courses() {
    }

    /** The packs read, null until first used (and after #course save). */
    private static List<KnownCourse> packs;
    /** The pack loaded, the world ({@link Config#world(Minecraft)}) and dimension it was loaded in; null when none. */
    static KnownCourse loaded;
    static String loadedIn, loadedDim;
    /** The pack whose markers matched in this world, or null. */
    static KnownCourse recognised;
    private static String world;
    private static ClientLevel level;
    /** Ticks left of the watch after joining; 0 when it is over. */
    private static int watch;

    static Path dir() {
        return MinePatherClient.folder("courses");
    }

    /** Every pack in {@link #dir()}, by file name; a file that doesn't read is skipped with one chat line. */
    static List<KnownCourse> packs() {
        if (packs != null) return packs;
        List<KnownCourse> out = new ArrayList<>();
        List<Path> files = new ArrayList<>();
        if (Files.isDirectory(dir())) {
            try (DirectoryStream<Path> s = Files.newDirectoryStream(dir(), "*.json")) {
                for (Path p : s) files.add(p);
            } catch (IOException e) {
                Messages.chat("can't read the course packs folder: " + e.getMessage());
            }
        }
        files.sort(null);
        for (Path p : files) {
            if (out.size() >= MAX) {
                Messages.chat("more than " + MAX + " course packs: the rest are left out");
                break;
            }
            String id = p.getFileName().toString().replaceFirst("\\.json$", "");
            try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                out.add(KnownCourse.read(r, id));
            } catch (IOException | RuntimeException e) {
                Messages.chat("course pack " + p.getFileName() + " not read: " + e.getMessage());
            }
        }
        packs = out;
        return out;
    }

    /** The pack whose id or name is {@code name} (case ignored), or null. */
    static KnownCourse find(String name) {
        for (KnownCourse k : packs()) if (k.id().equalsIgnoreCase(name)) return k;
        for (KnownCourse k : packs()) if (k.name().equalsIgnoreCase(name)) return k;
        return null;
    }

    /** Whether the loaded pack's area applies here: loaded in this world and dimension. */
    static boolean active(Minecraft mc) {
        return loaded != null && mc.level != null && loadedIn != null && loadedIn.equals(Config.world(mc))
                && Compat.dimension(mc.level).equals(loadedDim);
    }

    /** The box cut to the loaded pack's area while it applies here; unchanged otherwise (or when nothing would be left). */
    static int[] clip(int[] box) {
        Minecraft mc = Minecraft.getInstance();
        if (!active(mc)) return box;
        int[] a = loaded.area();
        int[] out = {Math.max(box[0], a[0]), Math.max(box[1], a[1]), Math.max(box[2], a[2]),
                Math.min(box[3], a[3]), Math.min(box[4], a[4]), Math.min(box[5], a[5])};
        return out[0] > out[3] || out[1] > out[4] || out[2] > out[5] ? box : out;
    }

    /** Whether block (x, y, z) is outside the loaded pack's area, while it applies here. */
    static boolean outside(Minecraft mc, int x, int y, int z) {
        if (!active(mc)) return false;
        int[] a = loaded.area();
        return x < a[0] || y < a[1] || z < a[2] || x > a[3] || y > a[4] || z > a[5];
    }

    /** Every tick: a world change clears the pack and starts the watch; while it runs, the packs are tried. */
    static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            level = null;
            return;
        }
        String w = Config.world(mc);
        if (w != null && !w.equals(world)) {
            world = w;
            loaded = null;
            loadedIn = loadedDim = null;
        }
        if (mc.level != level) {
            level = mc.level;
            recognised = null;
            watch = WATCH_TICKS;
        }
        if (watch <= 0) return;
        if (--watch % WATCH_EVERY != 0 || packs().isEmpty()) return;
        ClientLevel lv = mc.level;
        KnownCourse.Blocks blocks = (x, y, z) -> Compat.loaded(lv, x >> 4, z >> 4)
                ? Compat.blockId(lv.getBlockState(new BlockPos(x, y, z)).getBlock()) : null;
        for (KnownCourse k : packs()) {
            if (!k.matchesAll(blocks)) continue;
            recognised = k;
            watch = 0;
            if (loaded != null && loaded.id().equals(k.id())) return;
            var p = mc.player;
            int n = k.stages().size();
            p.displayClientMessage(Compat.text("[MinePather] this looks like " + k.name() + " (course pack, " + n
                    + (n == 1 ? " stage) " : " stages) ")).append(Compat.runOnClick(Compat.text("[load]"), "/pk course load")), false);
            return;
        }
    }

    /** Loads the pack: its stage goals but the last become the checkpoints, its fall rule is set, and its area applies. */
    static String load(KnownCourse k) {
        Minecraft mc = Minecraft.getInstance();
        Driver d = MinePatherClient.DRIVER;
        d.checkpoints.clear();
        List<KnownCourse.Stage> stages = k.stages();
        for (int i = 0; i < stages.size() - 1; i++) d.checkpoints.add(stages.get(i).goal());
        d.settings.ignoreFallDamage = k.ignoreFall();
        int fall = 0;
        for (KnownCourse.Stage s : stages) fall = Math.max(fall, s.maxFallDamage());
        d.settings.maxFallDamagePerJump = fall;
        loaded = k;
        loadedIn = Config.world(mc);
        loadedDim = mc.level == null ? null : Compat.dimension(mc.level);
        Goal.Block end = finish(k);
        int cps = stages.size() - 1;
        Trials.course(k);
        return "loaded " + k.name() + ": " + cps + (cps == 1 ? " checkpoint" : " checkpoints") + ", the finish at " + end
                + (k.ignoreFall() ? ", falls harmless" : "") + ", planning inside its area; #path course shows the way, #trial times it";
    }

    /** The pack's finish: its last stage's goal. */
    static Goal.Block finish(KnownCourse k) {
        return k.stages().get(k.stages().size() - 1).goal();
    }

    /** #course unload: the area and the pack go; checkpoints and settings stay. */
    static String unload() {
        if (loaded == null) return "no course pack loaded";
        String name = loaded.name();
        loaded = null;
        loadedIn = loadedDim = null;
        return "unloaded " + name + " (its checkpoints and fall rule stay)";
    }

    /** Writes the pack to {@code <dir>/<id>.json} and reads the packs again on next use. */
    static Path save(KnownCourse k) throws IOException {
        Files.createDirectories(dir());
        Path file = dir().resolve(k.id() + ".json");
        try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            k.write(w);
        }
        packs = null;
        return file;
    }

    // ---- checkpoint plates (#checkpoint plates)

    /** How long the plates offered are numbered in the world, in ms; how many the chat line names. */
    static final long PLATES_SHOWN = 30_000;
    static final int PLATES_NAMED = 6;
    /** Round you, without a pack: 64 blocks across and 32 up and down. */
    static final int PLATES_AROUND = 64, PLATES_UP = 32;
    /** The plates of the last offer, in route order, and until when they are numbered; empty when none. */
    static List<Goal.Block> offered = List.of();
    static long offeredUntil;

    /**
     * #checkpoint plates [gold|iron]: the weighted pressure plates of one kind in the loaded pack's area (or round
     * you), in route order from your feet (core Plates); one chat line with an [add], and their numbers for 30 s.
     */
    static String plates(Minecraft mc, String kind) {
        var p = mc.player;
        ClientLevel lv = mc.level;
        int px = Compat.blockX(p), py = Compat.blockY(p), pz = Compat.blockZ(p);
        int[] box = active(mc) ? loaded.area() : new int[]{px - PLATES_AROUND, py - PLATES_UP, pz - PLATES_AROUND,
                px + PLATES_AROUND, py + PLATES_UP, pz + PLATES_AROUND};
        // only the plates go into the copy: each section's palette says whether it has one (as Portals reads them)
        io.github.svgbml.minepather.core.world.World w = new io.github.svgbml.minepather.core.world.World();
        int base = Compat.minY(lv) >> 4;
        for (int cx = box[0] >> 4; cx <= box[3] >> 4; cx++)
            for (int cz = box[2] >> 4; cz <= box[5] >> 4; cz++) {
                if (!Compat.loaded(lv, cx, cz)) continue;
                var sections = lv.getChunk(cx, cz).getSections();
                for (int i = 0; i < sections.length; i++) {
                    var s = sections[i];
                    int sy = base + i;
                    if (s == null || sy << 4 > box[4] || (sy << 4) + 15 < box[1] || !s.maybeHas(st -> isPlate(st.getBlock()))) continue;
                    for (int y = 0; y < 16; y++)
                        for (int z = 0; z < 16; z++)
                            for (int x = 0; x < 16; x++) {
                                var b = s.getBlockState(x, y, z).getBlock();
                                if (isPlate(b)) w.set((cx << 4) + x, (sy << 4) + y, (cz << 4) + z, Compat.blockId(b));
                            }
                }
            }
        String k = kind == null ? null : kind.equals("gold") ? io.github.svgbml.minepather.core.plan.Plates.GOLD
                : io.github.svgbml.minepather.core.plan.Plates.IRON;
        List<Goal.Block> found = io.github.svgbml.minepather.core.plan.Plates.find(w, box, k);
        offered = io.github.svgbml.minepather.core.plan.Plates.order(found, new double[]{p.getX(), p.getY(), p.getZ()});
        String where = active(mc) ? "in " + loaded.name() + "'s area" : "within " + PLATES_AROUND + " blocks";
        if (offered.isEmpty()) {
            offeredUntil = 0;
            return null;
        }
        offeredUntil = System.currentTimeMillis() + PLATES_SHOWN;
        boolean gold = io.github.svgbml.minepather.core.plan.Plates.GOLD.equals(k) || k == null && w.get(
                offered.get(0).x(), offered.get(0).y(), offered.get(0).z()).name.equals(io.github.svgbml.minepather.core.plan.Plates.GOLD);
        StringBuilder b = new StringBuilder("[MinePather] " + offered.size() + (gold ? " gold" : " iron")
                + (offered.size() == 1 ? " plate " : " plates ") + where + ", in route order: ");
        for (int i = 0; i < offered.size(); i++) {
            if (i == PLATES_NAMED) {
                b.append("… ");
                break;
            }
            b.append(offered.get(i)).append(i == offered.size() - 1 ? " " : ", ");
        }
        p.displayClientMessage(Compat.text(b.toString()).append(Compat.runOnClick(Compat.text("[add]"), "/pk checkpoint plates add")), false);
        return "";
    }

    private static boolean isPlate(net.minecraft.world.level.block.Block b) {
        return b == net.minecraft.world.level.block.Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE
                || b == net.minecraft.world.level.block.Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE;
    }

    /** The plates still numbered in the world: the last offer, for 30 s. */
    static List<Goal.Block> shownPlates() {
        return System.currentTimeMillis() < offeredUntil ? offered : List.of();
    }

    /** The names for Tab: the pack ids. */
    static List<String> ids() {
        List<String> out = new ArrayList<>();
        for (KnownCourse k : packs()) out.add(k.id());
        return out;
    }
}
