package dev.mcoo.time.mixin;

import dev.mcoo.time.Capture;
import net.irisshaders.iris.pipeline.CompositeRenderer;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(value = CompositeRenderer.class, remap = false)
abstract class Composite {
    @Unique private boolean time$beforeToneMap;
    @Unique private boolean time$chart;

    // Iris 1.11.2 pushes a stage group first, then the ProgramSource name for each pass.
    @ModifyArg(method = "renderAll", index = 1, at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/irisshaders/iris/gl/GLDebug;pushGroup(ILjava/lang/String;)V"))
    private String time$pass(String name) {
        time$chart = "composite1".equals(name);
        time$beforeToneMap = "composite5".equals(name);
        return name;
    }

    @ModifyArgs(method = "createProgram", at = @At(value = "INVOKE",
            target = "Lnet/irisshaders/iris/pipeline/transform/TransformPatcher;patchComposite(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Lnet/irisshaders/iris/shaderpack/texture/TextureStage;Lit/unimi/dsi/fastutil/objects/Object2ObjectMap;)Ljava/util/Map;"))
    private void time$prepare(Args args) {
        if ("composite1".equals(args.get(0))) args.set(3, Capture.prepareChart(args.get(3)));
        if ("composite5".equals(args.get(0))) args.set(3, Capture.prepare(args.get(3)));
    }

    @ModifyArg(method = "renderAll", index = 2, at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/opengl/GlStateManager;_drawElements(IIIJ)V"))
    private int time$sample(int mode, int count, int type, long offset) {
        if (time$chart) Capture.chart(mode,count,type,offset);
        if (time$beforeToneMap) Capture.beforeToneMap(mode, count, type, offset);
        return type;
    }
}
