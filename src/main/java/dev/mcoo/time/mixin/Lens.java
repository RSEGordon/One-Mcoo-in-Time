package dev.mcoo.time.mixin;

import dev.mcoo.time.Viewfinder;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
abstract class Lens {
    @Inject(method = "calculateFov", at = @At("HEAD"), cancellable = true)
    private void time$zoom(float partial, CallbackInfoReturnable<Float> result) {
        Viewfinder view = Viewfinder.active();
        if (view != null) result.setReturnValue(view.verticalFov());
    }

    @ModifyArg(method = "setRotation", index = 2, at = @At(value = "INVOKE",
            target = "Lorg/joml/Quaternionf;rotationYXZ(FFF)Lorg/joml/Quaternionf;"))
    private float time$roll(float original) {
        Viewfinder view = Viewfinder.active();
        return view == null ? original : view.rollRadians();
    }
}
