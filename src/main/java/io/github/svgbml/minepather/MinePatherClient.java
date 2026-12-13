package io.github.svgbml.minepather;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.svgbml.minepather.core.io.MapFile;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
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

    /** Chat messages starting with this run a MinePather command and never reach the server, like Baritone's "#". */
    public static final String PREFIX = "#";
    /** Chunks the K key saves around you; set with the slider in the settings screen. */
    static int exportRadius = 4;
    static KeyMapping menuKey, stopKey, exportKey, pathKey, barrierKey, checkpointKey, removeCheckpointKey, findNextKey;

    /** A switch for one kind of door or jump the route may use (#toggle, the Toggles screen, the config file). */
    record Toggle(String name, String label, String what, java.util.function.Predicate<PlanSettings> get,
                  java.util.function.BiConsumer<PlanSettings, Boolean> set) {
    }

    static final java.util.List<Toggle> TOGGLES = new java.util.ArrayList<>();
    static {
        TOGGLES.add(new Toggle("neos", "Neos", "jump around the end of a wall", s -> s.allowNeos, (s, on) -> s.allowNeos = on));
        TOGGLES.add(new Toggle("headhitters", "Headhitters", "jump with a low ceiling that stops the head",
                s -> s.allowHeadHitters, (s, on) -> s.allowHeadHitters = on));
        TOGGLES.add(new Toggle("airturns", "Mid-air turns", "steer in the air, to jump round a corner or a wall (neos too)",
                s -> s.allowAirTurns, (s, on) -> s.allowAirTurns = on));
    }

    static final String HELP = String.join("\n",
            "Commands (type them in chat as #path ... or /pk path ...):",
            "path <x> <y> <z> | <x> <z>: find the route and draw it, without walking it",
            "keys (Options > Controls > Key Binds > MinePather): H draws the path to the block you look at, X stops, M opens the menu, B shows barriers",
            "path clear: hide the drawn path",
            "path hide | show: stop or start drawing the route's line (also while walking); the goal boxes stay",
            "checkpoint add <x> <y> <z> | here: path passes these in order first",
            "checkpoint list | clear | remove <number>",
            "waypoints: list the waypoints of Xaero's Minimap and JourneyMap for this world",
            "path player <name>: show the path to where another player stands; Tab completes the name",
            "path highest [radius]: show the path to the highest spot within radius blocks (64)",
            "path waypoint <name> | checkpoint waypoint <name>: use one as goal or checkpoint",
            "stop: stop a path search and hide the path",
            "ignorefall <true or false>: treat falls as harmless",
            "falldamage [0-20]: fall damage one drop may cost, in half-hearts (default 0: none)",
            "minhealth [1-20]: never take a drop that leaves less health than this, in half-hearts (default 12)",
            "coach [true or false]: on a path #path draws, show the keys to press and a ghost that runs it ahead of you",
            "barriers [true or false]: draw a red box on the barriers within 64 blocks of you",
            "find <block> [more blocks]: an easter egg hunt: show every one of the block in the loaded chunks, with a beam over it, and count the ones you found (touch or click one)",
            "find this: hunt the block you look at; a player head only with the same skin",
            "find biome <id>: show where a biome is in the loaded chunks (like cherry_grove)",
            "find entity <types>: make the entities of a kind glow through walls (like cow or armor_stand); N goes to the nearest",
            "find cluster <size> <block>: show places where at least <size> of the block sit together",
            "find area <x1> <y1> <z1> <x2> <y2> <z2> | here <radius> | off: keep the hunt inside a box",
            "find next (key N): show the path to the nearest one still to find; find list | reset (forget what was found here) | off",
            "difficulty [0-10]: how hard the jumps may be. 10 takes the fastest route however hard, lower takes a longer route with easier jumps (default 8)",
            "toggle [name] [true or false]: switch what the route may use: "
                    + String.join(", ", TOGGLES.stream().map(Toggle::name).toList()) + " (all on by default); no name lists them",
            "alternative: the route goes where you can't (an invisible border, a button or door you can't use): wall it off and find another way",
            "walls: how many places #alternative walled off",
            "walls clear: forget them",
            "forget: forget the routes remembered in this world (this dimension)",
            "forget here: forget the remembered routes within 16 blocks of you",
            "export <radius>: save the blocks around you for the offline lab (radius up to 256)",
            "export <x1> <y1> <z1> <x2> <y2> <z2>: save the area between two corners (any size)",
            "export chunks [radius]: save whole loaded chunks around you (default 4, up to 32 chunks)",
            "export chunks <radius> <below> <above>: the same, only from <below> blocks under your feet to <above> over them",
            "export cancel: stop an export in progress (a big one is read over many ticks)",
            "hitboxes: check the built-in block shapes against the game");

    @Override
    public void onInitializeClient() {
        // the physics copy plays this Minecraft version's movement rules
        FabricLoader.getInstance().getModContainer("minecraft").ifPresent(m -> io.github.svgbml.minepather.core.physics.MoveRules.current =
                io.github.svgbml.minepather.core.physics.MoveRules.of(m.getMetadata().getVersion().getFriendlyString()));
        Config.load();
        ClientTickEvents.START_CLIENT_TICK.register(DRIVER::tick);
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
        findNextKey = Compat.key("key.minepather.find_next", org.lwjgl.glfw.GLFW.GLFW_KEY_N);
        // a click on a block the hunt shows finds it
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (world.isClientSide()) Finder.clicked(hit.getBlockPos());
            return net.minecraft.world.InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player, world, hand, pos, side) -> {
            if (world.isClientSide()) Finder.clicked(pos);
            return net.minecraft.world.InteractionResult.PASS;
        });
        checkpointKey = Compat.key("key.minepather.checkpoint_look", org.lwjgl.glfw.GLFW.GLFW_KEY_C);
        removeCheckpointKey = Compat.key("key.minepather.checkpoint_remove", org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (exporting != null) exporting.tick(mc);
            while (exportKey.consumeClick()) {
                if (mc.player != null) run("export chunks " + exportRadius);
            }
            while (menuKey.consumeClick()) {
                if (mc.player != null && mc.screen == null) mc.setScreen(new Screens.Menu(null));
            }
            while (stopKey.consumeClick()) {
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
            while (findNextKey.consumeClick()) {
                if (mc.player != null && mc.screen == null) findNext(mc, Messages.Source.KEY);
            }
            Barriers.tick(mc);
            Finder.tick(mc);
            Coach.tick(mc);
            Config.tick(mc);
        });
        HudRenderCallback.EVENT.register((g, tickDelta) -> {
            Screens.hud(new Gfx(g));
            Coach.hud(new Gfx(g), Minecraft.getInstance());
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
        dispatcher.register(pk
                .executes(MinePatherClient::help)
                .then(literal("help").executes(MinePatherClient::help))
                .then(literal("path")
                        .then(literal("clear").executes(c -> {
                            DRIVER.clearPath(); // only the drawn path: a goto runs on (#stop ends that)
                            c.getSource().sendFeedback(Compat.text("[MinePather] path cleared"));
                            return 1;
                        }))
                        .then(literal("hide").executes(c -> showRoute(c.getSource(), false)))
                        .then(literal("show").executes(c -> showRoute(c.getSource(), true)))
                        .then(literal("waypoint").then(argument("name", StringArgumentType.greedyString())
                                .suggests(MinePatherClient::waypointNames).executes(c -> toWaypoint(c, true))))
                        .then(literal("player").then(argument("name", StringArgumentType.word())
                                .suggests(MinePatherClient::playerNames).executes(c -> toPlayer(c, true))))
                        .then(literal("highest").executes(c -> toHighest(c, HIGHEST_RADIUS, true))
                                .then(argument("radius", IntegerArgumentType.integer(1, 256)).executes(c -> toHighest(c, i(c, "radius"), true))))
                        .then(argument("x", IntegerArgumentType.integer())
                                .then(argument("y_or_z", IntegerArgumentType.integer())
                                        .executes(c -> gotoTop(c, i(c, "x"), i(c, "y_or_z"), true))
                                        .then(argument("z", IntegerArgumentType.integer()).executes(c -> {
                                            DRIVER.preview(new Goal(i(c, "x"), i(c, "y_or_z"), i(c, "z")), Messages.Source.COMMAND);
                                            return 1;
                                        })))))
                .then(literal("checkpoint")
                        .then(literal("add").then(argument("x", IntegerArgumentType.integer())
                                .then(argument("y", IntegerArgumentType.integer()).then(argument("z", IntegerArgumentType.integer())
                                        .executes(c -> addCheckpoint(c, new Goal(i(c, "x"), i(c, "y"), i(c, "z"))))))))
                        .then(literal("here").executes(c -> {
                            LocalPlayer p = player(c);
                            return addCheckpoint(c, new Goal(Compat.blockX(p), Compat.blockY(p), Compat.blockZ(p)));
                        }))
                        .then(literal("waypoint").then(argument("name", StringArgumentType.greedyString())
                                .suggests(MinePatherClient::waypointNames).executes(c -> {
                                    Goal g = waypointGoal(c);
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
                            Goal removed = DRIVER.checkpoints.remove(n - 1);
                            c.getSource().sendFeedback(Compat.text("[MinePather] removed checkpoint " + n + ": " + removed));
                            return 1;
                        }))))
                .then(literal("waypoints").executes(MinePatherClient::listWaypoints))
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
                })))
                .then(literal("stop").executes(c -> {
                    DRIVER.stop("stopped");
                    Messages.clear(); // the leftover lines of the run go too
                    return 1;
                }))
                .then(literal("coach").executes(c -> coach(c.getSource(), !Coach.on))
                        .then(argument("on", BoolArgumentType.bool())
                                .executes(c -> coach(c.getSource(), BoolArgumentType.getBool(c, "on")))))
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
                .then(findCommand())
                .then(literal("forget").executes(c -> forget(c, false))
                        .then(literal("here").executes(c -> forget(c, true))))
                .then(literal("export")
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

    private static int listWaypoints(CommandContext<FabricClientCommandSource> c) {
        var all = Waypoints.all(Minecraft.getInstance());
        if (all.isEmpty()) {
            c.getSource().sendFeedback(Compat.text("[MinePather] no waypoints of Xaero's Minimap or JourneyMap for this world and dimension"));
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
                Waypoints.all(Minecraft.getInstance()).stream().map(Waypoints.Waypoint::name).toList(), b);
    }

    /** The goal of the waypoint named in the command, or null (with the reason said) when there is none. */
    private static Goal waypointGoal(CommandContext<FabricClientCommandSource> c) {
        Minecraft mc = Minecraft.getInstance();
        String name = StringArgumentType.getString(c, "name");
        Waypoints.Waypoint w = Waypoints.find(mc, name);
        if (w == null) {
            c.getSource().sendError(Compat.text("[MinePather] no waypoint called " + name + " here (#waypoints lists them)"));
            return null;
        }
        Goal g = Waypoints.goal(mc, w);
        if (g == null) c.getSource().sendError(Compat.text("[MinePather] " + w.name() + " has no height and its chunk isn't loaded; come closer"));
        return g;
    }

    /** #path waypoint (preview) or #goto waypoint. */
    private static int toWaypoint(CommandContext<FabricClientCommandSource> c, boolean preview) {
        Goal g = waypointGoal(c);
        if (g == null) return 0;
        DRIVER.preview(g, Messages.Source.COMMAND);
        return 1;
    }

    // ---- #goto player / #path player: to where another player stands

    /** The other players' names: the server's tab list and the players the client sees, for Tab to complete. */
    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> playerNames(
            CommandContext<FabricClientCommandSource> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b) {
        Minecraft mc = Minecraft.getInstance();
        java.util.Set<String> names = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        if (mc.getConnection() != null)
            for (var info : mc.getConnection().getOnlinePlayers()) names.add(Compat.profileName(info.getProfile()));
        if (mc.level != null) for (var p : mc.level.players()) names.add(p.getName().getString());
        if (mc.player != null) names.remove(mc.player.getName().getString());
        names.add(NEAREST);
        return net.minecraft.commands.SharedSuggestionProvider.suggest(names, b);
    }

    /**
     * #goto player (or, with preview, #path player): to the floor under where the named player stands now. The
     * client only knows where players are that the server sends it: within its view distance.
     */
    private static int toPlayer(CommandContext<FabricClientCommandSource> c, boolean preview) {
        Minecraft mc = Minecraft.getInstance();
        String name = StringArgumentType.getString(c, "name");
        if (mc.player.getName().getString().equalsIgnoreCase(name)) {
            c.getSource().sendError(Compat.text("[MinePather] that's you"));
            return 0;
        }
        net.minecraft.world.entity.player.Player target = null;
        for (var p : mc.level.players())
            if (p != mc.player && p.getName().getString().equalsIgnoreCase(name)) target = p;
        if (target == null && name.equalsIgnoreCase(NEAREST))
            for (var p : mc.level.players())
                if (p != mc.player && (target == null || p.distanceToSqr(mc.player) < target.distanceToSqr(mc.player))) target = p;
        if (target == null && name.equalsIgnoreCase(NEAREST)) {
            c.getSource().sendError(Compat.text("[MinePather] no other player near enough for the server to send"));
            return 0;
        }
        if (target == null) {
            boolean online = mc.getConnection() != null && mc.getConnection().getOnlinePlayers().stream()
                    .anyMatch(i -> Compat.profileName(i.getProfile()).equalsIgnoreCase(name));
            c.getSource().sendError(Compat.text("[MinePather] " + (online
                    ? name + " is online but further than the server sends players (or in another dimension); come closer, or ask for their coordinates"
                    : "no player called " + name + " here (Tab lists the players)")));
            return 0;
        }
        Goal g = standAt(mc.level, target);
        c.getSource().sendFeedback(Compat.text("[MinePather] " + target.getName().getString() + " stands at " + g
                + " (where they are now; if they walk off, run it again)"));
        DRIVER.preview(g, Messages.Source.COMMAND);
        return 1;
    }

    /** How far #goto highest looks without a radius, in blocks. */
    static final int HIGHEST_RADIUS = 64;

    /** What #goto player takes for the nearest other player. */
    static final String NEAREST = "nearest";

    /** Where the feet go to stand where e is: its feet may be in the air (jumping, flying), so the floor under them. */
    static Goal standAt(net.minecraft.world.level.Level level, net.minecraft.world.entity.Entity e) {
        var at = new net.minecraft.core.BlockPos(Compat.blockX(e), net.minecraft.util.Mth.floor(e.getY() + 0.01), Compat.blockZ(e));
        for (int k = 0; k < 64 && at.getY() > Compat.minY(level); k++) {
            var under = at.below();
            if (!level.getBlockState(under).getCollisionShape(level, under).isEmpty()) break;
            at = under;
        }
        var feet = feetOn(level, at.below());
        return room(level, feet) ? new Goal(feet.getX(), feet.getY(), feet.getZ()) : new Goal(at.getX(), at.getY(), at.getZ());
    }

    // ---- #goto highest / #path highest: the highest spot around

    /**
     * The highest spot to stand on within {@code radius} blocks (level) of the player, among loaded chunks: the top of
     * the tallest column; of equal ones the nearest. Null when nothing is loaded.
     */
    static Goal highest(Minecraft mc, int radius) {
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
        return new Goal(feet.getX(), feet.getY(), feet.getZ());
    }

    private static int toHighest(CommandContext<FabricClientCommandSource> c, int radius, boolean preview) {
        Minecraft mc = Minecraft.getInstance();
        Goal g = highest(mc, radius);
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

    private static int addCheckpoint(CommandContext<FabricClientCommandSource> c, Goal g) {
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
        Goal g = new Goal(x, feet.getY(), z);
        DRIVER.preview(g, Messages.Source.COMMAND);
        return 1;
    }

    /** How far away (blocks) the block looked at can be. */
    static final double LOOK_REACH = 192;


    /** Goes to (or, with preview, only finds and draws the path to) the block the player looks at. */
    private static void lookGoal(Minecraft mc, boolean preview) {
        if (mc.player == null || mc.level == null || mc.screen != null) return;
        Goal g = lookedAt(mc);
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
        Goal g = lookedAt(mc);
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
        Goal removed = DRIVER.checkpoints.remove(n - 1);
        Messages.show("Checkpoint " + n + " removed: " + removed, Screens.WHITE, Messages.KEY);
    }

    /**
     * Where the feet go for the block looked at: on top of it (in it, for a slab, a carpet or a flower; the goal is
     * the block the feet end up in). Looking at the side of a block with no room on top, the floor in front of that
     * side instead.
     */
    static Goal lookedAt(Minecraft mc) {
        var hit = Freecam.eye(mc).pick(LOOK_REACH, Compat.partialTick(mc), false); // the free camera in freecam
        if (!(hit instanceof net.minecraft.world.phys.BlockHitResult b) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK)
            return null;
        var level = mc.level;
        net.minecraft.core.BlockPos pos = b.getBlockPos();
        net.minecraft.core.BlockPos feet = feetOn(level, pos);
        if (room(level, feet) || b.getDirection() == net.minecraft.core.Direction.UP) return new Goal(feet.getX(), feet.getY(), feet.getZ());
        // no room on top (a wall under a ceiling): the floor in front of the face looked at, down to 16 below
        net.minecraft.core.BlockPos at = pos.relative(b.getDirection());
        for (int k = 0; k < 16 && at.getY() > Compat.minY(level); k++, at = at.below()) {
            if (!room(level, at)) break;
            net.minecraft.core.BlockPos under = at.below();
            if (!level.getBlockState(under).getCollisionShape(level, under).isEmpty()) {
                net.minecraft.core.BlockPos f = feetOn(level, under);
                return new Goal(f.getX(), f.getY(), f.getZ());
            }
        }
        return new Goal(feet.getX(), feet.getY(), feet.getZ());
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
        var hit = Freecam.eye(mc).pick(LOOK_REACH, Compat.partialTick(mc), false); // the free camera in freecam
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
        Goal g = Finder.entityHunt() ? standAt(mc.level, Finder.nearestEntity(mc)) : Finder.goalNear(mc.level, at);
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
        Memory.save();
        c.getSource().sendFeedback(Compat.text("[MinePather] forgot " + n + " remembered section" + (n == 1 ? "" : "s")
                + (here ? " within " + FORGET_RADIUS + " blocks of you" : " in this world (" + Compat.dimension(Minecraft.getInstance().level) + ")")));
        return 1;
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
        exporting = new Export(level, box, new double[]{p.getX(), p.getY(), p.getZ(), Compat.yaw(p)}, blocks);
        c.getSource().sendFeedback(Compat.text(String.format(java.util.Locale.ROOT,
                "[MinePather] exporting %dx%dx%d blocks (%.1f million)...", box[3] - box[0] + 1, box[4] - box[1] + 1,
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
        int shown;

        Export(net.minecraft.client.multiplayer.ClientLevel level, int[] box, double[] player, long blocks) {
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
            Path file = FabricLoader.getInstance().getGameDir().resolve("minepather").resolve("exports")
                    .resolve("map-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".json");
            double secs = (System.nanoTime() - started) / 1e9;
            java.util.concurrent.CompletableFuture.runAsync(() -> {
                String msg;
                boolean saved;
                try {
                    m.write(file);
                    saved = true;
                    msg = String.format(java.util.Locale.ROOT, "[MinePather] exported %dx%dx%d blocks (%d block types) in %.0f s to %s",
                            m.size[0], m.size[1], m.size[2], m.palette.size() - 1, secs, file);
                } catch (Exception e) {
                    saved = false;
                    msg = "[MinePather] export failed: " + e.getMessage();
                }
                String text = msg;
                boolean ok = saved;
                mc.execute(() -> {
                    if (mc.player != null) mc.player.displayClientMessage(Compat.text(text), false);
                    if (ok) Driver.toast("Chunks saved", file.getFileName().toString());
                });
            });
        }
    }
}
