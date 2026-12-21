package dev.mcoo.time.mixin;

import dev.mcoo.time.DistantDepth;
import dev.mcoo.time.Viewfinder;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="me.cortex.voxy.client.core.AbstractRenderPipeline",remap=false)
abstract class DistantTerrain {
    @Inject(method="runPipeline(Lme/cortex/voxy/client/core/rendering/Viewport;IIII)V",at=@At("RETURN"),require=0)
    private void time$depth(@Coerce Object viewport,int depth,int color,int width,int height,CallbackInfo ci){
        if(Viewfinder.active()!=null)DistantDepth.capture(this,viewport);
    }
}
