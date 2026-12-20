package dev.mcoo.time.mixin;

import dev.mcoo.time.Capture;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = IrisRenderingPipeline.class, remap = false)
abstract class FinalFrame {
    @Inject(method = "finalizeLevelRendering", at = @At("RETURN"))
    private void time$finish(CallbackInfo ci) {
        Capture.finish();
    }
}
