package io.github.svgbml.minepather;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.svgbml.minepather.core.view.Flight;
import io.github.svgbml.minepather.core.view.Flythrough;
import java.util.List;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * MinePather's own freecam (V): the view leaves the player and flies freely, through blocks, while the player stays
 * where it stands, seen from outside. The camera is an entity that only this client knows of (an invisible armor
 * stand, never added to the world), made the game's camera entity and moved every frame. WASD fly along the ground
 * the way the camera faces, jump goes up, sneak down, sprint faster; scrolling sets the speed. The flying reads the
 * keys on the keyboard itself, not the key bindings: a goto keeps running in freecam and walks the player by pressing
 * those, so the keyboard's presses are kept from them (FreecamKeysMixin) and the camera flies on while it walks.
 * Ends on V, death, leaving the world or changing dimension. Under the ground, Distant Horizons' far terrain is hidden
 * (see DistantHorizons). The flight maths is in core's Flight.
 * <p>
 * The route flythrough (#flythrough) moves the same camera along a route instead of by the keys: core's Flythrough
 * gives the pose for the time flown. Meanwhile the mouse and the movement keys don't steer it, scrolling sets its
 * speed, and Esc (FlythroughMixin), #stop or X end it. Started from freecam it ends in freecam where the camera is;
 * started from the normal view, freecam ends with it.
 */
final class Freecam {
    private Freecam() {
    }

    static KeyMapping key;
    /** Speed (blocks a second) each freecam starts at (setting, minepather.json "freecamSpeed"). */
    static int startSpeed = 10;

    /** The camera entity, or null when freecam is off. */
    private static Entity cam;
    /** The player and world freecam started with: another one ends it (respawn, other dimension, other server). */
    private static LocalPlayer owner;
    private static Level level;
    /** Where the camera's eyes are, and its velocity (blocks a second). */
    private static double x, y, z;
    private static double[] velocity = new double[3];
    private static double speed;
    private static long lastFrame;
    private static boolean smartCullBefore;
    /** The player's own input, put back when the player may move again (no goto, or freecam ended). */
    private static Object playerInput;

    /** The route flythrough under way, or null; the drawn path it was started from; whether freecam was on before. */
    private static Flythrough guided;
    private static List<double[]> flownFrom;
    private static boolean freecamBefore;
    private static int flyTicks;

    static boolean on() {
        return cam != null;
    }

    /** The camera entity while freecam is on, else null. */
    static Entity camera() {
        return cam;
    }

    static void toggle(Minecraft mc) {
        if (on()) end(mc, null);
        else start(mc);
    }

    static void start(Minecraft mc) {
        start(mc, true);
    }

    /** Starts freecam; {@code say} shows the "Freecam on" line (a flythrough says its own). */
    private static void start(Minecraft mc, boolean say) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || on()) return;
        // the Freecam mod's camera would fight this one for the view and the keys
        boolean mod = FreecamMod.on();
        FreecamMod.off();
        ArmorStand a = new ArmorStand(EntityType.ARMOR_STAND, mc.level);
        a.setInvisible(true);
        a.setNoGravity(true);
        a.noPhysics = true;
        float pt = Compat.partialTick(mc);
        net.minecraft.world.phys.Vec3 eye = p.getEyePosition(pt);
        x = eye.x;
        y = eye.y;
        z = eye.z;
        Compat.setYaw(a, p.getViewYRot(pt));
        Compat.setPitch(a, p.getViewXRot(pt));
        cam = a;
        owner = p;
        level = mc.level;
        velocity = new double[3];
        speed = startSpeed;
        lastFrame = 0;
        place();
        mc.setCameraEntity(a);
        // the game skips drawing what it thinks the camera can't see past: from inside a block that is everything
        smartCullBefore = mc.smartCull;
        mc.smartCull = false;
        mc.levelRenderer.needsUpdate();
        // keys held now would stay down: their release is freecam's now
        if (!MinePatherClient.DRIVER.active()) letGo(mc.options);
        cutInput(mc, p);
        if (say) Messages.show("Freecam on" + (mod ? " (Freecam mod switched off)" : "") + ": " + CameraSettings.key(key) + " ends it",
                Screens.WHITE, Messages.KEY);
    }

    /** Ends freecam: back to the player's own view. {@code why} is said on screen, or null for nothing extra. */
    static void end(Minecraft mc, String why) {
        end(mc, why, true);
    }

    private static void end(Minecraft mc, String why, boolean say) {
        if (!on()) return;
        guided = null;
        flownFrom = null;
        Entity was = cam;
        cam = null;
        if (mc.player != null && (mc.getCameraEntity() == was || mc.getCameraEntity() == null)) mc.setCameraEntity(mc.player);
        mc.smartCull = smartCullBefore;
        DistantHorizons.hide(false);
        if (mc.levelRenderer != null && mc.level != null) mc.levelRenderer.needsUpdate();
        if (owner != null && playerInput != null) setInput(owner, playerInput);
        if (mc.options != null && !MinePatherClient.DRIVER.active()) letGo(mc.options);
        playerInput = null;
        owner = null;
        level = null;
        if (say && mc.player != null) Messages.show(why == null ? "Freecam off" : "Freecam off: " + why, Screens.WHITE, Messages.KEY);
    }

    /** Every tick (after the game's): ends freecam when the player or the world it belongs to is gone. */
    static void tick(Minecraft mc) {
        if (!on()) return;
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) end(mc, null);
        else if (mc.level != level) end(mc, "changed dimension");
        else if (p != owner) end(mc, "respawned");
        else if (p.isDeadOrDying()) end(mc, "died");
        else if (mc.getCameraEntity() != cam) end(mc, null); // something else took the view (spectating a mob)
        else {
            cutInput(mc, p);
            DistantHorizons.hide(underground(mc));
            if (guided != null && flyTicks++ % 10 == 0)
                p.displayClientMessage(Compat.text(String.format(java.util.Locale.ROOT, "Flythrough %d / %d s · scroll: speed · Esc ends it",
                        Math.round(guided.along() / guided.speed()), Math.round(guided.seconds()))), true);
        }
    }

    /**
     * Flies the camera along {@code path} (feet positions, one a tick), from 4 blocks behind and 3 above, at 8 blocks
     * a second; freecam starts first if it is off. The flythrough keeps its own copy, so a later #path or #path clear
     * doesn't change it. False when it can't start (no world, or a path under 1 block long).
     */
    static boolean flythrough(Minecraft mc, List<double[]> path) {
        if (mc.player == null || mc.level == null) return false;
        Flythrough f = new Flythrough(path);
        if (f.done()) return false;
        if (guided == null) freecamBefore = on();
        if (!on()) start(mc, false);
        if (!on()) return false;
        guided = f;
        flownFrom = path;
        flyTicks = 0;
        velocity = new double[3];
        pose(f.pose());
        return true;
    }

    /** Whether a route flythrough is under way. */
    static boolean flying() {
        return guided != null;
    }

    /** The flythrough's pose now, or null when none runs. */
    static Flythrough.Pose flythroughPose() {
        return guided == null ? null : guided.pose();
    }

    /** Whether the flythrough under way was started from {@code drawn} (the path PathRender draws). */
    static boolean flownFrom(List<double[]> drawn) {
        return guided != null && drawn != null && drawn == flownFrom;
    }

    /** The flythrough's runner: at the point it follows, facing the route's heading, its limbs swung by the way flown. */
    static Coach.Ghost flythroughGhost() {
        if (guided == null) return null;
        Flythrough.Pose q = guided.pose();
        return new Coach.Ghost(q.point(), q.heading(), (float) (guided.along() * io.github.svgbml.minepather.core.view.WalkCycle.PHASE), 1);
    }

    /**
     * Ends the flythrough, if one runs: freecam ends too unless it was on before, and it says "Flythrough done" at
     * the route's end, else "Flythrough ended" (with {@code why} after it, if given). True if one was running.
     */
    static boolean endFlythrough(Minecraft mc, String why) {
        if (guided == null) return false;
        boolean done = guided.done();
        guided = null;
        flownFrom = null;
        velocity = new double[3];
        if (!freecamBefore) end(mc, null, false);
        if (mc.player != null) Messages.show(done ? "Flythrough done" : why == null ? "Flythrough ended" : "Flythrough ended: " + why,
                Screens.WHITE, Messages.KEY);
        return true;
    }

    /** Puts the camera at a flythrough pose. */
    private static void pose(Flythrough.Pose q) {
        x = q.x();
        y = q.y();
        z = q.z();
        Compat.setYaw(cam, q.yaw());
        Compat.setPitch(cam, q.pitch());
        place();
    }

    /** Whether the camera is below the ground of its column (the top block that stops you, leaves not counted). */
    private static boolean underground(Minecraft mc) {
        int ground = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
        return y < ground;
    }

    /** Every tick, after the goto's keys are pressed and before the player moves: see cutInput. */
    static void beforeTick(Minecraft mc) {
        if (on() && mc.player != null && mc.player == owner) cutInput(mc, mc.player);
    }

    /**
     * The player stands still in freecam, unless a goto walks it: the goto presses the movement key bindings, which
     * the player's own input reads. Without one that input is swapped for an empty one.
     */
    private static void cutInput(Minecraft mc, LocalPlayer p) {
        boolean cut = !MinePatherClient.DRIVER.active();
        if (cut && playerInput == null) {
            playerInput = p.input;
            setInput(p, emptyInput());
        } else if (!cut && playerInput != null) {
            setInput(p, playerInput);
            playerInput = null;
        }
    }

    private static Object emptyInput() {
        //? if >=1.21.2 {
        /*return new net.minecraft.client.player.ClientInput();
        *///?} else {
        return new net.minecraft.client.player.Input();
        //?}
    }

    private static void setInput(LocalPlayer p, Object in) {
        //? if >=1.21.2 {
        /*p.input = (net.minecraft.client.player.ClientInput) in;
        *///?} else {
        p.input = (net.minecraft.client.player.Input) in;
        //?}
    }

    /** Once a frame, before it is drawn: flies the camera by the keys held. */
    static void frame(Minecraft mc) {
        if (!on()) return;
        long t = System.nanoTime();
        double seconds = lastFrame == 0 ? 0 : Math.min(0.1, (t - lastFrame) / 1e9);
        lastFrame = t;
        if (mc.isPaused()) seconds = 0;
        if (guided != null) {
            // the flythrough steers: the keys don't fly the camera
            pose(guided.step(seconds));
            if (guided.done()) endFlythrough(mc, null);
            return;
        }
        boolean keys = mc.screen == null && mc.isWindowActive();
        var o = mc.options;
        int forward = keys ? (held(mc, o.keyUp) ? 1 : 0) - (held(mc, o.keyDown) ? 1 : 0) : 0;
        int left = keys ? (held(mc, o.keyLeft) ? 1 : 0) - (held(mc, o.keyRight) ? 1 : 0) : 0;
        int up = keys ? (held(mc, o.keyJump) ? 1 : 0) - (held(mc, o.keyShift) ? 1 : 0) : 0;
        boolean sprint = keys && held(mc, o.keySprint);
        double[] wanted = Flight.wanted(forward, left, up, sprint, Compat.yaw(cam), speed);
        velocity = Flight.ease(velocity, wanted, seconds);
        x += velocity[0] * seconds;
        y += velocity[1] * seconds;
        z += velocity[2] * seconds;
        place();
    }

    /**
     * Puts the camera entity's eyes at x y z, with nothing to blend from (it is moved every frame). The view's yaw
     * of a living entity (the armor stand) is its head's, not its own: the mouse only turns its own, so the head
     * and body are set to it too. Left alone the head kept a random start angle, the view didn't follow the mouse
     * sideways and, blending the head's old and new angle by a different part each frame, it shook.
     */
    private static void place() {
        double feet = y - cam.getEyeHeight();
        cam.setPos(x, feet, z);
        cam.xo = cam.xOld = x;
        cam.yo = cam.yOld = feet;
        cam.zo = cam.zOld = z;
        float yaw = Compat.yaw(cam);
        cam.yRotO = yaw;
        cam.xRotO = Compat.pitch(cam);
        if (cam instanceof net.minecraft.world.entity.LivingEntity l) {
            l.yHeadRot = l.yHeadRotO = yaw;
            l.yBodyRot = l.yBodyRotO = yaw;
        }
    }

    /** Whether the key or mouse button bound to k is held down on the keyboard or mouse itself. */
    private static boolean held(Minecraft mc, KeyMapping k) {
        InputConstants.Key key = KeyBindingHelper.getBoundKeyOf(k);
        //? if >=1.21.9 {
        /*long window = mc.getWindow().handle();
        *///?} else {
        long window = mc.getWindow().getWindow();
        //?}
        if (key.getType() == InputConstants.Type.KEYSYM && key.getValue() >= 0)
            return org.lwjgl.glfw.GLFW.glfwGetKey(window, key.getValue()) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        if (key.getType() == InputConstants.Type.MOUSE)
            return org.lwjgl.glfw.GLFW.glfwGetMouseButton(window, key.getValue()) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        return false;
    }

    private static KeyMapping[] movement(Minecraft mc) {
        var o = mc.options;
        return new KeyMapping[]{o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keyShift, o.keySprint};
    }

    /** Whether the key is bound to a movement key: in freecam it flies the camera and leaves the binding alone. */
    static boolean flies(Minecraft mc, InputConstants.Key key) {
        if (!on() || mc.options == null) return false;
        for (KeyMapping k : movement(mc)) if (KeyBindingHelper.getBoundKeyOf(k).equals(key)) return true;
        return false;
    }

    /** Lets go of the movement keys held as freecam starts or ends, so none stays down. */
    private static void letGo(net.minecraft.client.Options o) {
        for (KeyMapping k : new KeyMapping[]{o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keyShift, o.keySprint}) press(k, false);
    }
    private static void press(KeyMapping k, boolean down) {
        if (k.isDown() != down) k.setDown(down);
    }

    private static boolean[] kept;

    /** Around the game setting every binding from the keyboard: the movement ones keep what the goto set. */
    static void keep(Minecraft mc, boolean before) {
        if (!on() || mc.options == null) {
            kept = null;
            return;
        }
        KeyMapping[] keys = movement(mc);
        if (before) {
            kept = new boolean[keys.length];
            for (int i = 0; i < keys.length; i++) kept[i] = keys[i].isDown();
        } else if (kept != null) {
            for (int i = 0; i < keys.length; i++) press(keys[i], kept[i]);
            kept = null;
        }
    }

    /** A scroll in freecam: faster or slower (during a flythrough, its speed, for that flythrough only). */
    static boolean scroll(Minecraft mc, double amount) {
        if (!on() || amount == 0) return false;
        if (guided != null) {
            guided.speed(guided.speed() * Math.pow(Flight.STEP, amount));
            mc.player.displayClientMessage(Compat.text(String.format(java.util.Locale.ROOT, "Flythrough speed %.1f blocks/s", guided.speed())), true);
            return true;
        }
        speed = Flight.speed(speed, amount);
        mc.player.displayClientMessage(Compat.text(String.format(java.util.Locale.ROOT, "Freecam speed %.1f blocks/s", speed)), true);
        return true;
    }
}
