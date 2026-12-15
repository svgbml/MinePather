package io.github.svgbml.minepather;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.svgbml.minepather.core.io.WaypointFiles;
import io.github.svgbml.minepather.core.plan.Goal;
import io.github.svgbml.minepather.core.plan.PlanSettings;
import io.github.svgbml.minepather.core.view.KeyClashes;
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

    /** The click sound a button makes. */
    static void click() {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    /** What a name of a profile or set may hold: what a command's word takes. */
    static final String NAME_CHARS = "[A-Za-z0-9_.+-]*";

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
            // from 1.20.2 on Screen.render draws the background itself (twice darkens it, and from 1.20.5 crashes the blur)
            //? if <1.20.2 {
            renderBackground(gg);
            //?}
            super.render(gg, mouseX, mouseY, delta);
            Gfx g = new Gfx(gg);
            if (showTitle()) {
                g.centered(font, title, width / 2, 15, WHITE);
                if (subtitle != null) g.centered(font, subtitle, width / 2, 30, GREY);
            }
            for (Panel p : panels) p.draw(g, font, mouseX, mouseY);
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

        /** Whether the title is drawn centred at the top; a screen with tabs there draws its own. */
        boolean showTitle() {
            return true;
        }

        /** The screen's {@link Panel}s: drawn before {@link #draw}, and given the mouse first. Cleared by init. */
        final List<Panel> panels = new java.util.ArrayList<>();

        Panel panel(Panel p) {
            panels.add(p);
            return p;
        }

        /** A mouse button went down at (x, y): true if a panel took it. */
        boolean press(double x, double y, int button) {
            for (Panel p : panels) if (p.press(x, y, button)) return true;
            return false;
        }

        boolean scrolled(double x, double y, double amount) {
            for (Panel p : panels) if (p.scroll(x, y, amount)) return true;
            return false;
        }

        // the mouse events' shapes per version, all passed to press, scrolled and the panels
        //? if >=1.21.9 {
        /*@Override
        public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent e, boolean doubleClick) {
            return press(e.x(), e.y(), e.button()) || super.mouseClicked(e, doubleClick);
        }

        @Override
        public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent e, double dx, double dy) {
            for (Panel p : panels) if (p.drag(e.x())) return true;
            return super.mouseDragged(e, dx, dy);
        }

        @Override
        public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent e) {
            panels.forEach(Panel::release);
            return super.mouseReleased(e);
        }
        *///?} else {
        @Override
        public boolean mouseClicked(double x, double y, int button) {
            return press(x, y, button) || super.mouseClicked(x, y, button);
        }

        @Override
        public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
            for (Panel p : panels) if (p.drag(x)) return true;
            return super.mouseDragged(x, y, button, dx, dy);
        }

        @Override
        public boolean mouseReleased(double x, double y, int button) {
            panels.forEach(Panel::release);
            return super.mouseReleased(x, y, button);
        }
        //?}

        //? if >=1.20.2 {
        /*@Override
        public boolean mouseScrolled(double x, double y, double h, double v) {
            return scrolled(x, y, v) || super.mouseScrolled(x, y, h, v);
        }
        *///?} else {
        @Override
        public boolean mouseScrolled(double x, double y, double amount) {
            return scrolled(x, y, amount) || super.mouseScrolled(x, y, amount);
        }
        //?}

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

        /** Before 1.19.3 a box has no hint of its own: this writes it in grey while the box is empty and unfocused. */
        void hint(Gfx g, EditBox b, String text, int x, int y) {
            //? if <1.19.3
            /*if (b.getValue().isEmpty() && !b.isFocused()) g.text(font, text, x + 4, y + 6, GREY);*/
        }

        /** Runs a command that ends the screen's job (starting a route): close all screens first. */
        void runAndClose(String command) {
            minecraft.setScreen(null);
            MinePatherClient.run(command);
        }
    }

    /** The menu M opens: a column of rows, the route's state over it and what the row under the mouse does beside it. */
    static final class Menu extends Base {
        private final Panel list = new Panel();

        Menu(Screen parent) {
            super("MinePather", null, parent);
        }

        @Override
        boolean showTitle() {
            return false;
        }

        @Override
        protected void init() {
            panels.clear();
            Driver d = driver();
            List<Panel.Item> out = new java.util.ArrayList<>();
            out.add(new Panel.Action("Show a path", "Find the route to a block and draw it. Same as #path", () -> minecraft.setScreen(new GoTo(this))));
            out.add(new Panel.Action(() -> d.busy() && !d.active() && !d.previewRunning() ? "Clear path" : "Stop route",
                    "Stop the route, or clear the path that is shown. Same as #stop", () -> "›", () -> MinePatherClient.run("stop")).when(d::busy));
            out.add(new Panel.Action("Another way", "The route goes where you can't (an invisible border, a button or door you can't use):"
                    + " wall it off and find another way. Same as #alternative", () -> runAndClose("alternative"))
                    .when(() -> d.busy() && !d.previewRunning()));
            out.add(new Panel.Gap());
            out.add(new Panel.Action(() -> "Checkpoints", "Points to pass, in order, before the goal. Same as #checkpoint",
                    () -> d.checkpoints.isEmpty() ? "›" : d.checkpoints.size() + "  ›", () -> minecraft.setScreen(new Checkpoints(this))));
            out.add(new Panel.Action("Route memory", "The routes remembered here: show or forget one, export or import. Same as #memory",
                    () -> minecraft.setScreen(new MemoryScreen(this))));
            out.add(new Panel.Action("Waypoints", "Waypoints of Xaero's Minimap, JourneyMap and VoxelMap for this world. Same as #waypoints",
                    () -> minecraft.setScreen(new WaypointList(this))));
            out.add(new Panel.Action("Find",
                    "Look for blocks, biomes, entities or the highest spot around. Same as #find",
                    () -> minecraft.setScreen(new Find(this))));
            out.add(new Panel.Gap());
            out.add(new Panel.Action("Training", "Course packs, time trials, the school, your skills and stats", () -> minecraft.setScreen(new Training(this))));
            out.add(new Panel.Action(() -> "Save chunks", "Save the loaded chunks for the offline lab. Same as #export chunks",
                    () -> MinePatherClient.exportRadius + " chunks", () -> MinePatherClient.run("export chunks " + MinePatherClient.exportRadius)));
            out.add(new Panel.Gap());
            out.add(new Panel.Action("Settings", "Everything MinePather can be set to, in tabs", () -> minecraft.setScreen(new Settings(this))));
            out.add(new Panel.Action(() -> "Done", null, () -> null, this::onClose));
            int w = 200, x0 = width / 2 - w / 2, top = 44;
            panel(list).bounds(x0, top, x0 + w, height - 8).set(out);
        }

        @Override
        void draw(Gfx g, int mouseX, int mouseY, float delta) {
            Driver d = driver();
            int x0 = list.x0, x1 = list.x1;
            g.text(font, "MinePather", x0, 14, Gfx.TEXT);
            String status = d.active() ? "Running: " + d.title() : d.previewRunning() ? "Finding the " + d.title()
                    : d.busy() ? "Showing a path" : "No route running";
            // the state as a flat row: the accent at its left edge while a route runs
            g.fill(x0, 26, x1, 38, Gfx.ROW);
            g.fill(x0, 26, x0 + 2, 38, d.busy() ? Gfx.ACCENT : Gfx.DIM);
            g.text(font, Panel.cut(font, status, x1 - x0 - 12), x0 + 6, 28, d.busy() ? Gfx.TEXT : Gfx.MUTED);
            list.describe(g, font, x1 + 12, list.y0, Math.min(width - 8, x1 + 12 + 180));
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

    /**
     * A list of rows to pick from, with the version switches of Minecraft's selection list in one place. A screen adds
     * it with addRenderableWidget (from 1.17); on 1.16.5 with addWidget, and draws it itself in draw.
     */
    /** Training: course packs and your trial bests (and, from later phases' tasks, the school, skills and stats). */
    static final class Training extends Base {
        Training(Screen parent) {
            super("Training", "Course packs and time trials", parent);
        }

        @Override
        protected void init() {
            int x = width / 2 - 100;
            tip(button("Course packs…", x, 48, 200, b -> minecraft.setScreen(new CourseList(this))),
                    "The course packs saved: load one, unload it, or time it. Same as #course");
            tip(button("Parkour school…", x, 96, 98, b -> minecraft.setScreen(new SchoolScreen(this, false))),
                    "26 lessons, one jump each, the coach practising it with you. Same as #school");
            tip(button("Ground trainer…", x + 102, 96, 98, b -> minecraft.setScreen(new SchoolScreen(this, true))),
                    "The lessons' jumps as see-through blocks on flat ground, judged by the physics: no falls, any server. Same as #train");
            tip(button("Skills…", x, 72, 98, b -> minecraft.setScreen(new Skills(this))),
                    "How often you make each kind of jump the coach grades. Same as #skills");
            tip(button("Statistics…", x + 102, 72, 98, b -> minecraft.setScreen(new StatsScreen(this))),
                    "Routes, jumps, falls, time on foot and the hardest jump. Same as #stats");
            button("Done", x, height - 27, 200, b -> onClose());
        }

        @Override
        void draw(Gfx g, int mouseX, int mouseY, float delta) {
            String[] lines = Trials.bests(minecraft).split("\n");
            g.centered(font, "Trial bests", width / 2, 128, WHITE);
            boolean none = lines.length == 1;
            for (int i = none ? 0 : 1, y = 142; i < lines.length && y < height - 40; i++, y += 11)
                g.centered(font, lines[i], width / 2, y, none ? GREY : YELLOW);
        }
    }

    /** The skill profile (#skills): a row per jump kind, the worst first, over 7 or 30 days, and the kind to practise. */
    static final class Skills extends Base {
        private Rows rows;
        private int days = 30;
        private Button week, month;

        Skills(Screen parent) {
            super("Skills", "Jumps the coach graded: made of tried", parent);
        }

        @Override
        protected void init() {
            //? if >=1.17 {
            rows = addRenderableWidget(new Rows());
            //?} else {
            /*rows = addWidget(new Rows());
            *///?}
            rows.refill();
            int l = width / 2 - 118, bottom = height - 27;
            week = button("7 days", l, bottom, 76, b -> {
                days = 7;
                rows.refill();
            });
            month = button("30 days", l + 80, bottom, 76, b -> {
                days = 30;
                rows.refill();
            });
            button("Done", l + 160, bottom, 76, b -> onClose());
            tick();
        }

        @Override
        public void tick() {
            week.active = days != 7;
            month.active = days != 30;
        }

        @Override
        void draw(Gfx g, int mouseX, int mouseY, float delta) {
            //? if <1.17
            /*rows.render(g.pose, mouseX, mouseY, delta);*/
            if (rows.children().isEmpty())
                g.centered(font, "Nothing graded " + io.github.svgbml.minepather.core.view.SkillProfile.SHOW_MIN + " times in "
                        + days + " days: run a path with the coach on (#coach)", width / 2, 60, GREY);
            String weakest = Stats.skills.weakest(java.time.LocalDate.now());
            if (weakest != null)
                g.centered(font, "Practise next: " + weakest + MinePatherClient.lessonFor(weakest), width / 2, height - 42, YELLOW);
        }

        final class Rows extends ListRows<Row> {
            Rows() {
                super(Skills.this.minecraft, Skills.this.width, Skills.this.height, 42, 50, 14);
            }

            void refill() {
                List<Row> out = new java.util.ArrayList<>();
                for (var r : Stats.skills.rates(java.time.LocalDate.now(), days)) out.add(new Row(this, r));
                fill(out);
            }
        }

        final class Row extends ListRow<Row> {
            final io.github.svgbml.minepather.core.view.SkillProfile.Rate rate;

            Row(Rows rows, io.github.svgbml.minepather.core.view.SkillProfile.Rate rate) {
                super(rows);
                this.rate = rate;
            }

            @Override
            void draw(Gfx g, int top, int left, int mouseX, int mouseY) {
                g.text(font, MinePatherClient.rateText(rate), left + 4, top + 2, PathRender.hardColour(1 - rate.share()));
            }

            @Override
            String narration() {
                return MinePatherClient.rateText(rate);
            }
        }
    }

    /**
     * The parkour school (#school), or the ground trainer (#train) on the same lessons: the lessons, the passed ones in
     * green; Start the selected one, Stop the one on.
     */
    static final class SchoolScreen extends Base {
        private Rows rows;
        private Button start, stop;
        /** The ground trainer's list rather than the school's. */
        private final boolean ground;

        SchoolScreen(Screen parent, boolean ground) {
            super(ground ? "Ground trainer" : "Parkour school", ground ? "Run each jump on flat ground; the physics judges it"
                    : "Make each jump 3 times in a row to pass it", parent);
            this.ground = ground;
        }

        private String command() {
            return ground ? "train" : "school";
        }

        /** The lesson on, 0 for none. */
        private int on() {
            return ground ? Train.lesson : School.lesson;
        }

        @Override
        protected void init() {
            //? if >=1.17 {
            rows = addRenderableWidget(new Rows());
            //?} else {
            /*rows = addWidget(new Rows());
            *///?}
            rows.refill();
            int l = width / 2 - 118, bottom = height - 27;
            start = tip(button("Start", l, bottom, 76, b -> {
                Row r = rows.getSelected();
                if (r != null) runAndClose(command() + " " + r.n);
            }), ground ? "Draw the lesson's jump on the ground 2 blocks ahead of you and run it. Same as #train <n>"
                    : "Put the lesson's jump 5 blocks ahead of you and practise it. Same as #school <n>");
            stop = tip(button("Stop", l + 80, bottom, 76, b -> {
                MinePatherClient.run(command() + " stop");
                rows.refill();
            }), ground ? "End the training. Same as #train stop" : "End the lesson on. Same as #school stop");
            button("Done", l + 160, bottom, 76, b -> onClose());
            tick();
        }

        @Override
        public void tick() {
            start.active = rows.getSelected() != null;
            stop.active = on() != 0;
        }

        @Override
        void draw(Gfx g, int mouseX, int mouseY, float delta) {
            //? if <1.17
            /*rows.render(g.pose, mouseX, mouseY, delta);*/
            Row r = rows.getSelected();
            if (r != null) {
                String text = font.plainSubstrByWidth(r.lesson.text(), width - 20);
                g.centered(font, text, width / 2, height - 42, GREY);
            }
        }

        final class Rows extends ListRows<Row> {
            Rows() {
                super(SchoolScreen.this.minecraft, SchoolScreen.this.width, SchoolScreen.this.height, 42, 50, 14);
            }

            void refill() {
                String w = Config.world(minecraft);
                int passed = w == null ? 0 : Stats.school.lesson(w);
                List<Row> out = new java.util.ArrayList<>();
                var all = io.github.svgbml.minepather.core.lab.Lessons.ALL;
                for (int i = 0; i < all.size(); i++) out.add(new Row(this, i + 1, all.get(i), ground ? Train.passed(minecraft, i + 1) : i < passed));
                fill(out);
                int next = ground ? Train.next(minecraft) : School.next(minecraft);
                if (next > 0) setSelected(out.get(next - 1));
            }
        }

        final class Row extends ListRow<Row> {
            final int n;
            final io.github.svgbml.minepather.core.lab.Lessons.Lesson lesson;
            final boolean passed;

            Row(Rows rows, int n, io.github.svgbml.minepather.core.lab.Lessons.Lesson lesson, boolean passed) {
                super(rows);
                this.n = n;
                this.lesson = lesson;
                this.passed = passed;
            }

            @Override
            void draw(Gfx g, int top, int left, int mouseX, int mouseY) {
                boolean on = on() == n;
                g.text(font, n + ". " + lesson.station() + " (" + lesson.kind() + ")" + (passed ? "  passed" : "") + (on ? "  (on)" : ""),
                        left + 4, top + 2, passed ? GREEN : on ? YELLOW : WHITE);
            }

            @Override
            String narration() {
                return "lesson " + n + ", " + lesson.station() + (passed ? ", passed" : "");
            }
        }
    }

    /** Run statistics (#stats): this world's totals and all worlds'. */
    static final class StatsScreen extends Base {
        StatsScreen(Screen parent) {
            super("Statistics", "Kept in config/minepather-stats.json", parent);
        }

        @Override
        protected void init() {
            button("Done", width / 2 - 100, height - 27, 200, b -> onClose());
        }

        @Override
        void draw(Gfx g, int mouseX, int mouseY, float delta) {
            String w = Config.world(minecraft);
            int y = 56;
            if (w != null) {
                y = block(g, "This world", Stats.runs.of(w), y);
                y += 12;
            }
            block(g, "All worlds", Stats.runs.all(), y);
        }

        private int block(Gfx g, String title, io.github.svgbml.minepather.core.view.RunStats.Totals t, int y) {
            g.centered(font, title, width / 2, y, WHITE);
            long s = t.footTicks() / 20;
            String[] lines = {t.routes() + " " + MinePatherClient.routesWord() + " finished", t.jumps() + " jumps", t.falls() + " falls",
                    String.format(java.util.Locale.ROOT, "%d:%02d:%02d on foot", s / 3600, s / 60 % 60, s % 60),
                    "hardest jump made: " + Math.round(t.hardest() * 100) + "%"};
            for (String l : lines) g.centered(font, l, width / 2, y += 11, GREY);
            return y + 11;
        }
    }

    /** The course packs (Courses.packs): how much of each is done here, its best per stage, and load, unload, trial. */
    static final class CourseList extends Base {
        private Rows rows;
        private Button load, unload, trial;

        CourseList(Screen parent) {
            super("Course packs", ".minecraft/minepather/courses/", parent);
        }

        @Override
        protected void init() {
            //? if >=1.17 {
            rows = addRenderableWidget(new Rows());
            //?} else {
            /*rows = addWidget(new Rows());
            *///?}
            rows.refill();
            int l = width / 2 - 158, bottom = height - 27;
            load = tip(button("Load", l, bottom, 76, b -> {
                Row r = rows.getSelected();
                if (r != null) MinePatherClient.run("course load " + r.pack.id());
                rows.refill();
            }), "Its checkpoints, fall rule and area; and #trial course. Same as #course load");
            unload = tip(button("Unload", l + 80, bottom, 76, b -> {
                MinePatherClient.run("course unload");
                rows.refill();
            }), "Lift the pack's area; its checkpoints and settings stay. Same as #course unload");
            trial = tip(button("Trial", l + 160, bottom, 76, b -> runAndClose("trial course")),
                    "Time the loaded pack, with a split at each stage. Same as #trial course");
            button("Done", l + 240, bottom, 76, b -> onClose());
            tick();
        }

        @Override
        public void tick() {
            Row r = rows.getSelected();
            load.active = r != null;
            unload.active = Courses.loaded != null;
            trial.active = r != null && Courses.active(minecraft) && Courses.loaded.id().equals(r.pack.id());
        }

        @Override
        void draw(Gfx g, int mouseX, int mouseY, float delta) {
            //? if <1.17
            /*rows.render(g.pose, mouseX, mouseY, delta);*/
            if (rows.children().isEmpty()) {
                g.centered(font, "No course packs: set a map's checkpoints, stand at its start and #course save <name>", width / 2, 60, GREY);
                return;
            }
            Row r = rows.getSelected();
            if (r == null) return;
            StringBuilder b = new StringBuilder("best per stage:");
            int[] best = r.done.best();
            for (int i = 0; i < best.length; i++)
                b.append(i == 0 ? " " : " · ").append(i + 1).append(": ")
                        .append(best[i] < 0 ? "—" : io.github.svgbml.minepather.core.view.Trial.seconds(best[i]) + " s");
            String text = font.plainSubstrByWidth(b.toString(), width - 20);
            g.centered(font, text, width / 2, height - 42, GREY);
        }

        final class Rows extends ListRows<Row> {
            Rows() {
                super(CourseList.this.minecraft, CourseList.this.width, CourseList.this.height, 42, 50, 24);
            }

            void refill() {
                String world = Config.world(minecraft);
                Row was = getSelected();
                List<Row> out = new java.util.ArrayList<>();
                for (var k : Courses.packs())
                    out.add(new Row(this, k, io.github.svgbml.minepather.core.view.Completion.of(k, Stats.trials, world == null ? "" : world)));
                fill(out);
                for (Row r : out) if (was != null && r.pack.id().equals(was.pack.id())) setSelected(r);
            }
        }

        final class Row extends ListRow<Row> {
            final io.github.svgbml.minepather.core.plan.KnownCourse pack;
            final io.github.svgbml.minepather.core.view.Completion.Done done;

            Row(Rows rows, io.github.svgbml.minepather.core.plan.KnownCourse pack, io.github.svgbml.minepather.core.view.Completion.Done done) {
                super(rows);
                this.pack = pack;
                this.done = done;
            }

            @Override
            void draw(Gfx g, int top, int left, int mouseX, int mouseY) {
                boolean loaded = Courses.loaded != null && Courses.loaded.id().equals(pack.id());
                boolean here = Courses.recognised != null && Courses.recognised.id().equals(pack.id());
                g.text(font, pack.name() + (loaded ? "  (loaded)" : "") + (here ? "  recognised here" : ""), left + 4, top + 2,
                        loaded ? YELLOW : WHITE);
                g.text(font, done.done() + " / " + done.stages() + " stages · " + Math.round(done.share() * 100) + "%",
                        left + 4, top + 12, done.done() == done.stages() ? GREEN : GREY);
            }

            @Override
            String narration() {
                return pack.name() + ", " + done.done() + " of " + done.stages() + " stages done";
            }
        }
    }

    /** #mapcheck's results: a row per leg; the selected leg's path is drawn as a side path. */
    static final class MapCheckScreen extends Base {
        static final int ORANGE = 0xFFFFAA33;
        private final MinePatherClient.MapRun run;
        private Rows rows;
        private Row shown;

        MapCheckScreen(Screen parent, MinePatherClient.MapRun run) {
            super("Map check", "click a leg to draw its path", parent);
            this.run = run;
        }

        /** {@code 5 of 7 made · 41.2 s in all · 1 checkpoint can be skipped}. */
        static String summary(List<io.github.svgbml.minepather.core.lab.MapCheck.LegReport> r) {
            int made = 0, ticks = 0, skip = 0;
            for (var l : r) {
                if (l.made()) made++;
                ticks += l.ticks();
                if (l.bypassable()) skip++;
            }
            return made + " of " + r.size() + " made · " + io.github.svgbml.minepather.core.view.Trial.seconds(ticks) + " s in all · "
                    + (skip == 0 ? "no checkpoint can be skipped" : skip + (skip == 1 ? " checkpoint can" : " checkpoints can") + " be skipped");
        }

        @Override
        protected void init() {
            //? if >=1.17 {
            rows = addRenderableWidget(new Rows());
            //?} else {
            /*rows = addWidget(new Rows());
            *///?}
            int l = width / 2 - 118, bottom = height - 27;
            tip(button("Check again", l, bottom, 116, b -> runAndClose("mapcheck")), "Check the course again. Same as #mapcheck");
            button("Done", l + 120, bottom, 116, b -> onClose());
        }

        @Override
        public void tick() {
            Row r = rows.getSelected();
            if (r == shown) return;
            shown = r;
            if (r == null) return;
            var path = r.report.path();
            var scheme = PathRender.looks.scheme();
            float[][] steps = new float[path.size()][];
            java.util.Arrays.fill(steps, io.github.svgbml.minepather.core.view.Palette.walk(scheme));
            for (var j : PathRender.jumps(path)) {
                if (j.hardness() < 0) continue;
                float[] k = io.github.svgbml.minepather.core.view.Palette.jump(scheme, j.hardness());
                for (int i = j.takeoff() + 1; i <= j.landing(); i++) steps[i] = k;
            }
            MinePatherClient.DRIVER.showSides(List.of(new Driver.Side(path, io.github.svgbml.minepather.core.view.Palette.walk(scheme),
                    r.name(), steps)));
        }

        @Override
        void draw(Gfx g, int mouseX, int mouseY, float delta) {
            //? if <1.17
            /*rows.render(g.pose, mouseX, mouseY, delta);*/
            g.centered(font, summary(run.reports()), width / 2, height - 42, GREY);
        }

        final class Rows extends ListRows<Row> {
            Rows() {
                super(MapCheckScreen.this.minecraft, MapCheckScreen.this.width, MapCheckScreen.this.height, 42, 50, 14);
                List<Row> out = new java.util.ArrayList<>();
                for (int i = 0; i < run.reports().size(); i++) out.add(new Row(this, i, run.reports().get(i)));
                fill(out);
            }
        }

        final class Row extends ListRow<Row> {
            final int index;
            final io.github.svgbml.minepather.core.lab.MapCheck.LegReport report;

            Row(Rows rows, int index, io.github.svgbml.minepather.core.lab.MapCheck.LegReport report) {
                super(rows);
                this.index = index;
                this.report = report;
            }

            String name() {
                return (run.pack() ? "stage " : "leg ") + (index + 1);
            }

            String text() {
                var r = report;
                String hard = r.hardestKind().equals("walk") ? "no jump"
                        : r.hardest() < 0 ? "hardest: " + r.hardestKind()
                        : "hardest " + Math.round(r.hardest() * 100) + "% (" + r.hardestKind() + ")";
                return name() + " · " + (r.made() ? "made" : "not made") + " · "
                        + io.github.svgbml.minepather.core.view.Trial.seconds(r.ticks()) + " s · " + hard
                        + (r.bypassable() ? " · can be skipped" : "");
            }

            @Override
            void draw(Gfx g, int top, int left, int mouseX, int mouseY) {
                g.text(font, font.plainSubstrByWidth(text(), MapCheckScreen.this.width - 40), left + 4, top + 2,
                        !report.made() ? RED : report.bypassable() ? ORANGE : GREEN);
            }

            @Override
            String narration() {
                return text();
            }
        }
    }

    abstract static class ListRows<E extends ListRow<E>> extends ObjectSelectionList<E> {
        ListRows(Minecraft mc, int width, int height, int top, int bottomGap, int rowHeight) {
            //? if >=1.20.3 {
            /*super(mc, width, height - top - bottomGap, top, rowHeight);
            *///?} else {
            super(mc, width, height, top, height - bottomGap, rowHeight);
            setRenderBackground(false);
            // from 1.20.2 renderBackground covers the top and bottom too
            //? if <1.20.2
            setRenderTopAndBottom(false);
            //?}
        }

        /** The rows, in place of those shown. */
        void fill(List<E> rows) {
            clearEntries();
            for (E e : rows) addEntry(e);
        }
    }

    /** A row of a {@link ListRows}: draws itself, and a click selects it unless {@link #click} does more. */
    abstract static class ListRow<E extends ListRow<E>> extends ObjectSelectionList.Entry<E> {
        final ListRows<E> list;
        /** Where the row was last drawn, for hit tests in {@link #click}. */
        int left;

        ListRow(ListRows<E> list) {
            this.list = list;
        }

        //? if >=1.21.9 {
        /*@Override
        public void renderContent(net.minecraft.client.gui.GuiGraphics g, int mouseX, int mouseY, boolean hovered, float delta) {
            left = getContentX();
            draw(new Gfx(g), getContentY(), getContentX(), mouseX, mouseY);
        }

        @Override
        public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent e, boolean doubleClick) {
            return click(e.x());
        }
        *///?} else {
        @Override
        //? if >=1.20 {
        public void render(net.minecraft.client.gui.GuiGraphics g, int index, int top, int left, int width, int height,
        //?} else {
        /*public void render(com.mojang.blaze3d.vertex.PoseStack g, int index, int top, int left, int width, int height,
        *///?}
                           int mouseX, int mouseY, boolean hovered, float delta) {
            this.left = left;
            draw(new Gfx(g), top, left, mouseX, mouseY);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            return click(mouseX);
        }
        //?}

        abstract void draw(Gfx g, int top, int left, int mouseX, int mouseY);

        /** A click on the row: selects it. */
        @SuppressWarnings("unchecked")
        boolean click(double mouseX) {
            list.setSelected((E) this);
            return true;
        }

        /** What a screen reader says for the row. */
        abstract String narration();

        //? if >=1.17
        @Override
        public Component getNarration() {
            return Compat.text(narration());
        }
    }

    static final class Checkpoints extends Base {
        /** Where the move arrows sit in a row, from its left. */
        private static final int UP = 190, DOWN = 204;
        private Rows rows;
        private EditBox x, y, z;
        private Button add, remove, clear;
        /** After an arrow moved a checkpoint: the row to select once the list is filled again (next tick), else -1. */
        private int moved = -1;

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
            if (moved >= 0) {
                // filled here, not inside the list's own click
                rows.refill();
                if (moved < rows.children().size()) rows.setSelected(rows.children().get(moved));
                moved = -1;
            }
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

        final class Rows extends ListRows<Row> {
            Rows() {
                super(Checkpoints.this.minecraft, Checkpoints.this.width, Checkpoints.this.height, 32, 60, 18);
            }

            void refill() {
                var cps = driver().checkpoints;
                List<Row> out = new java.util.ArrayList<>();
                for (int i = 0; i < cps.size(); i++) out.add(new Row(this, i + 1, cps.get(i)));
                fill(out);
            }
        }

        final class Row extends ListRow<Row> {
            final int number;
            final Goal.Block goal;

            Row(Rows rows, int number, Goal.Block goal) {
                super(rows);
                this.number = number;
                this.goal = goal;
            }

            private boolean up() {
                return number > 1;
            }

            private boolean down() {
                return number < driver().checkpoints.size();
            }

            private boolean on(double mouseX, int at) {
                return mouseX >= at - 2 && mouseX < at + 10;
            }

            @Override
            void draw(Gfx g, int top, int left, int mouseX, int mouseY) {
                g.text(font, number + ".", left + 4, top + 4, YELLOW);
                g.text(font, goal.x() + "   " + goal.y() + "   " + goal.z(), left + 32, top + 4, WHITE);
                boolean inRow = mouseY >= top && mouseY < top + 16;
                if (up()) g.text(font, "▲", left + UP, top + 4, inRow && on(mouseX, left + UP) ? YELLOW : GREY);
                if (down()) g.text(font, "▼", left + DOWN, top + 4, inRow && on(mouseX, left + DOWN) ? YELLOW : GREY);
            }

            @Override
            boolean click(double mouseX) {
                int to = up() && on(mouseX, left + UP) ? number - 1 : down() && on(mouseX, left + DOWN) ? number + 1 : 0;
                if (to == 0) return super.click(mouseX);
                MinePatherClient.run("checkpoint move " + number + " " + to);
                moved = to - 1;
                return true;
            }

            @Override
            String narration() {
                return "Checkpoint " + number + ": " + goal.x() + " " + goal.y() + " " + goal.z();
            }
        }
    }

    /** The waypoints of Xaero's Minimap, JourneyMap and VoxelMap here, a page at a time: pick one, then use it. */
    static final class WaypointList extends Base {
        private List<WaypointFiles.Waypoint> all;
        private WaypointFiles.Waypoint picked;
        private int page;
        private Button show, add;

        WaypointList(Screen parent) {
            this(parent, null, 0);
        }

        private WaypointList(Screen parent, WaypointFiles.Waypoint picked, int page) {
            super("Waypoints", "From Xaero's Minimap, JourneyMap and VoxelMap, for this world and dimension", parent);
            this.picked = picked;
            this.page = page;
        }

        @Override
        protected void init() {
            all = Waypoints.all(minecraft);
            int rows = Math.max(1, (height - 110) / 22), from = page * rows, x = width / 2 - 100;
            for (int k = from; k < Math.min(all.size(), from + rows); k++) {
                WaypointFiles.Waypoint w = all.get(k);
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
            if (all.isEmpty()) g.centered(font, "No waypoints of Xaero's Minimap, JourneyMap or VoxelMap here", width / 2, 60, GREY);
        }
    }

    /**
     * The route memory of this world and dimension (#memory): its sections, nearest first, to show one in the world
     * (PathRender.picked) or forget it; Export and Import… share the memory (#memory export / import).
     */
    static final class MemoryScreen extends Base {
        private Rows rows;
        private Button show, forget, export;

        MemoryScreen(Screen parent) {
            super("Route memory", null, parent);
        }

        @Override
        protected void init() {
            //? if >=1.17 {
            rows = addRenderableWidget(new Rows());
            //?} else {
            /*rows = addWidget(new Rows());
            *///?}
            rows.refill();
            int l = width / 2 - 198, bottom = height - 27;
            show = tip(button("Show", l, bottom, 76, b -> {
                Row r = rows.getSelected();
                if (r == null) return;
                PathRender.pick(r.section == PathRender.picked ? null : r.section);
            }), "Draw this section in the world, bright violet, with a beam and its name. Click again to hide it");
            forget = tip(button("Forget", l + 80, bottom, 76, b -> {
                Row r = rows.getSelected();
                var m = Memory.current();
                if (r == null || m == null) return;
                if (r.section == PathRender.picked) PathRender.pick(null);
                m.drop(r.section);
                Memory.save(true);
                rows.refill();
            }), "Forget this section. #forget undo brings it back");
            export = tip(button("Export", l + 160, bottom, 76, b -> MinePatherClient.run("memory export")),
                    "Write this memory to minepather/shared/ to give to a friend. Same as #memory export");
            tip(button("Import…", l + 240, bottom, 76, b -> minecraft.setScreen(new MemoryFiles(this))),
                    "Add the routes of a file in minepather/shared/. Same as #memory import");
            button("Done", l + 320, bottom, 76, b -> onClose());
            tick();
        }

        @Override
        public void tick() {
            Row r = rows.getSelected();
            show.active = forget.active = r != null;
            show.setMessage(Compat.text(r != null && r.section == PathRender.picked ? "Hide" : "Show"));
            export.active = !rows.children().isEmpty();
        }

        @Override
        void draw(Gfx g, int mouseX, int mouseY, float delta) {
            //? if <1.17
            /*rows.render(g.pose, mouseX, mouseY, delta);*/
            int n = rows.children().size();
            String dim = minecraft.level == null ? "" : Compat.dimension(minecraft.level).replace("minecraft:", "");
            g.centered(font, dim + " · " + n + (n == 1 ? " section" : " sections"), width / 2, 30, GREY);
            if (n == 0) g.centered(font, "Nothing remembered in this world (this dimension) yet", width / 2, 60, GREY);
        }

        final class Rows extends ListRows<Row> {
            Rows() {
                super(MemoryScreen.this.minecraft, MemoryScreen.this.width, MemoryScreen.this.height, 42, 34, 24);
            }

            /** The sections, nearest first; how far each is is worked out here, once. */
            void refill() {
                var m = Memory.current();
                var p = minecraft.player;
                List<Row> out = new java.util.ArrayList<>();
                if (m != null)
                    for (var sec : m.sections()) {
                        double best = Double.MAX_VALUE;
                        if (p != null)
                            for (var at : sec.at()) {
                                double dx = at.x() + 0.5 - p.getX(), dy = at.y() - p.getY(), dz = at.z() + 0.5 - p.getZ();
                                best = Math.min(best, dx * dx + dy * dy + dz * dz);
                            }
                        out.add(new Row(this, sec, p == null ? -1 : (int) Math.round(Math.sqrt(best))));
                    }
                out.sort(java.util.Comparator.comparingInt(r -> r.metres < 0 ? Integer.MAX_VALUE : r.metres));
                Row was = getSelected();
                fill(out);
                if (was != null)
                    for (Row r : out) if (r.section.equals(was.section)) setSelected(r);
            }
        }

        final class Row extends ListRow<Row> {
            final io.github.svgbml.minepather.core.memory.Section section;
            /** How far the nearest of its positions is from your feet, in blocks; -1 when not known. */
            final int metres;

            Row(Rows rows, io.github.svgbml.minepather.core.memory.Section section, int metres) {
                super(rows);
                this.section = section;
                this.metres = metres;
            }

            private String kind() {
                return section.kind().climb() ? "climb" : section.kind() == io.github.svgbml.minepather.core.memory.Section.Kind.GROUND
                        ? "ground" : "platform";
            }

            @Override
            void draw(Gfx g, int top, int left, int mouseX, int mouseY) {
                boolean picked = section == PathRender.picked;
                g.text(font, section.name() + (picked ? "  (shown)" : ""), left + 4, top + 2, picked ? YELLOW : WHITE);
                if (metres >= 0) {
                    String far = metres + " m";
                    g.text(font, far, left + 214 - font.width(far), top + 2, YELLOW);
                }
                g.text(font, kind() + " · " + section.most() + " · walked " + section.walked(), left + 4, top + 12, GREY);
            }

            @Override
            String narration() {
                return section.name() + " at " + section.most() + (metres >= 0 ? ", " + metres + " blocks away" : "");
            }
        }
    }

    /** The memory files in minepather/shared/, a page at a time: a click imports one (#memory import) and goes back. */
    static final class MemoryFiles extends Base {
        private final int page;
        private boolean none;

        MemoryFiles(Screen parent) {
            this(parent, 0);
        }

        private MemoryFiles(Screen parent, int page) {
            super("Import route memory", "Files in minepather/shared/; sections you already have are left out", parent);
            this.page = page;
        }

        @Override
        protected void init() {
            List<String> all = Memory.sharedFiles();
            none = all.isEmpty();
            int rows = Math.max(1, (height - 110) / 22), from = page * rows, x = width / 2 - 100;
            for (int k = from; k < Math.min(all.size(), from + rows); k++) {
                String name = all.get(k);
                tip(button(name, x, 46 + (k - from) * 22, 200, b -> {
                    MinePatherClient.run("memory import " + name);
                    onClose();
                }), "Same as #memory import " + name);
            }
            if (page > 0) button("<", x - 24, 46, 20, b -> minecraft.setScreen(new MemoryFiles(parent, page - 1)));
            if (from + rows < all.size()) button(">", x + 204, 46, 20, b -> minecraft.setScreen(new MemoryFiles(parent, page + 1)));
            button("Cancel", width / 2 - 49, height - 27, 98, b -> onClose());
        }

        @Override
        void draw(Gfx g, int mouseX, int mouseY, float delta) {
            if (none)
                g.centered(font, "Put a memory file in .minecraft/minepather/shared/ to import it", width / 2, 60, GREY);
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

    /**
     * The settings, in tabs along the top like the game's own video settings in a modern look: a column of rows on the
     * left, what the row under the mouse does on the right, and a search box that looks through every tab.
     */
    static final class Settings extends Base {
        /** The tab open last, so Settings opens where you left it. */
        private static int lastTab;
        private final Panel.Tabs tabs = new Panel.Tabs();
        private final Panel list = new Panel(), done = new Panel();
        /** Per tab: its rows, or null for a tab that opens a screen of its own. */
        private final List<java.util.function.Supplier<List<Panel.Item>>> content = new java.util.ArrayList<>();
        private final List<Runnable> opens = new java.util.ArrayList<>();
        private EditBox box;
        private String query = "";
        private int descX, boxTop;

        Settings(Screen parent) {
            this(parent, lastTab);
        }

        Settings(Screen parent, int tab) {
            super("MinePather Settings", null, parent);
            tab("General", this::general);
            tab("Toggles", () -> toggles());
            tab("HUD", () -> hud());
            tab("Looks", () -> looks());
            tab("Camera", CameraSettings::items);
            link("Profiles", () -> minecraft.setScreen(new ProfilesScreen(this)));
            link("Keys", () -> minecraft.setScreen(new Keys(this)));
            link("Developer", () -> minecraft.setScreen(new Dev(this)));
            tabs.chosen = Math.max(0, Math.min(tab, content.size() - 1));
            if (content.get(tabs.chosen) == null) tabs.chosen = 0;
        }

        private void tab(String name, java.util.function.Supplier<List<Panel.Item>> rows) {
            tabs.names.add(name);
            content.add(rows);
            opens.add(null);
        }

        private void link(String name, Runnable open) {
            tabs.names.add(name);
            content.add(null);
            opens.add(open);
        }

        @Override
        boolean showTitle() {
            return false;
        }

        @Override
        protected void init() {
            panels.clear();
            int left = 8, listW = Math.max(200, Math.min(300, width / 2 - 12));
            tabs.layout(font, left, 6, width - 8);
            int top = tabs.bottom + 8;
            // a box without its frame, its text in the flat row draw() puts behind it
            boxTop = top;
            box = new EditBox(font, left + 6, top + 5, listW - 12, 10, Compat.text("Search settings"));
            box.setMaxLength(64);
            box.setBordered(false);
            //? if >=1.19.3
            box.setHint(Compat.text("Search settings"));
            box.setValue(query);
            box.setResponder(text -> {
                query = text;
                fill();
            });
            // a child for the keys and clicks, but drawn by render() below, over the row draw() puts behind it
            //? if >=1.17 {
            addWidget(box);
            //?} else {
            /*children.add(box);
            *///?}
            panel(list).bounds(left, top + 22, left + listW, height - 30);
            list.empty = "No setting matches";
            descX = left + listW + 12;
            panel(done).bounds(width - 8 - 90, height - 24, width - 8, height - 6)
                    .set(List.of(new Panel.Action(() -> "Done", null, () -> null, this::onClose)));
            fill();
        }

        /** Puts the open tab's rows in the list, or every row that matches the search. */
        private void fill() {
            if (query.isBlank()) {
                list.set(content.get(tabs.chosen).get());
                return;
            }
            List<Panel.Item> all = new java.util.ArrayList<>();
            for (java.util.function.Supplier<List<Panel.Item>> c : content)
                if (c != null) for (Panel.Item i : c.get()) if (i.matches(query)) all.add(i);
            list.set(all);
        }

        @Override
        boolean press(double x, double y, int button) {
            int k = tabs.at(x, y);
            if (k >= 0) {
                click();
                if (opens.get(k) != null) {
                    opens.get(k).run();
                } else {
                    tabs.chosen = lastTab = k;
                    query = "";
                    box.setValue("");
                    fill();
                }
                return true;
            }
            return super.press(x, y, button);
        }

        @Override
        void draw(Gfx g, int mouseX, int mouseY, float delta) {
            int saved = tabs.chosen;
            if (!query.isBlank()) tabs.chosen = -1;
            tabs.draw(g, font, mouseX, mouseY);
            tabs.chosen = saved;
            // the search box as a flat row with the accent under it while it has the focus
            int bx0 = list.x0, by0 = boxTop, bx1 = list.x1;
            g.fill(bx0, by0, bx1, by0 + 18, Gfx.ROW);
            if (box.isFocused()) g.fill(bx0, by0 + 17, bx1, by0 + 18, Gfx.ACCENT);
            //? if <1.19.3
            /*if (box.getValue().isEmpty() && !box.isFocused()) g.text(font, "Search settings", bx0 + 6, by0 + 5, Gfx.DIM);*/
            list.describe(g, font, descX, list.y0, Math.min(width - 8, descX + 220));
            g.text(font, title, 8, height - 19, Gfx.DIM);
        }

        //? if >=1.20 {
        @Override
        public void render(net.minecraft.client.gui.GuiGraphics gg, int mouseX, int mouseY, float delta) {
        //?} else {
        /*@Override
        public void render(com.mojang.blaze3d.vertex.PoseStack gg, int mouseX, int mouseY, float delta) {
        *///?}
            super.render(gg, mouseX, mouseY, delta);
            box.render(gg, mouseX, mouseY, delta);
        }

        /** The General tab: how the route is planned, what is drawn, and saving. */
        private List<Panel.Item> general() {
            List<Panel.Item> out = new java.util.ArrayList<>();
            out.add(new Panel.Slider("Difficulty", "How hard the jumps may be. 10: the fastest route, however hard."
                    + " Lower: a longer route with easier jumps. Same as #difficulty", 0, PlanSettings.MAX_DIFFICULTY,
                    () -> driver().settings.difficulty, v -> driver().settings.difficulty = v,
                    d -> d + (d == PlanSettings.MAX_DIFFICULTY ? " (any)" : d == 0 ? " (easiest)" : "")));
            out.add(new Panel.Toggle("Ignore fall damage", "For maps with fall damage turned off: the planner then takes any drop. Same as #ignorefall",
                    () -> driver().settings.ignoreFallDamage, on -> MinePatherClient.run("ignorefall " + on)));
            out.add(new Panel.Slider("Fall damage per drop", "How much fall damage one drop may cost, in half-hearts, for a shorter route in survival. Same as #falldamage",
                    0, 20, () -> driver().settings.maxFallDamagePerJump, v -> driver().settings.maxFallDamagePerJump = v,
                    v -> v == 0 ? "none" : MinePatherClient.hearts(v)));
            out.add(new Panel.Slider("Keep health", "Never take a drop that leaves less health than this, in half-hearts. Same as #minhealth",
                    1, 20, () -> driver().settings.minHealth, v -> driver().settings.minHealth = v, MinePatherClient::hearts));
            out.add(new Panel.Gap());
            out.add(new Panel.Toggle("Show route", "Draw the route's line; off hides it, also while walking. The goal boxes stay. Same as #path hide / show",
                    () -> PathRender.showRoute, on -> MinePatherClient.run("path " + (on ? "show" : "hide"))));
            out.add(colourByDifficulty());
            out.add(new Panel.Toggle("Coach", "On a path you run yourself: the keys to press now and a ghost that runs it ahead of you. Same as #coach",
                    () -> Coach.on, on -> MinePatherClient.run("coach " + on)));
            out.add(new Panel.Toggle("Best-run ghost", "During a trial, your best run, at the same moment. Same as #trial ghost",
                    () -> Trials.ghostOn, on -> MinePatherClient.run("trial ghost " + on)));
            out.add(new Panel.Toggle("Builder assist", "In creative, each block you place shows whether the last one reaches it and how hard. Same as #builder",
                    () -> BuilderAssist.on, on -> MinePatherClient.run("builder " + on)));
            out.add(new Panel.Gap());
            out.add(new Panel.Toggle("Show barriers", "Draws a box on the barriers (red), light blocks (yellow) and structure voids (grey) within 64 blocks of you,"
                    + " and the world border as a grid when you are near it. Same as B and #barriers",
                    () -> Barriers.on, on -> MinePatherClient.run("barriers " + on)));
            out.add(new Panel.Gap());
            out.add(new Panel.Slider("Chunks to save", "How many chunks around you K and the menu save (1 to " + CHUNKS_MAX + ")",
                    1, CHUNKS_MAX, () -> Math.min(MinePatherClient.exportRadius, CHUNKS_MAX), v -> MinePatherClient.exportRadius = v, String::valueOf));
            return out;
        }

        private static Panel.Item colourByDifficulty() {
            return new Panel.Toggle("Colour by difficulty", "Colour the route by how hard each jump is: blue for walking, yellow to red for hard jumps;"
                    + " off, all of it has the walking colour", () -> PathRender.byDifficulty, on -> PathRender.byDifficulty = on);
        }

        /** The Toggles tab: what the route may use (MinePatherClient.TOGGLES). */
        static List<Panel.Item> toggles() {
            List<Panel.Item> out = new java.util.ArrayList<>();
            String group = null;
            for (MinePatherClient.Toggle t : MinePatherClient.TOGGLES) {
                // a gap between what the route may use, what it keeps out of, and the kinds of jump it may make
                if (group != null && !group.equals(t.group())) out.add(new Panel.Gap());
                group = t.group();
                String what = t.group().equals("avoid") ? "On: the route will " + t.what() : "On: the route may " + t.what();
                out.add(new Panel.Toggle(t.label(), what + ". Same as #toggle " + t.name(),
                        () -> t.get().test(driver().settings), on -> MinePatherClient.run("toggle " + t.name() + " " + on)));
            }
            return out;
        }

        /** The HUD tab: which overlays show (Hud.PARTS). */
        static List<Panel.Item> hud() {
            List<Panel.Item> out = new java.util.ArrayList<>();
            for (Hud.Part p : Hud.PARTS)
                out.add(new Panel.Toggle(p.label(), "On: " + p.what() + ". Same as #hud " + p.name(),
                        () -> Hud.on(p.name()), on -> MinePatherClient.run("hud " + p.name() + " " + on)));
            return out;
        }

        /** A look that is true or false. */
        private static Panel.Item flag(String label, String name) {
            return new Panel.Toggle(label, tipOf(name), () -> Boolean.parseBoolean(PathRender.looks.get(name)),
                    on -> MinePatherClient.run("looks " + name + " " + on));
        }

        /** A look that is one of {@code values}. */
        private static Panel.Item steps(String label, String name, List<String> values) {
            return new Panel.Choice(label, tipOf(name), values, () -> PathRender.looks.get(name),
                    v -> PathRender.looks = PathRender.looks.with(name, v));
        }

        private static String tipOf(String name) {
            String what = switch (name) {
                case "width" -> "How wide the route's band is, in blocks (0.08 to 0.32; 0.16 by default)";
                case "dashed" -> "Draw the route as dashes that stay put as you walk";
                case "arrows" -> "White arrows every 4 blocks along the route, pointing the way to the goal";
                case "scheme" -> "The route's colours: yellow to red, or blue to orange with grey walking for colour-blind players."
                        + " The goal, checkpoints, landing outline, grades and height profile follow it";
                case "length" -> "How far ahead the route is drawn, in blocks along it (8 to 256), or all of it";
                case "flow" -> "White dots that flow along the route toward the goal";
                case "throughwalls" -> "Show the route faintly where walls or the ground hide it";
                case "ghost" -> "The coach's ghost: a see-through player in your own skin, arms and legs swinging, or a plain box";
                case "tint" -> "The colour the ghost in your skin is tinted: " + String.join(", ", io.github.svgbml.minepather.core.view.Looks.TINTS.keySet());
                case "trail" -> "A faint line where you walked. It is recorded either way, for #back";
                case "beam" -> "The tall beam over the goal, and over finds and found jumps";
                case "lights" -> "Show barriers' yellow boxes round light blocks (invisible blocks that give light, from 1.17)";
                case "voids" -> "Show barriers' grey boxes round structure voids";
                case "glow" -> "Show players' glowing outline and beam round other players; their name labels stay";
                case "labels" -> "The numbers over the checkpoints and the word goal over the goal";
                case "trajectory" -> "While you hold something to throw (a pearl, a snowball, a potion...), draw a bow or a trident or hold"
                        + " a loaded crossbow: the line it would fly and a square where it lands, in another colour on a mob or a player";
                case "walls" -> "Draw the places taken as walls (#walls), such as what #alternative walled off, as orange boxes."
                        + " #walls undo lifts the last #alternative's";
                default -> name;
            };
            return what + ". Same as #looks " + name;
        }

        /** The Looks tab: how the route is drawn (PathRender.looks, #looks). */
        static List<Panel.Item> looks() {
            List<Panel.Item> out = new java.util.ArrayList<>();
            out.add(new Panel.Slider("Line width", tipOf("width"), 8, 32, () -> (int) Math.round(PathRender.looks.width() * 100),
                    v -> PathRender.looks = PathRender.looks.with("width", Double.toString(v / 100.0)),
                    v -> String.format(Locale.ROOT, "%.2f", v / 100.0)));
            // the length in steps of 8 blocks; the right end is all of it
            out.add(new Panel.Slider("Route length", tipOf("length"), 1, 33,
                    () -> PathRender.looks.length() == 0 ? 33 : Math.max(1, Math.min(32, (int) Math.round(PathRender.looks.length() / 8.0))),
                    v -> PathRender.looks = PathRender.looks.with("length", v == 33 ? "all" : Integer.toString(v * 8)),
                    v -> v == 33 ? "all" : v * 8 + " blocks"));
            out.add(steps("Colours", "scheme", List.of("default", "colour-blind")));
            out.add(colourByDifficulty());
            out.add(flag("Dashed", "dashed"));
            out.add(flag("Arrows", "arrows"));
            out.add(flag("Flowing dots", "flow"));
            out.add(flag("Through walls", "throughwalls"));
            out.add(new Panel.Gap());
            out.add(flag("Goal beam", "beam"));
            out.add(flag("Goal labels", "labels"));
            out.add(flag("Show walls", "walls"));
            out.add(flag("Breadcrumbs", "trail"));
            out.add(flag("Light blocks", "lights"));
            out.add(flag("Structure voids", "voids"));
            out.add(flag("Trajectories", "trajectory"));
            out.add(new Panel.Gap());
            out.add(steps("Ghost", "ghost", List.of("skin", "box")));
            out.add(steps("Ghost tint", "tint", List.copyOf(io.github.svgbml.minepather.core.view.Looks.TINTS.keySet())));
            return out;
        }
    }

    /** Named sets of settings (#profile): pick one to load, delete or use in this world, or save the settings in use. */
    static final class ProfilesScreen extends Base {
        private final String picked, typed;
        private int page;
        private EditBox name;
        private Button save, load, delete, here;

        ProfilesScreen(Screen parent) {
            this(parent, null, 0, "");
        }

        private ProfilesScreen(Screen parent, String picked, int page, String typed) {
            super("Profiles", "Saved sets of settings · this world: " + linkedHere(), parent);
            this.picked = picked;
            this.page = page;
            this.typed = typed;
        }

        private static String linkedHere() {
            String p = Config.world() == null ? null : Config.profiles.linked(Config.world());
            return p == null ? "none" : p;
        }

        @Override
        protected void init() {
            List<String> all = Config.profiles.names();
            int rows = Math.max(1, (height - 104) / 22), from = page * rows, x = width / 2 - 100;
            for (int k = from; k < Math.min(all.size(), from + rows); k++) {
                String n = all.get(k);
                button(n.equalsIgnoreCase(picked == null ? "" : picked) ? "> " + n + " <" : n, x, 46 + (k - from) * 22, 200,
                        b -> rebuild(n, page, n));
            }
            if (page > 0) button("<", x - 24, 46, 20, b -> rebuild(picked, page - 1, name.getValue()));
            if (from + rows < all.size()) button(">", x + 204, 46, 20, b -> rebuild(picked, page + 1, name.getValue()));
            int l = width / 2 - 202, row = height - 52, bottom = height - 27;
            name = new EditBox(font, l, row, 200, 20, Compat.text("Profile name"));
            name.setMaxLength(32);
            name.setFilter(v -> v.matches(NAME_CHARS));
            //? if >=1.19.3
            name.setHint(Compat.text("Profile name"));
            name.setValue(typed);
            add(name);
            save = tip(button("Save", l + 204, row, 98, b -> {
                String n = name.getValue();
                if (Config.profiles.get(n) == null) {
                    MinePatherClient.run("profile save " + n);
                    rebuild(n, page, n);
                    return;
                }
                minecraft.setScreen(new ConfirmScreen(yes -> {
                    if (yes) MinePatherClient.run("profile save " + n);
                    rebuild(n, page, n);
                }, Compat.text("Replace profile " + n + "?"), Compat.text("It gets the settings in use now in place of those it holds.")));
            }), "Save the settings in use under this name. Same as #profile save");
            load = tip(button("Load", l + 306, row, 98, b -> {
                MinePatherClient.run("profile load " + picked);
                rebuild(picked, page, name.getValue());
            }), "Put this profile's settings in use. Same as #profile load");
            boolean linked = picked != null && picked.equalsIgnoreCase(linkedHere());
            here = tip(button("Use in this world: " + (linked ? "ON" : "OFF"), l, bottom, 200, b -> {
                MinePatherClient.run("profile world " + (linked ? "none" : picked));
                rebuild(picked, page, name.getValue());
            }), "Load this profile whenever you join this world (or server); leaving it brings back the settings from before."
                    + " Same as #profile world <name> | none");
            delete = tip(button("Delete…", l + 204, bottom, 98, b -> minecraft.setScreen(new ConfirmScreen(yes -> {
                if (yes) MinePatherClient.run("profile delete " + picked);
                rebuild(yes ? null : picked, page, name.getValue());
            }, Compat.text("Delete profile " + picked + "?"), Compat.text("A world that loads it won't any more. You can't undo it.")))),
                    "Same as #profile delete");
            button("Done", l + 306, bottom, 98, b -> onClose());
            setInitialFocus(name);
            tick();
        }

        /** The same screen again, with the new pick, page or name. */
        private void rebuild(String pick, int page, String text) {
            minecraft.setScreen(new ProfilesScreen(parent, pick, page, text));
        }

        @Override
        public void tick() {
            save.active = !name.getValue().isEmpty();
            load.active = delete.active = picked != null;
            here.active = picked != null && Config.world() != null;
        }

        @Override
        void draw(Gfx g, int mouseX, int mouseY, float delta) {
            if (Config.profiles.names().isEmpty())
                g.centered(font, "No profiles yet: type a name and Save keeps the settings in use", width / 2, 60, GREY);
            hint(g, name, "Profile name", width / 2 - 202, height - 52);
        }
    }

    /** MinePather's keys, changed the way Minecraft's own Key Binds screen does it. */
    static final class Keys extends Base {
        private static final int KEYS_Y = 42, KEY_ROW = 22;
        /** What {@link #warnClashes} said last, so the same clashes are told once per game start. */
        private static String warned = "";
        /** Where the rows start and how far apart they are: closer, and without the heading, on a short screen. */
        private int top = KEYS_Y + 14, step = KEY_ROW;
        private final Map<KeyMapping, Button> keys = new LinkedHashMap<>();
        /** The key waiting for a new button, like in Minecraft's own Key Binds screen. */
        private KeyMapping changing;
        /** The page of keys shown, when they don't all fit. */
        private final int page;

        Keys(Screen parent) {
            this(parent, 0);
        }

        private Keys(Screen parent, int page) {
            super("MinePather Keys", null, parent);
            this.page = page;
        }

        /** Every MinePather key: the main ones first, then the rest in the order they were made. */
        private static List<KeyMapping> mine() {
            List<KeyMapping> mine = new java.util.ArrayList<>(List.of(MinePatherClient.menuKey, MinePatherClient.stopKey,
                    MinePatherClient.pathKey, MinePatherClient.barrierKey, MinePatherClient.exportKey));
            mine.add(Zoom.key);
            mine.add(Freecam.key);
            for (KeyMapping k : Compat.MINE) if (!mine.contains(k)) mine.add(k);
            return mine;
        }

        /**
         * One chat line for each key that one of MinePather's keys shares with another key, as in
         * "X is both Stop route and Load Hotbar Activator". Says nothing while the clashes are those it told last.
         */
        static void warnClashes(Minecraft mc) {
            if (mc.player == null) return;
            List<KeyClashes.Bind> binds = new java.util.ArrayList<>();
            Map<String, String> shown = new java.util.HashMap<>();
            for (KeyMapping k : mc.options.keyMappings) {
                binds.add(new KeyClashes.Bind(Compat.translated(k.getName()).getString(), k.saveString(), Compat.MINE.contains(k)));
                shown.putIfAbsent(k.saveString(), k.getTranslatedKeyMessage().getString());
            }
            StringBuilder said = new StringBuilder();
            List<String> lines = new java.util.ArrayList<>();
            for (KeyClashes.Clash c : KeyClashes.of(binds)) {
                List<String> n = c.names();
                String names = n.size() == 2 ? "both " + n.get(0) + " and " + n.get(1)
                        : String.join(", ", n.subList(0, n.size() - 1)) + " and " + n.get(n.size() - 1);
                lines.add(shown.getOrDefault(c.key(), c.key()) + " is " + names + ": change one in Settings > Keys…");
                said.append(c.key()).append('=').append(n).append('\n');
            }
            if (said.toString().equals(warned)) return;
            warned = said.toString();
            lines.forEach(Messages::chat);
        }

        @Override
        protected void init() {
            int l = width / 2 - 155, r = width / 2 + 5;
            keys.clear();
            List<KeyMapping> mine = mine();
            // every row above the buttons at the bottom: closer together on a short screen, then without the heading,
            // then paged
            int room = height - 31;
            top = KEYS_Y + 14;
            step = Math.max(20, Math.min(KEY_ROW, (room - top) / mine.size()));
            if (top + mine.size() * step > room) {
                top = 28;
                step = Math.max(20, Math.min(KEY_ROW, (room - top) / mine.size()));
            }
            int perPage = Math.max(1, Math.min(mine.size(), (room - top) / step));
            int at = Math.min(page, (mine.size() - 1) / perPage), from = at * perPage;
            if (at > 0) button("<", l - 24, top, 20, b -> minecraft.setScreen(new Keys(parent, at - 1)));
            if (from + perPage < mine.size()) button(">", r + 154, top, 20, b -> minecraft.setScreen(new Keys(parent, at + 1)));
            int row = top;
            for (KeyMapping k : mine.subList(from, Math.min(mine.size(), from + perPage))) {
                Button b = button("", width / 2 + 55, row, 100, x -> {
                    changing = k;
                    showKeys();
                });
                tip(b, "Click, then press a key or mouse button. Esc leaves it unbound.");
                keys.put(k, b);
                row += step;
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
            if (top > KEYS_Y) g.text(font, "MinePather keys", l, KEYS_Y, GREY);
            int row = top;
            for (KeyMapping k : keys.keySet()) {
                g.text(font, Compat.translated(k.getName()), l, row + 6, WHITE);
                row += step;
            }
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

    /** The most chunks K and the menu save: as far as a client can load (render distance 32). */
    static final int CHUNKS_MAX = 12;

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
        List<HudLine> lines = new java.util.ArrayList<>();
        int y = 0;
        String stop = MinePatherClient.stopKey.getTranslatedKeyMessage().getString() + " or #stop to stop";
        if (d.previewRunning()) {
            y = line(lines, f, "MinePather: finding the " + d.title(), WHITE, y);
            y = line(lines, f, "Trying it out in the physics; you won't move", YELLOW, y);
            y = line(lines, f, stop, GREY, y);
        } else if (running) {
            y = line(lines, f, "MinePather: " + d.title(), WHITE, y);
            String planning = "Planning…";
            String run = "Running";
            y = line(lines, f, d.waiting() ? planning : run, YELLOW, (d.usedMemory() ? " · used memory" : "") + Lag.tag(), GREY, y);
            y = line(lines, f, d.legs() > 1 ? "Leg " + d.leg() + " of " + d.legs() + ": to " + d.target() : "To " + d.target(), WHITE, y);
            y = line(lines, f, String.format(Locale.ROOT, "%.1f s · %s", d.seconds(), stop), GREY, y);
        } else y = line(lines, f, "MinePather", WHITE, y);
        for (Messages.Line l : said) y = wrapped(lines, f, l.text(), l.color(), y);
        // all of it in one panel, the accent down its left edge while a route runs
        int widest = 0;
        for (HudLine l : lines) widest = Math.max(widest, f.width(l.text() + l.tag()));
        int top = 4, x = 8;
        g.panel(2, top - 3, x + widest + 4, top + 10 * lines.size() + 1);
        g.fill(2, top - 3, 3, top + 10 * lines.size() + 1, running ? Gfx.ACCENT : Gfx.DIM);
        for (HudLine l : lines) {
            g.text(f, l.text(), x, top, l.color());
            if (!l.tag().isEmpty()) g.text(f, l.tag(), x + f.width(l.text()), top, l.tagColor());
            top += 10;
        }
    }

    /** Widest a message line gets before it wraps, in GUI pixels. */
    private static final int WRAP = 300;

    /** A line broken at spaces to at most {@link #WRAP} wide. */
    private static int wrapped(List<HudLine> lines, Font f, String s, int color, int y) {
        StringBuilder cur = new StringBuilder();
        for (String word : s.split(" ")) {
            if (cur.length() > 0 && f.width(cur + " " + word) > WRAP) {
                y = line(lines, f, cur.toString(), color, y);
                cur.setLength(0);
            }
            if (cur.length() > 0) cur.append(' ');
            cur.append(word);
        }
        return line(lines, f, cur.toString(), color, y);
    }

    private static int line(List<HudLine> lines, Font f, String s, int color, int y) {
        return line(lines, f, s, color, "", color, y);
    }

    /** A line of the status panel, with a tag after it in another colour. */
    private record HudLine(String text, int color, String tag, int tagColor) {
    }

    /** A line with a tag after it in another colour. */
    private static int line(List<HudLine> lines, Font f, String s, int color, String tag, int tagColor, int y) {
        lines.add(new HudLine(s, color, tag, tagColor));
        return y + 10;
    }
}
