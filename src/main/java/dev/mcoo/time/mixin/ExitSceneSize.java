package dev.mcoo.time.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mcoo.time.Viewfinder;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** EXIT copies depth from the actual target. A still tile can be smaller than the window. */
@Pseudo
@Mixin(targets="ml.mypals.exit.impl.SceneSize",remap=false)
abstract class ExitSceneSize {
    // Replace only the window baseline, including the stretch check. Keep EXIT's
    // own Super Resolution overrides and shader scale detection intact.
    @ModifyExpressionValue(method={"width()I","mergeStretched()Z"},require=0,
            at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/platform/Window;getWidth()I"))
    private static int omt$width(int window){
        return Viewfinder.active()==null?window:Minecraft.getInstance().gameRenderer.mainRenderTarget().width;
    }
    @ModifyExpressionValue(method={"height()I","mergeStretched()Z"},require=0,
            at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/platform/Window;getHeight()I"))
    private static int omt$height(int window){
        return Viewfinder.active()==null?window:Minecraft.getInstance().gameRenderer.mainRenderTarget().height;
    }
}
