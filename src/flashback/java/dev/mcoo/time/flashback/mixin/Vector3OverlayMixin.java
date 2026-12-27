package dev.mcoo.time.flashback.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.editor.ui.ReplayUI;
import dev.mcoo.time.ReplayOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets="ml.mypals.exit.impl.Composite",remap=false)
abstract class Vector3OverlayMixin {
    // Change only the final destination. Exit still samples the original
    // world and hand depths, in the same projection as the editor primitives.
    @ModifyArg(method="draw",at=@At(value="INVOKE",target="Lml/mypals/exit/impl/Gpu;draw(Lml/mypals/exit/impl/Gpu$Pipeline;Lcom/mojang/blaze3d/pipeline/RenderTarget;[Lml/mypals/exit/impl/Gpu$Sampler;)V"),index=1,require=0)
    private static RenderTarget omt$overlay(RenderTarget main){
        return !Flashback.isExporting() && ReplayUI.isActive()?ReplayOverlay.target(main):main;
    }
}
