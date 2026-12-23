package dev.mcoo.time.flashback.mixin;

import com.moulberry.flashback.editor.ui.ReplayUI;
import dev.mcoo.time.flashback.FocusPicker;
import dev.mcoo.time.flashback.LensWindow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=ReplayUI.class,remap=false)
abstract class FocusClickMixin {
    @Inject(method="drawOverlayInternal",at=@At(value="INVOKE",target="Lcom/moulberry/flashback/editor/ui/windows/TimelineWindow;render()V"))
    private static void omt$lensWindow(CallbackInfo ci){FocusPicker.finish();LensWindow.draw();}
    @Inject(method="handleBasicInputs",at=@At("HEAD"),cancellable=true)
    private static void omt$pick(CallbackInfo ci){if(FocusPicker.handleClick())ci.cancel();}
}
