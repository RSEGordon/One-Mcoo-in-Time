package dev.mcoo.time.mixin;

import dev.mcoo.time.CameraScreen;
import dev.mcoo.time.Viewfinder;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Unique;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=KeyboardHandler.class,priority=2000)
abstract class Keyboard {
    @Unique private final java.util.Set<Integer> time$owned=new java.util.HashSet<>();
    @Inject(method = "keyPress(JILnet/minecraft/client/input/KeyEvent;)V", at = @At("HEAD"), cancellable = true)
    private void time$open(long window, int action, KeyEvent key, CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        if(window!=mc.getWindow().handle())return;
        var screen=mc.gui.screen();
        boolean camera=screen instanceof Viewfinder || screen instanceof CameraScreen;
        if(action==GLFW.GLFW_RELEASE) {
            if(time$owned.remove(key.key())) {
                KeyMapping.set(InputConstants.getKey(key),false);
                if(camera)screen.keyReleased(key);
                ci.cancel();
            }
            return;
        }
        if(action==GLFW.GLFW_REPEAT && time$owned.contains(key.key())) {
            if(camera && key.key()>=GLFW.GLFW_KEY_RIGHT && key.key()<=GLFW.GLFW_KEY_UP)screen.keyPressed(key);
            ci.cancel();return;
        }
        if(action!=GLFW.GLFW_PRESS)return;
        if(screen==null && mc.player!=null && dev.mcoo.time.RideRecorder.key(mc,key)){
            time$owned.add(key.key());ci.cancel();return;
        }
        if(screen==null && mc.player!=null && CameraScreen.OPEN.matches(key)) {
            KeyMapping.releaseAll();
            mc.setScreenAndShow(new Viewfinder());
        } else if(!camera || !screen.keyPressed(key)) {
            return;
        }
        time$owned.add(key.key());
        ci.cancel();
    }
}
