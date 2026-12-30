package dev.mcoo.time.flashback.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.moulberry.flashback.configuration.FlashbackConfigV1;
import com.moulberry.flashback.editor.ui.windows.ExportScreenshotWindow;
import com.moulberry.flashback.exporting.ExportJob;
import com.moulberry.flashback.state.EditorState;
import dev.mcoo.time.flashback.LensSampler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value=ExportScreenshotWindow.class,remap=false)
abstract class ExportScreenshotMixin {
    @ModifyExpressionValue(method="lambda$render$0",at=@At(value="NEW",target="com/moulberry/flashback/exporting/ExportJob"))
    private static ExportJob omt$snapshot(ExportJob job,FlashbackConfigV1 config,EditorState source,String path){
        ((LensSampler.ScreenshotJob)(Object)job).omt$setLens(LensSampler.screenshot(source));
        return job;
    }
}
