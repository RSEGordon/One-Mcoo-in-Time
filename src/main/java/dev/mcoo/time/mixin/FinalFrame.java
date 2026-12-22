package dev.mcoo.time.mixin;

import dev.mcoo.time.Capture;
import dev.mcoo.time.Viewfinder;
import dev.mcoo.time.FrameInput;
import com.mojang.blaze3d.opengl.GlTexture;
import net.irisshaders.iris.targets.RenderTargets;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = IrisRenderingPipeline.class, remap = false)
abstract class FinalFrame {
    @Shadow @Final private RenderTargets renderTargets;
    @Inject(method = "finalizeLevelRendering", at = @At("HEAD"))
    private void time$beginOptics(CallbackInfo ci) {
        var view = Viewfinder.active();
        if (view != null) view.beginOptics();
    }
    @Inject(method = "finalizeLevelRendering", at = @At("RETURN"))
    private void time$finish(CallbackInfo ci) {
        var view = Viewfinder.active();
        try {
            if(view==null && dev.mcoo.time.McooReplayState.current()==null)return;
            var input=new FrameInput(renderTargets.getDepthTextureNoTranslucents() instanceof GlTexture tex?tex.glId():0,
                    net.irisshaders.iris.uniforms.CapturedRenderingState.INSTANCE.getGbufferProjection(),false);
            if(view==null){dev.mcoo.time.McooReplayState.render(input);return;}
            view.focusFrame();
            Capture.expose(view,input);
            view.preview(input);
            Capture.finish();
            view.assist(input);
        } finally { Capture.releaseBase(); }
    }
}
