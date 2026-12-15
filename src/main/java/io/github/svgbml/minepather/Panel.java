package io.github.svgbml.minepather;

import net.minecraft.client.gui.Font;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * A list of rows drawn in MinePather's own flat look: dark see-through rows in groups, the name on the left and the
 * value on the right (a check box, a word, a number over a thin slider). Nothing here is a Minecraft widget, so the
 * look and the clicks are the same in every version; the screen passes its mouse events in ({@link Screens.Base}).
 */
final class Panel {
    static final int ROW_H = 18, GAP = 5, PAD = 6, SLIDER_W = 80;

    /** One row. Its label and tip are what a search matches. */
    abstract static class Item {
        private final Supplier<String> label;
        final String tip;
        private BooleanSupplier active = () -> true;

        Item(String label, String tip) {
            this(() -> label, tip);
        }

        Item(Supplier<String> label, String tip) {
            this.label = label;
            this.tip = tip;
        }

        String label() {
            return label.get();
        }

        /** Greyed out and not clickable while {@code active} is false. */
        Item when(BooleanSupplier active) {
            this.active = active;
            return this;
        }

        boolean active() {
            return active.getAsBoolean();
        }

        int height() {
            return ROW_H;
        }

        /** Every word of {@code query} is in the label or the tip, ignoring case. */
        boolean matches(String query) {
            String t = (label() + " " + (tip == null ? "" : tip)).toLowerCase(Locale.ROOT);
            for (String w : query.toLowerCase(Locale.ROOT).trim().split("\\s+"))
                if (!t.contains(w)) return false;
            return true;
        }

        /** The text on the right, or null. */
        String value() {
            return null;
        }

        /** How wide the right-hand part is, for cutting the label short. */
        int valueWidth(Font f) {
            String v = value();
            return v == null ? 0 : f.width(v);
        }

        /** A click on the row; {@code button} 1 is the right button. {@code at} is where along the slider, 0 to 1. */
        void click(int button, double at) {
        }

        /** The right-hand part, which ends at {@code x1}; {@code y} is the row's top. */
        void drawValue(Gfx g, Font f, int x1, int y) {
            String v = value();
            if (v != null) g.text(f, v, x1 - f.width(v), y + 5, active() ? Gfx.TEXT : Gfx.DIM);
        }
    }

    /** On or off: a check box. */
    static final class Toggle extends Item {
        private final BooleanSupplier get;
        private final Consumer<Boolean> set;

        Toggle(String label, String tip, BooleanSupplier get, Consumer<Boolean> set) {
            super(label, tip);
            this.get = get;
            this.set = set;
        }

        @Override
        int valueWidth(Font f) {
            return 9;
        }

        @Override
        void click(int button, double at) {
            set.accept(!get.getAsBoolean());
        }

        @Override
        void drawValue(Gfx g, Font f, int x1, int y) {
            g.checkbox(x1 - 9, y + 4, get.getAsBoolean(), active());
        }
    }

    /** One of a few words: a click steps to the next, a right click to the one before. */
    static final class Choice extends Item {
        private final List<String> values;
        private final Supplier<String> get;
        private final Consumer<String> set;
        private final java.util.function.Function<String, String> shown;

        Choice(String label, String tip, List<String> values, Supplier<String> get, Consumer<String> set) {
            this(label, tip, values, get, set, v -> v);
        }

        Choice(String label, String tip, List<String> values, Supplier<String> get, Consumer<String> set,
               java.util.function.Function<String, String> shown) {
            super(label, tip);
            this.values = values;
            this.get = get;
            this.set = set;
            this.shown = shown;
        }

        @Override
        String value() {
            return shown.apply(get.get());
        }

        @Override
        void click(int button, double at) {
            int k = Math.max(0, values.indexOf(get.get()));
            set.accept(values.get(Math.floorMod(k + (button == 1 ? -1 : 1), values.size())));
        }
    }

    /** A whole number from min to max: the value, with a thin bar under it to click or drag along. */
    static final class Slider extends Item {
        private final int min, max;
        private final IntSupplier get;
        private final IntConsumer set;
        private final IntFunction<String> shown;

        Slider(String label, String tip, int min, int max, IntSupplier get, IntConsumer set, IntFunction<String> shown) {
            super(label, tip);
            this.min = min;
            this.max = max;
            this.get = get;
            this.set = set;
            this.shown = shown;
        }

        @Override
        String value() {
            return shown.apply(get.getAsInt());
        }

        @Override
        int valueWidth(Font f) {
            return Math.max(SLIDER_W, super.valueWidth(f));
        }

        @Override
        void click(int button, double at) {
            int v = min + (int) Math.round(Math.max(0, Math.min(1, at)) * (max - min));
            if (v != get.getAsInt()) set.accept(v);
        }

