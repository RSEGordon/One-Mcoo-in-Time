package lab;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=dev.mcoo.time.Capture.class,remap=false)
abstract class ChartRead {
    @Inject(method="beforeToneMap",at=@At("HEAD"))
    private static void lab$read(int mode,int count,int type,long offset,CallbackInfo ci){
        dev.mcoo.time.InputChart.read(mode,count,type,offset);
    }
}
