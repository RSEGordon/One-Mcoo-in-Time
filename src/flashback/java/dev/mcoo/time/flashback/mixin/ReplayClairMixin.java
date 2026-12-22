package dev.mcoo.time.flashback.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mcoo.time.McooReplayState;
import dev.mcoo.time.ReplayFilter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Flashback uses the display image, which already contains Clair's pass. Change only its
 * per-draw lens inputs, leaving the user's configuration and the HDR photo API untouched. */
@Pseudo
@Mixin(targets="dev.mcoo.irisaddon.IrisPointLightRenderer",remap=false)
abstract class ReplayClairMixin {
    @ModifyExpressionValue(method={"render","renderCandidates"},require=0,at=@At(value="INVOKE",target="Ldev/mcoo/irisaddon/IrisAddonConfig;starburstSpikeCount()I"))
    private int omt$spikes(int original){
        var filter=McooReplayState.filter();
        return filter.kind()==ReplayFilter.Kind.STAR?filter.spikes():original;
    }
    @ModifyExpressionValue(method={"render","renderCandidates"},require=0,at=@At(value="INVOKE",target="Ldev/mcoo/irisaddon/IrisAddonConfig;starburstIntensity()F"))
    private float omt$intensity(float original){
        var camera=McooReplayState.current();if(camera==null)return original;
        var filter=McooReplayState.filter();double f=McooReplayState.aperture();
        if(filter.kind()==ReplayFilter.Kind.STAR)return filter.diffraction(f,camera.minAperture());
        return f<=8?0:original;
    }
    @ModifyExpressionValue(method={"render","renderCandidates","buildVertices"},require=0,at=@At(value="INVOKE",target="Ldev/mcoo/irisaddon/IrisAddonConfig;starburstLength()F"))
    private float omt$length(float original){
        var filter=McooReplayState.filter();
        if(filter.kind()!=ReplayFilter.Kind.STAR)return original;
        float intensity=filter.diffraction(McooReplayState.aperture(),McooReplayState.current().minAperture());
        return Math.min(2f,.55f+.7f*intensity);
    }
}
