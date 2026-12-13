package io.github.svgbml.minepather;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The Minecraft calls whose names or signatures change between game versions, so the rest of the mod can stay the
 * same for every version. The //? comments are Stonecutter's: each version's build keeps only its own branch.
 */
final class Compat {
    private Compat() {
    }

    static MutableComponent text(String s) {
        //? if >=1.19 {
        return net.minecraft.network.chat.Component.literal(s);
        //?} else {
        /*return new net.minecraft.network.chat.TextComponent(s);
        *///?}
    }

    static MutableComponent translated(String key) {
        //? if >=1.19 {
        return net.minecraft.network.chat.Component.translatable(key);
        //?} else {
        /*return new net.minecraft.network.chat.TranslatableComponent(key);
        *///?}
    }

    /** Lowest block y of the world. */
    static int minY(Level level) {
        //? if >=1.21.2 {
        /*return level.getMinY();
        *///?} elif >=1.17 {
        return level.getMinBuildHeight();
        //?} else {
        /*return 0;
        *///?}
    }

    /** The dimension's id, like minecraft:overworld or minecraft:the_nether. */
    static String dimension(Level level) {
        //? if >=1.21.11 {
        /*return level.dimension().identifier().toString();
        *///?} else {
        return level.dimension().location().toString();
        //?}
    }

    /** Highest block y of the world (a block can be there). */
    static int maxY(Level level) {
        //? if >=1.21.2 {
        /*return level.getMaxY();
        *///?} else {
        return level.getMaxBuildHeight() - 1;
        //?}
    }

    /** The block's id, like minecraft:stone. */
    static String blockId(Block b) {
        //? if >=1.19.3 {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).toString();
        //?} else {
        /*return net.minecraft.core.Registry.BLOCK.getKey(b).toString();
        *///?}
    }

    static Iterable<Block> blocks() {
        //? if >=1.19.3 {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        //?} else {
        /*return net.minecraft.core.Registry.BLOCK;
        *///?}
    }

    static Iterable<net.minecraft.world.entity.EntityType<?>> entityTypes() {
        //? if >=1.19.3 {
        return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;
        //?} else {
        /*return net.minecraft.core.Registry.ENTITY_TYPE;
        *///?}
    }

    static String entityId(net.minecraft.world.entity.EntityType<?> t) {
        //? if >=1.19.3 {
        return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(t).toString();
        //?} else {
        /*return net.minecraft.core.Registry.ENTITY_TYPE.getKey(t).toString();
        *///?}
    }

    /** The ids of the biomes this world has (the server sends them), e.g. minecraft:cherry_grove. */
    static java.util.List<String> biomeIds(Level level) {
        //? if >=1.21.2 {
        /*var reg = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME);
        *///?} elif >=1.19.3 {
        var reg = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        //?} else {
        /*var reg = level.registryAccess().registryOrThrow(net.minecraft.core.Registry.BIOME_REGISTRY);
        *///?}
        java.util.List<String> ids = new java.util.ArrayList<>();
        for (var k : reg.keySet()) ids.add(k.toString());
        return ids;
    }

    /** How far the current frame is between two game ticks, 0 to 1. */
    static float partialTick(Minecraft mc) {
        //? if >=1.21.2 {
        /*return mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        *///?} elif >=1.21 {
        /*return mc.getTimer().getGameTimeDeltaPartialTick(true);
        *///?} else {
        return mc.getFrameTime();
        //?}
    }

    static void toast(String title, String msg) {
        //? if >=1.21.2 {
        /*net.minecraft.client.gui.components.toasts.SystemToast.add(Minecraft.getInstance().getToastManager(),
                net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId.PERIODIC_NOTIFICATION, text(title), text(msg));
        *///?} elif >=1.20.3 {
        /*net.minecraft.client.gui.components.toasts.SystemToast.add(Minecraft.getInstance().getToasts(),
                net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId.PERIODIC_NOTIFICATION, text(title), text(msg));
        *///?} elif >=1.19 {
        net.minecraft.client.gui.components.toasts.SystemToast.add(Minecraft.getInstance().getToasts(),
                net.minecraft.client.gui.components.toasts.SystemToast.SystemToastIds.PERIODIC_NOTIFICATION, text(title), text(msg));
        //?} else {
        /*net.minecraft.client.gui.components.toasts.SystemToast.add(Minecraft.getInstance().getToasts(),
                net.minecraft.client.gui.components.toasts.SystemToast.SystemToastIds.TUTORIAL_HINT, text(title), text(msg));
        *///?}
    }

