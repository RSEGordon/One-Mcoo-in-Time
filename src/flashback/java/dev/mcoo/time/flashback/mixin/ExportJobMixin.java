package dev.mcoo.time.flashback.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.exporting.ExportJob;
import com.moulberry.flashback.exporting.ExportSettings;
import com.moulberry.flashback.ext.WindowExt;
import dev.mcoo.time.ReplayLog;
import dev.mcoo.time.ReplayStarTrails;
import dev.mcoo.time.flashback.LogExport;
import dev.mcoo.time.flashback.LensSampler;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=ExportJob.class,remap=false)
abstract class ExportJobMixin implements LensSampler.ScreenshotJob {
    @Unique private LensSampler.Still omt$still;
    @Override public void omt$setLens(LensSampler.Still lens){omt$still=lens;}
    @Override public LensSampler.Still omt$lens(){return omt$still;}
    @Shadow @Final private ExportSettings settings;
    @Shadow private int writtenFrames;
    @Shadow public int progressOutOf;
    @WrapMethod(method="run")
    private void omt$run(Operation<Void> original){
        LensSampler.startExport();
        boolean log=false,done=false;
        try{
            log=LogExport.begin(settings);
            dev.mcoo.time.flashback.ExportScope.running=true;
            original.call();done=true;
        }
        finally{
            dev.mcoo.time.flashback.ExportScope.running=false;
            ReplayStarTrails.finish();
            if(log)ReplayLog.finish(done && writtenFrames==progressOutOf,writtenFrames,
                    settings.recordAudio() && !settings.container().isImageSequence()?settings.output():null);
        }
    }
    // Flashback temporarily disables its override while presenting progress. A GLFW resize
    // there clears the cached size. Restore it before camera update and WindowRenderState
    // extraction so all passes (including SSAA and depth copies) agree on this frame.
    @Inject(method="render",at=@At("HEAD"))
    private static void omt$restoreExportSize(CallbackInfo ci){
        var job=Flashback.EXPORT_JOB;
        if(job==null || !job.shouldChangeFramebufferSize())return;
        var window=Minecraft.getInstance().getWindow();
        if(window.getWidth()!=job.getWidth() || window.getHeight()!=job.getHeight())
            ((WindowExt)(Object)window).flashback$updateScaledFramebuffer(false);
    }
    // Flashback 0.43.6: render calls 0/1 are dummy frames and cubemap faces. 2 is the actual perspective frame.
    @Inject(method="doExport",at=@At(value="INVOKE",ordinal=2,target="Lcom/moulberry/flashback/exporting/ExportJob;render(Lcom/mojang/blaze3d/pipeline/RenderTarget;Lnet/minecraft/client/DeltaTracker$Timer;)V"))
    private void omt$arm(CallbackInfo ci){ReplayLog.arm();ReplayStarTrails.arm(progressOutOf);}
    @Inject(method="finishFrameNormal",at=@At("HEAD"))
    private void omt$submit(CallbackInfoReturnable<Boolean> cir){ReplayStarTrails.commit();ReplayLog.commit();LensSampler.nextFrame();}
}
