package io.github.svgbml.minepather;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/**
 * Text and rectangles on screen: GuiGraphics from 1.20 on, a PoseStack before. Colours are ARGB with the alpha
 * byte set (from 1.21.6 on, text without it is invisible).
 */
final class Gfx {
    //? if >=1.20 {
    final net.minecraft.client.gui.GuiGraphics g;

    Gfx(net.minecraft.client.gui.GuiGraphics g) {
        this.g = g;
    }

    void text(Font f, String s, int x, int y, int color) {
        g.drawString(f, s, x, y, color);
    }

    void text(Font f, Component s, int x, int y, int color) {
        g.drawString(f, s, x, y, color);
    }

    void centered(Font f, String s, int x, int y, int color) {
        g.drawCenteredString(f, s, x, y, color);
    }

    void centered(Font f, Component s, int x, int y, int color) {
        g.drawCenteredString(f, s, x, y, color);
    }

    void fill(int x0, int y0, int x1, int y1, int color) {
        g.fill(x0, y0, x1, y1, color);
    }
    //?} else {
    /*final com.mojang.blaze3d.vertex.PoseStack pose;

    Gfx(com.mojang.blaze3d.vertex.PoseStack pose) {
        this.pose = pose;
    }

    void text(Font f, String s, int x, int y, int color) {
        f.drawShadow(pose, s, x, y, color);
    }

    void text(Font f, Component s, int x, int y, int color) {
        f.drawShadow(pose, s, x, y, color);
    }

    void centered(Font f, String s, int x, int y, int color) {
        f.drawShadow(pose, s, x - f.width(s) / 2f, y, color);
    }

    void centered(Font f, Component s, int x, int y, int color) {
        f.drawShadow(pose, s, x - f.width(s) / 2f, y, color);
    }

    void fill(int x0, int y0, int x1, int y1, int color) {
        net.minecraft.client.gui.GuiComponent.fill(pose, x0, y0, x1, y1, color);
    }
    *///?}
}
