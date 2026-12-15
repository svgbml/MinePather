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

    /** text, in aqua, running {@code command} (a "/..." command line) when clicked in chat. */
    static MutableComponent runOnClick(MutableComponent text, String command) {
        //? if >=1.21.5 {
        /*return text.withStyle(s -> s.withClickEvent(new net.minecraft.network.chat.ClickEvent.RunCommand(command))
                .withColor(net.minecraft.ChatFormatting.AQUA));
        *///?} else {
        return text.withStyle(s -> s.withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND, command))
                .withColor(net.minecraft.ChatFormatting.AQUA));
        //?}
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

    /** Every key {@link #key} made, in the order it made them: the Keys screen lists them, and key clashes look at them. */
    static final java.util.List<KeyMapping> MINE = new java.util.ArrayList<>();

    /** A key under Options > Controls > Key Binds > MinePather. */
    static KeyMapping key(String name, int code) {
        //? if >=1.21.9 {
        /*KeyMapping k = KeyBindingHelper.registerKeyBinding(new KeyMapping(name, InputConstants.Type.KEYSYM, code, CATEGORY));
        *///?} else {
        KeyMapping k = KeyBindingHelper.registerKeyBinding(new KeyMapping(name, InputConstants.Type.KEYSYM, code, "key.categories.minepather"));
        //?}
        MINE.add(k);
        return k;
    }

    /**
     * The player's effect by its id (speed, slowness, jump_boost, slow_falling, levitation, blindness, dolphins_grace,
     * fire_resistance), or null.
     */
    static MobEffectInstance effect(LocalPlayer p, String id) {
        return p.getEffect(effectType(id));
    }

    /** The effect {@link #effect} names by id: a registry holder from 1.20.5, the effect itself before. */
    //? if >=1.20.5 {
    /*private static net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effectType(String id) {
    *///?} else {
    private static net.minecraft.world.effect.MobEffect effectType(String id) {
    //?}
        //? if >=1.21.5 {
        /*var e = switch (id) {
            case "speed" -> MobEffects.SPEED;
            case "slowness" -> MobEffects.SLOWNESS;
            case "jump_boost" -> MobEffects.JUMP_BOOST;
            case "slow_falling" -> MobEffects.SLOW_FALLING;
            case "levitation" -> MobEffects.LEVITATION;
            case "dolphins_grace" -> MobEffects.DOLPHINS_GRACE;
            case "fire_resistance" -> MobEffects.FIRE_RESISTANCE;
            default -> MobEffects.BLINDNESS;
        };
        *///?} else {
        var e = switch (id) {
            case "speed" -> MobEffects.MOVEMENT_SPEED;
            case "slowness" -> MobEffects.MOVEMENT_SLOWDOWN;
            case "jump_boost" -> MobEffects.JUMP;
            case "slow_falling" -> MobEffects.SLOW_FALLING;
            case "levitation" -> MobEffects.LEVITATION;
            case "dolphins_grace" -> MobEffects.DOLPHINS_GRACE;
            case "fire_resistance" -> MobEffects.FIRE_RESISTANCE;
            default -> MobEffects.BLINDNESS;
        };
        //?}
        return e;
    }

    /**
     * The level of an enchantment (depth_strider, soul_speed, swift_sneak, feather_falling, protection) on what the
     * player wears in a slot, 0 without. Up to 1.20.6 enchantments are objects (Protection and Feather Falling took
     * those names in 1.20.5, before that ALL_DAMAGE_PROTECTION and FALL_PROTECTION); from 1.21 they are data, looked up
     * in the world's registry by key. Swift Sneak came in 1.19.
     */
    static int enchantment(LocalPlayer p, net.minecraft.world.entity.EquipmentSlot slot, String id) {
        return enchantmentOn(p, p.getItemBySlot(slot), id);
    }

    /** The level of an enchantment (as {@link #enchantment} names them, and riptide) on a stack, 0 without. */
    static int enchantmentOn(LocalPlayer p, net.minecraft.world.item.ItemStack stack, String id) {
        if (stack.isEmpty()) return 0;
        //? if >=1.21 {
        /*var key = switch (id) {
            case "depth_strider" -> net.minecraft.world.item.enchantment.Enchantments.DEPTH_STRIDER;
            case "soul_speed" -> net.minecraft.world.item.enchantment.Enchantments.SOUL_SPEED;
            case "swift_sneak" -> net.minecraft.world.item.enchantment.Enchantments.SWIFT_SNEAK;
            case "feather_falling" -> net.minecraft.world.item.enchantment.Enchantments.FEATHER_FALLING;
            case "protection" -> net.minecraft.world.item.enchantment.Enchantments.PROTECTION;
            case "riptide" -> net.minecraft.world.item.enchantment.Enchantments.RIPTIDE;
            default -> throw new IllegalArgumentException(id);
        };
        *///?} elif >=1.20.5 {
        /*net.minecraft.world.item.enchantment.Enchantment e = switch (id) {
            case "depth_strider" -> net.minecraft.world.item.enchantment.Enchantments.DEPTH_STRIDER;
            case "soul_speed" -> net.minecraft.world.item.enchantment.Enchantments.SOUL_SPEED;
            case "swift_sneak" -> net.minecraft.world.item.enchantment.Enchantments.SWIFT_SNEAK;
            case "feather_falling" -> net.minecraft.world.item.enchantment.Enchantments.FEATHER_FALLING;
            case "protection" -> net.minecraft.world.item.enchantment.Enchantments.PROTECTION;
            case "riptide" -> net.minecraft.world.item.enchantment.Enchantments.RIPTIDE;
            default -> throw new IllegalArgumentException(id);
        };
        *///?} elif >=1.19 {
        net.minecraft.world.item.enchantment.Enchantment e = switch (id) {
            case "depth_strider" -> net.minecraft.world.item.enchantment.Enchantments.DEPTH_STRIDER;
            case "soul_speed" -> net.minecraft.world.item.enchantment.Enchantments.SOUL_SPEED;
            case "swift_sneak" -> net.minecraft.world.item.enchantment.Enchantments.SWIFT_SNEAK;
            case "feather_falling" -> net.minecraft.world.item.enchantment.Enchantments.FALL_PROTECTION;
            case "protection" -> net.minecraft.world.item.enchantment.Enchantments.ALL_DAMAGE_PROTECTION;
            case "riptide" -> net.minecraft.world.item.enchantment.Enchantments.RIPTIDE;
            default -> throw new IllegalArgumentException(id);
        };
        //?} else {
        /*net.minecraft.world.item.enchantment.Enchantment e = switch (id) {
            case "depth_strider" -> net.minecraft.world.item.enchantment.Enchantments.DEPTH_STRIDER;
            case "soul_speed" -> net.minecraft.world.item.enchantment.Enchantments.SOUL_SPEED;
            case "swift_sneak" -> null;
            case "feather_falling" -> net.minecraft.world.item.enchantment.Enchantments.FALL_PROTECTION;
            case "protection" -> net.minecraft.world.item.enchantment.Enchantments.ALL_DAMAGE_PROTECTION;
            case "riptide" -> net.minecraft.world.item.enchantment.Enchantments.RIPTIDE;
            default -> throw new IllegalArgumentException(id);
        };
        *///?}
        //? if >=1.21.2 {
        /*return net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(
                p.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(key), stack);
        *///?} elif >=1.21 {
        /*return net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(
                p.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getHolderOrThrow(key), stack);
        *///?} else {
        return e == null ? 0 : net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(e, stack);
        //?}
    }

    /** The player may fly (creative, spectator): then hunger never stops a sprint. */
    static boolean mayFly(LocalPlayer p) {
        //? if >=1.17 {
        return p.getAbilities().mayfly;
        //?} else {
        /*return p.abilities.mayfly;
        *///?}
    }

    /** The player flies (creative or spectator flight) or glides with an elytra. */
    static boolean flying(LocalPlayer p) {
        //? if >=1.17 {
        return p.getAbilities().flying || p.isFallFlying();
        //?} else {
        /*return p.abilities.flying || p.isFallFlying();
        *///?}
    }

    /**
     * The player wears something to glide with: an elytra that isn't about to break, or from 1.21.2 any item with the
     * glider component in the slot it's worn in (LivingEntity.canGlide, without its ground and levitation checks).
     */
    static boolean canGlide(LocalPlayer p) {
        //? if >=1.21.2 {
        /*for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values())
            if (net.minecraft.world.entity.LivingEntity.canGlideUsing(p.getItemBySlot(slot), slot)) return true;
        return false;
        *///?} else {
        net.minecraft.world.item.ItemStack chest = p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        return chest.getItem() == net.minecraft.world.item.Items.ELYTRA && net.minecraft.world.item.ElytraItem.isFlyEnabled(chest);
        //?}
    }

    /** A firework rocket within 2 blocks of the player's eyes: one they fired that boosts them now. */
    static boolean rocketNear(Minecraft mc, LocalPlayer p) {
        if (mc.level == null) return false;
        net.minecraft.world.phys.AABB around = new net.minecraft.world.phys.AABB(p.getX() - 2, p.getEyeY() - 2, p.getZ() - 2,
                p.getX() + 2, p.getEyeY() + 2, p.getZ() + 2);
        return !mc.level.getEntitiesOfClass(net.minecraft.world.entity.projectile.FireworkRocketEntity.class, around).isEmpty();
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

    /** The way the camera faces (yaw), which in freecam isn't the player's. */
    static float cameraYaw(Minecraft mc) {
        //? if >=1.21.11 {
        /*return mc.gameRenderer.getMainCamera().yRot();
        *///?} else {
        return mc.gameRenderer.getMainCamera().getYRot();
        //?}
    }

    /** How many boss bars show at the top centre. */
    static int bossBars(Minecraft mc) {
        return ((io.github.svgbml.minepather.mixin.BossOverlayAccessor) mc.gui.getBossOverlay()).minepather$events().size();
    }

    /**
     * Sends {@code command} (without its slash) to the server as if typed in chat: 1.19.4 and later have the packet
     * listener's sendCommand, 1.19.2 the player's commandUnsigned (a command with no message argument, such as /tp),
     * and before 1.19 a command is a chat line that starts with a slash.
     */
    static void runCommand(Minecraft mc, String command) {
        //? if >=1.19.4 {
        mc.player.connection.sendCommand(command);
        //?} elif >=1.19 {
        /*mc.player.commandUnsigned(command);
        *///?} else {
        /*mc.player.chat("/" + command);
        *///?}
    }

    /** The item's id without "minecraft:" (a mod's keeps its own namespace), like bread or wind_charge. */
    static String itemId(net.minecraft.world.item.ItemStack stack) {
        //? if >=1.19.3 {
        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        //?} else {
        /*String id = net.minecraft.core.Registry.ITEM.getKey(stack.getItem()).toString();
        *///?}
        return id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
    }

    /**
     * What a loaded crossbow holds: {projectiles, 1 for a firework else 0, the firework's flight duration}, or null when
     * it isn't loaded. Multishot loads three. Up to 1.20.4 the "ChargedProjectiles" tag (CrossbowItem.getChargedProjectiles)
     * and the rocket's "Fireworks" "Flight" byte; from 1.20.5 the charged_projectiles and fireworks components.
     */
    static int[] crossbowLoad(net.minecraft.world.item.ItemStack stack) {
        if (stack.isEmpty() || !net.minecraft.world.item.CrossbowItem.isCharged(stack)) return null;
        //? if >=1.20.5 {
        /*var load = stack.get(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES);
        if (load == null || load.isEmpty()) return null;
        java.util.List<net.minecraft.world.item.ItemStack> items = load.getItems();
        net.minecraft.world.item.ItemStack first = items.get(0);
        if (!itemId(first).equals("firework_rocket")) return new int[]{items.size(), 0, 0};
        var fw = first.get(net.minecraft.core.component.DataComponents.FIREWORKS);
        return new int[]{items.size(), 1, fw == null ? 0 : fw.flightDuration()};
        *///?} else {
        net.minecraft.nbt.CompoundTag tag = stack.getTag();
        if (tag == null) return null;
        net.minecraft.nbt.ListTag list = tag.getList("ChargedProjectiles", 10);
        if (list.size() == 0) return null;
        net.minecraft.world.item.ItemStack first = net.minecraft.world.item.ItemStack.of(list.getCompound(0));
        if (!itemId(first).equals("firework_rocket")) return new int[]{list.size(), 0, 0};
        net.minecraft.nbt.CompoundTag fw = first.getTagElement("Fireworks");
        return new int[]{list.size(), 1, fw == null ? 0 : fw.getByte("Flight")};
        //?}
    }


    /** The player may run cheat commands such as /tp (permission level 2: cheats on, or an operator). */
    static boolean mayCheat(LocalPlayer p) {
        //? if >=1.21.11 {
        /*return p.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);
        *///?} else {
        return p.hasPermissions(2);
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

    /** Whether st is a light block (from 1.17; there are none before). */
    static boolean isLight(net.minecraft.world.level.block.state.BlockState st) {
        //? if >=1.17 {
        return st.getBlock() == net.minecraft.world.level.block.Blocks.LIGHT;
        //?} else {
        /*return false;
        *///?}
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

    /** A player's skin: its texture (its type differs between versions, so it is passed on unnamed) and slim arms. */
    record Skin(Object texture, boolean slim) {
    }

    /** The skin player p shows. */
    static Skin skin(net.minecraft.client.player.AbstractClientPlayer p) {
        //? if >=1.21.9 {
        /*var s = p.getSkin();
        return new Skin(s.body().texturePath(), s.model() == net.minecraft.world.entity.player.PlayerModelType.SLIM);
        *///?} elif >=1.20.2 {
        /*var s = p.getSkin();
        return new Skin(s.texture(), s.model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM);
        *///?} else {
        return new Skin(p.getSkinTextureLocation(), "slim".equals(p.getModelName()));
        //?}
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

    /**
     * Whether a profile is a real player and not something a server dresses up as one: NPCs, and the made-up entries
     * some servers fill the tab list with (names like "bnliorukvp4c2kpe"). A real account's id is a version 4 UUID
     * (version 3 on an offline-mode server); NPCs mostly get version 2. The name must also be one an account can have.
     */
    static boolean realPlayer(java.util.UUID id, String name) {
        if (id == null || name == null || !name.matches("[A-Za-z0-9_]{3,16}")) return false;
        int v = id.version();
        return v == 4 || v == 3;
    }

    /**
     * The other players online, by name: the server's tab list (only the entries it shows there) and the players the
     * client sees, without NPCs and made-up entries (see {@link #realPlayer}).
     */
    static java.util.Set<String> otherPlayers(Minecraft mc) {
        java.util.Set<String> names = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        if (mc.getConnection() != null) {
            //? if >=1.19.4 {
            var infos = mc.getConnection().getListedOnlinePlayers();
            //?} else {
            /*var infos = mc.getConnection().getOnlinePlayers();
            *///?}
            for (var info : infos) {
                var p = info.getProfile();
                //? if >=1.21.9 {
                /*java.util.UUID id = p.id();
                *///?} else {
                java.util.UUID id = p.getId();
                //?}
                if (realPlayer(id, profileName(p))) names.add(profileName(p));
            }
        }
        if (mc.level != null)
            for (var p : mc.level.players())
                if (realPlayer(p.getUUID(), p.getName().getString())) names.add(p.getName().getString());
        if (mc.player != null) names.remove(mc.player.getName().getString());
        return names;
    }

    /** The width of the screen in GUI pixels. */
    static int guiWidth(Minecraft mc) {
        return mc.getWindow().getGuiScaledWidth();
    }

    /** Whether a chunk section holds only air (null, as 1.16 and 1.17 keep empty sections, counts too). */
    static boolean onlyAir(net.minecraft.world.level.chunk.LevelChunkSection s) {
        //? if >=1.18 {
        return s == null || s.hasOnlyAir();
        //?} else {
        /*return net.minecraft.world.level.chunk.LevelChunkSection.isEmpty(s);
        *///?}
    }
}
