package io.github.svgbml.minepather;

import java.util.ArrayList;
import java.util.List;

/** The zoom and freecam settings (the Camera tab of Settings), kept in minepather.json. */
final class CameraSettings {
    private CameraSettings() {
    }

    /** Half-steps as text: 7 is "3.5". */
    private static String half(int v) {
        return v % 2 == 0 ? String.valueOf(v / 2) : v / 2 + ".5";
    }

    static List<Panel.Item> items() {
        List<Panel.Item> out = new ArrayList<>();
        out.add(new Panel.Slider("Zoom", "How strong the zoom is when you press " + key(Zoom.key) + "; scroll while holding it to zoom more or less",
                3, 20, () -> (int) Math.round(Zoom.start * 2), v -> Zoom.start = v / 2.0, v -> half(v) + "x"));
        out.add(new Panel.Toggle("Smooth zoom", "Ease in and out of the zoom rather than jump", () -> Zoom.smooth, on -> Zoom.smooth = on));
        out.add(new Panel.Gap());
        out.add(new Panel.Slider("Freecam speed", "How fast freecam (" + key(Freecam.key) + ") flies when it starts; scroll in freecam for faster or slower,"
                + " sprint for faster still", 1, 50, () -> Freecam.startSpeed, v -> Freecam.startSpeed = v, v -> v + " blocks/s"));
        out.add(new Panel.Toggle("Freecam clicks", "On: in freecam, use and attack/break act on what the camera looks at, within your own reach"
                + " from where you stand. Off: clicks do nothing in freecam", () -> FreecamClicks.on, on -> FreecamClicks.on = on));
        return out;
    }

    static String key(net.minecraft.client.KeyMapping k) {
        return k == null ? "?" : k.getTranslatedKeyMessage().getString();
    }
}
