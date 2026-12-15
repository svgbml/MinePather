package io.github.svgbml.minepather;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.io.WaypointFiles;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.KnownCourse;
import io.github.svgbml.minepather.core.plan.GoalPick;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.view.Looks;
import net.fabricmc.api.ClientModInitializer;
//? if >=1.19 {
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
//?} else {
/*import net.fabricmc.fabric.api.client.command.v1.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v1.FabricClientCommandSource;
*///?}
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.Heightmap;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

//? if >=1.19 {
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;
//?} else {
/*import static net.fabricmc.fabric.api.client.command.v1.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v1.ClientCommandManager.literal;
*///?}

public final class MinePatherClient implements ClientModInitializer {
    static final Driver DRIVER = new Driver();
    /** One thread for the tools' searches (#reach, #path forward), beside the planner's, so the game never waits on them. */
    static final java.util.concurrent.ExecutorService TOOLS = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "MinePather tools");
        t.setDaemon(true);
        return t;
    });

    /** One thread for the checks that prove jumps (#findjump), so a long search never holds up #reach or #canjump. */
    static final java.util.concurrent.ExecutorService CHECKS = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "MinePather checks");
        t.setDaemon(true);
        return t;
    });

    /** Chat messages starting with this run a MinePather command and never reach the server, like Baritone's "#". */
    public static final String PREFIX = "#";
    /** Chunks the K key saves around you; set with the slider in the settings screen. */
    static int exportRadius = 4;
    static KeyMapping menuKey, stopKey, exportKey, pathKey, barrierKey, checkpointKey, removeCheckpointKey, findNextKey;
    /** A screen a command asked for: opened on the next tick, once the chat screen the command came from has closed. */
    private static net.minecraft.client.gui.screens.Screen later;

    /** Opens s on the next tick with no screen open (a command's chat screen closes after the command runs). */
    static void openLater(net.minecraft.client.gui.screens.Screen s) {
        later = s;
    }

    /** A switch for one kind of door or jump the route may use (#toggle, the Toggles screen, the config file). */
    record Toggle(String name, String label, String what, java.util.function.Predicate<PlanSettings> get,
                  java.util.function.BiConsumer<PlanSettings, Boolean> set, String group) {
        /** A toggle of what the route may use (the first group of the Toggles tab). */
        Toggle(String name, String label, String what, java.util.function.Predicate<PlanSettings> get,
               java.util.function.BiConsumer<PlanSettings, Boolean> set) {
            this(name, label, what, get, set, "use");
        }
    }

    static final java.util.List<Toggle> TOGGLES = new java.util.ArrayList<>();
    static {
        TOGGLES.add(new Toggle("doors", "Doors", "let the route go through wooden doors (you open them); off: they count as solid",
                s -> s.useDoors, (s, on) -> s.useDoors = on));
        TOGGLES.add(new Toggle("gates", "Fence gates", "let the route go through fence gates (you open them); off: they count as solid",
                s -> s.useGates, (s, on) -> s.useGates = on));
        TOGGLES.add(new Toggle("trapdoors", "Trapdoors", "let the route climb through wooden trapdoors over a ladder (you open them); off: they count as solid",
                s -> s.useTrapdoors, (s, on) -> s.useTrapdoors = on));
        TOGGLES.add(new Toggle("mobs", "Avoid mobs", "keep 3 blocks from hostile mobs where a detour of up to a second does it",
                s -> s.avoidMobs, (s, on) -> s.avoidMobs = on));
        TOGGLES.add(new Toggle("fencejump", "Fence jumps",
                "jump over fences, walls and fence gates: a jump beside one goes higher, by hand too (off by default; anti-cheats may flag it)",
                s -> s.fenceJump, (s, on) -> s.fenceJump = on));
        // what the route keeps out of
        TOGGLES.add(new Toggle("hazards", "Avoid hazards", "keep out of lava, fire, cactus, berry bushes, wither roses, lit campfires and off magma",
                s -> s.avoidHazards, (s, on) -> s.avoidHazards = on, "avoid"));
        TOGGLES.add(new Toggle("portals", "Avoid portals", "never walk into a nether portal, an end portal or an end gateway",
                s -> s.avoidPortals, (s, on) -> s.avoidPortals = on, "avoid"));
        TOGGLES.add(new Toggle("powdersnow", "Avoid powder snow", "keep out of powder snow, where you sink and freeze (unless you wear leather boots)",
                s -> s.avoidPowderSnow, (s, on) -> s.avoidPowderSnow = on, "avoid"));
        TOGGLES.add(new Toggle("cobwebs", "Avoid cobwebs", "keep out of cobwebs, also to break a fall (off by default)",
                s -> s.avoidCobwebs, (s, on) -> s.avoidCobwebs = on, "avoid"));
        TOGGLES.add(new Toggle("water", "Avoid water", "never swim or land in water, for maps where water sends you back (off by default)",
                s -> s.avoidWater, (s, on) -> s.avoidWater = on, "avoid"));
        TOGGLES.add(new Toggle("traps", "Avoid traps", "keep off tripwire and stone and wooden pressure plates; the weighted ones are checkpoints and stay (off by default)",
                s -> s.avoidTraps, (s, on) -> s.avoidTraps = on, "avoid"));
        TOGGLES.add(new Toggle("sculk", "Avoid sculk", "never step on or into a sculk sensor or shrieker; one in range still hears you walk (off by default)",
                s -> s.avoidSculk, (s, on) -> s.avoidSculk = on, "avoid"));
        TOGGLES.add(new Toggle("crops", "Avoid trampling", "keep off turtle eggs, and never fall onto farmland from more than half a block (off by default)",
                s -> s.avoidCrops, (s, on) -> s.avoidCrops = on, "avoid"));
        // the kinds of jump the route may make
        TOGGLES.add(new Toggle("neos", "Neos", "jump around the end of a wall", s -> s.allowNeos, (s, on) -> s.allowNeos = on, "jumps"));
        TOGGLES.add(new Toggle("headhitters", "Headhitters", "jump with a low ceiling that stops the head",
                s -> s.allowHeadHitters, (s, on) -> s.allowHeadHitters = on, "jumps"));
        TOGGLES.add(new Toggle("airturns", "Mid-air turns", "steer in the air, to jump round a corner or a wall (neos too)",
                s -> s.allowAirTurns, (s, on) -> s.allowAirTurns = on, "jumps"));
        TOGGLES.add(new Toggle("longjumps", "Long jumps", "jump a gap of 4 blocks or more (4b, quads)",
                s -> s.allowLongJumps, (s, on) -> s.allowLongJumps = on, "jumps"));
        TOGGLES.add(new Toggle("momentum", "Momentum jumps", "jump a gap of 4 or more right after a landing, with no run-up",
                s -> s.allowMomentum, (s, on) -> s.allowMomentum = on, "jumps"));
        TOGGLES.add(new Toggle("diagonals", "Diagonal jumps", "jump to a block offset to the side (3x1, 4x2)",
                s -> s.allowDiagonals, (s, on) -> s.allowDiagonals = on, "jumps"));
        TOGGLES.add(new Toggle("upjumps", "Up jumps", "jump across a gap onto a higher block (3+1, 4+0.5); hopping up the block in front stays",
                s -> s.allowUpJumps, (s, on) -> s.allowUpJumps = on, "jumps"));
        TOGGLES.add(new Toggle("tdhh", "Trapdoor headhitters", "jump under a closed trapdoor 1.8125 blocks up (tdhh)",
                s -> s.allowTrapdoorHeadHitters, (s, on) -> s.allowTrapdoorHeadHitters = on, "jumps"));
        TOGGLES.add(new Toggle("slime", "Slime bounces", "fall onto a slime block and bounce on from it",
                s -> s.allowSlime, (s, on) -> s.allowSlime = on, "jumps"));
        TOGGLES.add(new Toggle("ladderjumps", "Ladder jumps", "jump from or onto a ladder or vine; climbing it stays",
                s -> s.allowLadderJumps, (s, on) -> s.allowLadderJumps = on, "jumps"));
        TOGGLES.add(new Toggle("waterjumps", "Water jumps", "jump into water",
                s -> s.allowWaterJumps, (s, on) -> s.allowWaterJumps = on, "jumps"));
        TOGGLES.add(new Toggle("thinlandings", "Thin landings", "land a jump on a fence, a wall or a pane (f2f)",
                s -> s.allowThinLandings, (s, on) -> s.allowThinLandings = on, "jumps"));
    }

    static final String HELP = String.join("\n",
            "Commands (type them in chat as #path ... or /pk path ...):",
            "path <x> <y> <z> | <x> <z>: find the route and draw it, without walking it",
            "path forward [blocks]: draw the path to the farthest spot you can get to along your view (8 to " + GoalPick.MAX_BLOCKS + " blocks, default 64), through the checkpoints as every path",
            "path y <height> | surface | area <x1> <z1> <x2> <z2>: draw the route to any spot at that height, under the open sky, or in those columns",
            "keys (Options > Controls > Key Binds > MinePather): H draws the path to the block you look at, X stops, M opens the menu, B shows barriers",
            "flythrough: fly the camera along the route #path drew, 3 blocks above and 4 behind, at 8 blocks a second; scroll for faster or slower, Esc ends it",
            "path clear: hide the drawn path",
            "path hide | show: stop or start drawing the route's line (also while walking); the goal boxes stay",
            "checkpoint add <x> <y> <z> | here: path passes these in order first",
            "checkpoint list | clear | remove <number>",
            "checkpoint plates [gold|iron]: the map's weighted pressure plates of one kind (the more common if left out), in route order from you, numbered for 30 s; [add] or checkpoint plates add adds them",
            "checkpoint suggested: add the rest spots the last #path of 30 s or more offered ([add] in chat does the same)",
            "checkpoint move <number> <to>: move a checkpoint to another place in the order",
            "checkpoint save | load | delete <name>, checkpoint sets: named sets of this world's checkpoints",
            "waypoints: list the waypoints of Xaero's Minimap, JourneyMap and VoxelMap for this world",
            "back: show the path back to where you were before the last teleport, or where you died",
            "note <text> | note remove: pin a note to the block you look at, or remove its note (saved per world and dimension)",
            "notes: the 10 nearest notes, with how far they are",
            "deepplan [minutes] | deepplan <x> <y> <z> [minutes]: minutes (1 to 30, default 2) on one route to the block looked at: four searches at difficulty 10, each better route shown as it comes",
            "deepplan stop: end it and keep its best route",
            "measure | measure clear: look at one block, #measure, look at another, #measure: the distance, the rise and the running time between them",
            "compare <d1> <d2> | compare clear: the last #path's route (or to the block looked at) at two difficulties, 0 to 10, in blue and orange",
            "hazards [radius]: boxes for 30 s on lava under thin floors, deadly drops, magma, powder snow and hidden holes within radius blocks (4 to 32, 16)",
            "trail clear: forget the breadcrumbs (the faint line where you walked, #looks trail)",
            "portal: where a nether portal here lets out on the other side, the portal known there, and the nearest portal here",
            "course [list]: the course packs saved in .minecraft/minepather/courses/, the one loaded and the one recognised here",
            "course save <name>: save your checkpoints as a course pack (the last is the finish) starting where you stand, with marker blocks to know the map by",
            "course load [name] | unload: load a pack (no name: the one recognised here): its checkpoints, fall rule and area; unload lifts the area",
            "path course: draw the route to the loaded pack's finish, through its checkpoints, inside its area",
            "trial start | finish: time your runs from the block you look at to another, through your checkpoints (with a split at each); leaving the start starts the clock, stepping back on restarts it",
            "trial course | stage <n>: time the loaded course pack, whole or one stage (#course load sets the whole one)",
            "trial | trial best | trial stop: what is set and your best here; your bests in this world; stop timing",
            "trial ghost [true or false]: during a trial, show your best run as a gold ghost at the same moment (default true)",
            "path highest [radius]: show the path to the highest spot within radius blocks (64)",
            "path waypoint <name> | checkpoint waypoint <name>: use one as goal or checkpoint",
            "stop: stop a path search and hide the path",
            "ignorefall <true or false>: treat falls as harmless",
            "falldamage [0-20]: fall damage one drop may cost, in half-hearts (default 0: none)",
            "minhealth [1-20]: never take a drop that leaves less health than this, in half-hearts (default 12)",
            "coach [true or false]: on a path #path draws, show the keys to press and a ghost that runs it ahead of you",
            "practice [stop]: the coach shows only the next jump of the path, its run-up and landing, and counts your tries;"
                    + " in singleplayer with cheats a fall puts you back at the run-up",
            "hud [name] [true or false]: switch an overlay: " + String.join(", ", Hud.PARTS.stream().map(Hud.Part::name).toList())
                    + "; no name lists them",
            "looks [name] [value]: how the route is drawn: " + String.join(", ", Looks.NAMES)
                    + "; no name lists them with their values and ranges; true or false left out switches",
            "profile [list] | save | load | delete <name>: named sets of settings (route settings, toggles, HUD, looks and the rest; not checkpoints)",
            "profile world <name> | none: the profile this world (or server) loads when you join it; leaving it brings back the settings from before",
            "reach [seconds] | off: colour every spot you can run to within that many seconds (1 to 30, default 10), near to far (green to red); off clears it",
            "glide [fireworks <0-3> [flight <1-3>]] | off: with an elytra on, colour every spot a glide from here lands on safely, soon to late, and draw the best glide toward the goal shown; rockets count at their shortest flight; off clears it",
            "glide record | stop: record your next glide to minepather/glides/, for checking the physics; it stops by itself a second after you land",
            "canjump: can you make the jump to the block you look at from where you stand? Its name, how hard it is and the keys, and the jump drawn for 10 s (plans 1 s)",
            "mapcheck | stop: check your course: every leg (from where you stand through your checkpoints, the last the finish; or the loaded pack's stages) planned as #path does: made or not, its time, its hardest jump, and whether its checkpoint can be skipped",
            "skips [minutes] | clear: after #mapcheck (or with one first), find ways from one checkpoint to a later one past those between, faster than the legs (at most 13 points, 3 minutes unless given, up to 30); the best is drawn in orange",
            "findjump <kind> | clear: find jumps of a kind within 48 blocks of you (the loaded chunks) and mark them, each checked in the physics: 4b, 3x1, 3+1, 5-2, 3x1+0.5, neo, headhitter, ladder; clear hides them",
            "jumptable: the longest straight sprint jump off the block you stand on with your effects now: flat, one up, one down, onto a slab, two down",
            "school [lesson] | list | stop: the parkour school: 26 lessons, one jump each, easiest first; the lesson's jump is put 5 blocks ahead of you as a blueprint to build, then its path is shown with the coach practising it; 3 makes in a row pass it",
            "train [kind or lesson] | next | list | stop: the ground trainer: a lesson's jump drawn as see-through blocks on the flat ground 2 blocks ahead of you, its gap marked red;"
                    + " run it on the ground and the physics judges from your keys whether you made it (a ghost shows where you would be), on any server, with no fall",
            "skills: how often you make each kind of jump the coach grades, over the last 30 days, the worst first, and the kind to practise next",
            "stats: this world's and all worlds' routes finished, jumps, falls, time on foot and hardest jump made",
            "builder [true or false]: builder assist: in creative, each block you place that you can stand on shows whether a jump from the last one reaches it and how hard (its kind and a mark in its colour), or \"can't jump here\"; one next to the last at its height is the same platform",
            "generate <jumps> <difficulty> [seed]: a course of 1 to 50 jumps of one difficulty (1 easy to 4 very hard), each checked in the physics, starting 3 blocks ahead of you the way you face, as a yellow blueprint of the blocks to place by hand; once built, a time trial runs on it with its goals as checkpoints. The same seed gives the same course",
            "barriers [true or false]: draw a box on the barriers (red), light blocks (yellow) and structure voids (grey) within 64 blocks of you, and the world border's grid within 16 blocks of it",
            "find <block> [more blocks]: an easter egg hunt: show every one of the block in the loaded chunks, with a beam over it, and count the ones you found (touch or click one)",
            "find this: hunt the block you look at; a player head only with the same skin",
            "find biome <id>: show where a biome is in the loaded chunks (like cherry_grove)",
            "find entity <types>: make the entities of a kind glow through walls (like cow or armor_stand); N goes to the nearest",
            "find cluster <size> <block>: show places where at least <size> of the block sit together",
            "find area <x1> <y1> <z1> <x2> <y2> <z2> | here <radius> | off: keep the hunt inside a box",
            "find next (key N): show the path to the nearest one still to find; find list | reset (forget what was found here) | off",
            "difficulty [0-10]: how hard the jumps may be. 10 takes the fastest route however hard, lower takes a longer route with easier jumps (default 8)",
            "toggle [name] [true or false]: switch what the route may use: "
                    + String.join(", ", TOGGLES.stream().map(Toggle::name).toList()) + " (all on by default but mobs, fencejump, cobwebs, water, traps, sculk and crops); no name lists them",
            "alternative: the route goes where you can't (an invisible border, a button or door you can't use): wall it off and find another way",
            "walls: how many places #alternative walled off",
            "walls clear: forget them",
            "walls undo: lift the walls of the last #alternative",
            "walls show [true or false]: draw the walls as orange boxes (same as #looks walls)",
            "forget: forget the routes remembered in this world (this dimension)",
            "forget here: forget the remembered routes within 16 blocks of you",
            "forget undo: bring back the route memory as it was before the last change",
            "share: copy the last route (its checkpoints, goal and the remembered sections it uses) as a code to paste to a friend",
            "import [code]: bring in a route code from #share (the clipboard's without a code): its checkpoints, its sections, and the path to its goal",
            "memory: a screen with the routes remembered here: show one in the world, forget it, export or import",
            "memory export [name]: write the routes remembered here (this dimension) to minepather/shared/<name>.txt, to give to a friend",
            "memory import <name>: add the routes of minepather/shared/<name>.txt to those remembered here; sections you already have stay as they are",
            "export <radius>: save the blocks around you for the offline lab (radius up to 256)",
            "export <x1> <y1> <z1> <x2> <y2> <z2>: save the area between two corners (any size)",
            "export chunks [radius]: save whole loaded chunks around you (default 4, up to 32 chunks)",
            "export chunks <radius> <below> <above>: the same, only from <below> blocks under your feet to <above> over them",
            "export route [name]: write the shown #path to minepather/runs/ for the plan viewer (tools/viewer/index.html)",
            "export cancel: stop an export in progress (a big one is read over many ticks)",
            "report: save the last goto or path with the chunks around you, for the lab (--report)",
            "station <name>: save the jump to the block you look at, from where you stand, as a lab course station",
            "hitboxes: check the built-in block shapes against the game");

    @Override
    public void onInitializeClient() {
        // the physics copy plays this Minecraft version's movement rules
        FabricLoader.getInstance().getModContainer("minecraft").ifPresent(m -> io.github.svgbml.minepather.core.physics.MoveRules.current =
                io.github.svgbml.minepather.core.physics.MoveRules.of(m.getMetadata().getVersion().getFriendlyString()));
        Config.load();
        Stats.load();
        // each graded jump: the skill profile, and the hardest jump made here
        Coach.GRADED.add(g -> {
            Stats.skills.add(g.kind(), g.grade().made(), java.time.LocalDate.now());
            String w = Config.world(Minecraft.getInstance());
            if (g.grade().made() && g.hardness() >= 0 && w != null) Stats.runs.hardest(w, g.hardness());
        });
        Coach.GRADED.add(School::graded);
        ClientTickEvents.START_CLIENT_TICK.register(FenceJump::sync); // before the driver plans
        ClientTickEvents.START_CLIENT_TICK.register(DRIVER::tick);
        // a chunk loaded, sent again in place, or unloaded: the snapshot sections kept of it are read again
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_LOAD.register((level, chunk) ->
                SnapshotCache.dropChunk(level, chunk.getPos().x, chunk.getPos().z));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_UNLOAD.register((level, chunk) ->
                SnapshotCache.dropChunk(level, chunk.getPos().x, chunk.getPos().z));
        ClientTickEvents.START_CLIENT_TICK.register(Freecam::beforeTick);
        // before 1.19.3 there is no chat event: mixin.ChatMixin calls chat() instead
        //? if >=1.19.3
        net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents.ALLOW_CHAT.register(MinePatherClient::chat);
        // K by default; change it under Options > Controls > Key Binds > MinePather
        exportKey = Compat.key("key.minepather.export_chunks", org.lwjgl.glfw.GLFW.GLFW_KEY_K);
        menuKey = Compat.key("key.minepather.open_menu", org.lwjgl.glfw.GLFW.GLFW_KEY_M);
        stopKey = Compat.key("key.minepather.stop", org.lwjgl.glfw.GLFW.GLFW_KEY_X);
        // no typing: look at a block and press a key
        pathKey = Compat.key("key.minepather.path_look", org.lwjgl.glfw.GLFW.GLFW_KEY_H);
        barrierKey = Compat.key("key.minepather.barriers", org.lwjgl.glfw.GLFW.GLFW_KEY_B);
        Zoom.key = Compat.key("key.minepather.zoom", org.lwjgl.glfw.GLFW.GLFW_KEY_Z);
        Freecam.key = Compat.key("key.minepather.freecam", org.lwjgl.glfw.GLFW.GLFW_KEY_V);
        findNextKey = Compat.key("key.minepather.find_next", org.lwjgl.glfw.GLFW.GLFW_KEY_N);
        // a click on a block the hunt shows finds it
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (world.isClientSide()) {
                Finder.clicked(hit.getBlockPos());
                if (BuilderAssist.on && world instanceof net.minecraft.client.multiplayer.ClientLevel cl)
                    BuilderAssist.placed(hit.getBlockPos(), hit.getDirection(), cl);
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player, world, hand, pos, side) -> {
            if (world.isClientSide()) Finder.clicked(pos);
            return net.minecraft.world.InteractionResult.PASS;
        });
        checkpointKey = Compat.key("key.minepather.checkpoint_look", org.lwjgl.glfw.GLFW.GLFW_KEY_C);
        removeCheckpointKey = Compat.key("key.minepather.checkpoint_remove", org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            GlideRecorder.tick(mc);
            if (exporting != null) exporting.tick(mc);
            if (later != null && mc.screen == null) {
                if (mc.player != null) mc.setScreen(later);
                later = null;
            }
            while (exportKey.consumeClick()) {
                if (mc.player != null) run("export chunks " + exportRadius);
            }
            while (menuKey.consumeClick()) {
                if (mc.player != null && mc.screen == null) mc.setScreen(new Screens.Menu(null));
            }
            while (stopKey.consumeClick()) {
                if (Freecam.flying()) {
                    run("stop");
                    continue;
                }
                if (DRIVER.busy()) run("stop");
            }
            while (pathKey.consumeClick()) lookGoal(mc, true);
            while (checkpointKey.consumeClick()) lookCheckpoint(mc);
            while (removeCheckpointKey.consumeClick()) removeLastCheckpoint(mc);
            while (barrierKey.consumeClick()) {
                Barriers.toggle();
                if (mc.player != null)
                    mc.player.displayClientMessage(Compat.text("Barriers " + (Barriers.on ? "shown" : "hidden")), true);
            }
            while (Freecam.key.consumeClick()) {
                if (mc.screen == null) Freecam.toggle(mc);
            }
            while (findNextKey.consumeClick()) {
                if (mc.player != null && mc.screen == null) findNext(mc, Messages.Source.KEY);
            }
            Barriers.tick(mc);
            Freecam.tick(mc);
            Finder.tick(mc);
            Portals.tick(mc);
            Breadcrumbs.tick(mc);
            Notes.tick(mc);
            Courses.tick(mc);
            Coach.tick(mc);
            Trials.tick(mc);
            Blueprint.tick(mc);
            BuilderAssist.tick(mc);
            School.tick(mc);
            Train.tick(mc);
            NearWorld.tick(mc);
            Hud.tick(mc);
            Config.tick(mc);
            Stats.tick(mc);
        });
        HudRenderCallback.EVENT.register((g, tickDelta) -> {
            Screens.hud(new Gfx(g));
            Coach.hud(new Gfx(g), Minecraft.getInstance());
            Train.hud(new Gfx(g), Minecraft.getInstance());
            Hud.draw(new Gfx(g), Minecraft.getInstance());
            Finder.hud(new Gfx(g), Minecraft.getInstance());
        });
        //? if >=1.21.9 {
        /*net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents.END_MAIN.register(ctx -> PathRender.render(ctx.matrices()));
        *///?} else {
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.LAST.register(ctx -> PathRender.render(ctx.matrixStack()));
        //?}
        //? if >=1.19 {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) -> commands(dispatcher));
        //?} else {
        /*commands(ClientCommandManager.DISPATCHER);
        *///?}
    }

    /** The client command tree to run #... and /pk ... against. */
    public static com.mojang.brigadier.CommandDispatcher<FabricClientCommandSource> dispatcher() {
        //? if >=1.19 {
        return ClientCommandManager.getActiveDispatcher();
        //?} else {
        /*return ClientCommandManager.DISPATCHER;
        *///?}
    }

    private static void commands(com.mojang.brigadier.CommandDispatcher<FabricClientCommandSource> dispatcher) {
        var pk = literal("pk");
        var toggle = literal("toggle").executes(c -> {
            for (Toggle t : TOGGLES)
                c.getSource().sendFeedback(Compat.text("[MinePather] " + t.name() + ": " + (t.get().test(DRIVER.settings) ? "on" : "off") + " (" + t.what() + ")"));
            return 1;
        });
        for (Toggle t : TOGGLES)
            toggle.then(literal(t.name()).executes(c -> toggle(c.getSource(), t, !t.get().test(DRIVER.settings)))
                    .then(argument("on", BoolArgumentType.bool()).executes(c -> toggle(c.getSource(), t, BoolArgumentType.getBool(c, "on")))));
        pk.then(toggle);
        var hud = literal("hud").executes(c -> {
            for (Hud.Part p : Hud.PARTS)
                c.getSource().sendFeedback(Compat.text("[MinePather] " + p.name() + ": " + (Hud.on(p.name()) ? "on" : "off") + " (" + p.what() + ")"));
            return 1;
        });
        for (Hud.Part p : Hud.PARTS)
            hud.then(literal(p.name()).executes(c -> hud(c.getSource(), p, !Hud.on(p.name())))
                    .then(argument("on", BoolArgumentType.bool()).executes(c -> hud(c.getSource(), p, BoolArgumentType.getBool(c, "on")))));
        pk.then(hud);
        var looks = literal("looks").executes(c -> {
            for (String n : Looks.NAMES)
                c.getSource().sendFeedback(Compat.text("[MinePather] " + n + ": " + PathRender.looks.get(n) + " (" + Looks.help(n) + ")"));
            return 1;
        });
        for (String n : Looks.NAMES) {
            var node = literal(n);
            java.util.List<String> choices = lookChoices(n);
            if (choices == null) // true or false: without one it switches
                node.executes(c -> look(c.getSource(), n, Boolean.toString(!Boolean.parseBoolean(PathRender.looks.get(n)))))
                        .then(argument("on", BoolArgumentType.bool()).executes(c -> look(c.getSource(), n, Boolean.toString(BoolArgumentType.getBool(c, "on")))));
            else {
                node.executes(c -> {
                    c.getSource().sendFeedback(Compat.text("[MinePather] " + n + ": " + PathRender.looks.get(n) + " (" + Looks.help(n) + ")"));
                    return 1;
                });
                for (String v : choices) node.then(literal(v).executes(c -> look(c.getSource(), n, v)));
                if (n.equals("width"))
                    node.then(argument("blocks", DoubleArgumentType.doubleArg(Looks.MIN_WIDTH, Looks.MAX_WIDTH))
                            .executes(c -> look(c.getSource(), n, Double.toString(DoubleArgumentType.getDouble(c, "blocks")))));
                if (n.equals("length"))
                    node.then(argument("blocks", IntegerArgumentType.integer(Looks.MIN_LENGTH, Looks.MAX_LENGTH))
                            .executes(c -> look(c.getSource(), n, Integer.toString(i(c, "blocks")))));
            }
            looks.then(node);
        }
        pk.then(looks);
        pk.then(profileCommand());
        pk.then(reachCommand());
        pk.then(glideCommand());
        pk.then(courseCommand());
        pk.then(trialCommand());
        pk.then(literal("canjump").executes(MinePatherClient::canJump));
        pk.then(literal("jumptable").executes(MinePatherClient::jumpTable));
        pk.then(findJumpCommand());
        pk.then(literal("skips").executes(c -> skips(c, SKIP_MINUTES))
                .then(literal("clear").executes(c -> {
                    boolean was = skipping || skipsShown;
                    skipStop.set(true);
                    skipping = false;
                    if (skipsShown) DRIVER.clearSides();
                    skipsShown = false;
                    return say(c, was ? "skips cleared" : "no skips shown");
                }))
                .then(argument("minutes", IntegerArgumentType.integer(1, 30)).executes(c -> skips(c, i(c, "minutes")))));
        pk.then(literal("school").executes(c -> {
                    int n = School.next(Minecraft.getInstance());
                    if (n == 0) return say(c, "every lesson is passed here; #school <n> does one again, #school list lists them");
                    return say(c, School.start(Minecraft.getInstance(), n));
                })
                .then(argument("lesson", IntegerArgumentType.integer(1, io.github.svgbml.minepather.core.lab.Lessons.ALL.size()))
                        .executes(c -> say(c, School.start(Minecraft.getInstance(), i(c, "lesson")))))
                .then(literal("list").executes(c -> say(c, School.list(Minecraft.getInstance()))))
                .then(literal("stop").executes(c -> say(c, School.stop() ? "lesson stopped" : "no lesson on")))
        );
        pk.then(literal("flythrough").executes(MinePatherClient::flythrough));
        pk.then(literal("train").executes(c -> train(c, Train.next(Minecraft.getInstance())))
                .then(literal("next").executes(c -> train(c, Train.next(Minecraft.getInstance()))))
                .then(literal("list").executes(c -> say(c, Train.list(Minecraft.getInstance()))))
                .then(literal("stop").executes(c -> say(c, Train.stop() ? "training stopped" : "no training on")))
                .then(argument("lesson", StringArgumentType.word())
                        .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(Train.names(), b))
                        .executes(c -> {
                            String what = StringArgumentType.getString(c, "lesson");
                            int n = Train.lessonOf(what);
                            return n == 0 ? fail(c, "not a lesson: " + what + "; a number 1 to " + Train.count()
                                    + ", a kind (3b, 4b, 3+1, neo, headhitter, ladder, ...) or #train list") : train(c, n);
                        })));
        pk.then(literal("skills").executes(c -> say(c, skillsLine(30))));
        pk.then(literal("stats").executes(c -> say(c, statsLine(Minecraft.getInstance()))));
        pk.then(literal("builder").executes(c -> builder(c, !BuilderAssist.on))
                .then(argument("on", BoolArgumentType.bool()).executes(c -> builder(c, BoolArgumentType.getBool(c, "on")))));
        pk.then(literal("generate").then(argument("jumps", IntegerArgumentType.integer(1, io.github.svgbml.minepather.core.lab.Generator.MAX_JUMPS))
                .then(argument("difficulty", IntegerArgumentType.integer(1, 4))
                        .executes(c -> generate(c, i(c, "jumps"), i(c, "difficulty"), null))
                        .then(argument("seed", com.mojang.brigadier.arguments.LongArgumentType.longArg())
                                .executes(c -> generate(c, i(c, "jumps"), i(c, "difficulty"), c.getArgument("seed", Long.class)))))));
        pk.then(literal("mapcheck").executes(MinePatherClient::mapCheck)
                .then(literal("stop").executes(c -> {
                    boolean was = mapChecking;
                    mapStop.set(true);
                    mapChecking = false;
                    return say(c, was ? "map check stopped" : "no map check running");
                })));
        dispatcher.register(pk
                .executes(MinePatherClient::help)
                .then(literal("help").executes(MinePatherClient::help))
                .then(literal("path")
                        .then(literal("clear").executes(c -> {
                            DRIVER.clearPath(); // only the drawn path: a goto runs on (#stop ends that)
                            SideTools.clearMeasure(); // and the side paths (#measure, #compare)
                            c.getSource().sendFeedback(Compat.text("[MinePather] path cleared"));
                            return 1;
                        }))
                        .then(literal("hide").executes(c -> showRoute(c.getSource(), false)))
                        .then(literal("show").executes(c -> showRoute(c.getSource(), true)))
                        .then(literal("forward").executes(c -> forward(c, GoalPick.DEFAULT_BLOCKS, true))
                                .then(argument("blocks", IntegerArgumentType.integer(8, GoalPick.MAX_BLOCKS)).executes(c -> forward(c, i(c, "blocks"), true))))
                        .then(literal("waypoint").then(argument("name", StringArgumentType.greedyString())
                                .suggests(MinePatherClient::waypointNames).executes(c -> toWaypoint(c, true))))
                        .then(literal("highest").executes(c -> toHighest(c, HIGHEST_RADIUS, true))
                                .then(argument("radius", IntegerArgumentType.integer(1, 256)).executes(c -> toHighest(c, i(c, "radius"), true))))
                        .then(heightGoal(true))
                        .then(literal("surface").executes(c -> toKind(new Goal.Surface(), true)))
                        .then(literal("course").executes(c -> toCourse(c, true)))
                        .then(literal("area").then(areaCorners(true)))
                        .then(argument("x", IntegerArgumentType.integer())
                                .then(argument("y_or_z", IntegerArgumentType.integer())
                                        .executes(c -> gotoTop(c, i(c, "x"), i(c, "y_or_z"), true))
                                        .then(argument("z", IntegerArgumentType.integer()).executes(c -> {
                                            DRIVER.preview(new Goal.Block(i(c, "x"), i(c, "y_or_z"), i(c, "z")), Messages.Source.COMMAND);
                                            return 1;
                                        })))))
                .then(literal("checkpoint")
                        .then(literal("plates").executes(c -> plates(c, null))
                                .then(literal("gold").executes(c -> plates(c, "gold")))
                                .then(literal("iron").executes(c -> plates(c, "iron")))
                                .then(literal("add").executes(c -> {
                                    var spots = Courses.offered;
                                    if (spots.isEmpty()) return say(c, "no plates offered (#checkpoint plates first)");
                                    DRIVER.checkpoints.addAll(spots);
                                    Courses.offered = java.util.List.of();
                                    return say(c, "added " + spots.size() + (spots.size() == 1 ? " plate" : " plates") + " as checkpoints ("
                                            + DRIVER.checkpoints.size() + " in all)");
                                })))
                        .then(literal("suggested").executes(c -> {
                            var spots = DRIVER.suggested;
                            if (spots.isEmpty()) return say(c, "nothing suggested (only after a #path of more than 30 s)");
                            DRIVER.checkpoints.addAll(spots);
                            DRIVER.suggested = java.util.List.of();
                            return say(c, "added " + spots.size() + (spots.size() == 1 ? " checkpoint" : " checkpoints") + "; #path again plans through them");
                        }))
                        .then(literal("add").then(argument("x", IntegerArgumentType.integer())
                                .then(argument("y", IntegerArgumentType.integer()).then(argument("z", IntegerArgumentType.integer())
                                        .executes(c -> addCheckpoint(c, new Goal.Block(i(c, "x"), i(c, "y"), i(c, "z"))))))))
                        .then(literal("here").executes(c -> {
                            LocalPlayer p = player(c);
                            return addCheckpoint(c, new Goal.Block(Compat.blockX(p), Compat.blockY(p), Compat.blockZ(p)));
                        }))
                        .then(literal("waypoint").then(argument("name", StringArgumentType.greedyString())
                                .suggests(MinePatherClient::waypointNames).executes(c -> {
                                    Goal.Block g = waypointGoal(c);
                                    return g == null ? 0 : addCheckpoint(c, g);
                                })))
                        .then(literal("list").executes(MinePatherClient::listCheckpoints))
                        .then(literal("clear").executes(c -> {
                            DRIVER.checkpoints.clear();
                            c.getSource().sendFeedback(Compat.text("[MinePather] checkpoints cleared"));
                            return 1;
                        }))
                        .then(literal("remove").then(argument("number", IntegerArgumentType.integer(1)).executes(c -> {
                            int n = i(c, "number");
                            if (n > DRIVER.checkpoints.size()) {
                                c.getSource().sendError(Compat.text("[MinePather] there are " + DRIVER.checkpoints.size() + " checkpoints"));
                                return 0;
                            }
                            Goal.Block removed = DRIVER.checkpoints.remove(n - 1);
                            c.getSource().sendFeedback(Compat.text("[MinePather] removed checkpoint " + n + ": " + removed));
                            return 1;
                        })))
                        .then(literal("move").then(argument("number", IntegerArgumentType.integer(1))
                                .then(argument("to", IntegerArgumentType.integer(1)).executes(c -> moveCheckpoint(c, i(c, "number"), i(c, "to"))))))
                        .then(literal("save").then(argument("name", StringArgumentType.word()).suggests(MinePatherClient::setNames)
                                .executes(c -> saveSet(c, StringArgumentType.getString(c, "name")))))
                        .then(literal("load").then(argument("name", StringArgumentType.word()).suggests(MinePatherClient::setNames)
                                .executes(c -> loadSet(c, StringArgumentType.getString(c, "name")))))
                        .then(literal("delete").then(argument("name", StringArgumentType.word()).suggests(MinePatherClient::setNames)
                                .executes(c -> deleteSet(c, StringArgumentType.getString(c, "name")))))
                        .then(literal("sets").executes(MinePatherClient::listSets)))
                .then(literal("waypoints").executes(MinePatherClient::listWaypoints))
                .then(literal("back").executes(MinePatherClient::back))
                .then(literal("note")
                        .then(literal("remove").executes(c -> {
                            Minecraft mc = Minecraft.getInstance();
                            net.minecraft.core.BlockPos at = Notes.lookedAt(mc);
                            String place = Notes.place(mc);
                            if (at == null || place == null) return say(c, "look at the block whose note to remove");
                            Notes.refresh();
                            return say(c, Config.notes.remove(place, at.getX(), at.getY(), at.getZ())
                                    ? "removed the note of " + at.getX() + " " + at.getY() + " " + at.getZ()
                                    : "no note on " + at.getX() + " " + at.getY() + " " + at.getZ());
                        }))
                        .then(argument("text", StringArgumentType.greedyString()).executes(c -> {
                            Minecraft mc = Minecraft.getInstance();
                            net.minecraft.core.BlockPos at = Notes.lookedAt(mc);
                            String place = Notes.place(mc);
                            if (at == null || place == null) return say(c, "look at the block to pin the note to");
                            String text = StringArgumentType.getString(c, "text").trim();
                            if (text.isEmpty()) return say(c, "#note <text>");
                            Config.notes.pin(place, at.getX(), at.getY(), at.getZ(), text);
                            Notes.refresh();
                            String kept = Config.notes.near(place, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 1).get(0).text();
                            return say(c, "pinned \"" + kept + "\" to " + at.getX() + " " + at.getY() + " " + at.getZ());
                        })))
                .then(literal("deepplan").executes(c -> deepPlan(c, null, DEEP_MINUTES))
                        .then(literal("stop").executes(c -> say(c, DRIVER.stopDeepPlan()
                                ? "deep plan stopped; the best route so far stays shown" : "no deep plan is running")))
                        .then(argument("x_or_minutes", IntegerArgumentType.integer()).executes(c -> {
                                    int m = i(c, "x_or_minutes");
                                    if (m < 1 || m > io.github.svgbml.minepather.core.lab.DeepPlan.MAX_MINUTES)
                                        return fail(c, "minutes go from 1 to " + io.github.svgbml.minepather.core.lab.DeepPlan.MAX_MINUTES
                                                + "; for a spot, give <x> <y> <z>");
                                    return deepPlan(c, null, m);
                                })
                                .then(argument("y", IntegerArgumentType.integer()).then(argument("z", IntegerArgumentType.integer())
                                        .executes(c -> deepPlan(c, new Goal.Block(i(c, "x_or_minutes"), i(c, "y"), i(c, "z")), DEEP_MINUTES))
                                        .then(argument("minutes", IntegerArgumentType.integer(1, io.github.svgbml.minepather.core.lab.DeepPlan.MAX_MINUTES))
                                                .executes(c -> deepPlan(c, new Goal.Block(i(c, "x_or_minutes"), i(c, "y"), i(c, "z")), i(c, "minutes"))))))))
                .then(literal("measure").executes(c -> say(c, SideTools.measure(Minecraft.getInstance())))
                        .then(literal("clear").executes(c -> {
                            SideTools.clearMeasure();
                            return say(c, "measure cleared");
                        })))
                .then(literal("compare")
                        .then(literal("clear").executes(c -> {
                            DRIVER.clearSides();
                            return say(c, "compare cleared");
                        }))
                        .then(argument("d1", IntegerArgumentType.integer(0, 10)).then(argument("d2", IntegerArgumentType.integer(0, 10))
                                .executes(c -> say(c, SideTools.compare(Minecraft.getInstance(), i(c, "d1"), i(c, "d2")))))))
                .then(literal("hazards").executes(c -> hazards(c, HazardView.DEFAULT_RADIUS))
                        .then(argument("radius", IntegerArgumentType.integer(HazardView.MIN_RADIUS, io.github.svgbml.minepather.core.plan.Hazards.MAX_RADIUS))
                                .executes(c -> hazards(c, i(c, "radius")))))
                .then(literal("notes").executes(c -> {
                    Minecraft mc = Minecraft.getInstance();
                    String place = Notes.place(mc);
                    if (place == null || mc.player == null) return 0;
                    var near = Config.notes.near(place, mc.player.getX(), mc.player.getY(), mc.player.getZ(), 10);
                    if (near.isEmpty()) return say(c, "no notes here (#note <text> pins one to the block you look at)");
                    for (var n : near)
                        say(c, n.x() + " " + n.y() + " " + n.z() + " (" + Math.round(Math.sqrt(io.github.svgbml.minepather.core.io.MapNotes.dist2(n,
                                mc.player.getX(), mc.player.getY(), mc.player.getZ()))) + " blocks): " + n.text());
                    return 1;
                }))
                .then(literal("trail").then(literal("clear").executes(c -> {
                    Breadcrumbs.clear();
                    return say(c, "breadcrumbs cleared");
                })))
                .then(literal("portal").executes(c -> {
                    Minecraft mc = Minecraft.getInstance();
                    if (mc.player == null || mc.level == null) return 0;
                    for (String line : Portals.calculator(mc)) say(c, line);
                    return 1;
                }))
                .then(literal("alternative").executes(c -> {
                    DRIVER.alternative(Messages.Source.COMMAND);
                    return 1;
                }))
                .then(literal("walls").executes(c -> {
                    c.getSource().sendFeedback(Compat.text("[MinePather] " + DRIVER.walls()
                            + " columns taken as walls here (places it found it can't get through, or #alternative walled off); walls clear forgets them"));
                    return 1;
                }).then(literal("clear").executes(c -> {
                    DRIVER.clearWalls();
                    c.getSource().sendFeedback(Compat.text("[MinePather] walls forgotten"));
                    return 1;
                })).then(literal("undo").executes(c -> {
                    int n = DRIVER.undoWalls();
                    if (n == 0) c.getSource().sendFeedback(Compat.text("[MinePather] nothing to undo: no #alternative walls left"));
                    else {
                        int left = DRIVER.undoableWalls();
                        c.getSource().sendFeedback(Compat.text("[MinePather] lifted the last " + n + " walls (#alternative); "
                                + left + (left == 1 ? " set" : " sets") + " left"));
                    }
                    return 1;
                })).then(literal("show").executes(c -> look(c.getSource(), "walls", Boolean.toString(!PathRender.looks.walls())))
                        .then(argument("on", BoolArgumentType.bool())
                                .executes(c -> look(c.getSource(), "walls", Boolean.toString(BoolArgumentType.getBool(c, "on")))))))
                .then(literal("stop").executes(c -> {
                    SideTools.clearMeasure();
                    Train.stop();
                    DRIVER.stop("stopped");
                    Messages.clear(); // the leftover lines of the run go too
                    Freecam.endFlythrough(Minecraft.getInstance(), null);
                    return 1;
                }))
                .then(literal("coach").executes(c -> coach(c.getSource(), !Coach.on))
                        .then(argument("on", BoolArgumentType.bool())
                                .executes(c -> coach(c.getSource(), BoolArgumentType.getBool(c, "on")))))
                .then(literal("practice").executes(c -> practice(c.getSource()))
                        .then(literal("stop").executes(c -> {
                            c.getSource().sendFeedback(Compat.text("[MinePather] " + (Coach.stopPractice()
                                    ? "practice stopped: the coach shows the whole path" : "not practising")));
                            return 1;
                        })))
                .then(literal("barriers").executes(c -> barriers(c.getSource(), !Barriers.on))
                        .then(argument("on", BoolArgumentType.bool())
                                .executes(c -> barriers(c.getSource(), BoolArgumentType.getBool(c, "on")))))
                .then(literal("ignorefall").then(argument("on", BoolArgumentType.bool()).executes(c -> {
                    DRIVER.settings.ignoreFallDamage = BoolArgumentType.getBool(c, "on");
                    c.getSource().sendFeedback(Compat.text("[MinePather] ignore fall damage: " + DRIVER.settings.ignoreFallDamage));
                    return 1;
                })))
                .then(literal("falldamage").executes(c -> fallDamage(c, -1))
                        .then(argument("health", IntegerArgumentType.integer(0, 20)).executes(c -> fallDamage(c, i(c, "health")))))
                .then(literal("minhealth").executes(c -> minHealth(c, -1))
                        .then(argument("health", IntegerArgumentType.integer(1, 20)).executes(c -> minHealth(c, i(c, "health")))))
                .then(literal("difficulty").executes(c -> {
                    c.getSource().sendFeedback(Compat.text("[MinePather] difficulty " + DRIVER.settings.difficulty + " of "
                            + PlanSettings.MAX_DIFFICULTY + " (" + PlanSettings.MAX_DIFFICULTY + ": fastest route, however hard; 0: easy jumps even if much longer)"));
                    return 1;
                }).then(argument("level", IntegerArgumentType.integer(0, PlanSettings.MAX_DIFFICULTY)).executes(c -> {
                    DRIVER.settings.difficulty = i(c, "level");
                    c.getSource().sendFeedback(Compat.text("[MinePather] difficulty " + DRIVER.settings.difficulty + " of " + PlanSettings.MAX_DIFFICULTY
                            + (DRIVER.settings.difficulty == PlanSettings.MAX_DIFFICULTY ? ": fastest route, however hard its jumps"
                            : ": a hard jump is worth " + Math.round(DRIVER.settings.hardnessCost() / 20.0 * 10) / 10.0 + " s of a longer, easier way")));
                    return 1;
                })))
                .then(literal("hitboxes").executes(MinePatherClient::hitboxes))
                .then(literal("report").executes(MinePatherClient::report))
                .then(literal("station").then(argument("name", StringArgumentType.word()).executes(MinePatherClient::station)))
                .then(findCommand())
                .then(literal("forget").executes(c -> forget(c, false))
                        .then(literal("here").executes(c -> forget(c, true)))
                        .then(literal("undo").executes(MinePatherClient::forgetUndo)))
                .then(literal("share").executes(MinePatherClient::share))
                .then(literal("import").executes(c -> importRoute(c, null))
                        .then(argument("code", StringArgumentType.greedyString())
                                .executes(c -> importRoute(c, StringArgumentType.getString(c, "code")))))
                .then(literal("memory").executes(c -> {
                            openLater(new Screens.MemoryScreen(null));
                            return 1;
                        })
                        .then(literal("export").executes(c -> exportMemory(c, null))
                                .then(argument("name", StringArgumentType.word()).suggests(MinePatherClient::sharedNames)
                                        .executes(c -> exportMemory(c, StringArgumentType.getString(c, "name")))))
                        .then(literal("import")
                                .then(argument("name", StringArgumentType.word()).suggests(MinePatherClient::sharedNames)
                                        .executes(c -> importMemory(c, StringArgumentType.getString(c, "name"))))))
                .then(literal("export")
                        .then(literal("route").executes(c -> exportRoute(c, null))
                                .then(argument("name", StringArgumentType.word()).executes(c -> exportRoute(c, StringArgumentType.getString(c, "name")))))
                        .then(literal("cancel").executes(c -> {
                            if (exporting == null) {
                                c.getSource().sendError(Compat.text("[MinePather] no export in progress"));
                                return 0;
                            }
                            exporting = null;
                            c.getSource().sendFeedback(Compat.text("[MinePather] export cancelled"));
                            return 1;
                        }))
                        .then(literal("chunks")
                                .executes(c -> exportChunks(c, 4, -1, -1))
                                .then(argument("radius", IntegerArgumentType.integer(0, MAX_EXPORT_CHUNKS))
                                        .executes(c -> exportChunks(c, i(c, "radius"), -1, -1))
                                        .then(argument("below", IntegerArgumentType.integer(0, 4096))
                                                .then(argument("above", IntegerArgumentType.integer(0, 4096))
                                                        .executes(c -> exportChunks(c, i(c, "radius"), i(c, "below"), i(c, "above")))))))
                        // one number is a radius, six are two corners; one shared first argument keeps Brigadier unambiguous
                        .then(argument("x1", IntegerArgumentType.integer()).executes(c -> {
                            LocalPlayer p = player(c);
                            int r = i(c, "x1");
                            if (r < 1 || r > MAX_EXPORT_RADIUS) {
                                c.getSource().sendError(Compat.text("[MinePather] radius must be 1 to " + MAX_EXPORT_RADIUS));
                                return 0;
                            }
                            return export(c, Compat.blockX(p) - r, Compat.blockY(p) - r, Compat.blockZ(p) - r,
                                    Compat.blockX(p) + r, Compat.blockY(p) + r, Compat.blockZ(p) + r);
                        }).then(argument("y1", IntegerArgumentType.integer())
                                .then(argument("z1", IntegerArgumentType.integer()).then(argument("x2", IntegerArgumentType.integer())
                                        .then(argument("y2", IntegerArgumentType.integer()).then(argument("z2", IntegerArgumentType.integer())
                                                .executes(c -> export(c, i(c, "x1"), i(c, "y1"), i(c, "z1"),
                                                        i(c, "x2"), i(c, "y2"), i(c, "z2")))))))))));
    }

    /** Runs a command as if typed after # in chat, e.g. run("path 1 2 3"). The screens' buttons use this. */
    static void run(String command) {
        chat(PREFIX + command);
    }

    private static int barriers(FabricClientCommandSource source, boolean on) {
        if (Barriers.on != on) Barriers.toggle();
        source.sendFeedback(Compat.text("[MinePather] show barriers: " + on));
        return 1;
    }


    private static int toggle(FabricClientCommandSource source, Toggle t, boolean on) {
        t.set().accept(DRIVER.settings, on);
        source.sendFeedback(Compat.text("[MinePather] " + t.label() + ": " + (on ? "on" : "off") + " (" + t.what() + ")"));
        return 1;
    }

    private static int hud(FabricClientCommandSource source, Hud.Part p, boolean on) {
        Hud.set(p.name(), on);
        source.sendFeedback(Compat.text("[MinePather] " + p.label() + ": " + (on ? "on" : "off") + " (" + p.what() + ")"));
        return 1;
    }

    /** The words a look takes as literals (Tab completes them); null for one that is true or false. */
    private static java.util.List<String> lookChoices(String name) {
        switch (name) {
            case "width": return java.util.List.of();
            case "length": return java.util.List.of("all");
            case "scheme": return java.util.List.of("default", "colour-blind");
            case "ghost": return java.util.List.of("skin", "box");
            case "tint": return java.util.List.copyOf(Looks.TINTS.keySet());
            default: return null;
        }
    }

    private static int look(FabricClientCommandSource source, String name, String value) {
        try {
            PathRender.looks = PathRender.looks.with(name, value);
        } catch (IllegalArgumentException e) {
            source.sendError(Compat.text("[MinePather] " + e.getMessage()));
            return 0;
        }
        source.sendFeedback(Compat.text("[MinePather] " + name + ": " + PathRender.looks.get(name)));
        return 1;
    }

    private static int showRoute(FabricClientCommandSource source, boolean on) {
        PathRender.showRoute = on;
        source.sendFeedback(Compat.text("[MinePather] route line " + (on ? "shown" : "hidden: #path show brings it back")));
        return 1;
    }

    private static int coach(FabricClientCommandSource source, boolean on) {
        Coach.on = on;
        source.sendFeedback(Compat.text("[MinePather] coach: " + on + (on ? " (keys to press and a ghost running ahead, on a path #path draws)" : "")));
        return 1;
    }

    private static int practice(FabricClientCommandSource source) {
        boolean[] failed = {false};
        String said = Coach.practise(Minecraft.getInstance(), failed);
        source.sendFeedback(Compat.text("[MinePather] " + said));
        return failed[0] ? 0 : 1;
    }

    private static int listWaypoints(CommandContext<FabricClientCommandSource> c) {
        var all = Waypoints.all(Minecraft.getInstance());
        if (all.isEmpty()) {
            c.getSource().sendFeedback(Compat.text("[MinePather] no waypoints of Xaero's Minimap, JourneyMap or VoxelMap for this world and dimension"));
            return 1;
        }
        StringBuilder sb = new StringBuilder("[MinePather] waypoints here (#path waypoint <name>, #checkpoint waypoint <name>):");
        for (var w : all) sb.append("\n").append(w);
        c.getSource().sendFeedback(Compat.text(sb.toString()));
        return 1;
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> waypointNames(
            CommandContext<FabricClientCommandSource> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        return net.minecraft.commands.SharedSuggestionProvider.suggest(
                Waypoints.all(Minecraft.getInstance()).stream().map(WaypointFiles.Waypoint::name).toList(), b);
    }

    /** The goal of the waypoint named in the command, or null (with the reason said) when there is none. */
    private static Goal.Block waypointGoal(CommandContext<FabricClientCommandSource> c) {
        Minecraft mc = Minecraft.getInstance();
        String name = StringArgumentType.getString(c, "name");
        WaypointFiles.Waypoint w = Waypoints.find(mc, name);
        if (w == null) {
            c.getSource().sendError(Compat.text("[MinePather] no waypoint called " + name + " here (#waypoints lists them)"));
            return null;
        }
        Goal.Block g = Waypoints.goal(mc, w);
        if (g == null) c.getSource().sendError(Compat.text("[MinePather] " + w.name() + " has no height and its chunk isn't loaded; come closer"));
        return g;
    }

    /** {@code y <height>} under #goto (or #path, with preview): any spot with the feet at that height. */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> heightGoal(boolean preview) {
        return literal("y").then(argument("height", IntegerArgumentType.integer())
                .executes(c -> toKind(new Goal.Height(i(c, "height")), preview)));
    }

    /** {@code area <x1> <z1> <x2> <z2>}'s corners: any spot in those columns, at any height. */
    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<FabricClientCommandSource, Integer> areaCorners(boolean preview) {
        return argument("x1", IntegerArgumentType.integer()).then(argument("z1", IntegerArgumentType.integer())
                .then(argument("x2", IntegerArgumentType.integer()).then(argument("z2", IntegerArgumentType.integer())
                        .executes(c -> toKind(new Goal.Area(i(c, "x1"), i(c, "z1"), i(c, "x2"), i(c, "z2")), preview)))));
    }

    /** #path (preview) or #goto to a goal other than a block: a height, the surface, an area. */
    private static int toKind(Goal g, boolean preview) {
        DRIVER.preview(g, Messages.Source.COMMAND);
        return 1;
    }

    /** #path waypoint (preview) or #goto waypoint. */
    private static int toWaypoint(CommandContext<FabricClientCommandSource> c, boolean preview) {
        Goal.Block g = waypointGoal(c);
        if (g == null) return 0;
        DRIVER.preview(g, Messages.Source.COMMAND);
        return 1;
    }



    /** #hazards [radius]: the scan starts; its result comes in chat. */
    private static int hazards(CommandContext<FabricClientCommandSource> c, int radius) {
        String why = HazardView.start(Minecraft.getInstance(), radius);
        if (why != null) {
            c.getSource().sendError(Compat.text("[MinePather] " + why));
            return 0;
        }
        return say(c, "scanning for hazards within " + radius + "…");
    }

    /**
     * #back: to where you were before the last teleport, or where you died (Breadcrumbs). MinePather+ walks there: in
     * Travel legs when far, through a portal in the other dimension; the public edition draws the path.
     */
    private static int back(CommandContext<FabricClientCommandSource> c) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return 0;
        io.github.svgbml.minepather.core.view.Trail.Spot s = Breadcrumbs.trail.back();
        if (s == null) return say(c, "no death or teleport yet this session");
        Goal.Block g = new Goal.Block((int) Math.floor(s.x()), (int) Math.floor(s.y()), (int) Math.floor(s.z()));
        String here = Compat.dimension(mc.level);
        double d = Math.hypot(s.x() - mc.player.getX(), s.z() - mc.player.getZ());
        if (!here.equals(s.dimension()) || d > BACK_REACH)
            return say(c, "you were at " + g + " in " + Portals.place(s.dimension()) + (Breadcrumbs.backIsDeath() ? " before you died" : " before the teleport")
                    + " (#path can't reach there from here)");
        DRIVER.preview(g, Messages.Source.COMMAND);
        return 1;
    }

    /** How far #back draws a path, as #path reaches. */
    private static final int BACK_REACH = 256;


    /** How far #goto highest looks without a radius, in blocks. */
    static final int HIGHEST_RADIUS = 64;

    /** What #goto player takes for the nearest other player. */
    static final String NEAREST = "nearest";

    /** Where the feet go to stand where e is: its feet may be in the air (jumping, flying), so the floor under them. */
    static Goal.Block standAt(net.minecraft.world.level.Level level, net.minecraft.world.entity.Entity e) {
        var at = new net.minecraft.core.BlockPos(Compat.blockX(e), net.minecraft.util.Mth.floor(e.getY() + 0.01), Compat.blockZ(e));
        for (int k = 0; k < 64 && at.getY() > Compat.minY(level); k++) {
            var under = at.below();
            if (!level.getBlockState(under).getCollisionShape(level, under).isEmpty()) break;
            at = under;
        }
        var feet = feetOn(level, at.below());
        return room(level, feet) ? new Goal.Block(feet.getX(), feet.getY(), feet.getZ()) : new Goal.Block(at.getX(), at.getY(), at.getZ());
    }

    // ---- #goto highest / #path highest: the highest spot around

    /**
     * The highest spot to stand on within {@code radius} blocks (level) of the player, among loaded chunks: the top of
     * the tallest column; of equal ones the nearest. Null when nothing is loaded.
     */
    static Goal.Block highest(Minecraft mc, int radius) {
        var lvl = mc.level;
        int px = Compat.blockX(mc.player), pz = Compat.blockZ(mc.player);
        int bestY = Integer.MIN_VALUE, bx = 0, bz = 0;
        long bestD = Long.MAX_VALUE;
        for (int x = px - radius; x <= px + radius; x++)
            for (int z = pz - radius; z <= pz + radius; z++) {
                long d = (long) (x - px) * (x - px) + (long) (z - pz) * (z - pz);
                if (d > (long) radius * radius || !Compat.loaded(lvl, x >> 4, z >> 4)) continue;
                int y = lvl.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
                if (y > bestY || (y == bestY && d < bestD)) {
                    bestY = y;
                    bestD = d;
                    bx = x;
                    bz = z;
                }
            }
        if (bestY == Integer.MIN_VALUE) return null;
        var feet = feetOn(lvl, new net.minecraft.core.BlockPos(bx, bestY - 1, bz));
        return new Goal.Block(feet.getX(), feet.getY(), feet.getZ());
    }

    private static int toHighest(CommandContext<FabricClientCommandSource> c, int radius, boolean preview) {
        Minecraft mc = Minecraft.getInstance();
        Goal.Block g = highest(mc, radius);
        if (g == null) {
            c.getSource().sendError(Compat.text("[MinePather] no loaded chunks around you"));
            return 0;
        }
        c.getSource().sendFeedback(Compat.text("[MinePather] the highest spot within " + radius + " blocks: " + g
                + (mc.level.dimensionType().hasCeiling() ? " (with a roof over this world, that may be on the roof)" : "")));
        DRIVER.preview(g, Messages.Source.COMMAND);
        return 1;
    }

    /** Sets (or, with -1, shows) the fall damage one drop may cost, in half-hearts. */
    private static int fallDamage(CommandContext<FabricClientCommandSource> c, int health) {
        if (health >= 0) DRIVER.settings.maxFallDamagePerJump = health;
        int d = DRIVER.settings.maxFallDamagePerJump;
        c.getSource().sendFeedback(Compat.text("[MinePather] fall damage per drop: " + (d == 0 ? "none" : "up to " + hearts(d))
                + (DRIVER.settings.ignoreFallDamage ? " (ignorefall is on, so any drop is taken)" : "")));
        return 1;
    }

    /** Sets (or, with -1, shows) the health a drop must leave, in half-hearts. */
    private static int minHealth(CommandContext<FabricClientCommandSource> c, int health) {
        if (health >= 0) DRIVER.settings.minHealth = health;
        c.getSource().sendFeedback(Compat.text("[MinePather] a drop never leaves less than " + hearts(DRIVER.settings.minHealth)));
        return 1;
    }

    /** Health in half-hearts as the game counts it, with the hearts: "3 (1.5 hearts)". */
    static String hearts(int health) {
        return health + " (" + (health % 2 == 0 ? String.valueOf(health / 2) : health / 2 + ".5") + (health == 2 ? " heart)" : " hearts)");
    }

    /** A line reached the chat box (ChatReceiveMixin): the server's and the client's alike. */
    public static void received(String text) {
    }

    /** Runs "#path 1 2 3" as "/pk path 1 2 3" on the client. Returns false so the message isn't sent. */
    public static boolean chat(String message) {
        if (!message.startsWith(PREFIX)) return true;
        Minecraft mc = Minecraft.getInstance();
        String rest = message.substring(PREFIX.length()).trim();
        if (mc.getConnection() == null) return false;
        var source = (FabricClientCommandSource) mc.getConnection().getSuggestionsProvider();
        try {
            dispatcher().execute(rest.isEmpty() ? "pk" : "pk " + rest, source);
        } catch (CommandSyntaxException e) {
            source.sendError(Compat.text("[MinePather] " + e.getMessage() + ". Type #help for the commands."));
        } catch (RuntimeException e) {
            source.sendError(Compat.text("[MinePather] " + e));
        }
        return false;
    }

    private static int addCheckpoint(CommandContext<FabricClientCommandSource> c, Goal.Block g) {
        DRIVER.checkpoints.add(g);
        c.getSource().sendFeedback(Compat.text("[MinePather] checkpoint " + DRIVER.checkpoints.size() + ": " + g));
        return 1;
    }

    private static int listCheckpoints(CommandContext<FabricClientCommandSource> c) {
        if (DRIVER.checkpoints.isEmpty()) {
            c.getSource().sendFeedback(Compat.text("[MinePather] no checkpoints"));
            return 1;
        }
        StringBuilder sb = new StringBuilder("[MinePather] checkpoints, in order:");
        for (int k = 0; k < DRIVER.checkpoints.size(); k++) sb.append("\n").append(k + 1).append(": ").append(DRIVER.checkpoints.get(k));
        c.getSource().sendFeedback(Compat.text(sb.toString()));
        return 1;
    }

    private static int help(CommandContext<FabricClientCommandSource> c) {
        String version = FabricLoader.getInstance().getModContainer("minepather")
                .map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("?");
        c.getSource().sendFeedback(Compat.text("[MinePather " + version + "] " + HELP));
        return 1;
    }

    /** goto x z (or path x z): stand on top of the highest block that stops movement at that column. */
    private static int gotoTop(CommandContext<FabricClientCommandSource> c, int x, int z, boolean preview) {
        var level = Minecraft.getInstance().level;
        if (level == null || !Compat.loaded(level, x >> 4, z >> 4)) {
            c.getSource().sendError(Compat.text("[MinePather] that chunk isn't loaded, so give a height: <x> <y> <z>"));
            return 0;
        }
        // the feet stand in the top block itself when it is lower than a full one (a slab, farmland, a path)
        var feet = feetOn(level, new net.minecraft.core.BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z));
        Goal.Block g = new Goal.Block(x, feet.getY(), z);
        DRIVER.preview(g, Messages.Source.COMMAND);
        return 1;
    }

    /** How far away (blocks) the block looked at can be. */
    static final double LOOK_REACH = 192;


    /** Goes to (or, with preview, only finds and draws the path to) the block the player looks at. */
    private static void lookGoal(Minecraft mc, boolean preview) {
        if (mc.player == null || mc.level == null || mc.screen != null) return;
        Goal.Block g = lookedAt(mc);
        if (g == null) {
            Messages.show("Not looking at a block (within " + (int) LOOK_REACH + " blocks, in loaded chunks)", Screens.GREY, Messages.KEY);
            return;
        }
        // started with a key: the run reports on screen only
        DRIVER.preview(g, Messages.Source.KEY);
    }

    /** Adds a checkpoint on the block the player looks at, and says so on screen. */
    private static void lookCheckpoint(Minecraft mc) {
        if (mc.player == null || mc.level == null || mc.screen != null) return;
        Goal.Block g = lookedAt(mc);
        if (g == null) {
            Messages.show("Not looking at a block (within " + (int) LOOK_REACH + " blocks, in loaded chunks)", Screens.GREY, Messages.KEY);
            return;
        }
        DRIVER.checkpoints.add(g);
        Messages.show("Checkpoint " + DRIVER.checkpoints.size() + " added: " + g, Screens.WHITE, Messages.KEY);
    }

    /** Removes the last checkpoint, and says so on screen. */
    private static void removeLastCheckpoint(Minecraft mc) {
        if (mc.player == null || mc.screen != null) return;
        int n = DRIVER.checkpoints.size();
        if (n == 0) {
            Messages.show("No checkpoints to remove", Screens.GREY, Messages.KEY);
            return;
        }
        Goal.Block removed = DRIVER.checkpoints.remove(n - 1);
        Messages.show("Checkpoint " + n + " removed: " + removed, Screens.WHITE, Messages.KEY);
    }

    /**
     * Where the feet go for the block looked at: on top of it (in it, for a slab, a carpet or a flower; the goal is
     * the block the feet end up in). Looking at the side of a block with no room on top, the floor in front of that
     * side instead.
     */
    static Goal.Block lookedAt(Minecraft mc) {
        var hit = FreecamMod.eye(mc).pick(LOOK_REACH, Compat.partialTick(mc), false); // the free camera in freecam
        if (!(hit instanceof net.minecraft.world.phys.BlockHitResult b) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK)
            return null;
        var level = mc.level;
        net.minecraft.core.BlockPos pos = b.getBlockPos();
        net.minecraft.core.BlockPos feet = feetOn(level, pos);
        if (room(level, feet) || b.getDirection() == net.minecraft.core.Direction.UP) return new Goal.Block(feet.getX(), feet.getY(), feet.getZ());
        // no room on top (a wall under a ceiling): the floor in front of the face looked at, down to 16 below
        net.minecraft.core.BlockPos at = pos.relative(b.getDirection());
        for (int k = 0; k < 16 && at.getY() > Compat.minY(level); k++, at = at.below()) {
            if (!room(level, at)) break;
            net.minecraft.core.BlockPos under = at.below();
            if (!level.getBlockState(under).getCollisionShape(level, under).isEmpty()) {
                net.minecraft.core.BlockPos f = feetOn(level, under);
                return new Goal.Block(f.getX(), f.getY(), f.getZ());
            }
        }
        return new Goal.Block(feet.getX(), feet.getY(), feet.getZ());
    }

    /** The block the feet are in standing on top of pos: pos itself for a block lower than a full one. */
    static net.minecraft.core.BlockPos feetOn(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        var shape = level.getBlockState(pos).getCollisionShape(level, pos);
        if (shape.isEmpty()) return pos; // a flower, tall grass: the feet stand in it
        return pos.above((int) Math.floor(shape.max(net.minecraft.core.Direction.Axis.Y)));
    }

    /** Nothing to bump into where the feet and the head would be (the feet block may hold a slab's top half). */
    static boolean room(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos feet) {
        net.minecraft.core.BlockPos head = feet.above();
        var low = level.getBlockState(feet).getCollisionShape(level, feet);
        return (low.isEmpty() || low.max(net.minecraft.core.Direction.Axis.Y) <= 0.5)
                && level.getBlockState(head).getCollisionShape(level, head).isEmpty();
    }

    // ---- #find: the easter egg hunt finder (see Finder)

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> findCommand() {
        return literal("find")
                .executes(c -> say(c, Finder.summary(Minecraft.getInstance())))
                .then(literal("off").executes(MinePatherClient::findOff))
                .then(literal("stop").executes(MinePatherClient::findOff))
                .then(literal("list").executes(c -> say(c, Finder.list(Minecraft.getInstance(), 10))))
                .then(literal("next").executes(c -> findNext(Minecraft.getInstance(), Messages.Source.COMMAND)))
                .then(literal("reset").executes(c -> {
                    Finder.forgetFound();
                    return say(c, "forgot which blocks were found in this world; they all count as still to find");
                }))
                .then(literal("this").executes(MinePatherClient::findThis))
                .then(literal("entity").then(argument("types", StringArgumentType.greedyString()).suggests(MinePatherClient::entityNames)
                        .executes(c -> {
                            String text = StringArgumentType.getString(c, "types");
                            if (java.util.Arrays.stream(text.trim().split("[\\s,]+")).anyMatch(n -> n.equalsIgnoreCase("player") || n.equalsIgnoreCase("minecraft:player")))
                                return fail(c, "players can't be hunted in this edition");
                            String why = Finder.startEntities(java.util.Arrays.stream(text.trim().split("[\\s,]+")).filter(n -> !n.isEmpty()).toList());
                            if (why != null) {
                                c.getSource().sendError(Compat.text("[MinePather] " + why));
                                return 0;
                            }
                            return say(c, "looking for " + Finder.what + ": they glow through walls; "
                                    + findNextKey.getTranslatedKeyMessage().getString() + " goes to the nearest, #find off ends it");
                        })))
                .then(literal("biome").then(argument("id", StringArgumentType.greedyString()).suggests(MinePatherClient::biomeNames).executes(c -> {
                    Finder.startBiome(StringArgumentType.getString(c, "id"));
                    return say(c, "looking for " + Finder.what + " in the loaded chunks; #find off ends it");
                })))
                .then(literal("cluster").then(argument("size", IntegerArgumentType.integer(2, 4096))
                        .then(argument("blocks", StringArgumentType.greedyString()).suggests(MinePatherClient::blockNames)
                                .executes(c -> findBlocks(c, StringArgumentType.getString(c, "blocks"), i(c, "size"))))))
                .then(literal("area")
                        .then(literal("off").executes(c -> {
                            Finder.setArea(null);
                            return say(c, "the hunt looks everywhere again");
                        }))
                        .then(literal("here").then(argument("radius", IntegerArgumentType.integer(1, 512)).executes(c -> {
                            LocalPlayer p = player(c);
                            int r = i(c, "radius"), x = Compat.blockX(p), y = Compat.blockY(p), z = Compat.blockZ(p);
                            return findArea(c, new int[]{x - r, y - r, z - r, x + r, y + r, z + r});
                        })))
                        .then(argument("x1", IntegerArgumentType.integer()).then(argument("y1", IntegerArgumentType.integer())
                                .then(argument("z1", IntegerArgumentType.integer()).then(argument("x2", IntegerArgumentType.integer())
                                        .then(argument("y2", IntegerArgumentType.integer()).then(argument("z2", IntegerArgumentType.integer())
                                                .executes(c -> findArea(c, new int[]{i(c, "x1"), i(c, "y1"), i(c, "z1"),
                                                        i(c, "x2"), i(c, "y2"), i(c, "z2")})))))))))
                .then(argument("blocks", StringArgumentType.greedyString()).suggests(MinePatherClient::blockNames)
                        .executes(c -> findBlocks(c, StringArgumentType.getString(c, "blocks"), 0)));
    }

    /** #checkpoint move: checkpoint {@code n} goes to place {@code to}; a goto reads the new order on its next leg. */
    private static int moveCheckpoint(CommandContext<FabricClientCommandSource> c, int n, int to) {
        int size = DRIVER.checkpoints.size();
        if (n > size || to > size) {
            c.getSource().sendError(Compat.text("[MinePather] there are " + size + " checkpoints"));
            return 0;
        }
        io.github.svgbml.minepather.core.io.CheckpointSets.move(DRIVER.checkpoints, n - 1, to - 1);
        return say(c, "moved checkpoint " + n + " to " + to + ": " + DRIVER.checkpoints.get(to - 1));
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> setNames(
            CommandContext<FabricClientCommandSource> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        return net.minecraft.commands.SharedSuggestionProvider.suggest(
                Config.world() == null ? java.util.List.of() : Config.sets.names(Config.world()), b);
    }

    /** The world checkpoint sets belong to; null (with an error said) before one is joined. */
    private static String setWorld(CommandContext<FabricClientCommandSource> c) {
        String w = Config.world();
        if (w == null) c.getSource().sendError(Compat.text("[MinePather] join a world first"));
        return w;
    }

    private static int saveSet(CommandContext<FabricClientCommandSource> c, String name) {
        String w = setWorld(c);
        if (w == null) return 0;
        int n = DRIVER.checkpoints.size();
        if (n == 0) {
            c.getSource().sendError(Compat.text("[MinePather] no checkpoints to save (#checkpoint add or here)"));
            return 0;
        }
        boolean had = Config.sets.load(w, name) != null;
        Config.sets.save(w, name, DRIVER.checkpoints);
        return say(c, (had ? "replaced checkpoint set " : "saved checkpoint set ") + name + " (" + n + (n == 1 ? " checkpoint)" : " checkpoints)"));
    }

    private static int loadSet(CommandContext<FabricClientCommandSource> c, String name) {
        String w = setWorld(c);
        if (w == null) return 0;
        java.util.List<Goal.Block> points = Config.sets.load(w, name);
        if (points == null) return noSet(c, w, name);
        DRIVER.checkpoints.clear();
        DRIVER.checkpoints.addAll(points);
        return say(c, "loaded checkpoint set " + name + ": " + points.size() + (points.size() == 1 ? " checkpoint" : " checkpoints"));
    }

    private static int deleteSet(CommandContext<FabricClientCommandSource> c, String name) {
        String w = setWorld(c);
        if (w == null) return 0;
        if (!Config.sets.delete(w, name)) return noSet(c, w, name);
        return say(c, "deleted checkpoint set " + name);
    }

    private static int listSets(CommandContext<FabricClientCommandSource> c) {
        String w = setWorld(c);
        if (w == null) return 0;
        var names = Config.sets.names(w);
        if (names.isEmpty()) return say(c, "no checkpoint sets in this world (#checkpoint save <name>)");
        java.util.List<String> each = new java.util.ArrayList<>();
        for (String n : names) each.add(n + " (" + Config.sets.load(w, n).size() + ")");
        return say(c, "checkpoint sets here: " + String.join(", ", each));
    }

    private static int noSet(CommandContext<FabricClientCommandSource> c, String w, String name) {
        var names = Config.sets.names(w);
        c.getSource().sendError(Compat.text("[MinePather] no checkpoint set " + name + " in this world"
                + (names.isEmpty() ? " (#checkpoint save <name>)" : "; sets: " + String.join(", ", names))));
        return 0;
    }

    /**
     * #path forward (draw true), and the goto to the same spot: the farthest spot you can get to along your view
     * (core GoalPick), once the tools thread has found it.
     */
    private static int forward(CommandContext<FabricClientCommandSource> c, int blocks, boolean draw) {
        String why = ReachView.forward(Minecraft.getInstance(), blocks, g -> {
            if (g == null) {
                Messages.say(Messages.Source.COMMAND, "nothing reachable ahead within " + blocks + " blocks", true);
                return;
            }
            DRIVER.preview(g, Messages.Source.COMMAND);
        });
        if (why != null) {
            c.getSource().sendError(Compat.text("[MinePather] " + why));
            return 0;
        }
        return 1;
    }

    /** #reach [seconds] | off: the reach map (ReachView). */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> reachCommand() {
        return literal("reach").executes(c -> reach(c, 10))
                .then(literal("off").executes(c -> {
                    boolean was = ReachView.on();
                    ReachView.clear();
                    return say(c, was ? "reach map cleared" : "no reach map shown");
                }))
                .then(argument("seconds", IntegerArgumentType.integer(1, 30)).executes(c -> reach(c, i(c, "seconds"))));
    }

    /** #glide [fireworks <0-3> [flight <1-3>]] | off | record [stop]: the glide map (GlideView) and the recorder. */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> glideCommand() {
        return literal("glide").executes(c -> glide(c, 0, 1))
                .then(literal("off").executes(c -> {
                    boolean was = GlideView.on();
                    GlideView.clear();
                    return say(c, was ? "glide map cleared" : "no glide map shown");
                }))
                .then(literal("fireworks").then(argument("rockets", IntegerArgumentType.integer(0, 3))
                        .executes(c -> glide(c, i(c, "rockets"), 1))
                        .then(literal("flight").then(argument("flight", IntegerArgumentType.integer(1, 3))
                                .executes(c -> glide(c, i(c, "rockets"), i(c, "flight")))))))
                .then(literal("record").executes(c -> say(c, GlideRecorder.start(Minecraft.getInstance())))
                        .then(literal("stop").executes(c -> say(c, GlideRecorder.stop(Minecraft.getInstance())))));
    }

    private static int glide(CommandContext<FabricClientCommandSource> c, int rockets, int flight) {
        String why = GlideView.start(Minecraft.getInstance(), new io.github.svgbml.minepather.core.plan.Glides.Options(rockets, flight, -1));
        if (why != null) {
            c.getSource().sendError(Compat.text("[MinePather] " + why));
            return 0;
        }
        return say(c, "working out where a glide from here lands"
                + (rockets == 0 ? "" : " with " + rockets + " rocket" + (rockets == 1 ? "" : "s") + " of flight " + flight) + "...");
    }

    private static int reach(CommandContext<FabricClientCommandSource> c, int seconds) {
        String why = ReachView.start(Minecraft.getInstance(), seconds);
        if (why != null) {
            c.getSource().sendError(Compat.text("[MinePather] " + why));
            return 0;
        }
        return say(c, "working out where you can run to within " + seconds + " s...");
    }

    /** #profile: named sets of settings, and the one a world loads when you join it. */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> profileCommand() {
        return literal("profile").executes(MinePatherClient::listProfiles)
                .then(literal("list").executes(MinePatherClient::listProfiles))
                .then(literal("save").then(argument("name", StringArgumentType.word()).suggests(MinePatherClient::profileNames)
                        .executes(c -> saveProfile(c, StringArgumentType.getString(c, "name")))))
                .then(literal("load").then(argument("name", StringArgumentType.word()).suggests(MinePatherClient::profileNames)
                        .executes(c -> loadProfile(c, StringArgumentType.getString(c, "name")))))
                .then(literal("delete").then(argument("name", StringArgumentType.word()).suggests(MinePatherClient::profileNames)
                        .executes(c -> deleteProfile(c, StringArgumentType.getString(c, "name")))))
                .then(literal("world")
                        .then(literal("none").executes(c -> worldProfile(c, null)))
                        .then(argument("name", StringArgumentType.word()).suggests(MinePatherClient::profileNames)
                                .executes(c -> worldProfile(c, StringArgumentType.getString(c, "name")))));
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> profileNames(
            CommandContext<FabricClientCommandSource> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        return net.minecraft.commands.SharedSuggestionProvider.suggest(Config.profiles.names(), b);
    }

    private static int listProfiles(CommandContext<FabricClientCommandSource> c) {
        var names = Config.profiles.names();
        if (names.isEmpty()) return say(c, "no profiles (#profile save <name>)");
        String here = Config.world() == null ? null : Config.profiles.linked(Config.world());
        return say(c, "profiles: " + String.join(", ", names) + " · this world: " + (here == null ? "none" : here));
    }

    private static int saveProfile(CommandContext<FabricClientCommandSource> c, String name) {
        boolean had = Config.profiles.get(name) != null;
        var s = io.github.svgbml.minepather.core.io.SettingsMap.of(Config.settings());
        Config.profiles.save(name, s);
        return say(c, (had ? "replaced profile " : "saved profile ") + name + " (" + s.size() + " settings)");
    }

    private static int loadProfile(CommandContext<FabricClientCommandSource> c, String name) {
        var s = Config.profiles.get(name);
        if (s == null) return noProfile(c, name);
        Config.apply(s.toJson());
        return say(c, "loaded profile " + Config.profiles.names().stream().filter(n -> n.equalsIgnoreCase(name)).findFirst().orElse(name));
    }

    private static int deleteProfile(CommandContext<FabricClientCommandSource> c, String name) {
        if (!Config.profiles.delete(name)) return noProfile(c, name);
        return say(c, "deleted profile " + name);
    }

    /** #profile world: links this world to a profile and loads it now; none unlinks it (the old settings come back in the next world without one). */
    private static int worldProfile(CommandContext<FabricClientCommandSource> c, String name) {
        String w = Config.world();
        if (w == null) {
            c.getSource().sendError(Compat.text("[MinePather] join a world first"));
            return 0;
        }
        if (name == null) {
            Config.profiles.link(w, null);
            return say(c, "this world has no profile now; the settings from before come back in the next world without one");
        }
        if (Config.profiles.get(name) == null) return noProfile(c, name);
        Config.profiles.link(w, name);
        say(c, "this world loads profile " + name + " when you join it");
        Config.enterProfile(w);
        return 1;
    }

    private static int noProfile(CommandContext<FabricClientCommandSource> c, String name) {
        var names = Config.profiles.names();
        c.getSource().sendError(Compat.text("[MinePather] no profile " + name + (names.isEmpty() ? " (#profile save <name>)" : "; profiles: " + String.join(", ", names))));
        return 0;
    }

    /** #deepplan's minutes when none are given. */
    static final int DEEP_MINUTES = 2;

    /** #deepplan: to g, or with none to the block looked at. */
    private static int deepPlan(CommandContext<FabricClientCommandSource> c, Goal.Block g, int minutes) {
        if (g == null) g = lookedAt(Minecraft.getInstance());
        if (g == null) return fail(c, "not looking at a block (within " + (int) LOOK_REACH + " blocks, in loaded chunks); or give <x> <y> <z>");
        DRIVER.deepPlan(g, minutes, Messages.Source.COMMAND);
        return 1;
    }

    private static int fail(CommandContext<FabricClientCommandSource> c, String msg) {
        c.getSource().sendError(Compat.text("[MinePather] " + msg));
        return 0;
    }

    /** #flythrough: the freecam flies the route #path drew (see Freecam.flythrough). */
    private static int flythrough(CommandContext<FabricClientCommandSource> c) {
        if (DRIVER.previewRunning()) return fail(c, "still finding the route");
        if (!DRIVER.hasShownPath()) return fail(c, "no route shown: #path first");
        java.util.List<double[]> path = DRIVER.shownPath();
        var route = new io.github.svgbml.minepather.core.view.Flythrough(path);
        if (route.done() || !Freecam.flythrough(Minecraft.getInstance(), path)) return fail(c, "the route is too short to fly");
        return say(c, String.format(java.util.Locale.ROOT, "flythrough: %d blocks, %d s at %d blocks/s; scroll for faster or slower, Esc ends it",
                Math.round(route.length()), Math.round(route.seconds()), Math.round(route.speed())));
    }

    /** #train: lesson n on the ground ahead (0: every lesson is passed). */
    private static int train(CommandContext<FabricClientCommandSource> c, int n) {
        if (n == 0) return say(c, "every lesson is passed here; #train <number or kind> does one again, #train list lists them");
        boolean[] failed = {false};
        String said = Train.start(Minecraft.getInstance(), n, failed);
        return failed[0] ? fail(c, said) : say(c, said);
    }

    private static int say(CommandContext<FabricClientCommandSource> c, String msg) {
        c.getSource().sendFeedback(Compat.text("[MinePather] " + msg));
        return 1;
    }

    private static int findOff(CommandContext<FabricClientCommandSource> c) {
        boolean was = Finder.on();
        Finder.stop();
        return say(c, was ? "hunt ended (what you found is kept for this world)" : "no hunt running");
    }

    private static int findBlocks(CommandContext<FabricClientCommandSource> c, String text, int clusterMin) {
        java.util.List<String> names = java.util.Arrays.stream(text.trim().split("[\\s,]+")).filter(n -> !n.isEmpty()).toList();
        String label = names.stream().map(io.github.svgbml.minepather.core.find.Hunt::plain).collect(java.util.stream.Collectors.joining(", "));
        String why = Finder.startBlocks(names, clusterMin, null, label);
        if (why != null) {
            c.getSource().sendError(Compat.text("[MinePather] " + why));
            return 0;
        }
        return say(c, (clusterMin > 0 ? "looking for groups of " + clusterMin + "+ " : "looking for ") + label
                + " in the loaded chunks" + (Finder.hunt.area() != null ? " of the area" : "") + "; "
                + findNextKey.getTranslatedKeyMessage().getString() + " goes to the nearest, #find off ends it");
    }

    private static int findThis(CommandContext<FabricClientCommandSource> c) {
        Minecraft mc = Minecraft.getInstance();
        var hit = FreecamMod.eye(mc).pick(LOOK_REACH, Compat.partialTick(mc), false); // the free camera in freecam
        if (!(hit instanceof net.minecraft.world.phys.BlockHitResult b) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) {
            c.getSource().sendError(Compat.text("[MinePather] look at the block to hunt first"));
            return 0;
        }
        var pos = b.getBlockPos();
        String id = io.github.svgbml.minepather.core.find.Hunt.plain(Compat.blockId(mc.level.getBlockState(pos).getBlock()));
        String skin = Compat.skin(mc.level.getBlockEntity(pos));
        // a head on a wall and on the floor are two blocks: hunt both
        String name = id.replace("_wall_", "_");
        String why = Finder.startBlocks(java.util.List.of(name), 0, skin, skin != null ? "this head" : name);
        if (why != null) {
            c.getSource().sendError(Compat.text("[MinePather] " + why));
            return 0;
        }
        return say(c, "looking for " + (skin != null ? "heads with this skin" : name) + " in the loaded chunks; "
                + findNextKey.getTranslatedKeyMessage().getString() + " goes to the nearest, #find off ends it");
    }

    private static int findArea(CommandContext<FabricClientCommandSource> c, int[] box) {
        Finder.setArea(box);
        int[] a = Finder.hunt.area();
        return say(c, "the hunt keeps to " + a[0] + " " + a[1] + " " + a[2] + " to " + a[3] + " " + a[4] + " " + a[5]
                + (Finder.on() ? "" : " (start one with #find <block>)") + "; #find area off lifts it");
    }

    /** Goes to (in this edition: shows the path to) the nearest block the hunt shows still to find. */
    static int findNext(Minecraft mc, Messages.Source from) {
        if (!Finder.on()) {
            Messages.say(from, "No hunt running: #find <block> starts one", true);
            return 0;
        }
        int[] at = Finder.next(mc);
        if (at == null) {
            Messages.say(from, Finder.summary(mc), true);
            return 0;
        }
        Goal.Block g = Finder.entityHunt() ? standAt(mc.level, Finder.nearestEntity(mc)) : Finder.goalNear(mc.level, at);
        DRIVER.preview(g, from);
        return 1;
    }

    /** Entity type ids for the last word typed after #find entity. */
    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> entityNames(
            CommandContext<FabricClientCommandSource> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        String typed = b.getRemaining();
        int cut = Math.max(typed.lastIndexOf(' '), typed.lastIndexOf(',')) + 1;
        var names = new java.util.ArrayList<String>();
        for (var t : Compat.entityTypes()) names.add(io.github.svgbml.minepather.core.find.Hunt.plain(Compat.entityId(t)));
        return net.minecraft.commands.SharedSuggestionProvider.suggest(names, b.createOffset(b.getStart() + cut));
    }

    /** The world's biome ids for #find biome. */
    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> biomeNames(
            CommandContext<FabricClientCommandSource> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        var lvl = Minecraft.getInstance().level;
        if (lvl == null) return b.buildFuture();
        return net.minecraft.commands.SharedSuggestionProvider.suggest(
                Compat.biomeIds(lvl).stream().map(io.github.svgbml.minepather.core.find.Hunt::plain).toList(), b);
    }

    /** Block ids for the last word typed after #find (and #find cluster N). */
    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> blockNames(
            CommandContext<FabricClientCommandSource> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        String typed = b.getRemaining();
        int cut = Math.max(typed.lastIndexOf(' '), typed.lastIndexOf(',')) + 1;
        var names = new java.util.ArrayList<String>();
        for (var block : Compat.blocks()) names.add(io.github.svgbml.minepather.core.find.Hunt.plain(Compat.blockId(block)));
        return net.minecraft.commands.SharedSuggestionProvider.suggest(names, b.createOffset(b.getStart() + cut));
    }

    private static int i(CommandContext<FabricClientCommandSource> c, String name) {
        return IntegerArgumentType.getInteger(c, name);
    }

    private static LocalPlayer player(CommandContext<FabricClientCommandSource> c) {
        return c.getSource().getPlayer();
    }

    /** How far around the player #forget here reaches, in blocks. */
    static final int FORGET_RADIUS = 16;

    /** #forget: clears the route memory of this world and dimension; with here, only the sections near the player. */
    private static int forget(CommandContext<FabricClientCommandSource> c, boolean here) {
        var memory = Memory.current();
        if (memory == null) return 0;
        LocalPlayer p = player(c);
        int n = here ? memory.forgetNear(p.getX(), p.getY(), p.getZ(), FORGET_RADIUS) : memory.forget();
        Memory.save(true);
        c.getSource().sendFeedback(Compat.text("[MinePather] forgot " + n + " remembered section" + (n == 1 ? "" : "s")
                + (here ? " within " + FORGET_RADIUS + " blocks of you" : " in this world (" + Compat.dimension(Minecraft.getInstance().level) + ")")));
        return 1;
    }


    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> sharedNames(
            CommandContext<FabricClientCommandSource> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        return net.minecraft.commands.SharedSuggestionProvider.suggest(Memory.sharedFiles(), b);
    }

    /** #memory export [name]: this world's route memory to minepather/shared/&lt;name&gt;.txt, to give to a friend. */
    private static int exportMemory(CommandContext<FabricClientCommandSource> c, String name) {
        var memory = Memory.current();
        if (memory == null) return 0;
        if (memory.isEmpty()) {
            c.getSource().sendError(Compat.text("[MinePather] no remembered routes here to export"));
            return 0;
        }
        try {
            Path to = Memory.exportTo(name == null ? Memory.defaultName() : name);
            int n = io.github.svgbml.minepather.core.memory.RouteMemory.read(to).sections().size();
            return say(c, "exported " + n + " section" + (n == 1 ? "" : "s") + " to "
                    + FabricLoader.getInstance().getGameDir().relativize(to).toString().replace('\\', '/')
                    + "; give the file to a friend, who puts it in minepather/shared and runs #memory import "
                    + to.getFileName().toString().replaceFirst("\\.txt$", ""));
        } catch (java.io.IOException | RuntimeException e) {
            c.getSource().sendError(Compat.text("[MinePather] couldn't export the route memory: " + e.getMessage()));
            return 0;
        }
    }

    /** #memory import &lt;name&gt;: adds minepather/shared/&lt;name&gt;.txt to this world's route memory (see Memory.importFrom). */
    private static int importMemory(CommandContext<FabricClientCommandSource> c, String name) {
        try {
            int[] n = Memory.importFrom(name);
            if (n == null) return 0;
            String had = n[1] == 0 ? "" : " (" + (n[0] == 0 ? "all " : "") + n[1] + " you already had)";
            return say(c, "imported " + n[0] + " section" + (n[0] == 1 ? "" : "s") + had
                    + (n[0] > 0 ? "; #forget undo takes them out again" : ""));
        } catch (java.nio.file.NoSuchFileException e) {
            c.getSource().sendError(Compat.text("[MinePather] no file " + name + ".txt in minepather/shared"));
            return 0;
        } catch (java.io.IOException | RuntimeException e) {
            c.getSource().sendError(Compat.text("[MinePather] couldn't import " + name + ": " + e.getMessage()));
            return 0;
        }
    }

    /** #share: the last goto's or #path's legs and the remembered sections its path stands on, as a code on the clipboard. */
    private static int share(CommandContext<FabricClientCommandSource> c) {
        Minecraft mc = Minecraft.getInstance();
        Driver.ReportStart start = DRIVER.reportStart();
        if (start == null || start.goals().isEmpty() || mc.level == null) {
            c.getSource().sendError(Compat.text("[MinePather] nothing to share: #path a route first"));
            return 0;
        }
        var legs = start.goals();
        var sections = DRIVER.shareSections();
        String code = io.github.svgbml.minepather.core.io.RouteCode.encode(legs, sections, Compat.dimension(mc.level));
        mc.keyboardHandler.setClipboard(code);
        int cps = legs.size() - 1;
        return say(c, "copied a " + code.length() + "-character route code (" + (cps == 0 ? "" : cps + (cps == 1 ? " checkpoint, " : " checkpoints, "))
                + "goal " + legs.get(cps) + ", " + sections.size() + (sections.size() == 1 ? " section" : " sections")
                + "). Paste it to a friend; they run #import");
    }

    /**
     * #import [code]: a route code from #share (the argument, else the clipboard): its checkpoints become yours, its
     * sections join the memory as a shown route (not saved), and #path finds the way to its goal along them.
     */
    private static int importRoute(CommandContext<FabricClientCommandSource> c, String code) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return 0;
        if (code == null) code = mc.keyboardHandler.getClipboard();
        if (code == null || code.isBlank()) {
            c.getSource().sendError(Compat.text("[MinePather] the clipboard is empty: copy a route code first, or #import <code>"));
            return 0;
        }
        io.github.svgbml.minepather.core.io.RouteCode.Decoded d;
        try {
            d = io.github.svgbml.minepather.core.io.RouteCode.decode(code);
        } catch (IllegalArgumentException e) {
            c.getSource().sendError(Compat.text("[MinePather] can't import that route code: " + e.getMessage()));
            return 0;
        }
        String here = Compat.dimension(mc.level);
        if (!d.dimension().equals(here)) {
            c.getSource().sendError(Compat.text("[MinePather] that route is in " + d.dimension().replace("minecraft:", "")
                    + " and you are in " + here.replace("minecraft:", "") + ": go there, then #import again"));
            return 0;
        }
        var legs = d.legs();
        DRIVER.checkpoints.clear();
        for (int i = 0; i < legs.size() - 1; i++) DRIVER.checkpoints.add((Goal.Block) legs.get(i));
        var memory = Memory.current();
        int added = memory == null ? 0 : memory.addShown(d.sections()).size();
        int cps = legs.size() - 1;
        say(c, "imported " + (cps == 0 ? "" : cps + (cps == 1 ? " checkpoint and " : " checkpoints and ")) + added
                + (added == 1 ? " section" : " sections") + (added < d.sections().size() ? " (" + (d.sections().size() - added) + " you already had)" : "")
                + "; finding the path…");
        DRIVER.preview(legs.get(cps), Messages.Source.COMMAND);
        return 1;
    }

    /** #forget undo: back to the memory file as it was before the last save (see Memory.restore). */
    private static int forgetUndo(CommandContext<FabricClientCommandSource> c) {
        try {
            int n = Memory.restore();
            if (n < 0) {
                c.getSource().sendError(Compat.text("[MinePather] no backup to restore"));
                return 0;
            }
            c.getSource().sendFeedback(Compat.text("[MinePather] route memory restored from the last backup (" + n + " section"
                    + (n == 1 ? "" : "s") + ")"));
            return 1;
        } catch (java.io.IOException | RuntimeException e) {
            c.getSource().sendError(Compat.text("[MinePather] couldn't restore the route memory: " + e.getMessage()));
            return 0;
        }
    }


    /** Checks the built-in shape library against every block state and writes .minecraft/minepather/hitboxes.txt. */
    private static int hitboxes(CommandContext<FabricClientCommandSource> c) {
        try {
            HitboxScan scan = new HitboxScan().run();
            Path file = FabricLoader.getInstance().getGameDir().resolve("minepather").resolve("hitboxes.txt");
            scan.write(file);
            c.getSource().sendFeedback(Compat.text("[MinePather] " + scan.states + " block states: " + scan.matched
                    + " match, " + scan.mismatches.size() + " differ, " + scan.skipped + " skipped. Report: " + file));
            return 1;
        } catch (Exception e) {
            c.getSource().sendError(Compat.text("[MinePather] hitbox scan failed: " + e));
            return 0;
        }
    }

    /** Saves every loaded chunk within r chunks of the player, full height. */
    /** Largest export radius in blocks (a cube) and in chunks; corners take any size. */
    static final int MAX_EXPORT_RADIUS = 256, MAX_EXPORT_CHUNKS = 32;
    /** Time an export reads blocks per game tick: a big area is read over many ticks instead of freezing the game. */
    static final long EXPORT_NANOS_PER_TICK = 20_000_000L;

    /** below and above: the height band around the player's feet, or -1 for the whole build height. */
    private static int exportChunks(CommandContext<FabricClientCommandSource> c, int r, int below, int above) {
        var level = Minecraft.getInstance().level;
        LocalPlayer p = player(c);
        int cx = Compat.blockX(p) >> 4, cz = Compat.blockZ(p) >> 4, loaded = 0;
        for (int x = cx - r; x <= cx + r; x++)
            for (int z = cz - r; z <= cz + r; z++)
                if (Compat.loaded(level, x, z)) loaded++;
        int side = 2 * r + 1;
        c.getSource().sendFeedback(Compat.text("[MinePather] " + loaded + " of " + side * side
                + " chunks are loaded; unloaded ones are saved as air"));
        int lo = below < 0 ? Compat.minY(level) : Compat.blockY(p) - below;
        int hi = above < 0 ? Compat.maxY(level) : Compat.blockY(p) + above;
        return export(c, (cx - r) * 16, lo, (cz - r) * 16, (cx + r) * 16 + 15, hi, (cz + r) * 16 + 15);
    }

    /** The export in progress, or null. */
    private static Export exporting;

    /**
     * Saves the area to .minecraft/minepather/exports for the offline lab. Works on servers too. The blocks are read
     * on the game thread, a slice every tick (see {@link #EXPORT_NANOS_PER_TICK}); the file is written on another.
     */
    private static int export(CommandContext<FabricClientCommandSource> c, int x1, int y1, int z1, int x2, int y2, int z2) {
        return export(c, x1, y1, z1, x2, y2, z2, "exporting", Export::writeMap);
    }

    /** What an export does with the blocks once read, off the game thread: writes a file, gives the chat line. */
    interface Finish {
        Done write(MapFile m, String time) throws Exception;
    }

    /** A finished export's chat line, and the toast's title and text. */
    record Done(String message, String toastTitle, String toastText) {}

    /** The same, finished by {@code finish} (a report or a station instead of a plain map); verb starts the chat line. */
    private static int export(CommandContext<FabricClientCommandSource> c, int x1, int y1, int z1, int x2, int y2, int z2,
                              String verb, Finish finish) {
        var level = Minecraft.getInstance().level;
        LocalPlayer p = player(c);
        if (exporting != null) {
            c.getSource().sendError(Compat.text("[MinePather] an export is already running (export cancel to stop it)"));
            return 0;
        }
        int lo = Math.max(Math.min(y1, y2), Compat.minY(level)), hi = Math.min(Math.max(y1, y2), Compat.maxY(level));
        if (lo > hi) {
            c.getSource().sendError(Compat.text("[MinePather] that area is outside the build height"));
            return 0;
        }
        int[] box = {Math.min(x1, x2), lo, Math.min(z1, z2), Math.max(x1, x2), hi, Math.max(z1, z2)};
        long blocks = (long) (box[3] - box[0] + 1) * (box[4] - box[1] + 1) * (box[5] - box[2] + 1);
        exporting = new Export(level, box, new double[]{p.getX(), p.getY(), p.getZ(), Compat.yaw(p)}, blocks, finish);
        c.getSource().sendFeedback(Compat.text(String.format(java.util.Locale.ROOT,
                "[MinePather] " + verb + " %dx%dx%d blocks (%.1f million)...", box[3] - box[0] + 1, box[4] - box[1] + 1,
                box[5] - box[2] + 1, blocks / 1e6)));
        return 1;
    }

    private static final class Export {
        final net.minecraft.client.multiplayer.ClientLevel level;
        final MapFile.Source source;
        final MapFile.Builder builder;
        final int[] box;
        final double[] player;
        final long blocks, started = System.nanoTime();
        final Finish finish;
        int shown;

        Export(net.minecraft.client.multiplayer.ClientLevel level, int[] box, double[] player, long blocks, Finish finish) {
            this.finish = finish;
            this.level = level;
            this.source = Snapshot.source(level);
            this.builder = new MapFile.Builder(box[0], box[1], box[2], box[3], box[4], box[5]);
            this.box = box;
            this.player = player;
            this.blocks = blocks;
        }

        void tick(Minecraft mc) {
            if (mc.level != level || mc.player == null) {
                exporting = null; // left the world
                return;
            }
            if (!builder.step(source, System.nanoTime() + EXPORT_NANOS_PER_TICK)) {
                int pct = (int) (builder.progress() * 100);
                if (blocks > 20_000_000 && pct / 10 > shown / 10) {
                    shown = pct;
                    mc.player.displayClientMessage(Compat.text("[MinePather] export " + pct + "%"), true);
                }
                return;
            }
            exporting = null;
            MapFile m = builder.finish();
            m.mc = io.github.svgbml.minepather.core.physics.MoveRules.current.version; // the lab plans with these rules
            m.player = player;
            m.commands = Snapshot.commands(level, box);
            String time = String.format(java.util.Locale.ROOT, "%.0f s", (System.nanoTime() - started) / 1e9);
            java.util.concurrent.CompletableFuture.runAsync(() -> {
                Done done;
                try {
                    done = finish.write(m, time);
                } catch (Exception e) {
                    done = new Done("[MinePather] saving failed: " + e.getMessage(), null, null);
                }
                Done d = done;
                mc.execute(() -> {
                    if (mc.player != null) mc.player.displayClientMessage(Compat.text(d.message()), false);
                    if (d.toastTitle() != null) Driver.toast(d.toastTitle(), d.toastText());
                });
            });
        }

        /** The plain #export: the map file in minepather/exports. */
        static Done writeMap(MapFile m, String time) throws Exception {
            Path file = folder("exports").resolve("map-" + stamp() + ".json");
            m.write(file);
            return new Done(String.format(java.util.Locale.ROOT, "[MinePather] exported %dx%dx%d blocks (%d block types) in %s to %s",
                    m.size[0], m.size[1], m.size[2], m.palette.size() - 1, time, file), "Chunks saved", file.getFileName().toString());
        }
    }

    /** .minecraft/minepather/&lt;name&gt;. */
    static Path folder(String name) {
        return FabricLoader.getInstance().getGameDir().resolve("minepather").resolve(name);
    }

    /** The time now, for file names: yyyyMMdd-HHmmss. */
    static String stamp() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
    }

    /**
     * #report: the chunks within the export radius, full height, with the last goto's or path's start, goals and
     * settings and its last plans, for the lab (Lab --report).
     */
    private static int report(CommandContext<FabricClientCommandSource> c) {
        Driver.ReportStart r = DRIVER.reportStart();
        if (r == null) {
            c.getSource().sendError(Compat.text("[MinePather] nothing to report yet: run a #path first"));
            return 0;
        }
        var level = Minecraft.getInstance().level;
        LocalPlayer p = player(c);
        int cx = Compat.blockX(p) >> 4, cz = Compat.blockZ(p) >> 4, k = exportRadius;
        com.google.gson.JsonObject settings = io.github.svgbml.minepather.core.io.ReportFile.settings(DRIVER.settings);
        java.util.List<io.github.svgbml.minepather.core.io.ReportFile.PlanLine> plans = DRIVER.lastPlans();
        String mcVersion = io.github.svgbml.minepather.core.physics.MoveRules.current.version;
        return export(c, (cx - k) * 16, Compat.minY(level), (cz - k) * 16, (cx + k) * 16 + 15, Compat.maxY(level), (cz + k) * 16 + 15,
                "saving a report of", (m, time) -> {
                    Path file = folder("reports").resolve("report-" + stamp() + ".json");
                    io.github.svgbml.minepather.core.io.ReportFile.write(file,
                            new io.github.svgbml.minepather.core.io.ReportFile.Report(m, r.start(), r.goals(), settings, plans, mcVersion));
                    return new Done("[MinePather] report saved: " + file + " (run it in the lab with --report)", "Report saved",
                            file.getFileName().toString());
                });
    }

    // ---- course packs (#course, #path course)

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> courseCommand() {
        return literal("course").executes(MinePatherClient::listCourses)
                .then(literal("list").executes(MinePatherClient::listCourses))
                .then(literal("save").then(argument("name", StringArgumentType.word()).suggests(MinePatherClient::courseNames)
                        .executes(c -> saveCourse(c, StringArgumentType.getString(c, "name")))))
                .then(literal("load").executes(c -> loadCourse(c, null))
                        .then(argument("name", StringArgumentType.word()).suggests(MinePatherClient::courseNames)
                                .executes(c -> loadCourse(c, StringArgumentType.getString(c, "name")))))
                .then(literal("unload").executes(c -> say(c, Courses.unload())));
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> courseNames(
            CommandContext<FabricClientCommandSource> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        return net.minecraft.commands.SharedSuggestionProvider.suggest(Courses.ids(), b);
    }

    /** #course: the packs, with the one loaded and the one recognised here marked. */
    private static int listCourses(CommandContext<FabricClientCommandSource> c) {
        java.util.List<KnownCourse> packs = Courses.packs();
        if (packs.isEmpty()) return say(c, "no course packs (#course save <name>)");
        StringBuilder b = new StringBuilder(packs.size() + (packs.size() == 1 ? " course pack:" : " course packs:"));
        String world = Config.world(Minecraft.getInstance());
        for (KnownCourse k : packs) {
            int n = k.stages().size();
            b.append("\n").append(k.id()).append(k.name().equals(k.id()) ? "" : " (" + k.name() + ")").append(" · ");
            if (world == null) b.append(n).append(n == 1 ? " stage" : " stages");
            else {
                // how much of it is done here: "2 of 3 stages · 67% · best 41.2 s"
                var done = io.github.svgbml.minepather.core.view.Completion.of(k, Stats.trials, world);
                var best = Stats.trials.best(world, io.github.svgbml.minepather.core.io.TrialRecords.pack(k.id()));
                b.append(done.done()).append(" of ").append(n).append(n == 1 ? " stage · " : " stages · ")
                        .append(Math.round(done.share() * 100)).append('%');
                if (best != null) b.append(" · best ").append(io.github.svgbml.minepather.core.view.Trial.seconds(best.ticks())).append(" s");
            }
            if (Courses.loaded != null && Courses.loaded.id().equals(k.id())) b.append(" (loaded)");
            if (Courses.recognised != null && Courses.recognised.id().equals(k.id())) b.append(" (recognised here)");
        }
        return say(c, b.toString());
    }

    /**
     * #course save &lt;name&gt;: a pack of the checkpoints: stage 1 from where you stand to checkpoint 1, each next one
     * from the checkpoint before to the next; the box round them; markers picked near the start; the fall rule as set.
     */
    private static int saveCourse(CommandContext<FabricClientCommandSource> c, String name) {
        if (!name.matches("[A-Za-z0-9_-]+")) return fail(c, "a course name is letters, digits, - and _");
        java.util.List<Goal.Block> cps = new java.util.ArrayList<>(DRIVER.checkpoints);
        if (cps.isEmpty()) return fail(c, "set the course's checkpoints first (the last is the finish), stand at its start, then #course save " + name);
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = player(c);
        int fall = DRIVER.settings.maxFallDamagePerJump;
        java.util.List<KnownCourse.Stage> stages = new java.util.ArrayList<>();
        double[] from = {p.getX(), p.getY(), p.getZ(), Compat.yaw(p)};
        for (int i = 0; i < cps.size(); i++) {
            Goal.Block g = cps.get(i);
            if (i > 0) {
                Goal.Block b = cps.get(i - 1);
                double dx = g.x() - b.x(), dz = g.z() - b.z();
                from = new double[]{b.x() + 0.5, b.y(), b.z() + 0.5, dx == 0 && dz == 0 ? 0 : (float) Math.toDegrees(Math.atan2(-dx, dz))};
            }
            stages.add(new KnownCourse.Stage("stage " + (i + 1), from, g, fall));
        }
        int[] area = KnownCourse.around(stages);
        double[] start = stages.get(0).start();
        int r = Courses.MARKER_BOX;
        int[] near = {Math.max(area[0], (int) Math.floor(start[0]) - r), area[1], Math.max(area[2], (int) Math.floor(start[2]) - r),
                Math.min(area[3], (int) Math.floor(start[0]) + r), area[4], Math.min(area[5], (int) Math.floor(start[2]) + r)};
        Snapshot snap = new Snapshot(mc.level, near[0], near[1], near[2], near[3], near[4], near[5]);
        boolean ignoreFall = DRIVER.settings.ignoreFallDamage;
        TOOLS.execute(() -> {
            String msg;
            try {
                java.util.List<KnownCourse.Marker> markers = KnownCourse.pickMarkers(snap.world, near, start, Courses.MARKERS);
                KnownCourse k = new KnownCourse(name, name, markers, stages, area, ignoreFall);
                Courses.save(k);
                msg = "saved course pack " + name + ": " + stages.size() + (stages.size() == 1 ? " stage, " : " stages, ")
                        + markers.size() + (markers.size() == 1 ? " marker" : " markers") + ", in .minecraft/minepather/courses/"
                        + (markers.isEmpty() ? " (no marker blocks near the start: it won't be recognised on joining)" : "");
            } catch (Exception e) {
                msg = "couldn't save course pack " + name + ": " + e.getMessage();
            }
            String m = msg;
            mc.execute(() -> Messages.chat(m));
        });
        return 1;
    }

    /** #course load [name]: the pack named, or the one recognised here. */
    private static int loadCourse(CommandContext<FabricClientCommandSource> c, String name) {
        if (Config.world(Minecraft.getInstance()) == null) return fail(c, "join a world first");
        KnownCourse k = name == null ? Courses.recognised : Courses.find(name);
        if (k == null) return fail(c, name == null ? "no course pack recognised here (#course load <name>)" : "no course pack " + name + " (#course lists them)");
        return say(c, Courses.load(k));
    }

    // ---- the time trial (#trial)

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> trialCommand() {
        return literal("trial").executes(c -> say(c, Trials.status(Minecraft.getInstance())))
                .then(literal("start").executes(c -> trialEnd(c, true)))
                .then(literal("finish").executes(c -> trialEnd(c, false)))
                .then(literal("course").executes(c -> {
                    if (!Courses.active(Minecraft.getInstance())) return fail(c, "no course pack loaded here (#course load)");
                    return say(c, Trials.course(Courses.loaded));
                }))
                .then(literal("stage").then(argument("number", IntegerArgumentType.integer(1)).executes(c -> {
                    if (!Courses.active(Minecraft.getInstance())) return fail(c, "no course pack loaded here (#course load)");
                    int n = i(c, "number"), stages = Courses.loaded.stages().size();
                    if (n > stages) return fail(c, Courses.loaded.name() + " has " + stages + (stages == 1 ? " stage" : " stages"));
                    return say(c, Trials.stage(Courses.loaded, n));
                })))
                .then(literal("best").executes(c -> say(c, Trials.bests(Minecraft.getInstance()))))
                .then(literal("ghost").executes(c -> trialGhost(c, !Trials.ghostOn))
                        .then(argument("on", BoolArgumentType.bool()).executes(c -> trialGhost(c, BoolArgumentType.getBool(c, "on")))))
                .then(literal("stop").executes(c -> say(c, Trials.stop())));
    }

    private static int trialGhost(CommandContext<FabricClientCommandSource> c, boolean on) {
        Trials.ghostOn = on;
        return say(c, "best-run ghost: " + on + (on ? " (during a trial, your best run in gold, at the same moment)" : ""));
    }

    /** #trial start, #trial finish: the block looked at (the block the feet stand in on it). */
    private static int trialEnd(CommandContext<FabricClientCommandSource> c, boolean start) {
        Goal.Block g = lookedAt(Minecraft.getInstance());
        if (g == null) return fail(c, "look at the " + (start ? "start" : "finish") + " block, then #trial " + (start ? "start" : "finish"));
        return say(c, Trials.hand(g, start));
    }

    /** #checkpoint plates [gold|iron]. */
    private static int plates(CommandContext<FabricClientCommandSource> c, String kind) {
        player(c);
        String said = Courses.plates(Minecraft.getInstance(), kind);
        if (said == null) return fail(c, "no " + (kind == null ? "gold or iron" : kind) + " weighted pressure plates "
                + (Courses.active(Minecraft.getInstance()) ? "in the course's area" : "within " + Courses.PLATES_AROUND + " blocks")
                + " (or only the one you stand on)");
        return 1;
    }

    /** #path course (preview), or its walking twin: to the loaded pack's finish, through its checkpoints. */
    private static int toCourse(CommandContext<FabricClientCommandSource> c, boolean preview) {
        if (!Courses.active(Minecraft.getInstance())) return fail(c, "no course pack loaded here (#course load)");
        return toKind(Courses.finish(Courses.loaded), preview);
    }

    /** Pad around the player and the goal a station saves, in blocks. */
    static final int STATION_PAD = 8;

    /**
     * #station &lt;name&gt;: the blocks around the player and the looked-at goal, with the player's feet and yaw as the
     * start, as a jump course station for the lab (course run --extra).
     */
    private static int station(CommandContext<FabricClientCommandSource> c) {
        String name = StringArgumentType.getString(c, "name");
        if (!name.matches("[A-Za-z0-9_-]+")) {
            c.getSource().sendError(Compat.text("[MinePather] a station name is letters, digits, - and _"));
            return 0;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = player(c);
        Goal.Block g = lookedAt(mc);
        if (g == null) {
            c.getSource().sendError(Compat.text("[MinePather] look at the block to land on, then #station " + name));
            return 0;
        }
        int px = Compat.blockX(p), py = Compat.blockY(p), pz = Compat.blockZ(p), k = STATION_PAD;
        int[] area = {Math.min(px, g.x()) - k, Math.min(py, g.y()) - k, Math.min(pz, g.z()) - k,
                Math.max(px, g.x()) + k, Math.max(py, g.y()) + k, Math.max(pz, g.z()) + k};
        double[] start = {p.getX(), p.getY(), p.getZ(), Compat.yaw(p)};
        int[] goal = {g.x(), g.y(), g.z()};
        int fall = DRIVER.settings.maxFallDamagePerJump;
        String mcVersion = io.github.svgbml.minepather.core.physics.MoveRules.current.version;
        return export(c, area[0], area[1], area[2], area[3], area[4], area[5], "saving station " + name + ":", (m, time) -> {
            Path file = folder("stations").resolve(name + ".json");
            new io.github.svgbml.minepather.core.lab.StationFile(name, m, start, goal, m.bounds(), fall, mcVersion).write(file);
            return new Done("[MinePather] station saved: " + file + " (course run x-" + name + " --extra <that folder>)",
                    "Station saved", name);
        });
    }

    // ---- the jump check (#canjump) and the jump table (#jumptable)

    /** A #canjump or #jumptable is working on the tools thread. */
    private static boolean jumpBusy;

    /** #canjump: whether the block looked at can be jumped to from where you stand (core JumpCheck), and how. */
    private static int canJump(CommandContext<FabricClientCommandSource> c) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return fail(c, "not in a world");
        if (jumpBusy) return fail(c, "still working on the last one");
        Goal.Block g = lookedAt(mc);
        if (g == null) return fail(c, "look at the block to jump to (within " + (int) LOOK_REACH + " blocks), then #canjump");
        var lvl = mc.level;
        int px = Compat.blockX(p), py = Compat.blockY(p), pz = Compat.blockZ(p), m = io.github.svgbml.minepather.core.lab.JumpCheck.MARGIN;
        int[] box = {Math.min(px, g.x()) - m, Math.max(Math.min(py, g.y()) - m, Compat.minY(lvl)), Math.min(pz, g.z()) - m,
                Math.max(px, g.x()) + m, Math.min(Math.max(py, g.y()) + m, Compat.maxY(lvl)), Math.max(pz, g.z()) + m};
        Snapshot snap = DRIVER.toolSnapshot(lvl, box);
        io.github.svgbml.minepather.core.physics.PlayerSim start = PlayerState.toSim(snap, p);
        PlanSettings s = DRIVER.settings.copy();
        var scheme = PathRender.looks.scheme();
        jumpBusy = true;
        TOOLS.execute(() -> {
            String line;
            Driver.Side side = null;
            try {
                var r = io.github.svgbml.minepather.core.lab.JumpCheck.check(snap.world, start, g, s);
                if (r.made()) {
                    line = canJumpLine(r);
                    float[][] steps = new float[r.path().size()][];
                    java.util.Arrays.fill(steps, io.github.svgbml.minepather.core.view.Palette.walk(scheme));
                    for (var j : io.github.svgbml.minepather.core.view.Jumps.of(r.path(), io.github.svgbml.minepather.core.view.Jumps.ground(snap.world))) {
                        if (j.hardness() < 0) continue;
                        float[] k = io.github.svgbml.minepather.core.view.Palette.jump(scheme, j.hardness());
                        for (int i = j.takeoff() + 1; i <= j.landing(); i++) steps[i] = k;
                    }
                    side = new Driver.Side(r.path(), io.github.svgbml.minepather.core.view.Palette.walk(scheme), "", steps);
                } else
                    line = "can't jump there from here (planned " + io.github.svgbml.minepather.core.lab.JumpCheck.BUDGET_MS / 1000
                            + " s; #path finds longer ways)";
            } catch (RuntimeException e) {
                line = "jump check failed: " + e;
            }
            String l = line;
            Driver.Side drawn = side;
            mc.execute(() -> {
                jumpBusy = false;
                if (mc.level != lvl) return; // another world by now
                if (drawn != null) DRIVER.showSidesFor(java.util.List.of(drawn), 10);
                Messages.chat(l);
            });
        });
        return say(c, "checking the jump...");
    }

    /** #builder [true|false]: builder assist on or off (off hides its marks). */
    private static int builder(CommandContext<FabricClientCommandSource> c, boolean on) {
        BuilderAssist.on = on;
        if (!on) BuilderAssist.clear();
        return say(c, on ? "builder assist on: in creative, each block you place shows whether a jump from the last one reaches it, and how hard"
                : "builder assist off");
    }

    /**
     * #skills: the kinds graded in the last {@code days} days, lowest share first, and the weakest over 30 days:
     * {@code last 30 days: neo 60% (3 of 5) · 4b 85% (6 of 7) · practise next: neo}.
     */
    static String skillsLine(int days) {
        java.time.LocalDate today = java.time.LocalDate.now();
        var rates = Stats.skills.rates(today, days);
        if (rates.isEmpty())
            return "no jump kind graded " + io.github.svgbml.minepather.core.view.SkillProfile.SHOW_MIN + " times in the last " + days
                    + " days: run a path #path draws with the coach on (#coach), and each jump you make yourself is graded";
        StringBuilder b = new StringBuilder("last " + days + " days: ");
        for (int i = 0; i < rates.size(); i++) b.append(i == 0 ? "" : " · ").append(rateText(rates.get(i)));
        String weakest = Stats.skills.weakest(today);
        if (weakest != null) b.append(" · practise next: ").append(weakest).append(lessonFor(weakest));
        return b.toString();
    }

    static String rateText(io.github.svgbml.minepather.core.view.SkillProfile.Rate r) {
        return r.kind() + " " + Math.round(r.share() * 100) + "% (" + r.made() + " of " + r.tries() + ")";
    }

    /** {@code  (#school 20)} when a lesson teaches that kind, else nothing. */
    static String lessonFor(String kind) {
        io.github.svgbml.minepather.core.lab.Lessons.Lesson l = io.github.svgbml.minepather.core.lab.Lessons.forKind(kind);
        return l == null ? "" : " (#school " + (io.github.svgbml.minepather.core.lab.Lessons.ALL.indexOf(l) + 1) + ")";
    }

    /** What the routes count: trials (and, in MinePather+, gotos that arrived). */
    static String routesWord() {
        String w = "trials";
        return w;
    }

    /** {@code 14 trials · 320 jumps · 6 falls · 1:12:40 on foot · hardest jump 81%}. */
    static String totalsText(io.github.svgbml.minepather.core.view.RunStats.Totals t) {
        long s = t.footTicks() / 20;
        return t.routes() + " " + routesWord() + " · " + t.jumps() + (t.jumps() == 1 ? " jump · " : " jumps · ") + t.falls()
                + (t.falls() == 1 ? " fall · " : " falls · ") + String.format(java.util.Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                + " on foot · hardest jump " + Math.round(t.hardest() * 100) + "%";
    }

    /** #stats: this world's totals, and all worlds'. */
    static String statsLine(Minecraft mc) {
        String w = Config.world(mc);
        return (w == null ? "" : "this world: " + totalsText(Stats.runs.of(w)) + "\n") + "all worlds: " + totalsText(Stats.runs.all());
    }

    /** #export route [name]: the last run (shown #path, or a goto in MinePather+) for tools/viewer, in minepather/runs/. */
    private static int exportRoute(CommandContext<FabricClientCommandSource> c, String name) {
        Minecraft mc = Minecraft.getInstance();
        Driver.RouteRun r = DRIVER.routeRun(mc);
        if (r.why() != null) return fail(c, r.why());
        String file = (name == null ? LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")) : Memory.safe(name)) + ".json";
        Path to = folder("runs").resolve(file);
        String map = Config.world(mc) == null ? "game" : Config.world(mc);
        TOOLS.execute(() -> {
            String line;
            try {
                r.view().write(to, r.world(), map, r.legs(), r.reached(), r.end());
                line = "wrote " + to.toAbsolutePath() + " (" + r.view().ticks() + " ticks): open it in tools/viewer/index.html";
            } catch (java.io.IOException | RuntimeException e) {
                line = "couldn't write " + to.getFileName() + ": " + e.getMessage();
            }
            String said = line;
            mc.execute(() -> Messages.chat(said));
        });
        return say(c, "writing the run...");
    }

    private static boolean generating;

    /**
     * #generate &lt;jumps&gt; &lt;difficulty&gt; [seed]: a course of one difficulty (core Generator, on the checks'
     * thread), turned to the way you face with its start 3 blocks ahead of you at your feet height; built (MinePather+,
     * creative singleplayer) or shown as a blueprint, then a trial on it and its goals as checkpoints.
     */
    private static int generate(CommandContext<FabricClientCommandSource> c, int jumps, int difficulty, Long seedArg) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return fail(c, "not in a world");
        if (generating) return fail(c, "still generating the last one");
        // a short seed, easy to type again
        long seed = seedArg != null ? seedArg : new java.util.Random().nextInt(100_000);
        int q = Math.floorMod(Math.round(Compat.yaw(p) / 90f), 4);
        int[][] ahead = {{0, 1}, {-1, 0}, {0, -1}, {1, 0}}; // south, west, north, east: yaw 0, 90, 180, 270
        int ox = Compat.blockX(p) + 3 * ahead[q][0], oy = Compat.blockY(p), oz = Compat.blockZ(p) + 3 * ahead[q][1];
        var lvl = mc.level;
        generating = true;
        CHECKS.execute(() -> {
            io.github.svgbml.minepather.core.lab.Generator.Course made = null;
            String why = null;
            try {
                made = io.github.svgbml.minepather.core.lab.Generator.generate(seed, jumps, difficulty).placed(q, ox, oy, oz);
            } catch (RuntimeException e) {
                why = e.getMessage();
            }
            var course = made;
            String said = why;
            mc.execute(() -> {
                generating = false;
                if (mc.level != lvl) return; // another world by now
                if (course == null) {
                    Messages.chat("couldn't generate a course: " + said);
                    return;
                }
                placeGenerated(mc, course, seed);
            });
        });
        return say(c, "generating " + jumps + (jumps == 1 ? " jump..." : " jumps..."));
    }

    private static void placeGenerated(Minecraft mc, io.github.svgbml.minepather.core.lab.Generator.Course g, long seed) {
        Runnable ready = () -> generatedReady(g, seed);
        int[] here = {0, 0, 0};
        String why = "";
        Blueprint.show(g.build(), here, ready);
        Messages.chat(why + "build it by hand: the yellow outlines are the " + Blueprint.total() + " blocks to place (seed " + seed + ")");
    }

    /** Once the generated course is built: a trial from its start to its finish, its goals as the checkpoints. */
    private static void generatedReady(io.github.svgbml.minepather.core.lab.Generator.Course g, long seed) {
        java.util.List<Goal.Block> goals = new java.util.ArrayList<>();
        for (int[] k : g.goals()) goals.add(new Goal.Block(k[0], k[1], k[2]));
        double[] s = g.build().start();
        Goal.Block start = new Goal.Block((int) Math.floor(s[0]), (int) Math.floor(s[1]), (int) Math.floor(s[2]));
        Trials.generated(start, goals.subList(0, goals.size() - 1), goals.get(goals.size() - 1), seed);
        DRIVER.checkpoints.clear();
        DRIVER.checkpoints.addAll(goals);
        int n = g.jumps().size();
        Messages.chat("generated " + n + (n == 1 ? " jump" : " jumps") + " (seed " + seed + "): " + String.join(", ", g.jumps())
                + "; run it for a time, or #course save <name> to keep it");
    }

    /** {@code can jump: 3+1 · hard 62% · sprint 5t · jump · W 9t (0.7 s)}. */
    static String canJumpLine(io.github.svgbml.minepather.core.lab.JumpCheck.Result r) {
        String time = String.format(java.util.Locale.ROOT, "%.1f s", r.ticks() / 20.0);
        if (r.kind().equals("walk")) return "can walk there: " + r.keys() + " (" + time + ")";
        String hard = r.hardness() < 0 ? "" : " · hard " + Math.round(r.hardness() * 100) + "%";
        return "can jump: " + r.kind() + hard + " · " + r.keys() + " (" + time + ")";
    }

    /** #jumptable: the longest straight sprint jumps off the block under your feet, with your effects (core JumpTable). */
    private static int jumpTable(CommandContext<FabricClientCommandSource> c) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return fail(c, "not in a world");
        if (jumpBusy) return fail(c, "still working on the last one");
        var lvl = mc.level;
        net.minecraft.core.BlockPos under = new net.minecraft.core.BlockPos(Compat.blockX(p), (int) Math.floor(p.getY() - 0.01), Compat.blockZ(p));
        var st = lvl.getBlockState(under);
        String floor = "stone";
        if (!st.getCollisionShape(lvl, under).isEmpty()) {
            String name = Snapshot.name(st);
            if (name.startsWith("minecraft:")) name = name.substring(10);
            StringBuilder spec = new StringBuilder(name);
            var props = Snapshot.props(st);
            if (!props.isEmpty()) {
                spec.append('[');
                props.forEach((k, v) -> spec.append(spec.charAt(spec.length() - 1) == '[' ? "" : ",").append(k).append('=').append(v));
                spec.append(']');
            }
            floor = spec.toString();
        }
        io.github.svgbml.minepather.core.physics.PlayerSim like = PlayerState.toSim(new io.github.svgbml.minepather.core.world.World(), p);
        String f = floor, shown = floor.indexOf('[') < 0 ? floor : floor.substring(0, floor.indexOf('['));
        jumpBusy = true;
        TOOLS.execute(() -> {
            String line;
            try {
                line = "jump table (sprint jump off " + shown + effects(like) + "): "
                        + io.github.svgbml.minepather.core.plan.JumpTable.text(io.github.svgbml.minepather.core.plan.JumpTable.table(like, f));
            } catch (RuntimeException e) {
                line = "jump table failed: " + e;
            }
            String l = line;
            mc.execute(() -> {
                jumpBusy = false;
                Messages.chat(l);
            });
        });
        return 1;
    }

    /** The effects that change a jump, as {@code , jump boost II, speed I}; "" for none. */
    private static String effects(io.github.svgbml.minepather.core.physics.PlayerSim p) {
        StringBuilder b = new StringBuilder();
        if (p.speedEffect > 0) b.append(", speed ").append(roman(p.speedEffect));
        if (p.slowness > 0) b.append(", slowness ").append(roman(p.slowness));
        if (p.jumpBoost > 0) b.append(", jump boost ").append(roman(p.jumpBoost));
        if (p.slowFalling) b.append(", slow falling");
        if (p.levitation > 0) b.append(", levitation ").append(roman(p.levitation));
        if (p.food <= io.github.svgbml.minepather.core.physics.PlayerSim.SPRINT_FOOD) b.append(", too hungry to sprint");
        return b.toString();
    }

    private static String roman(int n) {
        String[] r = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return n >= 1 && n <= r.length ? r[n - 1] : Integer.toString(n);
    }

    // ---- the jump finder (#findjump)

    /** The kinds Tab offers after #findjump; any other notation works too. */
    static final java.util.List<String> JUMP_KINDS = java.util.List.of("4b", "3+1", "3x1", "5-1", "neo", "headhitter", "ladder");
    /** How #findjump names its kinds when one isn't known. */
    static final String JUMP_FORMS = "4b (the gap), 3x1 (the gap and the offset to the side), 3+1, 5-2 or 3x1+0.5 (and the height, to 1/16),"
            + " neo, headhitter, ladder";
    /** The finds shown, and the level they are in. */
    private static java.util.List<io.github.svgbml.minepather.core.lab.JumpFinder.Found> jumpsFound = java.util.List.of();
    private static java.lang.ref.WeakReference<net.minecraft.client.multiplayer.ClientLevel> jumpsIn = new java.lang.ref.WeakReference<>(null);
    /** Stops the search running, if any; a new one each search. */
    private static java.util.concurrent.atomic.AtomicBoolean findStop = new java.util.concurrent.atomic.AtomicBoolean();
    private static boolean finding;

    /** The jumps #findjump found, in this level; none in another. */
    static java.util.List<io.github.svgbml.minepather.core.lab.JumpFinder.Found> foundJumps(Minecraft mc) {
        return mc.level != null && mc.level == jumpsIn.get() ? jumpsFound : java.util.List.of();
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> findJumpCommand() {
        return literal("findjump")
                .then(literal("clear").executes(c -> {
                    boolean had = finding || !jumpsFound.isEmpty();
                    findStop.set(true);
                    finding = false;
                    jumpsFound = java.util.List.of();
                    return say(c, had ? "findjump cleared" : "no jumps shown");
                }))
                .then(argument("kind", StringArgumentType.word())
                        .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(JUMP_KINDS, b))
                        .executes(c -> findJump(c, StringArgumentType.getString(c, "kind"))));
    }

    /** #findjump <kind>: the jumps of that kind round you, each proven (core JumpFinder), on the checks thread. */
    private static int findJump(CommandContext<FabricClientCommandSource> c, String kind) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return fail(c, "not in a world");
        if (!io.github.svgbml.minepather.core.lab.JumpFinder.known(kind)) return fail(c, "not a jump kind: " + kind + "; the kinds: " + JUMP_FORMS);
        if (finding) return fail(c, "still finding the last kind (#findjump clear stops it)");
        var lvl = mc.level;
        int px = Compat.blockX(p), py = Compat.blockY(p), pz = Compat.blockZ(p);
        // as far round you as the chunks are loaded, up to RADIUS
        int r = io.github.svgbml.minepather.core.lab.JumpFinder.RADIUS;
        while (r > 16 && !loadedAround(lvl, px, pz, r)) r -= 16;
        int h = io.github.svgbml.minepather.core.lab.JumpFinder.HEIGHT;
        int[] box = {px - r, Math.max(py - h, Compat.minY(lvl)), pz - r, px + r, Math.min(py + h, Compat.maxY(lvl)), pz + r};
        Snapshot snap = DRIVER.toolSnapshot(lvl, box);
        double[] near = {p.getX(), p.getY(), p.getZ()};
        java.util.concurrent.atomic.AtomicBoolean stop = new java.util.concurrent.atomic.AtomicBoolean();
        findStop.set(true);
        findStop = stop;
        finding = true;
        jumpsFound = java.util.List.of();
        int radius = r;
        CHECKS.execute(() -> {
            String line;
            java.util.List<io.github.svgbml.minepather.core.lab.JumpFinder.Found> found = java.util.List.of();
            try {
                var cands = io.github.svgbml.minepather.core.lab.JumpFinder.candidates(snap.world, box, kind, near);
                var s = io.github.svgbml.minepather.core.lab.JumpFinder.search(snap.world, cands, kind, 8, stop::get);
                found = s.found();
                line = "findjump " + kind + ": " + (found.isEmpty() ? "none within " + radius + " blocks" : found.size() + " found")
                        + " (" + s.checked() + (s.checked() == 1 ? " candidate" : " candidates") + " checked)";
            } catch (RuntimeException e) {
                line = "findjump failed: " + e;
            }
            String l = line;
            var f = found;
            mc.execute(() -> {
                if (stop.get()) return; // cleared
                finding = false;
                if (mc.level != lvl) return; // another world by now
                jumpsFound = f;
                jumpsIn = new java.lang.ref.WeakReference<>(lvl);
                Messages.chat(l);
            });
        });
        return say(c, "finding " + kind + " jumps within " + r + " blocks...");
    }

    /** Whether every chunk within r blocks of (x, z) is loaded. */
    private static boolean loadedAround(net.minecraft.client.multiplayer.ClientLevel lvl, int x, int z, int r) {
        for (int cx = (x - r) >> 4; cx <= (x + r) >> 4; cx++)
            for (int cz = (z - r) >> 4; cz <= (z + r) >> 4; cz++)
                if (!Compat.loaded(lvl, cx, cz)) return false;
        return true;
    }

    // ---- the map checker (#mapcheck)

    /** Stops the map check running, if any; a new one each check. */
    private static java.util.concurrent.atomic.AtomicBoolean mapStop = new java.util.concurrent.atomic.AtomicBoolean();
    private static boolean mapChecking;

    /** The last map check: its legs, the start given for each (null: chained), the reports, and the level it ran in. */
    record MapRun(java.util.List<Goal> legs, java.util.List<double[]> starts, boolean pack,
                  java.util.List<io.github.svgbml.minepather.core.lab.MapCheck.LegReport> reports,
                  java.lang.ref.WeakReference<net.minecraft.client.multiplayer.ClientLevel> level) {
    }

    static MapRun lastMapCheck;

    /** What a map check (or #skips) plans: the legs, the start of each, the world and box, the player, the settings. */
    record MapJob(java.util.List<Goal> legs, java.util.List<double[]> starts, boolean pack, io.github.svgbml.minepather.core.world.World world, int[] box,
                  io.github.svgbml.minepather.core.physics.PlayerSim start, PlanSettings s) {
    }

    /**
     * The course to check: the loaded pack's stages, else from where you stand through your checkpoints (the last the
     * finish); with the world copied round it. Null, with the reason in chat, when it can't.
     */
    static MapJob mapJob(Minecraft mc, java.util.function.Consumer<String> fail) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) {
            fail.accept("not in a world");
            return null;
        }
        boolean pack = Courses.active(mc);
        java.util.List<Goal> legs;
        java.util.List<double[]> starts = null;
        int ax = Compat.blockX(p), ay = Compat.blockY(p), az = Compat.blockZ(p);
        if (pack) {
            KnownCourse k = Courses.loaded;
            legs = new java.util.ArrayList<>(k.legs());
            starts = new java.util.ArrayList<>();
            for (KnownCourse.Stage st : k.stages()) starts.add(st.start().clone());
            double[] first = starts.get(0);
            ax = (int) Math.floor(first[0]);
            ay = (int) Math.floor(first[1]);
            az = (int) Math.floor(first[2]);
        } else {
            legs = new java.util.ArrayList<>(DRIVER.checkpoints);
            if (legs.isEmpty()) {
                fail.accept("no course to check: set its checkpoints (the last is the finish) and stand at its start, or #course load a pack");
                return null;
            }
        }
        if (legs.size() > io.github.svgbml.minepather.core.lab.MapCheck.MAX_LEGS) {
            fail.accept("more than " + io.github.svgbml.minepather.core.lab.MapCheck.MAX_LEGS + " legs to check");
            return null;
        }
        io.github.svgbml.minepather.core.world.World sky = Snapshot.sky(mc.level);
        java.util.List<Goal.Block> aims = new java.util.ArrayList<>();
        Goal.Block prev = new Goal.Block(ax, ay, az);
        for (Goal l : legs) aims.add(prev = l.nearest(sky, prev.x(), prev.y(), prev.z()));
        if (starts != null) for (double[] st : starts)
            aims.add(new Goal.Block((int) Math.floor(st[0]), (int) Math.floor(st[1]), (int) Math.floor(st[2])));
        int[] box = io.github.svgbml.minepather.core.plan.PlanArea.preview(ax, ay, az, aims);
        if (box == null) {
            fail.accept("too far to check: it looks at most " + io.github.svgbml.minepather.core.plan.PlanArea.PREVIEW_REACH
                    + " blocks from " + (pack ? "the first stage's start" : "you"));
            return null;
        }
        for (Goal.Block a : aims)
            if (!Compat.loaded(mc.level, a.x() >> 4, a.z() >> 4)) {
                fail.accept("can't check: the chunk of " + a + " isn't loaded");
                return null;
            }
        Driver.SideWorld sw = DRIVER.sideWorld(mc.level, Courses.clip(box));
        PlanSettings s = DRIVER.sideSettings(sw.snap(), p);
        return new MapJob(legs, starts, pack, sw.snap().world, sw.box(), PlayerState.toSim(sw.snap(), p), s);
    }

    /** #mapcheck: every leg of the course checked on the checks thread, then the results screen. */
    private static int mapCheck(CommandContext<FabricClientCommandSource> c) {
        Minecraft mc = Minecraft.getInstance();
        if (mapChecking) return fail(c, "a map check is running (#mapcheck stop)");
        String[] why = new String[1];
        MapJob job = mapJob(mc, m -> why[0] = m);
        if (job == null) return fail(c, why[0]);
        var lvl = mc.level;
        java.util.concurrent.atomic.AtomicBoolean stop = new java.util.concurrent.atomic.AtomicBoolean();
        mapStop = stop;
        mapChecking = true;
        int n = job.legs().size();
        CHECKS.execute(() -> {
            java.util.List<io.github.svgbml.minepather.core.lab.MapCheck.LegReport> reports = null;
            String error = null;
            try {
                reports = io.github.svgbml.minepather.core.lab.MapCheck.check(job.world(), job.box(), job.start(), job.legs(),
                        job.starts(), job.s(), stop::get, i -> mc.execute(() -> {
                            if (!stop.get() && mc.player != null)
                                mc.player.displayClientMessage(Compat.text("mapcheck: leg " + i + " of " + n + "…"), true);
                        }));
            } catch (RuntimeException e) {
                error = "map check failed: " + e;
            }
            var r = reports;
            String err = error;
            mc.execute(() -> {
                if (stop.get()) return; // stopped
                mapChecking = false;
                if (err != null) {
                    Messages.chat(err);
                    return;
                }
                if (mc.level != lvl) return;
                lastMapCheck = new MapRun(job.legs(), job.starts(), job.pack(), r, new java.lang.ref.WeakReference<>(lvl));
                Messages.chat(Screens.MapCheckScreen.summary(r));
                openLater(new Screens.MapCheckScreen(null, lastMapCheck));
            });
        });
        return say(c, "checking " + n + (n == 1 ? " leg" : " legs") + (job.pack() ? " of the loaded pack" : "") + "… (#mapcheck stop)");
    }

    // ---- the skip finder (#skips)

    /** #skips' budget when none is given, in minutes. */
    static final int SKIP_MINUTES = 3;
    /** The orange the best skip is drawn in. */
    static final float[] SKIP_COLOUR = {0.9f, 0.62f, 0f};
    private static java.util.concurrent.atomic.AtomicBoolean skipStop = new java.util.concurrent.atomic.AtomicBoolean();
    private static boolean skipping, skipsShown;

    /** #skips [minutes]: the skips of the course #mapcheck checked (checking it first when it isn't the same course). */
    private static int skips(CommandContext<FabricClientCommandSource> c, int minutes) {
        Minecraft mc = Minecraft.getInstance();
        if (skipping || mapChecking) return fail(c, "still working (#skips clear or #mapcheck stop ends it)");
        String[] why = new String[1];
        MapJob job = mapJob(mc, m -> why[0] = m);
        if (job == null) return fail(c, why[0]);
        int max = io.github.svgbml.minepather.core.lab.SkipFinder.MAX_POINTS;
        if (job.legs().size() > max) return fail(c, "more than " + max + " checkpoints to look for skips between (" + job.legs().size() + ")");
        if (job.legs().size() < 2) return fail(c, "nothing to skip: the course needs a checkpoint before the finish");
        var lvl = mc.level;
        MapRun last = lastMapCheck;
        boolean reuse = last != null && last.level().get() == lvl && last.pack() == job.pack() && last.legs().equals(job.legs())
                && last.reports().size() == job.legs().size();
        java.util.concurrent.atomic.AtomicBoolean stop = new java.util.concurrent.atomic.AtomicBoolean();
        skipStop = stop;
        skipping = true;
        CHECKS.execute(() -> {
            java.util.List<io.github.svgbml.minepather.core.lab.MapCheck.LegReport> legs;
            java.util.List<io.github.svgbml.minepather.core.lab.SkipFinder.Skip> found = null;
            String error = null;
            try {
                legs = reuse ? last.reports() : io.github.svgbml.minepather.core.lab.MapCheck.check(job.world(), job.box(), job.start(),
                        job.legs(), job.starts(), job.s(), stop::get, i -> {
                        });
                if (!stop.get()) {
                    java.util.List<double[]> starts = new java.util.ArrayList<>();
                    for (var l : legs) starts.add(l.path().get(0).clone());
                    found = io.github.svgbml.minepather.core.lab.SkipFinder.find(job.world(), job.box(), job.start(), starts, job.legs(),
                            legs, job.s(), minutes * 60_000L, stop::get);
                }
            } catch (RuntimeException e) {
                error = "skip search failed: " + e;
            }
            var f = found;
            String err = error;
            int n = job.legs().size();
            mc.execute(() -> {
                if (stop.get()) return; // cleared
                skipping = false;
                if (err != null) {
                    Messages.chat(err);
                    return;
                }
                if (mc.level != lvl || f == null) return;
                if (f.isEmpty()) {
                    Messages.chat("no skips: every checkpoint is needed, as far as " + minutes + (minutes == 1 ? " minute" : " minutes") + " of searching found");
                    return;
                }
                Messages.chat(f.size() + (f.size() == 1 ? " skip" : " skips") + " found:");
                for (int i = 0; i < Math.min(8, f.size()); i++) Messages.chat(skipLine(f.get(i), n));
                var best = f.get(0);
                DRIVER.showSides(java.util.List.of(new Driver.Side(best.path(), SKIP_COLOUR, "skip " + best.from() + " → " + best.to())));
                skipsShown = true;
            });
        });
        return say(c, (reuse ? "" : "checking the course, then ") + "looking for skips for up to " + minutes
                + (minutes == 1 ? " minute" : " minutes") + "… (#skips clear stops it)");
    }

    /** {@code skip checkpoints 2 to 4: from checkpoint 1 to 5 in 6.1 s, 3.4 s faster}; n is the points with the finish. */
    static String skipLine(io.github.svgbml.minepather.core.lab.SkipFinder.Skip k, int n) {
        String skipped = k.to() - k.from() == 2 ? "checkpoint " + (k.from() + 1) : "checkpoints " + (k.from() + 1) + " to " + (k.to() - 1);
        String from = k.from() == 0 ? "the start" : "checkpoint " + k.from();
        String to = k.to() == n ? "the finish" : k.from() == 0 ? "checkpoint " + k.to() : String.valueOf(k.to());
        return "skip " + skipped + ": from " + from + " to " + to + " in " + io.github.svgbml.minepather.core.view.Trial.seconds(k.ticks())
                + " s, " + io.github.svgbml.minepather.core.view.Trial.seconds(k.saved()) + " s faster";
    }
}
