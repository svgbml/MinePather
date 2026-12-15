package io.github.svgbml.minepather.core.view;

import io.github.svgbml.minepather.core.view.KeyClashes.Bind;
import io.github.svgbml.minepather.core.view.KeyClashes.Clash;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeyClashesTest {
    private static Bind mine(String name, String key) {
        return new Bind(name, key, true);
    }

    private static Bind game(String name, String key) {
        return new Bind(name, key, false);
    }

    @Test
    void aGameKeyOnTheSameKeyClashes() {
        List<Clash> c = KeyClashes.of(List.of(
                game("Load Hotbar Activator", "key.keyboard.x"),
                mine("Stop route", "key.keyboard.x"),
                mine("Open MinePather", "key.keyboard.m"),
                game("Inventory", "key.keyboard.e")));
        assertEquals(List.of(new Clash("key.keyboard.x", List.of("Stop route", "Load Hotbar Activator"))), c);
    }

    @Test
    void unboundKeysNeverClash() {
        assertTrue(KeyClashes.of(List.of(
                mine("Stop route", KeyClashes.UNBOUND),
                game("Load Hotbar Activator", KeyClashes.UNBOUND),
                mine("Zoom", KeyClashes.UNBOUND))).isEmpty());
    }

    @Test
    void twoOfMineClashOnce() {
        List<Clash> c = KeyClashes.of(List.of(
                mine("Open MinePather", "key.keyboard.m"),
                mine("Go to the nearest block #find shows", "key.keyboard.m")));
        assertEquals(List.of(new Clash("key.keyboard.m", List.of("Open MinePather", "Go to the nearest block #find shows"))), c);
    }

    @Test
    void othersAmongThemselvesDontCount() {
        assertTrue(KeyClashes.of(List.of(
                game("Walk forwards", "key.keyboard.w"),
                game("Some other mod", "key.keyboard.w"),
                mine("Stop route", "key.keyboard.x"))).isEmpty());
    }

    @Test
    void minesComeFirst() {
        List<Clash> c = KeyClashes.of(List.of(
                game("Save Hotbar Activator", "key.keyboard.c"),
                game("Load Hotbar Activator", "key.keyboard.x"),
                mine("Stop route", "key.keyboard.x"),
                game("Other mod's key", "key.keyboard.c"),
                mine("Add a checkpoint", "key.keyboard.c")));
        // in the order of MinePather's binds, MinePather's names before the others in each
        assertEquals(List.of(
                new Clash("key.keyboard.x", List.of("Stop route", "Load Hotbar Activator")),
                new Clash("key.keyboard.c", List.of("Add a checkpoint", "Save Hotbar Activator", "Other mod's key"))), c);
    }
}
