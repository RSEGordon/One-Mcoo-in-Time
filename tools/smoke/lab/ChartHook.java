package lab;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** Test jar only. Substitute a known working-linear chart after composite1 lighting, before Bloom Fog. */
@Mixin(targets="net.irisshaders.iris.pipeline.CompositeRenderer",remap=false)
abstract class ChartHook {
    @ModifyArgs(method="createProgram",at=@At(value="INVOKE",
            target="Lnet/irisshaders/iris/pipeline/transform/TransformPatcher;patchComposite(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Lnet/irisshaders/iris/shaderpack/texture/TextureStage;Lit/unimi/dsi/fastutil/objects/Object2ObjectMap;)Ljava/util/Map;"))
    private void lab$chart(Args args){
        if("composite1".equals(args.get(0)))args.set(3,dev.mcoo.time.InputChart.patch(args.get(3)));
    }
}
