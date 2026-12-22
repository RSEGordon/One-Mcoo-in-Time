package dev.mcoo.time.mixin;

import dev.mcoo.time.Capture;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.WindowRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import dev.mcoo.time.Viewfinder;
import dev.mcoo.time.FrameInput;

/** Let vanilla resize and restore its targets; never change the desktop window or GUI scale. */
@Mixin(GameRenderer.class)
abstract class StillTarget {
    @Inject(method="renderLevel",at=@At("HEAD"))
    private void time$clearDepth(CallbackInfo ci){dev.mcoo.time.DistantDepth.clear();}
    @Inject(method="renderItemInHand",at=@At("HEAD"),cancellable=true)
    private void time$hideHand(CallbackInfo ci){
        if(Viewfinder.active()!=null)ci.cancel();
    }
    @Inject(method="renderLevel",at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/systems/CommandEncoder;clearDepthTexture(Lcom/mojang/blaze3d/textures/GpuTexture;D)V"))
    private void time$baseFrame(CallbackInfo ci){
        var v=Viewfinder.active();
        if(Capture.shaders())return;
        if(v==null){
            if(dev.mcoo.time.McooReplayState.current()!=null)dev.mcoo.time.McooReplayState.render(FrameInput.vanillaFrame());
            return;
        }
        var input=FrameInput.vanillaFrame();
        v.beginOptics();v.focusFrame();v.preview(input);Capture.finish();v.assist(input);
    }
    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="renderLevel",at=@At(value="FIELD",target="Lnet/minecraft/client/renderer/state/level/CameraRenderState;projectionMatrix:Lorg/joml/Matrix4f;"))
    private org.joml.Matrix4f time$projection(org.joml.Matrix4f matrix) {return Capture.projection(matrix);}
    @Redirect(method="render",at=@At(value="FIELD",target="Lnet/minecraft/client/renderer/state/WindowRenderState;width:I"))
    private int time$width(WindowRenderState window) {return Capture.renderSize(window.width,window.height,true);}
    @Redirect(method="render",at=@At(value="FIELD",target="Lnet/minecraft/client/renderer/state/WindowRenderState;height:I"))
    private int time$height(WindowRenderState window) {return Capture.renderSize(window.width,window.height,false);}
}
