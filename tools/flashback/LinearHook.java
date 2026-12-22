package lab;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=dev.mcoo.time.Capture.class,remap=false)
abstract class LinearHook {
    @Inject(method="beforeToneMap",at=@At("HEAD"))
    private static void lab$probe(int mode,int count,int type,long offset,CallbackInfo ci){
        dev.mcoo.time.LinearProbe.check(mode,count,type,offset);
    }
    @Inject(method="beforeToneMap",at=@At("RETURN"))
    private static void lab$exposure(int mode,int count,int type,long offset,CallbackInfo ci){
        dev.mcoo.time.LinearProbe.verifyGain();
    }
}
