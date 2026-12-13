package io.github.svgbml.minepather;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Where run messages go. A run started with a typed command (or a menu button, which types one) reports in chat and
 * on screen; a run started with a key reports on screen only, in the top-left block (Screens.hud), where each message
 * stays for a few seconds. Replies to commands that aren't runs (#help, settings) go to chat as before.
 */
final class Messages {
    /** How a run was started. */
    enum Source { COMMAND, KEY }

    /** How long a line stays on screen, in ms: feedback to a key, a result or progress line, a failure. */
    static final long KEY = 3000, RESULT = 5000, FAILURE = 8000;

    /** Most lines kept on screen at once; older ones make room. */
    static final int MAX_LINES = 5;

    record Line(String text, int color, long until) {
    }

    /** Game thread only. */
    private static final List<Line> lines = new ArrayList<>();

    private Messages() {
    }

    /** A run message: in chat for a command-started run, and on screen either way. */
    static void say(Source from, String msg, boolean failure) {
        if (from == Source.COMMAND) chat(msg);
        show(msg, failure ? Screens.RED : Screens.WHITE, failure ? FAILURE : RESULT);
    }

    /** A line in the top-left block for {@code millis}. */
    static void show(String text, int color, long millis) {
        lines.add(new Line(text, color, System.currentTimeMillis() + millis));
        while (lines.size() > MAX_LINES) lines.remove(0);
    }

    /** Drops the leftover lines (a new goto, #stop). */
    static void clear() {
        lines.clear();
    }

    /** The lines still on screen. */
    static List<Line> live() {
        long now = System.currentTimeMillis();
        lines.removeIf(l -> l.until() <= now);
        return lines;
    }

    static void chat(String msg) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null) p.displayClientMessage(Compat.text("[MinePather] " + msg), false);
    }
}
