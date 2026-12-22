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
        int n=keyMappings.length;
        keyMappings = Arrays.copyOf(keyMappings,n+3);
        keyMappings[n]=CameraScreen.OPEN;
        keyMappings[n+1]=CameraScreen.RECORD;
        keyMappings[n+2]=CameraScreen.MONITOR;
    }
}
