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
    @Shadow public abstract net.irisshaders.iris.shaderpack.programs.ProgramSet getParent();
    @Inject(method="getFragmentSource",at=@At("RETURN"),cancellable=true)
    private void omt$stars(CallbackInfoReturnable<Optional<String>> result){
        String program=getName();
        if(!StarTrailShader.skyProgram(program))return;
        String source=result.getReturnValue().orElse(null);
        if(source==null)return;
        String adapted=StarTrailShader.prepare(getParent(),program,source);
        if(adapted!=source)result.setReturnValue(Optional.of(adapted));
    }
}
