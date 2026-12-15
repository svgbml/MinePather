package io.github.svgbml.minepather;

import io.github.svgbml.minepather.core.view.JumpStats;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The parkour stats panel (#hud stats), top right: your speed now, and for the last jump you made its take-off speed
 * and angle, how far before the edge you took off and past the edge you landed, its air time and the margin you had
 * on the landing block. Fed every tick from the copy of the blocks around you (NearWorld) while the part is on.
 */
final class StatsPanel {
    private StatsPanel() {
    }

    private static final JumpStats JUMPS = new JumpStats();
    /** The last jump's stats (null before the first), the speed now in blocks a tick, and the feet the tick before. */
    private static JumpStats.Stats last;
    private static double speedNow, px, pz;
    private static boolean had;

    /** Every tick, after NearWorld's: the speed now and, on a landing, the jump's stats. */
    static void tick(Minecraft mc) {
        var p = mc.player;
        var near = NearWorld.world();
        if (p == null || near == null) {
            had = false;
            return;
        }
        speedNow = had ? Math.hypot(p.getX() - px, p.getZ() - pz) : 0;
        px = p.getX();
        pz = p.getZ();
        had = true;
        JumpStats.Stats s = JUMPS.tick(near, p.getX(), p.getY(), p.getZ(), Compat.onGround(p), Compat.yaw(p));
        if (s != null) last = s;
    }

    /** Three lines from {@code y} down at the top right, right-aligned; hidden with F3. */
    static void draw(Gfx g, Minecraft mc, int y) {
        if (Compat.debugShown(mc)) return;
        List<String> lines = new ArrayList<>();
        JumpStats.Stats s = last;
        if (s == null) {
            lines.add(String.format(Locale.ROOT, "Speed %.3f b/t", speedNow));
        } else {
            lines.add(String.format(Locale.ROOT, "Speed %.3f b/t (%.3f at take-off) · Angle %.1f°", speedNow, s.speed(), s.angle()));
            lines.add(String.format(Locale.ROOT, "Take-off %.3f early · Landing %+.3f", s.takeoffOffset(), s.landingOffset()));
            lines.add(String.format(Locale.ROOT, "Air %d t · Margin %.3f", s.airTicks(), s.margin()));
        }
        int w = Compat.guiWidth(mc), width = 0;
        for (String l : lines) width = Math.max(width, mc.font.width(l));
        g.panel(w - width - 8, y, w - 2, y + 4 + 10 * lines.size());
        for (int k = 0; k < lines.size(); k++) {
            String l = lines.get(k);
            g.text(mc.font, l, w - 4 - mc.font.width(l), y + 2 + 10 * k, Screens.WHITE);
        }
    }
}
