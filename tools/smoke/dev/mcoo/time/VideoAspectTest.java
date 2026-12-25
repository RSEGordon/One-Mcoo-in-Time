package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import static org.lwjgl.glfw.GLFW.*;

/** Isolated night scene. Exercise both readback paths and the CPU time-lapse path. */
final class VideoAspectTest {
    private static Viewfinder v;
    private static int tick,w,h;
    private static void lamps(Minecraft mc){
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            var source=server.getPlayerList().getPlayers().getFirst().createCommandSourceStack();
            java.util.function.Consumer<String> execute=s->server.getCommands().performPrefixedCommand(source,s);
            execute.accept("gamemode spectator @s");execute.accept("time set midnight");
            execute.accept("tp @s 1700.5 270 205.5 0 0");
            execute.accept("fill 1680 263 245 1720 281 245 dark_oak_planks");
            for(int z=222;z<=242;z+=5)for(int i=-8;i<=8;i++){
                int x=1700+2*i,y=267+(i*i+z)%9;
                execute.accept("setblock "+x+" "+(y+1)+" "+z+" dark_oak_planks");
                execute.accept("setblock "+x+" "+y+" "+z+" lantern[hanging=true]");
            }
        });
    }
    private static void key(int code){var k=new KeyEvent(code,0,0);v.keyPressed(k);v.keyReleased(k);}
    private static void snap(Minecraft mc,String name){net.minecraft.client.Screenshot.grab(mc.gameDirectory,"ratio113-"+name+".png",mc.gameRenderer.mainRenderTarget(),1,c->{});}
    private static void saved(int aspect,int edge){
        if(LogRecorder.finishing){tick--;return;}
        if(LogRecorder.lastSaved==null)throw new AssertionError(Capture.status);
        try{
            var info=new MediaEdit(LogRecorder.lastSaved,0,0,0,0,0,0,null).probe();
            var expected=VideoFrame.of(edge>0 && edge<w?edge:w,edge>0 && edge<w?2*(int)Math.round(edge*.5*h/w):h,aspect);
            if(info.width()!=expected.evenWidth() || info.height()!=expected.evenHeight())throw new AssertionError(info+" "+expected);
            System.out.println("STABLE "+VideoFrame.NAMES[aspect]+" "+info);LogRecorder.lastSaved=null;
        }catch(Exception e){throw new AssertionError(e);}
    }
    private static void record(int edge,int fps,boolean log){
        v.kit.videoSize(edge);v.kit.fps=fps;v.kit.log=log;v.kit.recordAudio=true;
        v.mount.reset();v.mount.rotate(-9,0,1,0);v.mount.saveStart();v.mount.rotate(18,0,1,0);v.mount.saveEnd();v.mount.playing=System.nanoTime();
        v.capture.toggleRecording();
    }
    static void tick(Minecraft mc){
        switch(++tick){
            case 8 -> lamps(mc);
            case 55 -> {
                var target=mc.gameRenderer.mainRenderTarget();w=target.width;h=target.height;
                mc.options.framerateLimit().set(240);mc.options.enableVsync().set(false);
                mc.setScreenAndShow(v=new Viewfinder());v.changeBody(CameraKit.Body.DIGITAL);
                v.setDial(CameraMenu.Dial.MOVIE);v.kit.lens=LensSpec.SWIRL;v.fitLens();v.session.af.manualDistance(24);
                v.kit.curve=CameraCurve.SONY;v.session.timing=new TimedDrive();v.session.ae.mode=Exposure.Mode.A;
                v.kit.videoAspect(0);v.kit.videoSize(0);v.equipment.show(4);
                v.equipment.choose(v,v.equipment.hit(150,406));
                if(v.kit.videoAspect()!=1)throw new AssertionError("aspect button");
                v.equipment.scroll(v,24,1);if(v.kit.videoAspect()!=0)throw new AssertionError("aspect scroll");
                v.equipment.scroll(v,24,-1);
            }
            case 70 -> {snap(mc,"output");v.equipment.choose(v,v.equipment.hit(620,438));key(GLFW_KEY_F9);}
            case 83 -> {if(v.kit.videoAspect()!=13 || !v.masked())throw new AssertionError("portrait");snap(mc,"tall");key(GLFW_KEY_F9);}
            case 95 -> {
                v.mode(Exposure.Mode.M);v.cine.angle=5;v.cine.guide=2;v.cine.readout=14;
                v.cine.a=8;v.cine.b=24;v.cine.pull(v,false);
            }
            case 96 -> {if(v.kit.videoAspect()!=1)throw new AssertionError("landscape");record(2,30,true);}
            case 150 -> {if(v.shutter()!=60)throw new AssertionError("180 degree shutter");snap(mc,"wide");key(GLFW_KEY_F9);}
            case 196 -> v.capture.toggleRecording();
            case 220 -> saved(1,1920);
            case 225 -> {key(GLFW_KEY_F9);record(0,30,false);}
            case 275 -> v.capture.toggleRecording();
            case 298 -> saved(13,0);
            case 305 -> {v.kit.videoAspect(5);record(4,60,true);}
            case 365 -> {
                if(v.shutter()!=120 || Math.abs(v.session.af.plane-24)>.01)throw new AssertionError("angle or rack focus");
                snap(mc,"cinema");
            }
            case 405 -> v.capture.toggleRecording();
            case 425 -> saved(5,1280);
            case 430 -> {v.kit.videoAspect(9);v.kit.log=false;v.session.timing.lapseFrames=2;v.capture.startDrive(true);}
            case 475 -> saved(9,0);
            case 480 -> {v.kit.log=true;v.kit.videoAspect(13);v.capture.startDrive(true);}
            case 525 -> saved(13,0);
            case 530 -> {v.setDial(CameraMenu.Dial.PHOTO);if(v.session.timing.aspect!=0 || v.masked())throw new AssertionError("photo aspect changed");System.out.println("STABLE done");mc.stop();}
        }
    }
}
