package dev.mcoo.time.mixin;

import dev.mcoo.time.Viewfinder;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Litematica Pass sizes its depth copy from the window, which need not match a still tile. */
@Pseudo
@Mixin(targets="ml.mypals.litematicapass.render.SceneSize",remap=false)
abstract class SchematicSize {
    @Inject(method="width()I",at=@At("RETURN"),cancellable=true,require=0)
    private static void time$width(CallbackInfoReturnable<Integer> result){
        if(Viewfinder.active()!=null)result.setReturnValue(Minecraft.getInstance().gameRenderer.mainRenderTarget().width);
    }
    @Inject(method="height()I",at=@At("RETURN"),cancellable=true,require=0)
    private static void time$height(CallbackInfoReturnable<Integer> result){
        if(Viewfinder.active()!=null)result.setReturnValue(Minecraft.getInstance().gameRenderer.mainRenderTarget().height);
    }
}
