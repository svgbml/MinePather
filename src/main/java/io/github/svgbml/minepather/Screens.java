package io.github.svgbml.minepather;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The in-game screens (M opens the menu) and the route HUD. Every button runs its # command through
 * {@link MinePatherClient#run}, so it does and says exactly what typing the command would.
 */
final class Screens {
    // with the alpha byte: from 1.21.6 on, text drawn without it is invisible
    static final int WHITE = 0xFFFFFFFF, GREY = 0xFFA0A0A0, YELLOW = 0xFFFFFF55, RED = 0xFFFF5555, GREEN = 0xFF55FF55;

    private Screens() {
    }

    private static Driver driver() {
        return MinePatherClient.DRIVER;
    }

    private static boolean whole(String s) {
        return s.matches("-?\\d+");
    }

    /** Doesn't pause the game, so a route keeps running behind it; Esc goes back to the parent screen. */
    abstract static class Base extends Screen {
        final Screen parent;
        private final String subtitle;

        Base(String title, String subtitle, Screen parent) {
            super(Compat.text(title));
            this.subtitle = subtitle;
            this.parent = parent;
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public void onClose() {
            minecraft.setScreen(parent);
        }

        //? if >=1.20 {
        @Override
        public void render(net.minecraft.client.gui.GuiGraphics gg, int mouseX, int mouseY, float delta) {
        //?} else {
        /*@Override
        public void render(com.mojang.blaze3d.vertex.PoseStack gg, int mouseX, int mouseY, float delta) {
        *///?}
            // from 1.20.5 on Screen.render draws the background itself (twice crashes the blur)
            //? if <1.20.2 {
            renderBackground(gg);
            //?} elif <1.20.5 {
            /*renderBackground(gg, mouseX, mouseY, delta);
            *///?}
            super.render(gg, mouseX, mouseY, delta);
            Gfx g = new Gfx(gg);
            g.centered(font, title, width / 2, 15, WHITE);
            if (subtitle != null) g.centered(font, subtitle, width / 2, 30, GREY);
            draw(g, mouseX, mouseY, delta);
            //? if <1.19.3 {
            /*tips.forEach((w, text) -> {
                if (w.visible && w.isMouseOver(mouseX, mouseY)) renderTooltip(gg, font.split(Compat.text(text), 200), mouseX, mouseY);
            });
            *///?}
        }

        /** What a screen draws over its widgets. */
        void draw(Gfx g, int mouseX, int mouseY, float delta) {
        }

        //? if <1.19.3
        /*private final Map<net.minecraft.client.gui.components.AbstractWidget, String> tips = new java.util.HashMap<>();*/

        /** A tooltip shown while the mouse is over the widget. */
        <T extends net.minecraft.client.gui.components.AbstractWidget> T tip(T w, String text) {
            //? if >=1.19.3 {
            w.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Compat.text(text)));
            //?} else {
            /*tips.put(w, text);
            *///?}
            return w;
        }

        <T extends net.minecraft.client.gui.components.AbstractWidget> T add(T w) {
            //? if >=1.17 {
            return addRenderableWidget(w);
            //?} else {
            /*return addButton(w);
            *///?}
        }

        Button button(String label, int x, int y, int w, Button.OnPress press) {
            //? if >=1.19.3 {
            return add(Button.builder(Compat.text(label), press).bounds(x, y, w, 20).build());
            //?} else {
            /*return add(new Button(x, y, w, 20, Compat.text(label), press));
            *///?}
        }

        /** A button that flips between two values and shows the current one. */
        Button toggle(int x, int y, int w, java.util.function.Function<Boolean, String> label, boolean initial,
                      java.util.function.Consumer<Boolean> changed) {
            boolean[] on = {initial};
            Button[] b = new Button[1];
            b[0] = button(label.apply(initial), x, y, w, x2 -> {
                on[0] = !on[0];
                b[0].setMessage(Compat.text(label.apply(on[0])));
                changed.accept(on[0]);
            });
            return b[0];
        }

        EditBox box(int x, int y, int w, String name) {
            EditBox b = new EditBox(font, x, y, w, 20, Compat.text(name));
            b.setFilter(s -> s.matches("-?\\d{0,8}"));
            //? if >=1.19.3
            b.setHint(Compat.text(name));
            return add(b);
        }

        /** Runs a command that ends the screen's job (starting a route): close all screens first. */
        void runAndClose(String command) {
            minecraft.setScreen(null);
            MinePatherClient.run(command);
        }
    }

    static final class Menu extends Base {
        private Button stop, another;

        Menu(Screen parent) {
            super("MinePather", null, parent);
        }

        @Override
        protected void init() {
            int x = width / 2 - 100, y = 60;
            tip(button("Show a path…", x, y, 200, b -> minecraft.setScreen(new GoTo(this))), "Find the route to a block and draw it. Same as #path");
            tip(button("Checkpoints… (" + driver().checkpoints.size() + ")", x, y + 24, 200, b -> minecraft.setScreen(new Checkpoints(this))), "Points to pass, in order, before the goal. Same as #checkpoint");
            tip(button("Waypoints…", x, y + 48, 98, b -> minecraft.setScreen(new WaypointList(this))), "Waypoints of Xaero's Minimap and JourneyMap for this world. Same as #waypoints");
            tip(button("Find…", x + 102, y + 48, 98, b -> minecraft.setScreen(new Find(this))),
                    "Look for blocks, biomes, entities, players or the highest spot around. Same as #find");
            tip(button("Save chunks around me", x, y + 72, 200, b -> MinePatherClient.run("export chunks " + MinePatherClient.exportRadius)), "Save the loaded chunks for the offline lab. Same as #export chunks");
            stop = button("Stop route", x, y + 96, 98, b -> MinePatherClient.run("stop"));
            another = tip(button("Another way", x + 102, y + 96, 98, b -> runAndClose("alternative")),
                    "The route goes where you can't (an invisible border, a button or door you can't use): wall it off and find another way. Same as #alternative");
            button("Settings…", x, y + 132, 98, b -> minecraft.setScreen(new Settings(this)));
            button("Done", x + 102, y + 132, 98, b -> onClose());
            tick();
        }

        @Override
        public void tick() {
            Driver d = driver();
            stop.active = d.busy();
            another.active = d.busy() && !d.previewRunning();
            stop.setMessage(Compat.text(d.busy() && !d.active() && !d.previewRunning() ? "Clear path" : "Stop route"));
        }

        @Override
        void draw(Gfx g, int mouseX, int mouseY, float delta) {
            Driver d = driver();
            String status = d.active() ? "Running: " + d.title() : d.previewRunning() ? "Finding the " + d.title()
                    : d.busy() ? "Showing a path" : "No route running";
            g.centered(font, status, width / 2, 30, d.busy() ? YELLOW : GREY);
        }
    }

    static final class GoTo extends Base {
        /** Kept while the game runs, so the screen opens with the last goal. */
        private static String lastX, lastY, lastZ;
        private static boolean lastTop;
        private EditBox x, y, z;
        private boolean top;
        private Button topButton;
        private Button show;

        GoTo(Screen parent) {
            super("Show a path", "The block your feet should end up in, as F3 shows it", parent);
        }

        @Override
        protected void init() {
            if (lastX == null) useMine();
            int left = width / 2 - 100, row = 70;
            x = box(left, row, 64, "X");
            y = box(left + 68, row, 64, "Y");
            z = box(left + 136, row, 64, "Z");
            x.setValue(lastX);
            y.setValue(lastY);
            z.setValue(lastZ);
            top = lastTop;
            topButton = tip(toggle(left, row + 30, 200, b -> "Stand on: " + (b ? "Highest block" : "Exact block"), top, b -> top = b),
                    "Highest block: leave Y out and land on the top block of that column. Its chunk must be loaded.");
            button("Use my position", left, row + 54, 200, b -> {
                useMine();
                x.setValue(lastX);
                y.setValue(lastY);
                z.setValue(lastZ);
                top = false;
                topButton.setMessage(Compat.text("Stand on: Exact block"));
            });
            show = button("Show path", width / 2 - 49, height - 27, 98, b -> runAndClose("path " + target()));
            tip(show, "Find the route and draw it, without walking it. Same as #path");
            button("Cancel", width / 2 + 53, height - 27, 98, b -> onClose());
            setInitialFocus(x);
            tick();
        }

        private static void useMine() {
            var p = Minecraft.getInstance().player;
            if (p == null) return;
            lastX = String.valueOf(Compat.blockX(p));
            lastY = String.valueOf(Compat.blockY(p));
            lastZ = String.valueOf(Compat.blockZ(p));
            lastTop = false;
        }

        private String target() {
            return top ? x.getValue() + " " + z.getValue() : x.getValue() + " " + y.getValue() + " " + z.getValue();
        }

        @Override
        public void tick() {
            lastX = x.getValue();
            lastY = y.getValue();
            lastZ = z.getValue();
            lastTop = top;
            y.setEditable(!lastTop);
            show.active = whole(lastX) && whole(lastZ) && (lastTop || whole(lastY));
        }

        @Override
        void draw(Gfx g, int mouseX, int mouseY, float delta) {
            int left = width / 2 - 100;
            g.text(font, "X", left, 59, GREY);
            g.text(font, "Y", left + 68, 59, GREY);
            g.text(font, "Z", left + 136, 59, GREY);
            int n = driver().checkpoints.size();
            g.centered(font, n == 0 ? "No checkpoints: goes straight there"
                    : "Passes " + n + (n == 1 ? " checkpoint" : " checkpoints") + " first", width / 2, 160, GREY);
            String same = "Same as #path ";
            g.centered(font, show.active ? same + target() : "X, Y and Z must be whole numbers",
                    width / 2, 174, show.active ? GREY : RED);
        }
    }

    static final class Checkpoints extends Base {
        private Rows rows;
        private EditBox x, y, z;
        private Button add, remove, clear;

        Checkpoints(Screen parent) {
            super("Checkpoints", null, parent);
        }

        @Override
        protected void init() {
            //? if >=1.17 {
            rows = addRenderableWidget(new Rows());
            //?} else {
            /*rows = addWidget(new Rows());
            *///?}
            int left = width / 2 - 98, row = height - 52;
            x = box(left, row, 46, "X");
            y = box(left + 50, row, 46, "Y");
            z = box(left + 100, row, 46, "Z");
            add = button("Add", left + 150, row, 46, b -> {
                MinePatherClient.run("checkpoint add " + x.getValue() + " " + y.getValue() + " " + z.getValue());
                x.setValue("");
                y.setValue("");
                z.setValue("");
                rows.refill();
            });
            int l = width / 2 - 202, bottom = height - 27;
            tip(button("Add here", l, bottom, 98, b -> {
                MinePatherClient.run("checkpoint here");
                rows.refill();
            }), "Add the block you stand in. Same as #checkpoint here");
            remove = button("Remove", l + 102, bottom, 98, b -> {
                if (rows.getSelected() == null) return;
                MinePatherClient.run("checkpoint remove " + rows.getSelected().number);
                rows.refill();
            });
            clear = button("Clear all…", l + 204, bottom, 98, b -> {
                int n = driver().checkpoints.size();
                minecraft.setScreen(new ConfirmScreen(yes -> {
                    if (yes) MinePatherClient.run("checkpoint clear");
                    minecraft.setScreen(this);
                }, Compat.text("Clear all checkpoints?"),
                        Compat.text("This removes " + n + (n == 1 ? " checkpoint" : " checkpoints") + ". You can't undo it.")));
            });
            button("Done", l + 306, bottom, 98, b -> onClose());
            rows.refill();
            tick();
        }

        @Override
        public void tick() {
            add.active = whole(x.getValue()) && whole(y.getValue()) && whole(z.getValue());
            remove.active = rows.getSelected() != null;
            clear.active = !driver().checkpoints.isEmpty();
        }

        @Override
        void draw(Gfx g, int mouseX, int mouseY, float delta) {
            //? if <1.17
            /*rows.render(g.pose, mouseX, mouseY, delta);*/
            if (rows.children().isEmpty())
                g.centered(font, "No checkpoints. Go to walks straight to its goal.", width / 2, 50, GREY);
        }

        final class Rows extends ObjectSelectionList<Row> {
            Rows() {
                //? if >=1.20.3 {
                /*super(Checkpoints.this.minecraft, Checkpoints.this.width, Checkpoints.this.height - 92, 32, 18);
                *///?} else {
                super(Checkpoints.this.minecraft, Checkpoints.this.width, Checkpoints.this.height, 32, Checkpoints.this.height - 60, 18);
                setRenderBackground(false);
                setRenderTopAndBottom(false);
                //?}
            }

            void refill() {
                clearEntries();
                var cps = driver().checkpoints;
                for (int i = 0; i < cps.size(); i++) addEntry(new Row(i + 1, cps.get(i)));
            }
        }

        final class Row extends ObjectSelectionList.Entry<Row> {
            final int number;
            final Goal goal;

            Row(int number, Goal goal) {
                this.number = number;
                this.goal = goal;
            }

            //? if >=1.21.9 {
            /*@Override
            public void renderContent(net.minecraft.client.gui.GuiGraphics g, int mouseX, int mouseY, boolean hovered, float delta) {
                draw(g, getContentY(), getContentX());
            }

            @Override
            public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent e, boolean doubleClick) {
                rows.setSelected(this);
                return true;
            }
            *///?} else {
            @Override
            //? if >=1.20 {
            public void render(net.minecraft.client.gui.GuiGraphics g, int index, int top, int left, int width, int height,
            //?} else {
            /*public void render(com.mojang.blaze3d.vertex.PoseStack g, int index, int top, int left, int width, int height,
            *///?}
                               int mouseX, int mouseY, boolean hovered, float delta) {
                draw(g, top, left);
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                rows.setSelected(this);
                return true;
            }
            //?}

            //? if >=1.20 {
            private void draw(net.minecraft.client.gui.GuiGraphics gg, int top, int left) {
            //?} else {
            /*private void draw(com.mojang.blaze3d.vertex.PoseStack gg, int top, int left) {
            *///?}
                Gfx g = new Gfx(gg);
                g.text(font, number + ".", left + 4, top + 4, YELLOW);
                g.text(font, goal.x() + "   " + goal.y() + "   " + goal.z(), left + 32, top + 4, WHITE);
            }

            //? if >=1.17
            @Override
            public Component getNarration() {
                return Compat.text("Checkpoint " + number + ": " + goal.x() + " " + goal.y() + " " + goal.z());
            }
        }
    }

    /** The waypoints of Xaero's Minimap and JourneyMap here, a page at a time: pick one, then use it. */
    static final class WaypointList extends Base {
        private List<Waypoints.Waypoint> all;
        private Waypoints.Waypoint picked;
        private int page;
        private Button show, add;

        WaypointList(Screen parent) {
            this(parent, null, 0);
        }

        private WaypointList(Screen parent, Waypoints.Waypoint picked, int page) {
            super("Waypoints", "From Xaero's Minimap and JourneyMap, for this world and dimension", parent);
            this.picked = picked;
            this.page = page;
        }

        @Override
        protected void init() {
            all = Waypoints.all(minecraft);
            int rows = Math.max(1, (height - 110) / 22), from = page * rows, x = width / 2 - 100;
            for (int k = from; k < Math.min(all.size(), from + rows); k++) {
                Waypoints.Waypoint w = all.get(k);
                String label = w.name() + "  " + w.x() + " " + (w.y() == null ? "?" : w.y()) + " " + w.z();
                button(w.equals(picked) ? "> " + label + " <" : label, x, 46 + (k - from) * 22, 200, b -> {
                    picked = w;
                    rebuild();
                });
            }
            if (page > 0) button("<", x - 24, 46, 20, b -> {
                page--;
                rebuild();
            });
            if (from + rows < all.size()) button(">", x + 204, 46, 20, b -> {
                page++;
                rebuild();
            });
            int l = width / 2 - 202, bottom = height - 27;
            show = tip(button("Show path", l + 102, bottom, 98, b -> runAndClose("path waypoint " + picked.name())), "Same as #path waypoint");
            add = tip(button("Add checkpoint", l + 204, bottom, 98, b -> MinePatherClient.run("checkpoint waypoint " + picked.name())),
                    "Same as #checkpoint waypoint");
            button("Done", l + 306, bottom, 98, b -> onClose());
            tick();
        }

        /** The same screen again, with the new pick or page. */
        private void rebuild() {
            minecraft.setScreen(new WaypointList(parent, picked, page));
        }

        @Override
        public void tick() {
            show.active = add.active = picked != null;
        }

        @Override
        void draw(Gfx g, int mouseX, int mouseY, float delta) {
            if (all.isEmpty()) g.centered(font, "No waypoints of Xaero's Minimap or JourneyMap here", width / 2, 60, GREY);
        }
    }

    /** Find: blocks, the block looked at, biomes, entities, players, the highest spot, and an area to keep to. */
    static final class Find extends Base {
        /** Kept while the game runs, so the screen opens as it was left. */
        private static String lastBlock = "", lastBiome = "", lastEntity = "";
        private static int radius = 64, playerAt;
        private List<String> players;

        Find(Screen parent) {
            super("Find", null, parent);
        }

        @Override
        protected void init() {
            var mc = Minecraft.getInstance();
            int l = width / 2 - 155, r = l + 204, y = 46;
            List<String> blockIds = new java.util.ArrayList<>(), entityIds = new java.util.ArrayList<>();
            for (var b : Compat.blocks()) blockIds.add(io.github.svgbml.minepather.core.find.Hunt.plain(Compat.blockId(b)));
            for (var t : Compat.entityTypes()) entityIds.add(io.github.svgbml.minepather.core.find.Hunt.plain(Compat.entityId(t)));
            List<String> biomeIds = mc.level == null ? List.of()
                    : Compat.biomeIds(mc.level).stream().map(io.github.svgbml.minepather.core.find.Hunt::plain).sorted().toList();
            java.util.Collections.sort(blockIds);
            java.util.Collections.sort(entityIds);

            EditBox block = text(l, y, "Block, like player_head", lastBlock, blockIds, v -> lastBlock = v);
            tip(button("Find blocks", r, y, 106, b -> runAndClose("find " + pick(block, blockIds))),
                    "Light up every one in the loaded chunks and count them as you find them. Same as #find <block>");
            tip(button("Find the block I look at (also in freecam)", l, y + 24, 310, b -> runAndClose("find this")),
                    "Look for more of the block you look at; a head only with the same skin. Same as #find this");
            EditBox biome = text(l, y + 48, "Biome, like cherry_grove", lastBiome, biomeIds, v -> lastBiome = v);
            tip(button("Find biome", r, y + 48, 106, b -> runAndClose("find biome " + pick(biome, biomeIds))),
                    "Show where the biome is in the loaded chunks. Same as #find biome");
            EditBox entity = text(l, y + 72, "Entity, like cow or armor_stand", lastEntity, entityIds, v -> lastEntity = v);
            tip(button("Find entities", r, y + 72, 106, b -> runAndClose("find entity " + pick(entity, entityIds))),
                    "Make them glow through walls, as far as the server sends them. Same as #find entity");

            players = new java.util.ArrayList<>();
            players.add(MinePatherClient.NEAREST);
            java.util.Set<String> names = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            if (mc.getConnection() != null)
                for (var info : mc.getConnection().getOnlinePlayers()) names.add(Compat.profileName(info.getProfile()));
            if (mc.player != null) names.remove(mc.player.getName().getString());
            players.addAll(names);
            if (playerAt >= players.size()) playerAt = 0;
            Button[] who = new Button[1];
            who[0] = tip(button(playerLabel(), l, y + 96, 200, b -> {
                playerAt = (playerAt + 1) % players.size();
                who[0].setMessage(Compat.text(playerLabel()));
            }), "Click for the next player online (" + (players.size() - 1) + " besides you)");
            tip(button("Show", r + 55, y + 96, 51, b -> runAndClose("path player " + players.get(playerAt))), "Same as #path player");

            add(new IntSlider(l, y + 120, 8, 256, () -> radius, v -> radius = v, v -> "Within " + v + " blocks of me"));
            tip(toggle(l + 154, y + 120, 156, on -> "Hunt only in there: " + (on ? "ON" : "OFF"), Finder.hunt.area() != null,
                    on -> MinePatherClient.run(on ? "find area here " + radius : "find area off")),
                    "Keep the hunt to a box that far around you. Same as #find area here / off");
            tip(button("Show path to the highest", l + 154, y + 144, 156, b -> runAndClose("path highest " + radius)),
                    "Show the path to the highest spot within that distance. Same as #path highest");

            tip(button("Go to the nearest", width / 2 - 155, height - 27, 150, b -> runAndClose("find next")),
                    "Go to the nearest one the hunt shows. Same as N and #find next");
            button("End hunt", width / 2 + 5, height - 27, 73, b -> MinePatherClient.run("find off"));
            button("Done", width / 2 + 82, height - 27, 73, b -> onClose());
        }

        private String playerLabel() {
            String p = players.get(playerAt);
            return "Player: " + (p.equals(MinePatherClient.NEAREST) ? "the nearest" : p);
        }

        /** A text box that greys in the rest of the first id starting with what is typed. */
        private EditBox text(int x, int y, String hint, String value, List<String> ids, java.util.function.Consumer<String> keep) {
            EditBox b = new EditBox(font, x, y, 200, 20, Compat.text(hint));
            b.setMaxLength(100);
            //? if >=1.19.3
            b.setHint(Compat.text(hint));
            b.setValue(value);
            b.setResponder(v -> {
                keep.accept(v);
                String t = v.trim().toLowerCase(Locale.ROOT);
                String rest = null;
                if (!t.isEmpty() && t.equals(v.toLowerCase(Locale.ROOT)))
                    for (String id : ids)
                        if (id.startsWith(t)) {
                            rest = id.substring(t.length());
                            break;
                        }
                b.setSuggestion(rest);
            });
            return add(b);
        }

        /** What was typed, or the first id it starts (the greyed-in rest). */
        private static String pick(EditBox b, List<String> ids) {
            String t = b.getValue().trim().toLowerCase(Locale.ROOT);
            if (t.isEmpty() || ids.contains(t)) return t;
            for (String id : ids) if (id.startsWith(t)) return id;
            return t;
        }

        @Override
        void draw(Gfx g, int mouseX, int mouseY, float delta) {
            g.centered(font, Finder.summary(Minecraft.getInstance()), width / 2, 30, Finder.on() ? YELLOW : GREY);
        }
    }

    static final class Settings extends Base {
        Settings(Screen parent) {
            super("MinePather Settings", null, parent);
        }

        @Override
        protected void init() {
            int l = width / 2 - 155, r = width / 2 + 5, y = 42;
            PlanSettings s = driver().settings;
            tip(toggle(l, y, 150, on -> "Ignore fall damage: " + (on ? "ON" : "OFF"), s.ignoreFallDamage,
                    on -> MinePatherClient.run("ignorefall " + on)),
                    "For maps with fall damage turned off: the planner then takes any drop. Same as #ignorefall");
            tip(add(new RadiusSlider(r, y)), "How many chunks around you K and the menu save (1 to " + RadiusSlider.MAX + ")");
            tip(toggle(l, y + 24, 150, on -> "Show barriers: " + (on ? "ON" : "OFF"), Barriers.on,
                    on -> MinePatherClient.run("barriers " + on)),
                    "Draws a red box on the barriers within 64 blocks of you. Same as B and #barriers");
            tip(button("Keys…", r, y + 24, 150, b -> minecraft.setScreen(new Keys(this))), "MinePather's keys, and Minecraft's own Key Binds screen");
            tip(add(new DifficultySlider(l, y + 48)),
                    "How hard the jumps may be. 10: the fastest route, however hard. Lower: a longer route with easier jumps. Same as #difficulty");
            tip(add(new IntSlider(l, y + 72, 0, 20, () -> s.maxFallDamagePerJump, v -> s.maxFallDamagePerJump = v,
                    v -> "Fall damage per drop: " + (v == 0 ? "none" : MinePatherClient.hearts(v)))),
                    "How much fall damage one drop may cost, in half-hearts, for a shorter route in survival. Same as #falldamage");
            tip(add(new IntSlider(r, y + 72, 1, 20, () -> s.minHealth, v -> s.minHealth = v,
                    v -> "Keep health: " + MinePatherClient.hearts(v))),
                    "Never take a drop that leaves less health than this, in half-hearts. Same as #minhealth");
            tip(toggle(l, y + 96, 150, on -> "Colour by difficulty: " + (on ? "ON" : "OFF"), PathRender.byDifficulty,
                    on -> PathRender.byDifficulty = on),
                    "Colour the route by how hard each jump is: blue for walking, yellow to red for hard jumps");
            tip(toggle(r, y + 96, 150, on -> "Coach: " + (on ? "ON" : "OFF"), Coach.on, on -> MinePatherClient.run("coach " + on)),
                    "On a path you run yourself: the keys to press now and a ghost that runs it ahead of you. Same as #coach");
            tip(button("Toggles…", l, y + 120, 150, b -> minecraft.setScreen(new Toggles(this))),
                    "Switch what the route may use: doors, gates, trapdoors and kinds of jumps. Same as #toggle");
            tip(toggle(r, y + 120, 150, on -> "Show route: " + (on ? "ON" : "OFF"), PathRender.showRoute,
                    on -> MinePatherClient.run("path " + (on ? "show" : "hide"))),
                    "Draw the route's line; off hides it, also while walking. The goal boxes stay. Same as #path hide / show");
            tip(button("Developer tools…", l, height - 27, 150, b -> minecraft.setScreen(new Dev(this))), "Test maps and checks for working on the planner");
            button("Done", r, height - 27, 150, b -> onClose());
        }

    }

    /** What the route may use (MinePatherClient.TOGGLES), two to a row. */
    static final class Toggles extends Base {
        Toggles(Screen parent) {
            super("Toggles", "What the route may use", parent);
        }

        @Override
        protected void init() {
            int l = width / 2 - 155, r = width / 2 + 5, y = 42;
            PlanSettings s = driver().settings;
            for (int k = 0; k < MinePatherClient.TOGGLES.size(); k++) {
                MinePatherClient.Toggle t = MinePatherClient.TOGGLES.get(k);
                tip(toggle(k % 2 == 0 ? l : r, y + k / 2 * 24, 150, on -> t.label() + ": " + (on ? "ON" : "OFF"), t.get().test(s),
                        on -> MinePatherClient.run("toggle " + t.name() + " " + on)),
                        "On: the route may " + t.what() + ". Same as #toggle " + t.name());
            }
            button("Done", width / 2 - 100, height - 27, 200, b -> onClose());
        }
    }

    /** MinePather's keys, changed the way Minecraft's own Key Binds screen does it. */
    static final class Keys extends Base {
        private static final int KEYS_Y = 42, KEY_ROW = 22;
        private final Map<KeyMapping, Button> keys = new LinkedHashMap<>();
        /** The key waiting for a new button, like in Minecraft's own Key Binds screen. */
        private KeyMapping changing;

        Keys(Screen parent) {
            super("MinePather Keys", null, parent);
        }

        @Override
        protected void init() {
            int l = width / 2 - 155, r = width / 2 + 5;
            keys.clear();
            int row = KEYS_Y + 14;
            List<KeyMapping> mine = new java.util.ArrayList<>(List.of(MinePatherClient.menuKey, MinePatherClient.stopKey,
                    MinePatherClient.pathKey, MinePatherClient.barrierKey, MinePatherClient.exportKey));
            for (KeyMapping k : mine) {
                Button b = button("", width / 2 + 55, row, 100, x -> {
                    changing = k;
                    showKeys();
                });
                tip(b, "Click, then press a key or mouse button. Esc leaves it unbound.");
                keys.put(k, b);
                row += KEY_ROW;
            }
            showKeys();
            tip(button("All key binds…", l, height - 27, 150, b -> minecraft.setScreen(keyBinds())), "Minecraft's own Key Binds screen, with every key in the game");
            button("Done", r, height - 27, 150, b -> onClose());
        }

        private void showKeys() {
            keys.forEach((k, b) -> {
                MutableComponent key = k.getTranslatedKeyMessage().copy();
                if (k == changing) {
                    b.setMessage(Compat.text("> ").append(key.withStyle(ChatFormatting.UNDERLINE)).append(" <")
                            .withStyle(ChatFormatting.YELLOW));
                } else if (!k.isUnbound() && Arrays.stream(minecraft.options.keyMappings).anyMatch(o -> o != k && k.same(o))) {
                    b.setMessage(key.withStyle(ChatFormatting.RED));
                } else {
                    b.setMessage(key);
                }
            });
        }

        /** Minecraft's own Key Binds screen. */
        private Screen keyBinds() {
            //? if >=1.21 {
            /*return new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(this, minecraft.options);
            *///?} elif >=1.18 {
            return new net.minecraft.client.gui.screens.controls.KeyBindsScreen(this, minecraft.options);
            //?} else {
            /*return new net.minecraft.client.gui.screens.controls.ControlsScreen(this, minecraft.options);
            *///?}
        }

        private boolean bind(InputConstants.Key input) {
            if (changing == null) return false;
            changing.setKey(input);
            minecraft.options.save();
            KeyMapping.resetMapping();
            changing = null;
            showKeys();
            return true;
        }

        //? if >=1.21.9 {
        /*@Override
        public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
            if (changing != null) return bind(e.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE ? InputConstants.UNKNOWN : InputConstants.getKey(e));
            return super.keyPressed(e);
        }

        @Override
        public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent e, boolean doubleClick) {
            if (bind(InputConstants.Type.MOUSE.getOrCreate(e.button()))) return true;
            return super.mouseClicked(e, doubleClick);
        }
        *///?} else {
        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (changing != null) {
                return bind(keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE ? InputConstants.UNKNOWN : InputConstants.getKey(keyCode, scanCode));
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int mouseButton) {
            if (bind(InputConstants.Type.MOUSE.getOrCreate(mouseButton))) return true;
            return super.mouseClicked(mouseX, mouseY, mouseButton);
        }
        //?}

        @Override
        void draw(Gfx g, int mouseX, int mouseY, float delta) {
            int l = width / 2 - 155;
            g.text(font, "MinePather keys", l, KEYS_Y, GREY);
            int row = KEYS_Y + 14;
            for (KeyMapping k : keys.keySet()) {
                g.text(font, Compat.translated(k.getName()), l, row + 6, WHITE);
                row += KEY_ROW;
            }
        }
    }


    static final class DifficultySlider extends AbstractSliderButton {
        DifficultySlider(int x, int y) {
            super(x, y, 150, 20, Compat.text(""), driver().settings.difficulty / (double) PlanSettings.MAX_DIFFICULTY);
            updateMessage();
        }

        private int level() {
            return (int) Math.round(value * PlanSettings.MAX_DIFFICULTY);
        }

        @Override
        protected void updateMessage() {
            int d = level();
            setMessage(Compat.text("Difficulty: " + d + (d == PlanSettings.MAX_DIFFICULTY ? " (any)" : d == 0 ? " (easiest)" : "")));
        }

        @Override
        protected void applyValue() {
            driver().settings.difficulty = level();
        }
    }

    /** A slider over whole numbers min to max that sets a value as it moves. */
    static final class IntSlider extends AbstractSliderButton {
        private final int min, max;
        private final java.util.function.IntConsumer set;
        private final java.util.function.IntFunction<String> label;

        IntSlider(int x, int y, int min, int max, java.util.function.IntSupplier get, java.util.function.IntConsumer set,
                  java.util.function.IntFunction<String> label) {
            super(x, y, 150, 20, Compat.text(""), (get.getAsInt() - min) / (double) (max - min));
            this.min = min;
            this.max = max;
            this.set = set;
            this.label = label;
            updateMessage();
        }

        private int number() {
            return min + (int) Math.round(value * (max - min));
        }

        @Override
        protected void updateMessage() {
            setMessage(Compat.text(label.apply(number())));
        }

        @Override
        protected void applyValue() {
            set.accept(number());
        }
    }

    static final class RadiusSlider extends AbstractSliderButton {
        /** The most chunks K and the menu save: as far as a client can load (render distance 32). */
        static final int MAX = 12;

        RadiusSlider(int x, int y) {
            super(x, y, 150, 20, Compat.text(""), (Math.min(MinePatherClient.exportRadius, MAX) - 1) / (MAX - 1.0));
            updateMessage();
        }

        private int radius() {
            return 1 + (int) Math.round(value * (MAX - 1));
        }

        @Override
        protected void updateMessage() {
            setMessage(Compat.text("Chunks to save: " + radius()));
        }

        @Override
        protected void applyValue() {
            MinePatherClient.exportRadius = radius();
        }
    }

    static final class Dev extends Base {
        Dev(Screen parent) {
            super("Developer tools", "For testing the planner. You don't need these to play.", parent);
        }

        @Override
        protected void init() {
            int x = width / 2 - 100, y = 60;
            tip(button("Check block hitboxes", x, y, 200, b -> MinePatherClient.run("hitboxes")), "Compare the built-in block shapes with the game's. Writes minepather/hitboxes.txt. Same as #hitboxes");
            button("Done", width / 2 - 100, height - 27, 200, b -> onClose());
        }
    }

    /**
     * Top-left status lines while a route runs, like the F3 screen, and under them the run's messages for a few
     * seconds each (see Messages), so a result stays readable after the run ends. Nothing here can be clicked: stop
     * with the key or #stop.
     */
    static void hud(Gfx g) {
        Minecraft mc = Minecraft.getInstance();
        Driver d = driver();
        boolean running = d.active() || d.previewRunning();
        if (mc.options.hideGui || Compat.debugShown(mc)) return;
        List<Messages.Line> said = Messages.live();
        if (!running && said.isEmpty()) return;
        Font f = mc.font;
        int y = 4;
        String stop = MinePatherClient.stopKey.getTranslatedKeyMessage().getString() + " or #stop to stop";
        if (d.previewRunning()) {
            y = line(g, f, "MinePather: finding the " + d.title(), WHITE, y);
            y = line(g, f, "Trying it out in the physics; you won't move", YELLOW, y);
            y = line(g, f, stop, GREY, y);
        } else if (running) {
            y = line(g, f, "MinePather: " + d.title(), WHITE, y);
            y = line(g, f, d.waiting() ? "Planning…" : "Running", YELLOW, d.usedMemory() ? " · used memory" : "", GREY, y);
            y = line(g, f, d.legs() > 1 ? "Leg " + d.leg() + " of " + d.legs() + ": to " + d.target() : "To " + d.target(), WHITE, y);
            y = line(g, f, String.format(Locale.ROOT, "%.1f s · %s", d.seconds(), stop), GREY, y);
        } else y = line(g, f, "MinePather", WHITE, y);
        for (Messages.Line l : said) y = wrapped(g, f, l.text(), l.color(), y);
    }

    /** Widest a message line gets before it wraps, in GUI pixels. */
    private static final int WRAP = 300;

    /** A line broken at spaces to at most {@link #WRAP} wide. */
    private static int wrapped(Gfx g, Font f, String s, int color, int y) {
        StringBuilder cur = new StringBuilder();
        for (String word : s.split(" ")) {
            if (cur.length() > 0 && f.width(cur + " " + word) > WRAP) {
                y = line(g, f, cur.toString(), color, y);
                cur.setLength(0);
            }
            if (cur.length() > 0) cur.append(' ');
            cur.append(word);
        }
        return line(g, f, cur.toString(), color, y);
    }

    private static int line(Gfx g, Font f, String s, int color, int y) {
        return line(g, f, s, color, "", color, y);
    }

    /** A line with a tag after it in another colour. */
    private static int line(Gfx g, Font f, String s, int color, String tag, int tagColor, int y) {
        g.fill(2, y - 1, 6 + f.width(s + tag), y + 9, 0x90000000);
        g.text(f, s, 4, y, color);
        if (!tag.isEmpty()) g.text(f, tag, 4 + f.width(s), y, tagColor);
        return y + 10;
    }
}
