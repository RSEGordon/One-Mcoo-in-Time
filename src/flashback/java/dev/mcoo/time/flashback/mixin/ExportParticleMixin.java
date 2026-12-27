package dev.mcoo.time.flashback.mixin;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="fun.qu_an.minecraft.asyncparticles.client.config.ConfigHelper",remap=false)
abstract class ExportParticleMixin {
    @Inject(method="isAsyncParticleTick()Z",at=@At("HEAD"),cancellable=true,require=0)
    private static void omt$sync(CallbackInfoReturnable<Boolean> cir){
        if(dev.mcoo.time.flashback.ExportScope.running)cir.setReturnValue(false);
    }
}
