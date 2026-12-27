package dev.mcoo.time.flashback.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.mcoo.time.ReplayOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets="ml.mypals.exit.impl.Gpu",remap=false)
abstract class Vector3OverlayAlphaMixin {
    @ModifyArg(method="draw",at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/systems/RenderPass;setPipeline(Lcom/mojang/blaze3d/pipeline/RenderPipeline;)V"),index=0,require=0)
    private static RenderPipeline omt$alpha(RenderPipeline pipeline,@Local(argsOnly=true) RenderTarget target){
        return ReplayOverlay.pipeline(pipeline,target);
    }
}
