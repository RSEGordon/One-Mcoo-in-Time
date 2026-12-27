package dev.mcoo.time.mixin;

import dev.hiore.components.IconKey;
import dev.hiore.components.scene.ToolHubScene;
import dev.mcoo.time.CameraHub;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** HiOre 26.70.90 passes null for every hub glyph, even for a registered screen. */
@Mixin(value = ToolHubScene.Tool.class, remap = false)
abstract class HubIcon {
    @Shadow public abstract String id();

    @Inject(method = "icon", at = @At("RETURN"), cancellable = true, require = 0)
    private void time$icon(CallbackInfoReturnable<IconKey> result) {
        if (result.getReturnValue() == null && CameraHub.ID.equals(id())) result.setReturnValue(CameraHub.MARK);
    }
}
