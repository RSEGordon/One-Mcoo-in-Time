package dev.mcoo.time.mixin;

import dev.mcoo.time.Viewfinder;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Hud.class, ToastManager.class})
abstract class HideHud {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void time$hide(CallbackInfo ci) {
        if (Viewfinder.active() != null && !dev.mcoo.time.RideRecorder.running()) ci.cancel();
    }
}
