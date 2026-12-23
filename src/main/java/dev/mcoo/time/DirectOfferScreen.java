package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import java.util.UUID;
import static org.lwjgl.glfw.GLFW.*;

final class DirectOfferScreen extends Screen {
    private final UUID id;private final String sender;private final int total;
    DirectOfferScreen(UUID id,String sender,int total){super(Component.literal("私人照片"));this.id=id;this.sender=sender;this.total=total;}
    @Override public boolean isPauseScreen(){return false;}
    @Override public boolean keyPressed(KeyEvent e){if(e.key()==GLFW_KEY_ENTER){GalleryClient.acceptDirect(id);close();return true;}if(e.key()==GLFW_KEY_ESCAPE||e.key()==GLFW_KEY_BACKSPACE){GalleryClient.declineDirect(id);close();return true;}return true;}
    private void close(){Minecraft.getInstance().setScreenAndShow(null);}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial){int x=width/2-220,y=height/2-70;g.fill(0,0,width,height,0xdd070b12);g.fill(x,y,x+440,y+140,0xff151f2b);g.text(font,"私人照片传输",x+24,y+22,0xffffc45c);g.text(font,sender+" 想发送一张照片给你",x+24,y+54,0xffffffff);g.text(font,String.format(java.util.Locale.ROOT,"大小 %.2f MiB",total/1048576f),x+24,y+78,0xffb9c2ce);g.text(font,"Enter 接收    Esc 拒绝",x+24,y+112,0xff8d99a8);}
}