        @Override
        void drawValue(Gfx g, Font f, int x1, int y) {
            String v = value();
            g.text(f, v, x1 - f.width(v), y + 3, active() ? Gfx.TEXT : Gfx.DIM);
            double at = (Math.max(min, Math.min(max, get.getAsInt())) - min) / (double) Math.max(1, max - min);
            int x0 = x1 - SLIDER_W, mid = x0 + (int) Math.round(at * SLIDER_W);
            g.fill(x0, y + 13, x1, y + 14, Gfx.DIM);
            g.fill(x0, y + 13, mid, y + 14, active() ? Gfx.ACCENT : Gfx.MUTED);
            g.fill(mid - 1, y + 12, mid + 1, y + 15, active() ? Gfx.TEXT : Gfx.MUTED);
        }
    }

    /** A row that does something when clicked: opens a screen or runs a command. */
    static final class Action extends Item {
        private final Runnable run;
        private final Supplier<String> value;

        Action(String label, String tip, Runnable run) {
            this(() -> label, tip, () -> "›", run);
        }

        Action(Supplier<String> label, String tip, Supplier<String> value, Runnable run) {
            super(label, tip);
            this.run = run;
            this.value = value;
        }

        @Override
        String value() {
            return value.get();
        }

        @Override
        void click(int button, double at) {
            if (button == 0) run.run();
        }

        @Override
        void drawValue(Gfx g, Font f, int x1, int y) {
            String v = value();
            if (v != null) g.text(f, v, x1 - f.width(v), y + 5, active() ? Gfx.MUTED : Gfx.DIM);
        }
    }

    /** The space between two groups of rows. */
    static final class Gap extends Item {
        Gap() {
            super("", null);
        }

        @Override
        int height() {
            return GAP;
        }

        @Override
        boolean matches(String query) {
            return false;
        }
    }

    final List<Item> items = new ArrayList<>();
    int x0, y0, x1, y1;
    /** The first item shown: the panel scrolls a row at a time, so no row is ever cut in half. */
    private int first;
    private Item hovered, dragging;
    /** The item whose tip {@link #describe} shows: the last one the mouse was over. */
    Item described;
    /** What the panel says when it has no rows. */
    String empty = "";

    Panel bounds(int x0, int y0, int x1, int y1) {
        this.x0 = x0;
        this.y0 = y0;
        this.x1 = x1;
        this.y1 = y1;
        first = Math.min(first, maxFirst());
        return this;
    }

    Panel set(List<Item> items) {
        this.items.clear();
        this.items.addAll(items);
        // no group gap at the top or bottom, and none twice
        while (!this.items.isEmpty() && this.items.get(0) instanceof Gap) this.items.remove(0);
        while (!this.items.isEmpty() && this.items.get(this.items.size() - 1) instanceof Gap) this.items.remove(this.items.size() - 1);
        for (int k = this.items.size() - 1; k > 0; k--)
            if (this.items.get(k) instanceof Gap && this.items.get(k - 1) instanceof Gap) this.items.remove(k);
        first = 0;
        hovered = dragging = null;
        described = null;
        return this;
    }

    /** The height all items take. */
    int contentHeight() {
        int h = 0;
        for (Item i : items) h += i.height();
        return h;
    }

    /** The last first item that still fills the panel. */
    private int maxFirst() {
        int h = 0;
        for (int k = items.size() - 1; k >= 0; k--) {
            h += items.get(k).height();
            if (h > y1 - y0) return Math.min(items.size() - 1, k + 1);
        }
        return 0;
    }

    void draw(Gfx g, Font f, int mouseX, int mouseY) {
        hovered = null;
        if (items.isEmpty()) {
            if (!empty.isEmpty()) g.text(f, empty, x0 + PAD, y0 + 5, Gfx.MUTED);
            return;
        }
        int y = y0;
        for (int k = first; k < items.size(); k++) {
            Item i = items.get(k);
            if (y + i.height() > y1) break;
            if (!(i instanceof Gap)) {
                boolean over = mouseX >= x0 && mouseX < x1 && mouseY >= y && mouseY < y + i.height();
                if (over) hovered = described = i;
                g.fill(x0, y, x1, y + i.height(), over && i.active() ? Gfx.ROW_HOVER : Gfx.ROW);
                int room = x1 - x0 - 2 * PAD - i.valueWidth(f) - 8;
                g.text(f, cut(f, i.label(), room), x0 + PAD, y + 5, i.active() ? Gfx.TEXT : Gfx.DIM);
                i.drawValue(g, f, x1 - PAD, y);
            }
            y += i.height();
        }
        // a thin bar on the right when not everything fits
        int all = contentHeight();
        if (all > y1 - y0) {
            int above = 0;
            for (int k = 0; k < first; k++) above += items.get(k).height();
            int h = y1 - y0, barH = Math.max(12, h * h / all), barY = y0 + (int) ((long) (h - barH) * above / Math.max(1, all - h));
            g.fill(x1 + 2, y0, x1 + 4, y1, Gfx.ROW);
            g.fill(x1 + 2, Math.min(barY, y1 - barH), x1 + 4, Math.min(barY, y1 - barH) + barH, Gfx.MUTED);
        }
    }

