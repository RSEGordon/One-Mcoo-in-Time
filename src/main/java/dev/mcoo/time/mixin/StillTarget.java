package dev.mcoo.time.mixin;

import dev.mcoo.time.Capture;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.WindowRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Let vanilla resize and restore its targets; never change the desktop window or GUI scale. */
@Mixin(GameRenderer.class)
abstract class StillTarget {
    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="renderLevel",at=@At(value="FIELD",target="Lnet/minecraft/client/renderer/state/level/CameraRenderState;projectionMatrix:Lorg/joml/Matrix4f;"))
    private org.joml.Matrix4f time$projection(org.joml.Matrix4f matrix) {return Capture.projection(matrix);}
    @Redirect(method="render",at=@At(value="FIELD",target="Lnet/minecraft/client/renderer/state/WindowRenderState;width:I"))
    private int time$width(WindowRenderState window) {return Capture.renderSize(window.width,window.height,true);}
    @Redirect(method="render",at=@At(value="FIELD",target="Lnet/minecraft/client/renderer/state/WindowRenderState;height:I"))
    private int time$height(WindowRenderState window) {return Capture.renderSize(window.width,window.height,false);}
}
