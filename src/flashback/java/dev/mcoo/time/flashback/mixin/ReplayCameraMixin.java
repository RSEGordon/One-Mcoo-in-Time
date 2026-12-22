package dev.mcoo.time.flashback.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mcoo.time.flashback.LensSampler;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Camera.class)
abstract class ReplayCameraMixin {
    @ModifyExpressionValue(method="update",at=@At(value="INVOKE",target="Lnet/minecraft/client/Camera;calculateFov(F)F"))
    private float omt$sampleLens(float original){return LensSampler.fov(original);}
}
