package io.github.svgbml.minepather;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Clicks in freecam: use and attack/break act on what the free camera looks at, but only within the player's own
 * reach, measured from the player's eyes (the server checks that too). Further away the click is dropped and a
 * short "too far" shows. Can be turned off in the settings: then clicks in freecam do nothing.
 */
final class FreecamClicks {
    private FreecamClicks() {
    }

    /** Clicks act in freecam (setting, minepather.json "freecamClicks"). */
    static boolean on = true;
    /** Furthest the camera's aim is looked along for something to click, so a far target says "too far". */
    static final double AIM = 128;

    /**
     * Right before the game acts on a click (attack: the attack or break button, else use). Points the game's target
     * at what the camera looks at; true drops the click.
     */
    static boolean click(Minecraft mc, boolean attack) {
        LocalPlayer p = mc.player;
        Entity cam = Freecam.camera();
        if (cam == null || p == null || mc.level == null) return false;
        if (!on) {
            mc.player.displayClientMessage(Compat.text("Clicks are off in freecam (Settings > Zoom and freecam)"), true);
            if (attack) mc.gameMode.stopDestroyBlock();
            return true;
        }
        HitResult hit = aim(mc, p, cam);
        if (hit.getType() != HitResult.Type.MISS) {
            boolean entity = hit.getType() == HitResult.Type.ENTITY;
            double far = p.getEyePosition(1).distanceTo(hit.getLocation()), reach = reach(mc, p, entity);
            if (far > reach) {
                mc.player.displayClientMessage(Compat.text(String.format(java.util.Locale.ROOT,
                        "Too far: %.0f blocks from you (reach %.1f)", far, reach)), true);
                if (attack) mc.gameMode.stopDestroyBlock();
                return true;
            }
        }
        // never the player's own body, which the game's own aim from the camera can pick (attacking yourself gets
        // you kicked)
        mc.hitResult = hit;
        if (mc.crosshairPickEntity == p) mc.crosshairPickEntity = null;
        return false;
    }

    /** What the camera looks at, up to {@link #AIM} blocks: the nearest block or entity, never the player. */
    static HitResult aim(Minecraft mc, LocalPlayer p, Entity cam) {
        float pt = Compat.partialTick(mc);
        HitResult block = cam.pick(AIM, pt, false);
        Vec3 eye = cam.getEyePosition(pt), look = cam.getViewVector(pt);
        double far = block.getType() == HitResult.Type.MISS ? AIM : block.getLocation().distanceTo(eye);
        Vec3 end = eye.add(look.x * far, look.y * far, look.z * far);
        AABB box = cam.getBoundingBox().expandTowards(look.scale(far)).inflate(1);
        var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(cam, eye, end, box,
                e -> e != p && e != cam && !e.isSpectator() && e.isPickable(), far * far);
        return hit != null ? hit : block;
    }

    /** How far the player reaches, from its eyes: to blocks (at least the click reach setting), or to entities. */
    static double reach(Minecraft mc, LocalPlayer p, boolean entity) {
        double extra = 0;
        //? if >=1.20.5 {
        /*return entity ? p.entityInteractionRange() : Math.max(p.blockInteractionRange(), extra);
        *///?} else {
        return entity ? (p.isCreative() ? 6 : 3) : Math.max(mc.gameMode.getPickRange(), extra);
        //?}
    }
}
