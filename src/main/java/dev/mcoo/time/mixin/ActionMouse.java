package dev.mcoo.time.mixin;

import dev.mcoo.time.Viewfinder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=MouseHandler.class,priority=2000)
abstract class ActionMouse {
    @Inject(method="onMove",at=@At("HEAD"),cancellable=true)
    private void time$move(long window,double x,double y,CallbackInfo ci){
        var mc=Minecraft.getInstance();
        if(window==mc.getWindow().handle() && mc.gui.screen() instanceof Viewfinder v && v.actionMove(x,y))ci.cancel();
    }
    @Inject(method="onButton",at=@At("HEAD"),cancellable=true)
    private void time$button(long window,MouseButtonInfo button,int action,CallbackInfo ci){
        var mc=Minecraft.getInstance();
        if(window==mc.getWindow().handle() && mc.gui.screen() instanceof Viewfinder v && v.actionClick(button.button(),action))ci.cancel();
    }
}
