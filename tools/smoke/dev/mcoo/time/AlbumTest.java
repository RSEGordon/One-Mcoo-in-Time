package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import static dev.mcoo.time.share.MediaPacket.*;
import static org.lwjgl.glfw.GLFW.*;

final class AlbumTest {
    private static Viewfinder v;
    private static int t,initial;
    private static void cmd(Minecraft mc,String... commands){
        var s=mc.getSingleplayerServer();s.execute(()->{
            var player=s.getPlayerList().getPlayers().getFirst();
            for(String c:commands)s.getCommands().performPrefixedCommand(player.createCommandSourceStack(),c);
        });
    }
    private static void check(boolean ok,String description){if(!ok)throw new AssertionError(description+" "+GalleryClient.status);}
    private static void key(int k){var e=new KeyEvent(k,0,0);var screen=Minecraft.getInstance().gui.screen();screen.keyPressed(e);screen.keyReleased(e);}
    private static void snap(Minecraft mc,String n){net.minecraft.client.Screenshot.grab(mc.gameDirectory,n+"111.png",mc.gameRenderer.mainRenderTarget(),1,c->{});}
    private static void count(int added){
        int actual=GalleryClient.works.size()-initial;
        if(actual!=added)throw new AssertionError(actual+" vs "+added+" "+GalleryClient.status);
        System.out.println("STABLE album shared "+actual);
    }
    static void tick(Minecraft mc){
        switch(++t){
            case 10 -> cmd(mc,"omt","omt share on","omt print off","omt wall off");
            case 40 -> {mc.setScreenAndShow(v=new Viewfinder());v.changeBody(CameraKit.Body.DIGITAL);GalleryClient.send(LIST,NONE);key(GLFW_KEY_BACKSPACE);}
            case 60 -> key(GLFW_KEY_C);
            case 70 -> {initial=GalleryClient.works.size();key(GLFW_KEY_U);}
            case 90 -> {net.minecraft.client.Screenshot.grab(mc.gameDirectory,"album111.png",mc.gameRenderer.mainRenderTarget(),1,c->{});key(GLFW_KEY_ESCAPE);GalleryClient.send(LIST,NONE);}
            case 100 -> {count(0);key(GLFW_KEY_U);key(GLFW_KEY_SPACE);}
            case 136 -> GalleryClient.send(LIST,NONE);
            case 148 -> {count(1);key(GLFW_KEY_D);key(GLFW_KEY_UP);}
            case 175 -> {key(GLFW_KEY_U);key(GLFW_KEY_ENTER);}
            case 208 -> GalleryClient.send(LIST,NONE);
            case 220 -> {count(2);key(GLFW_KEY_ESCAPE);key(GLFW_KEY_G);key(GLFW_KEY_RIGHT);key(GLFW_KEY_U);}
            case 240 -> key(GLFW_KEY_ENTER);
            case 276 -> GalleryClient.send(LIST,NONE);
            case 292 -> {count(3);key(GLFW_KEY_X);}
            case 300 -> {snap(mc,"zoom");v.album.click(.5,.5,1000,600,false);v.album.drag(.22,.12,1000,600);v.album.release();v.overlay.invalidate();}
            case 308 -> {snap(mc,"pan");key(GLFW_KEY_HOME);key(GLFW_KEY_G);}
            case 325 -> {snap(mc,"grid");key(GLFW_KEY_DELETE);key(GLFW_KEY_ENTER);}
            case 345 -> key(GLFW_KEY_Y);
            case 370 -> key(GLFW_KEY_V);
            case 395 -> {snap(mc,"videos");key(GLFW_KEY_DELETE);key(GLFW_KEY_SPACE);}
            case 409 -> {key(GLFW_KEY_Y);key(GLFW_KEY_SPACE);}
            case 440 -> {key(GLFW_KEY_C);key(GLFW_KEY_EQUAL);key(GLFW_KEY_EQUAL);key(GLFW_KEY_EQUAL);key(GLFW_KEY_EQUAL);key(GLFW_KEY_SPACE);}
            case 462 -> {snap(mc,"crop");key(GLFW_KEY_ENTER);}
            case 516 -> {key(GLFW_KEY_ESCAPE);key(GLFW_KEY_ESCAPE);if(!v.album.open)throw new AssertionError("return to photos");}
            case 540 -> {snap(mc,"restored");key(GLFW_KEY_ENTER);cmd(mc,"omt share off","omt wall on","omt print on","gamemode survival @s","clear @s minecraft:map","give @s minecraft:map 1");}
            case 560 -> {check(!GalleryClient.sharing() && GalleryClient.printing() && GalleryClient.hanging(),"switches");key(GLFW_KEY_M);}
            case 568 -> {snap(mc,"print");key(GLFW_KEY_SPACE);}
            case 600 -> {
                check(GalleryClient.status.contains("已放入背包"),"print");
                var inventory=mc.player.getInventory();boolean found=false;
                for(int i=0;i<36;i++){
                    var stack=inventory.getItem(i);check(!stack.is(net.minecraft.world.item.Items.MAP),"cost");
                    if(stack.is(net.minecraft.world.item.Items.FILLED_MAP))found=true;
                }
                 check(found,"map in bag");cmd(mc,"omt print off","omt wall on","omt share on","gamemode creative @s");
             }
            case 620 -> {check(!GalleryClient.printing() && GalleryClient.hanging() && GalleryClient.sharing(),"switches");GalleryClient.send(LIST,NONE);}
            case 640 -> {v.album.click(.25,.05,1000,600,false);check(v.album.showingShared(),"shared tab");}
            case 660 -> {
                count(3);snap(mc,"shared");
                v.album.click(.5,.15,1000,600,false,true);
            }
            case 700 -> {check(GalleryClient.status.contains("已保存至 Inbox"),"shared album download");snap(mc,"download");key(GLFW_KEY_ESCAPE);}
            case 708 -> {check(v.album.showingShared(),"photo returns to list");key(GLFW_KEY_DELETE);key(GLFW_KEY_DELETE);}
            case 723 -> {count(2);v.album.click(.16,.05,1000,600,false);check(!v.album.showingShared(),"local tab");}
            case 730 -> {snap(mc,"local");key(GLFW_KEY_TAB);cmd(mc,"omt share off");}
            case 746 -> {key(GLFW_KEY_ESCAPE);check(!v.album.showingShared(),"exit disabled gallery");cmd(mc,"omt share on");}
            case 754 -> {key(GLFW_KEY_F7);check(mc.gui.screen() instanceof MediaConsole,"edit selected local photo");}
            case 760 -> {mc.setScreenAndShow(new MediaConsole(null));key(GLFW_KEY_TAB);}
            case 780 -> {check(mc.gui.screen() instanceof Viewfinder viewer && viewer.album.showingShared(),"F7 gallery");System.out.println("STABLE done");mc.stop();}
        }
    }
}
