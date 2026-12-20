package dev.mcoo.time.mixin;

import dev.mcoo.time.Capture;
import net.irisshaders.iris.pipeline.CompositeRenderer;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CompositeRenderer.class, remap = false)
abstract class Composite {
    @Unique private boolean time$beforeToneMap;

    // Iris 1.11.2 pushes a stage group first, then the ProgramSource name for each pass.
    @ModifyArg(method = "renderAll", index = 1, at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/irisshaders/iris/gl/GLDebug;pushGroup(ILjava/lang/String;)V"))
    private String time$pass(String name) {
        time$beforeToneMap = "composite5".equals(name);
        return name;
    }

    @Inject(method = "renderAll", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/irisshaders/iris/gl/program/Program;use()V"))
    private void time$sample(CallbackInfo ci) {
        if (time$beforeToneMap) Capture.beforeToneMap();
    }
}
