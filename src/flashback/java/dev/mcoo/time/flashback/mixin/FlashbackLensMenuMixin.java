package dev.mcoo.time.flashback.mixin;

import com.moulberry.flashback.editor.ui.windows.MainMenuBar;
import dev.mcoo.time.flashback.LensWindow;
import imgui.moulberry90.ImGui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Flashback 0.43.6 has no Window menu of its own. Only used without Vector3. */
@Mixin(value=MainMenuBar.class,remap=false)
abstract class FlashbackLensMenuMixin {
    @Inject(method="renderInner",at=@At(value="CONSTANT",args="stringValue=flashback.player_list"))
    private static void omt$windowMenu(CallbackInfo ci){
        if(ImGui.beginMenu("窗口")){
            try{LensWindow.menuItem();}finally{ImGui.endMenu();}
        }
    }
}
