package dev.mcoo.time.flashback.mixin;

import dev.mcoo.time.StarTrailShader;
import java.util.Optional;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=ProgramSource.class,remap=false)
abstract class SkySourceMixin {
    @Shadow public abstract String getName();
    @Inject(method="getFragmentSource",at=@At("RETURN"),cancellable=true)
    private void omt$stars(CallbackInfoReturnable<Optional<String>> result){
        if("gbuffers_skybasic".equals(getName()))
            result.setReturnValue(result.getReturnValue().map(StarTrailShader::prepare));
    }
}
