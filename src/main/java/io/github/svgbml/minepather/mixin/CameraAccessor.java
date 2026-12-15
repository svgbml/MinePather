package io.github.svgbml.minepather.mixin;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The camera's entity and third-person flag, for FreecamBodyMixin. */
@Mixin(Camera.class)
public interface CameraAccessor {
    @Accessor("entity")
    void minepather$setEntity(Entity entity);

    @Accessor("detached")
    void minepather$setDetached(boolean detached);
}