    //? if >=1.21.11 {
    /*private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(net.minecraft.resources.Identifier.fromNamespaceAndPath("minepather", "keys"));
    *///?} elif >=1.21.9 {
    /*private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("minepather", "keys"));
    *///?}

    /** A key under Options > Controls > Key Binds > MinePather. */
    static KeyMapping key(String name, int code) {
        //? if >=1.21.9 {
        /*return KeyBindingHelper.registerKeyBinding(new KeyMapping(name, InputConstants.Type.KEYSYM, code, CATEGORY));
        *///?} else {
        return KeyBindingHelper.registerKeyBinding(new KeyMapping(name, InputConstants.Type.KEYSYM, code, "key.categories.minepather"));
        //?}
    }

    /** The player's effect by its id (speed, slowness, jump_boost, slow_falling, levitation, blindness), or null. */
    static MobEffectInstance effect(LocalPlayer p, String id) {
        //? if >=1.21.5 {
        /*var e = switch (id) {
            case "speed" -> MobEffects.SPEED;
            case "slowness" -> MobEffects.SLOWNESS;
            case "jump_boost" -> MobEffects.JUMP_BOOST;
            case "slow_falling" -> MobEffects.SLOW_FALLING;
            case "levitation" -> MobEffects.LEVITATION;
            default -> MobEffects.BLINDNESS;
        };
        *///?} else {
        var e = switch (id) {
            case "speed" -> MobEffects.MOVEMENT_SPEED;
            case "slowness" -> MobEffects.MOVEMENT_SLOWDOWN;
            case "jump_boost" -> MobEffects.JUMP;
            case "slow_falling" -> MobEffects.SLOW_FALLING;
            case "levitation" -> MobEffects.LEVITATION;
            default -> MobEffects.BLINDNESS;
        };
        //?}
        return p.getEffect(e);
    }

    /** An effect that never runs out (beacons, /effect ... infinite). */
    static boolean infinite(MobEffectInstance e) {
        //? if >=1.19.4 {
        return e.isInfiniteDuration();
        //?} else {
        /*return false;
        *///?}
    }

    static Direction nearest(double x, double y, double z) {
        //? if >=1.21.2 {
        /*return Direction.getApproximateNearest(x, y, z);
        *///?} else {
        return Direction.getNearest(x, y, z);
        //?}
    }

