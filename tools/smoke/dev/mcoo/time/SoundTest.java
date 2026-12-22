package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import static org.lwjgl.glfw.GLFW.*;

/** Observe actual sound-manager events, including rejected shutters and multi-frame shots. */
final class SoundTest {
    private static Viewfinder v;
    private static int tick,clicks,opens,closes,burst;
    private static final KeyEvent SPACE=new KeyEvent(GLFW_KEY_SPACE,0,0);
    private static void tap(int key){var e=new KeyEvent(key,0,0);v.keyPressed(e);v.keyReleased(e);}
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    static void tick(Minecraft mc){
        if(v!=null && v.capture.drive()!=null && v.capture.drive().mode==TimedDrive.Mode.BURST){
            if(v.capture.drive().completed>=5 && !v.capture.exposing()){
                burst=v.capture.drive().completed;v.keyReleased(SPACE);
            }
        }
        if(Capture.busy())return;
        switch(++tick){
            case 45 -> {
                mc.setScreenAndShow(v=new Viewfinder());v.changeBody(CameraKit.Body.DIGITAL);
                v.kit.photo=Capture.Format.PNG;v.session.timing=new TimedDrive();v.mode(Exposure.Mode.M);
                v.shutterItem().commit().accept(39);v.setDrive(0);v.kit.shutterSound=2;
                mc.getSoundManager().addListener((sound,event,range)->{
                    var id=sound.getIdentifier();if(!id.getNamespace().equals("one_mcoo_in_time") || !id.getPath().startsWith("shutter_"))return;
                    System.out.println("STABLE "+id+" "+sound.getVolume());
                    switch(id.getPath()){case "shutter_open"->opens++;case "shutter_close"->closes++;default->clicks++;}
                });
            }
            case 60 -> {tap(GLFW_KEY_SPACE);check(!v.capture.request(Capture.Format.PNG),"busy shutter");}
            case 65 -> {check(clicks==1,"single");v.session.timing.noise=1;tap(GLFW_KEY_SPACE);}
            case 70 -> {check(clicks==2,"stack");v.session.timing.noise=0;v.shutterItem().commit().accept(19);tap(GLFW_KEY_SPACE);}
            case 75 -> {check(opens==1 && closes==1,"slow shutter");v.shutterItem().commit().accept(39);v.setDrive(4);v.keyPressed(SPACE);}
            case 80 -> {
                check(burst>=5 && clicks==burst+2,"burst");v.setDrive(0);v.settings.direct(v,3);
                for(int i=0;i<4;i++)tap(GLFW_KEY_DOWN);tap(GLFW_KEY_ENTER);tap(GLFW_KEY_HOME);tap(GLFW_KEY_ENTER);tap(GLFW_KEY_ESCAPE);
                check(v.kit.shutterSound==0,"mute menu");tap(GLFW_KEY_SPACE);
            }
            case 86 -> {check(clicks==burst+2,"silent");v.kit.shutterSound=1;v.setDrive(1);tap(GLFW_KEY_SPACE);}
            case 95 -> check(clicks==burst+2,"early timer");
            case 141 -> {check(clicks==burst+3,"timer");v.setDrive(0);v.kit.log=false;tap(GLFW_KEY_V);}
            case 170 -> {tap(GLFW_KEY_V);check(clicks==burst+3 && opens==1 && closes==1,"movie");}
            case 190 -> {
                v.kit.save();v.kit.layout=CameraKit.Layout.ARRI;v.kit.scale(5);
                tap(GLFW_KEY_TAB);tap(GLFW_KEY_DOWN);
            }
            case 201 -> {snap(mc,"arri");v.settings.click(325,421,false);tap(GLFW_KEY_HOME);tap(GLFW_KEY_ENTER);check(v.kit.shutterSound==0,"ARRI last row");tap(GLFW_KEY_TAB);v.kit.shutterSound=1;v.changeBody(CameraKit.Body.ACTION);tap(GLFW_KEY_TAB);}
            case 212 -> {snap(mc,"dji");v.settings.click(240,240,false);tap(GLFW_KEY_HOME);tap(GLFW_KEY_ENTER);check(v.kit.ui.get("recSound",1,0,1)==0,"DJI recording sound");tap(GLFW_KEY_TAB);v.kit.ui.put("recSound",1);v.changeBody(CameraKit.Body.DIGITAL);v.kit.layout=CameraKit.Layout.NIKON;tap(GLFW_KEY_TAB);}
            case 223 -> {snap(mc,"nikon");tap(GLFW_KEY_TAB);v.kit.save();System.out.println("STABLE done");mc.stop();}
        }
    }
    private static void snap(Minecraft mc,String name){
        net.minecraft.client.Screenshot.grab(mc.gameDirectory,"sound-"+name+".png",mc.gameRenderer.mainRenderTarget(),1,c->{});
    }
}
