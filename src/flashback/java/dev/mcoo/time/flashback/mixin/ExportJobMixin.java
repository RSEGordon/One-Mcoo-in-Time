package dev.mcoo.time.flashback.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.moulberry.flashback.exporting.ExportJob;
import com.moulberry.flashback.exporting.ExportSettings;
import dev.mcoo.time.ReplayLog;
import dev.mcoo.time.flashback.LogExport;
import dev.mcoo.time.flashback.LensSampler;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=ExportJob.class,remap=false)
abstract class ExportJobMixin {
    @Shadow @Final private ExportSettings settings;
    @Shadow private int writtenFrames;
    @Shadow public int progressOutOf;
    @WrapMethod(method="run")
    private void omt$run(Operation<Void> original){
        LensSampler.startExport();
        boolean log=LogExport.begin(settings),done=false;
        try{original.call();done=true;}
        finally{
            if(log)ReplayLog.finish(done && writtenFrames==progressOutOf,writtenFrames,
                    settings.recordAudio() && !settings.container().isImageSequence()?settings.output():null);
        }
    }
    // Flashback 0.43.6: render calls 0/1 are dummy frames and cubemap faces. 2 is the actual perspective frame.
    @Inject(method="doExport",at=@At(value="INVOKE",ordinal=2,target="Lcom/moulberry/flashback/exporting/ExportJob;render(Lcom/mojang/blaze3d/pipeline/RenderTarget;Lnet/minecraft/client/DeltaTracker$Timer;)V"))
    private void omt$arm(CallbackInfo ci){ReplayLog.arm();}
    @Inject(method="finishFrameNormal",at=@At("HEAD"))
    private void omt$submit(CallbackInfoReturnable<Boolean> cir){ReplayLog.commit();LensSampler.nextFrame();}
}
