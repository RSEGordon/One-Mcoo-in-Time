package dev.mcoo.time;

import java.util.*;
import net.minecraft.client.Minecraft;
import static dev.mcoo.time.CameraKit.Body.*;

/** A one-block pitch target, 40 blocks from its front face. Disposable world only. */
final class FieldTest {
    private record Case(LensSpec lens,int mm,CameraKit.Body body,Gate gate,int sensor,int aspect,String name){}
    private static final List<Case> cases=new ArrayList<>();
    private static Viewfinder v;
    private static int tick,index,seed;
    private static final boolean FAR=Boolean.getBoolean("mcoo.teleField");
    private static void wall(Minecraft mc){
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            var player=server.getPlayerList().getPlayers().getFirst().createCommandSourceStack().withSuppressedOutput();
            java.util.function.Consumer<String> cmd=s->server.getCommands().performPrefixedCommand(player,s);
            cmd.accept("gamemode spectator @s");cmd.accept("time set noon");cmd.accept("weather clear");
            cmd.accept(FAR?"tp @s 1800.5 290 260.0 0.0 0.0":"tp @s 1800.5 290 300.0 0.0 0.0");
        });
    }
    private static void bars(Minecraft mc){
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            var player=server.getPlayerList().getPlayers().getFirst().createCommandSourceStack().withSuppressedOutput();
            for(int x=1716;x<=1884;x++)server.getCommands().performPrefixedCommand(player,
                    "fill "+x+" 282 340 "+x+" 300 340 "+(x%2==0?"white_concrete":"black_concrete"));
        });
    }
    private static void build(){
        for(var lens:LensSpec.values()){
            boolean film=lens.ordinal()>=LensSpec.OM28.ordinal();
            Gate gate=lens.mediumFormat()?Gate.M645:Gate.FULL;
            for(int mm:new int[]{lens.min,lens.max}){
                cases.add(new Case(lens,mm,film?FILM:DIGITAL,gate,0,0,lens.name()+"-"+mm));
                if(lens.max==lens.min)break;
            }
        }
        for(int mm:new int[]{16,18,20,24,28,35,50,70,85,100,135,200,300,400,500})cases.add(new Case(LensSpec.FREE,mm,DIGITAL,Gate.FULL,0,0,"FREE-"+mm));
        for(int i=1;i<10;i++)cases.add(new Case(LensSpec.FREE,50,DIGITAL,Gate.FULL,0,i,"CROP-"+i));
        for(int i=1;i<=2;i++)for(int a:new int[]{0,i==1?1:2})cases.add(new Case(LensSpec.FREE,50,DIGITAL,Gate.FULL,i,a,"SENSOR-"+i+"-"+a));
        for(int i:new int[]{0,1,5,9,13})cases.add(new Case(LensSpec.FREE,50,DIGITAL,Gate.FULL,0,i,"VIDEO-"+i));
        for(int i:new int[]{1,5})cases.add(new Case(LensSpec.SCOPE50,50,DIGITAL,Gate.FULL,0,i,"ANAMORPHIC-"+i));
        for(var gate:Gate.values())if(gate!=Gate.FULL)cases.add(new Case(LensSpec.MF90,90,FILM,gate,0,0,"GATE-"+gate.name()));
        cases.add(new Case(LensSpec.FREE,65,INSTANT,Gate.FULL,0,0,"INSTANT"));
        for(int mm:new int[]{14,18,24})cases.add(new Case(LensSpec.WIDE,mm,ACTION,Gate.FULL,0,0,"ACTION-"+mm));
    }
    private static void setup(Case c){
        boolean video=c.name.startsWith("VIDEO-") || c.name.startsWith("ANAMORPHIC-");
        v.changeBody(c.body);v.setDial(video?CameraMenu.Dial.MOVIE:CameraMenu.Dial.PHOTO);
        if(c.body==FILM)v.kit.changeGate(c.gate);
        v.kit.lens=c.lens;v.session.focal=c.mm;v.fitLens();v.session.ae.sensor=c.sensor;
        v.session.timing=new TimedDrive();
        if(video){v.kit.videoSize(0);v.videoAspect(c.aspect);}else v.aspect(c.aspect);
        v.session.af.select(Focus.Mode.MANUAL);
        v.session.af.manualDistance(FAR?80:40);v.session.af.peaking=false;v.session.stop=CameraSession.F8;
        v.session.optics.correctBreath=true;v.session.optics.correctWarp=true;
        if(!v.kit.digital()){v.session.optics.warp=0;v.session.optics.breath=0;}
        v.session.ae.mode=Exposure.Mode.A;v.session.ae.autoIso=false;v.session.sensitivity=Exposure.BASE;
        v.kit.meter=3;v.actionRig.field=0;v.display=3;v.overlay.invalidate();
        if(v.mm()!=c.mm || v.kit.lens!=c.lens)throw new AssertionError(c);
        seed=v.sampleSeed;
    }
    static void tick(Minecraft mc){
        tick++;
        if(tick==5){wall(mc);build();if(FAR)cases.removeIf(c->c.mm<400);}
        if(tick==45)bars(mc);
        if(tick==85){mc.setScreenAndShow(v=new Viewfinder());mc.player.setYRot(0);mc.player.setXRot(0);setup(cases.getFirst());return;}
        if(tick<=85)return;
        if(index==cases.size()){
            if(tick-seed>=14){System.out.println("STABLE done");mc.stop();}return;
        }
        if(v.sampleSeed-seed<(FAR?22:7))return;
        var c=cases.get(index++);var cam=mc.gameRenderer.mainCamera();
        if(index==1)System.out.println("STABLE target heading "+cam.yRot()+" "+cam.xRot());
        System.out.printf(Locale.ROOT,"FIELD %s %.2f %.2f %.3f %.4f %.5f %.5f %.6f %.6f %.6f%n",c.name,v.mm(),v.sensorWidth(),c.lens.squeeze,v.cropRatio(),cam.getFov(),v.verticalFov(),cam.position().x,cam.position().y,cam.position().z);
        net.minecraft.client.Screenshot.grab(mc.gameDirectory,(FAR?"tele-":"field-")+c.name+".png",mc.gameRenderer.mainRenderTarget(),1,cc->{});
        if(index<cases.size())setup(cases.get(index));else seed=tick;
    }
}