    /** The tip of the row last under the mouse, word-wrapped in a panel of its own from (x0, y0), {@code x1} wide. */
    void describe(Gfx g, Font f, int x0, int y0, int x1) {
        if (described == null || described.tip == null || described.tip.isEmpty() || x1 - x0 < 60) return;
        List<String> lines = wrap(f, described.tip, x1 - x0 - 2 * PAD);
        int h = 2 * PAD + 12 + 10 * lines.size();
        g.fill(x0, y0, x1, y0 + h, Gfx.ROW);
        g.fill(x0, y0, x0 + 2, y0 + h, Gfx.ACCENT);
        g.text(f, described.label(), x0 + PAD + 2, y0 + PAD, Gfx.TEXT);
        int y = y0 + PAD + 14;
        for (String l : lines) {
            g.text(f, l, x0 + PAD + 2, y, Gfx.MUTED);
            y += 10;
        }
    }

    /** The item under (x, y) and that row's top, or null. */
    private Item at(double x, double y, int[] top) {
        if (x < x0 || x >= x1 || y < y0 || y >= y1) return null;
        int t = y0;
        for (int k = first; k < items.size(); k++) {
            Item i = items.get(k);
            if (t + i.height() > y1) break;
            if (y >= t && y < t + i.height()) {
                top[0] = t;
                return i instanceof Gap ? null : i;
            }
            t += i.height();
        }
        return null;
    }

    private double along(double x) {
        return (x - (x1 - PAD - SLIDER_W)) / SLIDER_W;
    }

    boolean press(double x, double y, int button) {
        Item i = at(x, y, new int[1]);
        if (i == null) return false;
        if (!i.active()) return true;
        if (i instanceof Slider) {
            if (along(x) < -0.1) return true;
            dragging = i;
        }
        Screens.click();
        i.click(button, along(x));
        return true;
    }

    boolean drag(double x) {
        if (dragging == null) return false;
        dragging.click(0, along(x));
        return true;
    }

    void release() {
        dragging = null;
    }

    boolean scroll(double x, double y, double amount) {
        if (x < x0 || x >= x1 + 6 || y < y0 || y >= y1) return false;
        first = Math.max(0, Math.min(maxFirst(), first - (int) Math.signum(amount) * 2));
        while (first > 0 && first < items.size() && items.get(first) instanceof Gap) first++;
        return true;
    }

    /** {@code s}, cut short with "…" to fit {@code w} pixels. */
    static String cut(Font f, String s, int w) {
        if (f.width(s) <= w) return s;
        while (!s.isEmpty() && f.width(s + "…") > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    /** {@code s} in lines no wider than {@code w}, broken between words. */
    static List<String> wrap(Font f, String s, int w) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            String next = line.length() == 0 ? word : line + " " + word;
            if (f.width(next) > w && line.length() > 0) {
                out.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(next);
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    /** A row of tabs: flat boxes, the chosen one lighter with the accent under it. Wraps to a second row if narrow. */
    static final class Tabs {
        final List<String> names = new ArrayList<>();
        /** The chosen tab, or -1 for none (while searching). */
        int chosen;
        private final List<int[]> boxes = new ArrayList<>();
        int bottom;

        /** Lays the tabs out from (x, y) to the right edge {@code right}. */
        void layout(Font f, int x, int y, int right) {
            boxes.clear();
            int cx = x, cy = y;
            for (String n : names) {
                int w = f.width(n) + 14;
                if (cx + w > right && cx > x) {
                    cx = x;
                    cy += ROW_H + 2;
                }
                boxes.add(new int[]{cx, cy, cx + w, cy + ROW_H});
                cx += w + 2;
            }
            bottom = cy + ROW_H;
        }

        void draw(Gfx g, Font f, int mouseX, int mouseY) {
            for (int k = 0; k < names.size(); k++) {
                int[] b = boxes.get(k);
                boolean over = mouseX >= b[0] && mouseX < b[2] && mouseY >= b[1] && mouseY < b[3];
                g.fill(b[0], b[1], b[2], b[3], k == chosen || over ? Gfx.ROW_HOVER : Gfx.ROW);
                if (k == chosen) g.fill(b[0], b[3] - 1, b[2], b[3], Gfx.ACCENT);
                g.text(f, names.get(k), b[0] + 7, b[1] + 5, k == chosen ? Gfx.TEXT : Gfx.MUTED);
            }
        }

        /** The tab under (x, y), or -1. */
        int at(double x, double y) {
            for (int k = 0; k < boxes.size(); k++) {
                int[] b = boxes.get(k);
                if (x >= b[0] && x < b[2] && y >= b[1] && y < b[3]) return k;
            }
            return -1;
        }
    }
}
