package dev.mcoo.time.flashback.mixin;

import dev.mcoo.time.flashback.LensWindow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vector3 draws this item inside its Window menu, just before the separator. */
@Pseudo
@Mixin(targets="ml.mypals.vectorthree.fb.camera.CameraPreview",remap=false)
abstract class Vector3LensMenuMixin {
    @Inject(method="renderMenuItem()V",at=@At("RETURN"),require=0)
    private static void omt$afterCameraPreview(CallbackInfo ci){LensWindow.menuItem();}
}
