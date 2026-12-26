package dev.mcoo.time.flashback.mixin;

import dev.mcoo.time.McooReplayState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Apply the lens to lit pixels before Vector3's optional screen effects. */
@Pseudo
@Mixin(targets="ml.mypals.vectorthree.mc.vfx.ScreenVFXRenderer", remap=false)
abstract class Vector3LightingMixin {
    @Inject(method="renderEffects",at=@At(value="INVOKE",
            target="Lml/mypals/vectorthree/mc/vfx/ScreenVFXRenderer;render()V"))
    private static void omt$finishOptics(CallbackInfo ci){
        McooReplayState.finishLights();
    }
}
