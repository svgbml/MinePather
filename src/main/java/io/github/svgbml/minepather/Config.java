package io.github.svgbml.minepather;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.svgbml.minepather.core.io.CheckpointSets;
import io.github.svgbml.minepather.core.io.KnownPortals;
import io.github.svgbml.minepather.core.io.MapNotes;
import io.github.svgbml.minepather.core.io.Profiles;
import io.github.svgbml.minepather.core.io.SettingsMap;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.view.Looks;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * Settings and checkpoints kept between game starts, in .minecraft/config/minepather.json. Checkpoints belong to a
 * world: a singleplayer save (by its folder name) or a server (by its address), and joining one brings back its own.
 * The file is written within a second of any change, whatever made it (a command, a button, a slider); keys are
 * kept by Minecraft itself, in its options.
 */
final class Config {
    private Config() {
    }

    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("minepather.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    /** Checkpoints of every world seen, by {@link #world}; the current world's are put in when saving. */
    private static JsonObject checkpoints = new JsonObject();
    /** Blocks found by #find hunts, by world and dimension ({@link #world} | dimension), as [x, y, z] lists. */
    private static JsonObject found = new JsonObject();
    /** The settings profiles, the profile of each world, and the settings from before a world's profile loaded. */
    static Profiles profiles = Profiles.read(new JsonObject());
    /** Named checkpoint lists, per world. */
    static CheckpointSets sets = CheckpointSets.read(new JsonObject());
    /** Nether portals seen and walked through, per world. */
    static KnownPortals portals = KnownPortals.read(new JsonObject());
    /** Map notes, per world and dimension. */
    static MapNotes notes = MapNotes.read(new JsonObject());
    /** The world the driver's checkpoints belong to, or null before the first one is joined. */
    private static String world;
    /** The file as last read or written: written again only when this changes. */
    private static String saved = "";
    private static int ticks;

    /** Reads the file, at game start. A missing or broken file leaves the defaults. */
    static void load() {
        try {
            if (!Files.exists(FILE)) return;
            saved = Files.readString(FILE);
            JsonObject o = GSON.fromJson(saved, JsonObject.class);
            if (o == null) return;
            apply(o);
            profiles = Profiles.read(o);
            sets = CheckpointSets.read(o);
            portals = KnownPortals.read(o);
            notes = MapNotes.read(o);
            if (o.has("checkpoints") && o.get("checkpoints").isJsonObject()) checkpoints = o.getAsJsonObject("checkpoints");
            if (o.has("found") && o.get("found").isJsonObject()) found = o.getAsJsonObject("found");
        } catch (Exception e) {
            // a file edited by hand into something unreadable: keep the defaults, and write a good one on the next change
        }
    }

    /**
     * Sets the settings in {@code o}: the file at game start, or a profile. Every key {@code o} lacks, or that doesn't
     * read, keeps the value in use, so a profile saved before a setting existed leaves that setting alone.
     */
    static void apply(JsonObject o) {
        Driver d = MinePatherClient.DRIVER;
        d.settings.difficulty = number(o, "difficulty", d.settings.difficulty);
        d.settings.ignoreFallDamage = flag(o, "ignoreFall", d.settings.ignoreFallDamage);
        for (MinePatherClient.Toggle t : MinePatherClient.TOGGLES) t.set().accept(d.settings, flag(o, t.name(), t.get().test(d.settings)));
        d.settings.maxFallDamagePerJump = number(o, "fallDamage", d.settings.maxFallDamagePerJump);
        d.settings.minHealth = number(o, "minHealth", d.settings.minHealth);
        if (flag(o, "barriers", Barriers.on) != Barriers.on) Barriers.toggle();
        Zoom.start = Math.max(1, Math.min(20, real(o, "zoom", Zoom.start)));
        Zoom.smooth = flag(o, "smoothZoom", Zoom.smooth);
        Freecam.startSpeed = Math.max(1, Math.min(50, number(o, "freecamSpeed", Freecam.startSpeed)));
        FreecamClicks.on = flag(o, "freecamClicks", FreecamClicks.on);
        MinePatherClient.exportRadius = number(o, "exportRadius", MinePatherClient.exportRadius);
        PathRender.byDifficulty = flag(o, "colourByDifficulty", PathRender.byDifficulty);
        Coach.on = flag(o, "coach", Coach.on);
        BuilderAssist.on = flag(o, "builder", BuilderAssist.on);
        Trials.ghostOn = flag(o, "trialGhost", Trials.ghostOn);
        PathRender.showRoute = flag(o, "showRoute", PathRender.showRoute);
        // a file from before the HUD switches has no "hud": every part keeps the value in use
        JsonObject hud = o.has("hud") && o.get("hud").isJsonObject() ? o.getAsJsonObject("hud") : new JsonObject();
        for (Hud.Part p : Hud.PARTS) Hud.set(p.name(), flag(hud, p.name(), Hud.on(p.name())));
        // a file from before the looks has no "looks"; a value that doesn't read keeps the one in use
        JsonObject looks = o.has("looks") && o.get("looks").isJsonObject() ? o.getAsJsonObject("looks") : new JsonObject();
        Looks l = PathRender.looks;
        // 0.6.0 saved "trail": true as its default; from 0.6.1 the trail is off unless chosen again, so a file
        // from before "beam" existed keeps the new default
        boolean beforeBeam = !looks.has("beam");
        for (String n : Looks.NAMES) {
            if (beforeBeam && n.equals("trail")) continue;
            JsonElement e = looks.get(n);
            if (e == null || !e.isJsonPrimitive()) continue;
            try {
                l = l.with(n, e.getAsString());
            } catch (IllegalArgumentException bad) {
                // keep the one in use
            }
        }
        // before 0.8.1 "lights" switched the structure voids' boxes too: a file without "voids" keeps them together
        if (!looks.has("voids") && looks.has("lights")) l = l.with("voids", l.get("lights"));
        PathRender.looks = l;
    }

    /** Every tick: swaps in the checkpoints of a world just joined, and once a second saves what changed. */
    static void tick(Minecraft mc) {
        String w = world(mc);
        Driver d = MinePatherClient.DRIVER;
        if (w != null && !w.equals(world)) {
            if (world != null) checkpoints.add(world, list(d.checkpoints));
            world = w;
            d.checkpoints.clear();
            JsonElement a = checkpoints.get(w);
            if (a != null && a.isJsonArray())
                for (JsonElement e : a.getAsJsonArray()) {
                    JsonArray p = e.getAsJsonArray();
                    d.checkpoints.add(new Goal.Block(p.get(0).getAsInt(), p.get(1).getAsInt(), p.get(2).getAsInt()));
                }
            enterProfile(w);
            Screens.Keys.warnClashes(mc);
        }
        if (++ticks < 20) return;
        ticks = 0;
        String text = GSON.toJson(current());
        if (text.equals(saved)) return;
        saved = text;
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, text);
        } catch (Exception e) {
            // settings that can't be saved still work for this session
        }
    }

    /** The settings in use, as the file keeps them: everything but the data (checkpoints, finds, profiles, sets). */
    static JsonObject settings() {
        Driver d = MinePatherClient.DRIVER;
        JsonObject o = new JsonObject();
        o.addProperty("difficulty", d.settings.difficulty);
        o.addProperty("ignoreFall", d.settings.ignoreFallDamage);
        for (MinePatherClient.Toggle t : MinePatherClient.TOGGLES) o.addProperty(t.name(), t.get().test(d.settings));
        o.addProperty("fallDamage", d.settings.maxFallDamagePerJump);
        o.addProperty("minHealth", d.settings.minHealth);
        o.addProperty("barriers", Barriers.on);
        o.addProperty("zoom", Zoom.start);
        o.addProperty("smoothZoom", Zoom.smooth);
        o.addProperty("freecamSpeed", Freecam.startSpeed);
        o.addProperty("freecamClicks", FreecamClicks.on);
        o.addProperty("exportRadius", MinePatherClient.exportRadius);
        o.addProperty("colourByDifficulty", PathRender.byDifficulty);
        o.addProperty("coach", Coach.on);
        o.addProperty("builder", BuilderAssist.on);
        o.addProperty("trialGhost", Trials.ghostOn);
        o.addProperty("showRoute", PathRender.showRoute);
        JsonObject hud = new JsonObject();
        for (Hud.Part p : Hud.PARTS) hud.addProperty(p.name(), Hud.on(p.name()));
        o.add("hud", hud);
        JsonObject looks = new JsonObject();
        for (String n : Looks.NAMES) looks.addProperty(n, PathRender.looks.get(n));
        o.add("looks", looks);
        return o;
    }

    /** What the file holds: the settings, then the data. */
    private static JsonObject current() {
        JsonObject o = settings();
        if (world != null) checkpoints.add(world, list(MinePatherClient.DRIVER.checkpoints));
        o.add("checkpoints", checkpoints);
        o.add("found", found);
        profiles.write(o);
        sets.write(o);
        portals.write(o);
        notes.write(o);
        return o;
    }

    /** The blocks #find hunts found at {@code place} (world | dimension), as packed positions (World.key). */
    static List<Long> found(String place) {
        List<Long> out = new java.util.ArrayList<>();
        JsonElement a = found.get(place);
        if (a == null || !a.isJsonArray()) return out;
        for (JsonElement e : a.getAsJsonArray()) {
            JsonArray p = e.getAsJsonArray();
            out.add(io.github.svgbml.minepather.core.world.World.key(p.get(0).getAsInt(), p.get(1).getAsInt(), p.get(2).getAsInt()));
        }
        return out;
    }

    static void setFound(String place, java.util.Collection<Long> keys) {
        if (keys.isEmpty()) {
            found.remove(place);
            return;
        }
        JsonArray a = new JsonArray();
        for (long k : keys) {
            JsonArray p = new JsonArray();
            p.add(io.github.svgbml.minepather.core.world.World.keyX(k));
            p.add(io.github.svgbml.minepather.core.world.World.keyY(k));
            p.add(io.github.svgbml.minepather.core.world.World.keyZ(k));
            a.add(p);
        }
        found.add(place, a);
    }

    /** Loads the profile of the world just joined, or brings back the settings from before one; says which in chat. */
    static void enterProfile(String w) {
        Profiles.Change c = profiles.enter(w, SettingsMap.of(settings()));
        if (c == null) return;
        apply(c.settings().toJson());
        if (c.profile() != null) Messages.chat("profile " + c.profile() + " loaded for this world");
        else Messages.chat("settings from before " + (worldProfile == null ? "the world's profile" : "profile " + worldProfile) + " are back");
        worldProfile = c.profile();
    }

    /** The profile a world loaded, while its settings are in use; null after a restart, when only "before" is kept. */
    private static String worldProfile;

    /** The world the player is in now ({@link #world(Minecraft)}), as the checkpoints know it; null before one. */
    static String world() {
        return world;
    }

    private static JsonArray list(List<Goal.Block> goals) {
        JsonArray a = new JsonArray();
        for (Goal.Block g : goals) {
            JsonArray p = new JsonArray();
            p.add(g.x());
            p.add(g.y());
            p.add(g.z());
            a.add(p);
        }
        return a;
    }

    private static int number(JsonObject o, String key, int otherwise) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsInt() : otherwise;
    }

    private static double real(JsonObject o, String key, double otherwise) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : otherwise;
    }

    private static boolean flag(JsonObject o, String key, boolean otherwise) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean() ? e.getAsBoolean() : otherwise;
    }

    /** The world the player is in: "world:" and the save's folder name, or "server:" and its address; else null. */
    static String world(Minecraft mc) {
        if (mc.level == null) return null;
        String save = saveFolder(mc);
        if (save != null) return "world:" + save;
        var server = mc.getCurrentServer();
        return server == null ? null : "server:" + server.ip.toLowerCase(Locale.ROOT);
    }

    /** The singleplayer save's folder name (under .minecraft/saves), or null on a server. */
    static String saveFolder(Minecraft mc) {
        var sp = mc.getSingleplayerServer();
        if (sp == null) return null;
        Path p = sp.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName();
        return p == null ? null : p.toString();
    }
}
