package dev.mcoo.time.flashback.mixin;

import dev.mcoo.time.StarTrailShader;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.shaderpack.loading.ProgramId;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An Iris pipeline belongs to one dimension. Do not carry star support across
 * a pack reload, across dimensions or from a failed shader compile. */
@Mixin(value=IrisRenderingPipeline.class,remap=false)
abstract class SkyPipelineMixin implements StarTrailShader.SkyPipeline {
    @Unique private StarTrailShader.Mode omt$mode=StarTrailShader.Mode.NONE;

    @Inject(method="<init>(Lnet/irisshaders/iris/shaderpack/programs/ProgramSet;)V",at=@At("RETURN"),require=0)
    private void omt$inspect(ProgramSet programs,CallbackInfo ci){
        String sky=programs.get(ProgramId.SkyBasic).flatMap(ProgramSource::getFragmentSource).orElse("");
        omt$mode=StarTrailShader.mode(programs,((IrisRenderingPipeline)(Object)this).shouldRenderStars(),sky);
        if(omt$mode!=StarTrailShader.Mode.NONE)
            LoggerFactory.getLogger("OneMcooInTime").info("OMT star trails: {} ({})",Iris.getCurrentPackName(),omt$mode);
    }

    @Override public StarTrailShader.Mode omt$starMode(){return omt$mode;}
}
