package dev.mcoo.time.flashback.mixin;

import com.moulberry.flashback.editor.ui.windows.VisualsWindow;
import dev.mcoo.time.flashback.LensPanel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=VisualsWindow.class,remap=false)
abstract class VisualsMixin {
    @Inject(method="render",at=@At(value="INVOKE",target="Lcom/moulberry/flashback/editor/ui/ImGuiHelper;separatorWithText(Ljava/lang/String;)V",ordinal=0))
    private static void omt$properties(CallbackInfo ci){LensPanel.draw();}
}
