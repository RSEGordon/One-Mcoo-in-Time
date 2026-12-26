package dev.mcoo.time.flashback.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mcoo.time.flashback.LensSampler;
import dev.mcoo.time.McooReplayState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Camera.class)
abstract class ReplayCameraMixin {
    // Shift the actual frustum, so depth, Iris and screen lights share the same projection.
    private static Matrix4f omt$shift(Matrix4f matrix,boolean culling){
        var state=McooReplayState.current();
        if(state==null || !state.canShift())return matrix;
        var m=state.movements();
        if(m.shiftX()==0 && m.shiftY()==0)return matrix;
        double aspect=Math.abs(matrix.m11()/matrix.m00());
        if(!Double.isFinite(aspect) || aspect<=0)return matrix;
        double scale=2.0/state.sensorWidth(aspect);
        // The safety frustum can be wider than the lens. Offset its centre by
        // the same angle as the image, even for shifts over half a frame.
        if(culling)scale*=Math.abs(matrix.m11())*Math.tan(Math.toRadians(state.verticalFov(aspect))*.5);
        return matrix.translateLocal((float)(-scale*m.shiftX()),(float)(-scale*m.shiftY()*aspect),0);
    }
    @Inject(method="extractRenderState",at=@At("RETURN"))
    private void omt$projection(CameraRenderState state,float partial,CallbackInfo ci){
        omt$shift(state.projectionMatrix,false);
    }
    @ModifyExpressionValue(method="update",at=@At(value="INVOKE",target="Lnet/minecraft/client/Camera;createProjectionMatrixForCulling()Lorg/joml/Matrix4f;"))
    private Matrix4f omt$frustum(Matrix4f projection){return omt$shift(projection,true);}

    @ModifyExpressionValue(method="update",at=@At(value="INVOKE",target="Lnet/minecraft/client/Camera;calculateFov(F)F"))
    private float omt$sampleLens(float original){return LensSampler.fov(original);}
}
