package dev.mcoo.time.flashback.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.moulberry.flashback.editor.ui.ReplayUI;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import java.util.Map;

/** Flashback 0.43.6 merges two large CJK fonts. Finish resource reads before
 * submitting any glyph ranges to ImGui. Keep the cache local to this rebuild. */
@Mixin(value=ReplayUI.class,remap=false)
abstract class ReplayFontMixin {
    @WrapOperation(method="initFonts",at=@At(value="INVOKE",
            target="Lcom/moulberry/flashback/editor/ui/ReplayUI;loadFont(Ljava/lang/String;)[B"))
    private static byte[] omt$stageFonts(String name,Operation<byte[]> load,
            @Local(argsOnly=true) String language,@Share("omtFonts") LocalRef<Map<String,byte[]>> staged){
        if(!language.startsWith("zh"))return load.call(name);
        if(staged.get()==null){
            var fonts=new java.util.HashMap<String,byte[]>();
            for(String file:new String[]{"inter-medium.ttf","materialiconsround-regular.otf",
                    "notosanstc-medium.ttf","notosanssc-medium.ttf"})fonts.put(file,load.call(file));
            staged.set(fonts);
            org.slf4j.LoggerFactory.getLogger("OneMcooInTime").info("Staged Flashback fonts for {}",language);
        }
        var bytes=staged.get().remove(name);
        return bytes!=null?bytes:load.call(name);
    }
}
