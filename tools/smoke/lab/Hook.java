package lab;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.KeyboardHandler.class)
abstract class Hook {
    @Inject(method="tick",at=@At("HEAD"))
    private void lab$tick(CallbackInfo ci){dev.mcoo.time.Smoke.tick();}
}
