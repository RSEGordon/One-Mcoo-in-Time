package dev.mcoo.time.mixin;

import dev.mcoo.time.CameraScreen;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class Keyboard {
    @Inject(method = "keyPress(JILnet/minecraft/client/input/KeyEvent;)V", at = @At("HEAD"), cancellable = true)
    private void time$open(long window, int action, KeyEvent key, CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        if (action == GLFW.GLFW_PRESS && window == mc.getWindow().handle() && mc.player != null
                && mc.gui.screen() == null && CameraScreen.OPEN.matches(key)) {
            mc.setScreenAndShow(new dev.mcoo.time.Viewfinder());
            ci.cancel();
        }
    }
}
