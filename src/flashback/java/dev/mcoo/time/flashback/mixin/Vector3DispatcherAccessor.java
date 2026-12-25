package dev.mcoo.time.flashback.mixin;

import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(FeatureRenderDispatcher.class)
public interface Vector3DispatcherAccessor {
    @Accessor("preparedFrame")
    FeatureRenderDispatcher.PreparedFrame omt$preparedFrame();
}
