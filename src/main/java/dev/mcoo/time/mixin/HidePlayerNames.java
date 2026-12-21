package dev.mcoo.time.mixin;

import dev.mcoo.time.Viewfinder;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Player labels are world geometry, so hiding the HUD alone leaves them in photos. */
@Mixin(AvatarRenderer.class)
abstract class HidePlayerNames {
    @Inject(method="submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at=@At("HEAD"),cancellable=true)
    private void time$hidePlayerName(CallbackInfo ci){
        if(Viewfinder.active()!=null)ci.cancel();
    }
}
