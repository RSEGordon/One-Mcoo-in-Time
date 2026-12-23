package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import java.awt.image.BufferedImage;
import java.io.IOException;
import static org.lwjgl.glfw.GLFW.*;

final class DirectSendScreen extends Screen {
    private final Viewfinder returnTo;private final BufferedImage image;private String target="";private String notice="输入在线玩家名称，按 Enter 发送";
    DirectSendScreen(Viewfinder returnTo,BufferedImage image){super(Component.literal("私人发送"));this.returnTo=returnTo;this.image=image;}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void onClose(){if(returnTo!=null)Minecraft.getInstance().setScreenAndShow(returnTo);else super.onClose();}
    @Override public boolean charTyped(CharacterEvent e){if(!Character.isISOControl(e.codepoint())&&target.codePointCount(0,target.length())<32)target+=e.codepointAsString();return true;}
    @Override public boolean keyPressed(KeyEvent e){
        if(e.key()==GLFW_KEY_ESCAPE){onClose();return true;}
        if(e.key()==GLFW_KEY_BACKSPACE&&!target.isEmpty()){target=target.substring(0,target.offsetByCodePoints(target.length(),-1));return true;}
        if(e.key()==GLFW_KEY_ENTER){if(target.isBlank()){notice="请先输入玩家名称";return true;}try{notice=GalleryClient.directOffer(target.trim(),AlbumShare.jpeg(image));}catch(IOException|RuntimeException ex){notice="照片副本生成失败";}if(returnTo!=null)returnTo.notify(notice);onClose();return true;}
        return true;
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial){int x=width/2-220,y=height/2-70;g.fill(0,0,width,height,0xdd070b12);g.fill(x,y,x+440,y+140,0xff151f2b);g.text(font,"私人发送照片",x+24,y+22,0xffffc45c);g.text(font,"目标玩家名称",x+24,y+52,0xffb9c2ce);g.text(font,target+"_",x+24,y+78,0xffffffff);g.text(font,"Enter 发送    Esc 取消",x+24,y+112,0xff8d99a8);g.text(font,notice,24,height-28,0xffffc45c);}
}
