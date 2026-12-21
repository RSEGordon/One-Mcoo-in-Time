package dev.mcoo.time.mixin;

import dev.mcoo.time.Viewfinder;
import net.irisshaders.iris.pathways.HandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Both Iris hand passes consult this before dispatching vanilla or Punchy renderers. */
@Mixin(value=HandRenderer.class,remap=false)
abstract class IrisHands {
    @Inject(method="canRender",at=@At("HEAD"),cancellable=true)
    private void time$hide(CallbackInfoReturnable<Boolean> result){
        if(Viewfinder.active()!=null)result.setReturnValue(false);
    }
}
