package io.github.svgbml.minepather;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/**
 * Text and rectangles on screen: GuiGraphics from 1.20 on, a PoseStack before. Colours are ARGB with the alpha
 * byte set (from 1.21.6 on, text without it is invisible). Also text in the world ({@link #worldText}).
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

    // ---- text in the world

    /** World text is this many blocks a pixel up to {@link #TEXT_NEAR} blocks from the camera; further, it grows. */
    static final float TEXT_SCALE = 0.025f;
    static final double TEXT_NEAR = 12;

    /**
     * {@code s} centred at (x, y, z) in the world, facing the camera like a name tag, in ARGB {@code colour}, into the
     * game's buffer source (the caller flushes it with endBatch). Up to {@link #TEXT_NEAR} blocks off it is
     * {@link #TEXT_SCALE} blocks a pixel, further it keeps the size on screen it has there. Drawn twice, as name tags
     * are: see-through at a quarter of the alpha on a faint backdrop, so it shows faintly behind blocks, then normally.
     */
    static void worldText(com.mojang.blaze3d.vertex.PoseStack ps, String s, double x, double y, double z, int colour) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        net.minecraft.world.phys.Vec3 cam = Compat.camera(mc);
        double dx = x - cam.x, dy = y - cam.y, dz = z - cam.z, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        float k = TEXT_SCALE * (float) Math.max(1, d / TEXT_NEAR);
        Font f = mc.font;
        var bs = mc.renderBuffers().bufferSource();
        ps.pushPose();
        ps.translate(dx, dy, dz);
        ps.mulPose(mc.gameRenderer.getMainCamera().rotation());
        // the camera's turn flips x from 1.21 on, so name tags scale x the other way there
        //? if >=1.21 {
        /*ps.scale(k, -k, k);
        *///?} else {
        ps.scale(-k, -k, k);
        //?}
        float left = -f.width(s) / 2f;
        int faint = (((colour >>> 24) / 4) << 24) | (colour & 0xFFFFFF), light = 0xF000F0;
        //? if >=1.19.4 {
        f.drawInBatch(s, left, 0, faint, false, ps.last().pose(), bs, Font.DisplayMode.SEE_THROUGH, 0x40000000, light);
        f.drawInBatch(s, left, 0, colour, false, ps.last().pose(), bs, Font.DisplayMode.NORMAL, 0, light);
        //?} else {
        /*f.drawInBatch(s, left, 0, faint, false, ps.last().pose(), bs, true, 0x40000000, light);
        f.drawInBatch(s, left, 0, colour, false, ps.last().pose(), bs, false, 0, light);
        *///?}
        ps.popPose();
    }

    // ---- the coach's ghost in the player's skin

    /**
     * The player model, made once for wide arms [0] and once for slim [1] (a PlayerModel before 1.17, else the baked
     * layer's root part), and the parts of each that swing: right arm, left arm, right leg, left leg, then their
     * sleeves and trouser legs where those are parts of their own (null where they hang on the arm or leg).
     */
    private static final Object[] MODEL = new Object[2];
    private static final net.minecraft.client.model.geom.ModelPart[][] LIMBS = new net.minecraft.client.model.geom.ModelPart[2][];

    private static void bake(int k, boolean slim) {
        //? if <1.17 {
        /*var m = new net.minecraft.client.model.PlayerModel<net.minecraft.world.entity.LivingEntity>(0f, slim);
        MODEL[k] = m;
        LIMBS[k] = new net.minecraft.client.model.geom.ModelPart[]{m.rightArm, m.leftArm, m.rightLeg, m.leftLeg,
                m.rightSleeve, m.leftSleeve, m.rightPants, m.leftPants};
        *///?} else {
        var root = net.minecraft.client.Minecraft.getInstance().getEntityModels().bakeLayer(slim
                ? net.minecraft.client.model.geom.ModelLayers.PLAYER_SLIM : net.minecraft.client.model.geom.ModelLayers.PLAYER);
        // before 1.21.2 the root also holds the ears and the cape, which the game draws only as layers of their own
        for (String n : new String[]{"ear", "cloak"}) {
            var c = child(root, n);
            if (c != null) c.visible = false;
        }
        MODEL[k] = root;
        String[] names = {"right_arm", "left_arm", "right_leg", "left_leg", "right_sleeve", "left_sleeve", "right_pants", "left_pants"};
        LIMBS[k] = new net.minecraft.client.model.geom.ModelPart[names.length];
        for (int i = 0; i < names.length; i++) LIMBS[k][i] = child(root, names[i]);
        //?}
    }

    //? if >=1.17 {
    /** The part of root called {@code name}, or null when root has none of that name. */
    private static net.minecraft.client.model.geom.ModelPart child(net.minecraft.client.model.geom.ModelPart root, String name) {
        try {
            return root.getChild(name);
        } catch (RuntimeException none) {
            return null;
        }
    }
    //?}

    /** Turns the pose {@code degrees} about the up axis. */
    static void turnY(com.mojang.blaze3d.vertex.PoseStack ps, float degrees) {
        //? if >=1.19.3 {
        ps.mulPose(com.mojang.math.Axis.YP.rotationDegrees(degrees));
        //?} else {
        /*ps.mulPose(com.mojang.math.Vector3f.YP.rotationDegrees(degrees));
        *///?}
    }

    /**
     * The coach's ghost as a see-through player in your own skin ({@link Compat#skin}): at {@code g}'s feet (in the
     * world), facing its yaw, arms and legs swinging as the game's walk cycle does, in {@code argb}'s colour at alpha
     * 0x66; posed as the game's player renderer poses a player, and drawn in a batch of its own.
     */
    static void ghost(com.mojang.blaze3d.vertex.PoseStack ps, Coach.Ghost g, int argb) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null) return;
        Compat.Skin skin = Compat.skin(mc.player);
        int k = skin.slim() ? 1 : 0;
        if (MODEL[k] == null) bake(k, skin.slim());
        // the game's walk: the arms swing by cos · swing, the legs by cos · 1.4 · swing, each side against the other
        float c = (float) Math.cos(g.limb()), o = (float) Math.cos(g.limb() + Math.PI);
        float[] rot = {o * g.swing(), c * g.swing(), c * 1.4f * g.swing(), o * 1.4f * g.swing()};
        net.minecraft.client.model.geom.ModelPart[] limbs = LIMBS[k];
        for (int i = 0; i < limbs.length; i++) if (limbs[i] != null) limbs[i].xRot = rot[i % 4];
        //? if >=1.21.11 {
        /*var type = net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucent((net.minecraft.resources.Identifier) skin.texture());
        *///?} else {
        var type = net.minecraft.client.renderer.RenderType.entityTranslucent((net.minecraft.resources.ResourceLocation) skin.texture());
        //?}
        net.minecraft.world.phys.Vec3 cam = Compat.camera(mc);
        var bs = mc.renderBuffers().bufferSource();
        ps.pushPose();
        ps.translate(g.feet()[0] - cam.x, g.feet()[1] - cam.y, g.feet()[2] - cam.z);
        turnY(ps, 180 - g.yaw());
        ps.scale(-1, -1, 1);
        ps.scale(0.9375f, 0.9375f, 0.9375f); // a player is drawn at 15/16 of its model
        ps.translate(0, -1.501, 0);
        try {
            com.mojang.blaze3d.vertex.VertexConsumer v = bs.getBuffer(type);
            int light = 0xF000F0, overlay = net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
            int colour = 0x66 << 24 | argb & 0xFFFFFF;
            //? if <1.17 {
            /*((net.minecraft.client.model.PlayerModel<?>) MODEL[k]).renderToBuffer(ps, v, light, overlay,
                    (colour >> 16 & 0xFF) / 255f, (colour >> 8 & 0xFF) / 255f, (colour & 0xFF) / 255f, (colour >>> 24) / 255f);
            *///?} elif <1.21 {
            ((net.minecraft.client.model.geom.ModelPart) MODEL[k]).render(ps, v, light, overlay,
                    (colour >> 16 & 0xFF) / 255f, (colour >> 8 & 0xFF) / 255f, (colour & 0xFF) / 255f, (colour >>> 24) / 255f);
            //?} else {
            /*((net.minecraft.client.model.geom.ModelPart) MODEL[k]).render(ps, v, light, overlay, colour);
            *///?}
        } finally {
            ps.popPose();
        }
        bs.endBatch(type);
    }

    // ---- the look shared by the screens and the HUD: dark see-through panels, flat rows, one accent colour

    /** A panel's fill: near black, see-through. */
    static final int PANEL = 0xB0101014;
    /** A row in a panel, and a row under the mouse. */
    static final int ROW = 0x90000000, ROW_HOVER = 0xA0303036;
    /** The one accent: a ticked box, the chosen tab, a slider's filled part, a panel's top edge. */
    static final int ACCENT = 0xFF7FD8C8;
    /** A panel's faint frame. */
    static final int EDGE = 0x30FFFFFF;
    static final int TEXT = 0xFFE8E8E8, MUTED = 0xFF8C8C94, DIM = 0xFF5A5A60;

    /** A HUD panel: the dark fill with a faint frame, the way every overlay draws its box. */
    void panel(int x0, int y0, int x1, int y1) {
        fill(x0, y0, x1, y1, PANEL);
        outline(x0, y0, x1, y1, EDGE);
    }

    /** A HUD panel with the accent along its top edge, for the one that matters now. */
    void accentPanel(int x0, int y0, int x1, int y1) {
        panel(x0, y0, x1, y1);
        fill(x0, y0, x1, y0 + 1, ACCENT);
    }

    /** A 9 by 9 check box with its top left at (x, y): ticked, a filled square inside the frame. */
    void checkbox(int x, int y, boolean on, boolean active) {
        outline(x, y, x + 9, y + 9, active ? TEXT : DIM);
        if (on) fill(x + 2, y + 2, x + 7, y + 7, active ? ACCENT : DIM);
    }

    /** A 1-pixel frame just inside the box from (x0, y0) to (x1, y1). */
    void outline(int x0, int y0, int x1, int y1, int color) {
        fill(x0, y0, x1, y0 + 1, color);
        fill(x0, y1 - 1, x1, y1, color);
        fill(x0, y0 + 1, x0 + 1, y1 - 1, color);
        fill(x1 - 1, y0 + 1, x1, y1 - 1, color);
    }
}
