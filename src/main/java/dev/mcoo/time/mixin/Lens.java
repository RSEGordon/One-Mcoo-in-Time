package dev.mcoo.time.mixin;

import dev.mcoo.time.Viewfinder;
import dev.mcoo.time.CameraRig;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
abstract class Lens {
    @Inject(method = "calculateFov", at = @At("HEAD"), cancellable = true)
    private void time$zoom(float partial, CallbackInfoReturnable<Float> result) {
        Viewfinder view = Viewfinder.active();
        if (view != null) result.setReturnValue(view.verticalFov());
    }

    @Shadow @Final private Vector3f forwards, up, left;
    @Shadow private int matrixPropertiesDirty;
    @Shadow protected abstract void setPosition(double x, double y, double z);
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    // Vanilla is still at the interpolated eye here. Let getMaxZoom run its
    // eight collision rays along the new direction before it moves the camera.
    @Inject(method = "alignWithEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"))
    private void time$selfieOrbit(float partial, CallbackInfo ci) {
        var orbit = CameraRig.selfieOrbit((Camera) (Object) this);
        if (orbit != null) setRotation(orbit.yaw(), orbit.pitch());
    }

    // Apply local adjustments after Fly/Jagger alignment, before the culling matrix is built.
    @Inject(method = "update", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/Camera;alignWithEntity(F)V"))
    private void time$rig(CallbackInfo ci) {
        Viewfinder view = Viewfinder.active();
        if (view == null) return;
        Camera cam = (Camera) (Object) this;
        var position = view.applyRig(cam);
        setPosition(position.x, position.y, position.z);
        cam.rotation().transform(forwards.set(0, 0, -1));
        cam.rotation().transform(up.set(0, 1, 0));
        cam.rotation().transform(left.set(-1, 0, 0));
        matrixPropertiesDirty = -1;
    }
}
