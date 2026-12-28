package dev.mcoo.time.flashback.mixin;

import dev.mcoo.time.ReplayStarTrails;
import net.irisshaders.iris.gl.state.FogMode;
import net.irisshaders.iris.gl.uniform.DynamicUniformHolder;
import net.irisshaders.iris.gl.uniform.FloatSupplier;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.irisshaders.iris.uniforms.CommonUniforms;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import static net.irisshaders.iris.gl.uniform.UniformUpdateFrequency.PER_FRAME;

@Mixin(value=CommonUniforms.class,remap=false)
abstract class SkyUniformsMixin {
    @Inject(method="addDynamicUniforms",at=@At("RETURN"))
    private static void omt$sky(DynamicUniformHolder uniforms,FogMode fog,CallbackInfo ci){
        uniforms.uniform4f(PER_FRAME,"omtStarOrbit",()->{
            var state=CapturedRenderingState.INSTANCE;
            return ReplayStarTrails.orbit(state.getGbufferProjection(),state.getGbufferModelView());
        });
        uniforms.uniform1f(PER_FRAME,"omtStarMesh",(FloatSupplier)()->ReplayStarTrails.drawMesh()?1:0);
        uniforms.uniform1f(PER_FRAME,"omtStarWorld",(FloatSupplier)ReplayStarTrails::worldMode);
        uniforms.uniform1f(PER_FRAME,"omtStarSoftness",(FloatSupplier)ReplayStarTrails::softness);
    }
}
