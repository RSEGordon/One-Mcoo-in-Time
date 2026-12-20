package dev.mcoo.time.mixin;

import dev.mcoo.time.CameraScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.Arrays;

@Mixin(Options.class)
abstract class Keys {
    @Shadow @Final @Mutable public KeyMapping[] keyMappings;

    @Inject(method = "load()V", at = @At("HEAD"))
    private void time$register(CallbackInfo ci) {
        for (var key : keyMappings) if (key == CameraScreen.OPEN) return;
        keyMappings = Arrays.copyOf(keyMappings, keyMappings.length + 1);
        keyMappings[keyMappings.length - 1] = CameraScreen.OPEN;
    }
}