    /** A right click on a block with the main hand, and the arm swing that goes with it. */
    static void useOn(Minecraft mc, LocalPlayer p, BlockHitResult hit) {
        //? if >=1.19 {
        mc.gameMode.useItemOn(p, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        //?} else {
        /*mc.gameMode.useItemOn(p, mc.level, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        *///?}
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    static boolean onGround(net.minecraft.world.entity.Entity p) {
        //? if >=1.20 {
        return p.onGround();
        //?} else {
        /*return p.isOnGround();
        *///?}
    }

    /** The F3 screen is open. */
    static boolean debugShown(Minecraft mc) {
        //? if >=1.20.2 {
        /*return mc.getDebugOverlay().showDebugScreen();
        *///?} else {
        return mc.options.renderDebug;
        //?}
    }

    /** Where the camera is, in the world. */
    static Vec3 camera(Minecraft mc) {
        //? if >=1.21.11 {
        /*return mc.gameRenderer.getMainCamera().position();
        *///?} else {
        return mc.gameRenderer.getMainCamera().getPosition();
        //?}
    }

    // ---- entity basics: 1.16 has fields where later versions have methods

    static float yaw(net.minecraft.world.entity.Entity e) {
        //? if >=1.17 {
        return e.getYRot();
        //?} else {
        /*return e.yRot;
        *///?}
    }

    static float pitch(net.minecraft.world.entity.Entity e) {
        //? if >=1.17 {
        return e.getXRot();
        //?} else {
        /*return e.xRot;
        *///?}
    }

    static void setYaw(net.minecraft.world.entity.Entity e, float yaw) {
        //? if >=1.17 {
        e.setYRot(yaw);
        //?} else {
        /*e.yRot = yaw;
        *///?}
    }

    static void setPitch(net.minecraft.world.entity.Entity e, float pitch) {
        //? if >=1.17 {
        e.setXRot(pitch);
        //?} else {
        /*e.xRot = pitch;
        *///?}
    }

    static int blockX(net.minecraft.world.entity.Entity e) {
        return net.minecraft.util.Mth.floor(e.getX());
    }

    static int blockY(net.minecraft.world.entity.Entity e) {
        return net.minecraft.util.Mth.floor(e.getY());
    }

    static int blockZ(net.minecraft.world.entity.Entity e) {
        return net.minecraft.util.Mth.floor(e.getZ());
    }

    /** Blocks whose shape moves with the position (bamboo, dripstone). */
    static boolean hasOffset(net.minecraft.world.level.block.state.BlockState st) {
        //? if >=1.19.4 {
        return st.hasOffsetFunction();
        //?} elif >=1.19 {
        /*return st.getOffsetType() != net.minecraft.world.level.block.state.BlockBehaviour.OffsetType.NONE;
        *///?} else {
        /*return st.getBlock().getOffsetType() != net.minecraft.world.level.block.state.BlockBehaviour.OffsetType.NONE;
        *///?}
    }
    /** The biome's id at pos, like minecraft:cherry_grove. */
    static String biome(Level level, net.minecraft.core.BlockPos pos) {
        //? if >=1.21.11 {
        /*return level.getBiome(pos).unwrapKey().map(k -> k.identifier().toString()).orElse("");
        *///?} elif >=1.18.2 {
        return level.getBiome(pos).unwrapKey().map(k -> k.location().toString()).orElse("");
        //?} else {
        /*var key = level.registryAccess().registryOrThrow(net.minecraft.core.Registry.BIOME_REGISTRY).getKey(level.getBiome(pos));
        return key == null ? "" : key.toString();
        *///?}
    }

    /**
     * What tells a player head's look from others: the skin URL in its profile (see Hunt.skinUrl), else "name:" and
     * the owner's name; null for a block that isn't a head with an owner.
     */
    static String skin(net.minecraft.world.level.block.entity.BlockEntity be) {
        if (!(be instanceof net.minecraft.world.level.block.entity.SkullBlockEntity s) || s.getOwnerProfile() == null) return null;
        var p = s.getOwnerProfile();
        //? if >=1.21.9 {
        /*var props = p.partialProfile().properties();
        String name = p.name().orElse(null);
        *///?} elif >=1.20.5 {
        /*var props = p.properties();
        String name = p.name().orElse(null);
        *///?} else {
        var props = p.getProperties();
        String name = p.getName();
        //?}
        for (var prop : props.get("textures")) {
            //? if >=1.20.2 {
            /*String url = io.github.svgbml.minepather.core.find.Hunt.skinUrl(prop.value());
            *///?} else {
            String url = io.github.svgbml.minepather.core.find.Hunt.skinUrl(prop.getValue());
            //?}
            if (url != null) return url;
        }
        return name == null || name.isEmpty() ? null : "name:" + name;
    }

    /**
     * Whether the client holds chunk cx, cz. Not Level.hasChunk: on the client (ClientLevel) that says yes to every
     * chunk, loaded or not, and an unloaded one reads as air.
     */
    static boolean loaded(Level level, int cx, int cz) {
        return level.getChunkSource().getChunkNow(cx, cz) != null;
    }

    /** The name in a player's profile (the tab list's entries). */
    static String profileName(com.mojang.authlib.GameProfile p) {
        //? if >=1.21.9 {
        /*return p.name();
        *///?} else {
        return p.getName();
        //?}
    }

    /** The width of the screen in GUI pixels. */
    static int guiWidth(Minecraft mc) {
        return mc.getWindow().getGuiScaledWidth();
    }
}
