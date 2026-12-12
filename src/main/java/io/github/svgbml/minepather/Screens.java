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
    static final int WHITE = 0xFFFFFFFF, GREY = 0xFFA0A0A0, YELLOW = 0xFFFFFF55, RED = 0xFFFF5555;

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
        private Button stop;

        Menu(Screen parent) {
            super("MinePather", null, parent);
        }

        @Override
        protected void init() {
            int x = width / 2 - 100, y = 60;
            tip(button("Show a path…", x, y, 200, b -> minecraft.setScreen(new GoTo(this))), "Find the route to a block and draw it. Same as #path");
            tip(button("Checkpoints… (" + driver().checkpoints.size() + ")", x, y + 24, 200, b -> minecraft.setScreen(new Checkpoints(this))), "Points to pass, in order, before the goal. Same as #checkpoint");
            tip(button("Save chunks around me", x, y + 48, 200, b -> MinePatherClient.run("export chunks " + MinePatherClient.exportRadius)), "Save the loaded chunks for the offline lab. Same as #export chunks");
            stop = button("Stop route", x, y + 72, 200, b -> MinePatherClient.run("stop"));
            button("Settings…", x, y + 108, 98, b -> minecraft.setScreen(new Settings(this)));
            button("Done", x + 102, y + 108, 98, b -> onClose());
            tick();
        }

        @Override
        public void tick() {
            Driver d = driver();
            stop.active = d.busy();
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

    static final class Settings extends Base {
        private static final int KEYS_Y = 42 + 76, KEY_ROW = 22;
        private final Map<KeyMapping, Button> keys = new LinkedHashMap<>();
        /** The key waiting for a new button, like in Minecraft's own Key Binds screen. */
        private KeyMapping changing;

        Settings(Screen parent) {
            super("MinePather Settings", null, parent);
        }

        @Override
        protected void init() {
            int l = width / 2 - 155, r = width / 2 + 5, y = 42;
            tip(toggle(l, y, 150, on -> "Ignore fall damage: " + (on ? "ON" : "OFF"), driver().settings.ignoreFallDamage,
                    on -> MinePatherClient.run("ignorefall " + on)),
                    "For maps with fall damage turned off: the planner then takes any drop. Same as #ignorefall");
            tip(add(new RadiusSlider(r, y)), "How many chunks around you K and the menu save (1 to 12)");
            tip(toggle(l, y + 24, 150, on -> "Show barriers: " + (on ? "ON" : "OFF"), Barriers.on,
                    on -> MinePatherClient.run("barriers " + on)),
                    "Marks barriers, light blocks and structure voids near you, as when you hold a barrier. Same as B and #barriers");
            tip(button("All key binds…", r, y + 24, 150, b -> minecraft.setScreen(keyBinds())), "Minecraft's own Key Binds screen, with every key in the game");
            tip(add(new DifficultySlider(l, y + 48)),
                    "How hard the jumps may be. 10: the fastest route, however hard. Lower: a longer route with easier jumps. Same as #difficulty");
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
            tip(button("Developer tools…", l, height - 27, 150, b -> minecraft.setScreen(new Dev(this))), "Test maps and checks for working on the planner");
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

    static final class RadiusSlider extends AbstractSliderButton {
        RadiusSlider(int x, int y) {
            super(x, y, 150, 20, Compat.text(""), (MinePatherClient.exportRadius - 1) / 11.0);
            updateMessage();
        }

        private int radius() {
            return 1 + (int) Math.round(value * 11);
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

    /** Top-left status lines while a route runs, like the F3 screen. Nothing here can be clicked: stop with the key or #stop. */
    static void hud(Gfx g) {
        Minecraft mc = Minecraft.getInstance();
        Driver d = driver();
        if (!(d.active() || d.previewRunning()) || mc.options.hideGui || Compat.debugShown(mc)) return;
        Font f = mc.font;
        int y = 4;
        String stop = MinePatherClient.stopKey.getTranslatedKeyMessage().getString() + " or #stop to stop";
        if (d.previewRunning()) {
            y = line(g, f, "MinePather: finding the " + d.title(), WHITE, y);
            y = line(g, f, "Trying it out in the physics; you won't move", YELLOW, y);
            line(g, f, stop, GREY, y);
            return;
        }
        y = line(g, f, "MinePather: " + d.title(), WHITE, y);
        y = line(g, f, d.waiting() ? "Planning…" : "Running", YELLOW, y);
        y = line(g, f, d.legs() > 1 ? "Leg " + d.leg() + " of " + d.legs() + ": to " + d.target() : "To " + d.target(), WHITE, y);
        line(g, f, String.format(Locale.ROOT, "%.1f s · %s", d.seconds(), stop), GREY, y);
    }

    private static int line(Gfx g, Font f, String s, int color, int y) {
        g.fill(2, y - 1, 6 + f.width(s), y + 9, 0x90000000);
        g.text(f, s, 4, y, color);
        return y + 10;
    }
}
