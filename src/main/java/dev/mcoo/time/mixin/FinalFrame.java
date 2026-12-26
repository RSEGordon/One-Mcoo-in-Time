package dev.mcoo.time.mixin;

import dev.mcoo.time.Capture;
import dev.mcoo.time.Viewfinder;
import dev.mcoo.time.FrameInput;
import com.mojang.blaze3d.opengl.GlTexture;
import net.irisshaders.iris.targets.RenderTargets;
import net.irisshaders.iris.pipeline.CompositeRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = IrisRenderingPipeline.class, remap = false)
abstract class FinalFrame {
    @Shadow @Final private RenderTargets renderTargets;
    /** Composite passes ping-pong colortex buffers. The final sampler reads the
     * alternate side for targets flipped by the last composite stage. */
    @Shadow @Final private CompositeRenderer compositeRenderer;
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
            int material=0;
            if(renderTargets.getRenderTargetCount()>6 && renderTargets.get(6)!=null) {
                var target=renderTargets.get(6);
                boolean readsAlt=compositeRenderer.getFlippedAtLeastOnceFinal().contains(6);
                material=readsAlt?target.getAltTexture():target.getMainTexture();
            }
            var input=new FrameInput(renderTargets.getDepthTextureNoTranslucents() instanceof GlTexture tex?tex.glId():0,
                    net.irisshaders.iris.uniforms.CapturedRenderingState.INSTANCE.getGbufferProjection(),false,material);
            if(view==null){dev.mcoo.time.McooReplayState.finishIris(input);return;}
            view.focusFrame();
            Capture.expose(view,input);
            view.preview(input);
            Capture.finish();
            view.assist(input);
        } finally { Capture.releaseBase(); }
    }
}
