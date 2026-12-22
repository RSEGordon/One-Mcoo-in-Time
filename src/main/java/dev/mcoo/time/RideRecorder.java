package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import static org.lwjgl.glfw.GLFW.*;

/** A headless viewfinder: steering and vehicle input stay with the game. */
public final class RideRecorder {
    private static Viewfinder recording;
    private static CameraKit.Body previous;
    private static Entity vehicle,lastRide;
    private static boolean review,guide;
    static Viewfinder view(){return recording;}
    public static boolean running(){return recording!=null;}
    static String recordKey(){return CameraScreen.RECORD.getTranslatedKeyMessage().getString();}
    static String monitorKey(){return CameraScreen.MONITOR.getTranslatedKeyMessage().getString();}
    static void hint(String text){var p=Minecraft.getInstance().player;if(p!=null)p.sendOverlayMessage(Component.literal(text));}
    public static boolean key(Minecraft mc,KeyEvent event){
        if(running()){
            if(CameraScreen.RECORD.matches(event) || CameraScreen.MONITOR.matches(event)){stop(true);return true;}
            if(event.key()==GLFW_KEY_P){recording.actionRig.cycle((event.modifiers()&GLFW_MOD_SHIFT)==0?1:-1);return true;}
            return CameraScreen.OPEN.matches(event);
        }
        if(review)return CameraScreen.OPEN.matches(event) || CameraScreen.RECORD.matches(event);
        if(CameraScreen.MONITOR.matches(event)){mc.setScreenAndShow(new MediaConsole(null));return true;}
        if(!CameraScreen.RECORD.matches(event) || mc.player.getVehicle()==null)return false;
        if(LogRecorder.finishing || Capture.busy()){hint("请等待写入完成");return true;}
        var kit=CameraKit.INSTANCE;previous=kit.body;kit.switchBody(CameraKit.Body.ACTION);
        vehicle=mc.player.getVehicle();recording=new Viewfinder();
        recording.setDial(CameraMenu.Dial.MOVIE);
        recording.actionRig.restore(new CameraMemory(kit.memory,"ACTION.MOVIE"));
        recording.capture.clair.connect(recording.capture);
        LogRecorder.lastSaved=null;
        recording.capture.toggleRecording();
        if(recording.capture.recordingLabel()==null){String reason=Capture.status;stop(false);hint(reason);}
        return true;
    }
    private static void stop(boolean show){
        var v=recording;if(v==null)return;
        recording=null;vehicle=null;
        v.session.store(v.session.bank());v.capture.close();v.layers.close();v.histogram.close();v.pass.close();
        v.kit.switchBody(previous);v.kit.save();review=show;
    }
    static void tick(Minecraft mc){
        if(mc.player==null || mc.level==null){stop(false);lastRide=null;review=guide=false;return;}
        var ride=mc.player.getVehicle();
        if(running()){
            recording.capture.expire();
            if(ride!=vehicle || !vehicle.isAlive() || recording.capture.recordingLabel()==null)stop(true);
            else if(mc.player.tickCount%15==0)hint("§c● "+recording.capture.recordingLabel()+"  §f"+recording.actionRig.label()+"  P 切机位   "+recordKey()+" 停止");
        }else if(!guide && mc.gui.screen()==null){
            hint(CameraScreen.OPEN.getTranslatedKeyMessage().getString()+" 相机   / 常用功能（取景时）   "+monitorKey()+" 影像监控台");guide=true;
        }
        if(ride!=lastRide && ride!=null && !running())hint(recordKey()+" 开始录像    "+monitorKey()+" 选择机位    下车自动停录");
        lastRide=ride;
        if(review && !LogRecorder.finishing && mc.gui.screen()==null){
            review=false;
            if(LogRecorder.lastSaved==null)hint(Capture.status);else mc.setScreenAndShow(new MediaConsole(LogRecorder.lastSaved));
        }
    }
}
