package dev.mcoo.time.flashback.mixin;

import com.moulberry.flashback.editor.ui.windows.StartExportWindow;
import com.moulberry.flashback.exporting.ExportSettings;
import dev.mcoo.time.flashback.LogExport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=StartExportWindow.class,remap=false)
abstract class ExportOptionsMixin {
    @Inject(method="renderVideoOptions",at=@At("RETURN"))
    private static void omt$log(CallbackInfo ci){LogExport.draw();}
    @Inject(method="lambda$createExportSettings$0",at=@At("RETURN"))
    private static void omt$job(CallbackInfoReturnable<ExportSettings> cir){LogExport.remember(cir.getReturnValue());}
}
