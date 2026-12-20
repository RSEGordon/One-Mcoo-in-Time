package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.input.KeyEvent;
import static org.lwjgl.glfw.GLFW.*;

/** Capture the cursor without calling MouseHandler.grabMouse(), which closes the current screen. */
final class ActionInput {
    boolean captured;
    private double lastX,lastY;
    private boolean reset;
    private final java.util.Map<Integer,KeyMapping> held=new java.util.HashMap<>();
    void sync(boolean enabled) {
        var mc=Minecraft.getInstance();
        enabled&=mc.isWindowActive();
        if(captured==enabled)return;
        captured=enabled;reset=true;
        if(!enabled){held.values().forEach(k->k.setDown(false));held.clear();}
        glfwSetInputMode(mc.getWindow().handle(),GLFW_CURSOR,enabled?GLFW_CURSOR_DISABLED:GLFW_CURSOR_NORMAL);
        mc.mouseHandler.setIgnoreFirstMove();
    }
    boolean move(double x,double y) {
        var mc=Minecraft.getInstance();
        if(!captured || mc.player==null || !mc.isWindowActive())return false;
        double dx=x-lastX,dy=y-lastY;lastX=x;lastY=y;
        if(reset){reset=false;return true;}
        double scale=8*Math.pow(.6*mc.options.sensitivity().get()+.2,3);
        mc.player.turn(dx*scale*(mc.options.invertMouseX().get()?-1:1),dy*scale*(mc.options.invertMouseY().get()?-1:1));
        return true;
    }
    boolean press(KeyEvent e){
        var o=Minecraft.getInstance().options;
        for(var k:new KeyMapping[]{o.keyUp,o.keyDown,o.keyLeft,o.keyRight,o.keyJump,o.keyShift,o.keySprint}) {
            if(k.matches(e)){held.put(e.key(),k);k.setDown(true);return true;}
        }
        return false;
    }
    void release(int key){var binding=held.remove(key);if(binding!=null)binding.setDown(false);}
}
