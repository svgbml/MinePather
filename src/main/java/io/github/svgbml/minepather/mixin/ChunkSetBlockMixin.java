package io.github.svgbml.minepather.mixin;

import io.github.svgbml.minepather.SnapshotCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Tells SnapshotCache that a block of a client chunk is about to change, so the section it keeps is read again. Every
 * block change on the client ends here: a single block update, a section update packet, the client's own guesses.
 * The integrated server's chunks are left alone.
 */
@Mixin(LevelChunk.class)
public abstract class ChunkSetBlockMixin {
    //? if >=1.21.5 {
    /*@Inject(method = "setBlockState", at = @At("HEAD"))
    private void minepather$setBlock(BlockPos pos, BlockState state, int flags, CallbackInfoReturnable<BlockState> cir) {
        minepather$dirty(pos);
    }
    *///?} else {
    @Inject(method = "setBlockState", at = @At("HEAD"))
    private void minepather$setBlock(BlockPos pos, BlockState state, boolean moved, CallbackInfoReturnable<BlockState> cir) {
        minepather$dirty(pos);
    }
    //?}

    private void minepather$dirty(BlockPos pos) {
        if (((LevelChunk) (Object) this).getLevel() instanceof ClientLevel cl)
            SnapshotCache.dirty(cl, pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
    }
}
