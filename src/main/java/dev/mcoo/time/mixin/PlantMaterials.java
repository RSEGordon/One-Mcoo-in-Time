package dev.mcoo.time.mixin;

import dev.mcoo.time.PlantMask;
import dev.mcoo.time.EntityMask;
import java.util.Optional;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=ProgramSource.class,remap=false)
abstract class PlantMaterials {
    @Shadow public abstract String getName();

    @Inject(method="getFragmentSource",at=@At("RETURN"),cancellable=true)
    private void time$plantMaterials(CallbackInfoReturnable<Optional<String>> result){
        if(getName().startsWith("gbuffers_terrain"))
            result.setReturnValue(result.getReturnValue().map(PlantMask::prepare));
        else if(getName().equals("gbuffers_entities") || getName().equals("gbuffers_entities_translucent"))
            result.setReturnValue(result.getReturnValue().map(EntityMask::prepare));
    }
}
