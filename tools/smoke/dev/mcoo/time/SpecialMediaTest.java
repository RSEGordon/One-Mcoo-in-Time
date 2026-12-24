package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import static org.lwjgl.glfw.GLFW.*;

final class SpecialMediaTest {
    private static int ticks; private static Viewfinder v; private static int sample; private static boolean waiting;
    private static final boolean CROSS=Boolean.getBoolean("mcoo.crossTest");
    private static final boolean AERO=Boolean.getBoolean("mcoo.aeroTest");
    private static final Stock[] SAMPLES=CROSS?new Stock[]{Stock.PORTRA,Stock.PORTRA,Stock.E100,Stock.E100}:AERO?new Stock[]{Stock.E100,Stock.AERO}:java.util.Arrays.stream(Stock.values()).filter(s -> s.medium!=Medium.PAPER).toArray(Stock[]::new);
    private static void check(boolean ok,String s){if(!ok)throw new AssertionError(s+": "+Capture.status);}
    static void tick(Minecraft mc){
        ticks++;
        if(ticks==8){
            FocusDepthTest.run();
            setupScene(mc);
        } else if(ticks==(AERO || CROSS?150:75)){
            mc.setScreenAndShow(v=new Viewfinder());v.changeBody(CameraKit.Body.FILM);
            v.kit.manualWind=false;v.kit.memory.setProperty("memory.media.folder",AERO?"AeroLab":"NightFilmSamples133");
            v.kit.lens=LensSpec.TAK50;v.fitLens();v.session.ae.mode=Exposure.Mode.M;
            v.session.speed=java.util.Arrays.binarySearch(CameraSession.SPEEDS,60);v.session.af.manualDistance(16);
            shoot();
        } else if(v!=null && v.kit.body==CameraKit.Body.FILM &&
                  waiting && !Capture.busy() && v.kit.remaining()<36){
            System.out.println("STABLE film sample "+SAMPLES[sample].name+" "+Capture.albumRoot());
            if(CROSS){
                check(v.kit.locked() && !v.kit.toggleProcess(),"process locked");
                v.kit.commitFilm(v.kit.film,Gate.FULL,Gate.FULL.length());
                if(v.kit.process()!=FilmProcess.NORMAL)check(v.kit.toggleProcess(),"reset process");
            }
            waiting=false;sample++;
            if(sample<SAMPLES.length)shoot();
            else if(CROSS){System.out.println("STABLE cross process OK");v.onClose();mc.stop();}
            else if(AERO){
                var server=mc.getSingleplayerServer();
                server.execute(()->{
                    var src=server.createCommandSourceStack();
                    server.getCommands().performPrefixedCommand(src,"tp @e[tag=omt_nir_test] 2000 -100 220");
                    server.getCommands().performPrefixedCommand(src,"kill @e[tag=omt_nir_test]");
                });
                System.out.println("STABLE Aerochrome OK material="+IrisReplay.nirProxyAvailable());v.onClose();mc.stop();
            }
            else {v.changeBody(CameraKit.Body.DIGITAL);v.kit.lens=LensSpec.BLOOM;v.fitLens();
                v.kit.photo=Capture.Format.PNG;v.session.ae.mode=Exposure.Mode.M;v.session.af.manualDistance(3);v.shutterButton();waiting=true;}
        } else if(sample>=SAMPLES.length && waiting && !Capture.busy() && v.kit.body==CameraKit.Body.DIGITAL){
            check(Capture.status.contains("已保存"),"Bloom lens photo");
            System.out.println("STABLE special film samples and Bloom lens OK");
            waiting=false;
            FocusDepthTest.startTracking(mc,v);
        } else if(sample>=SAMPLES.length && !waiting){
            if(FocusDepthTest.tracked(mc,v)){v.onClose();mc.stop();}
        }
        if(ticks>800)throw new AssertionError("special test timeout");
    }
    private static void shoot(){
        if(CROSS){
            v.kit.memory.setProperty("memory.media.folder","ProcessLab"+sample);
            v.kit.film=SAMPLES[sample];
            v.kit.gate=Gate.FULL;
            v.kit.commitFilm(v.kit.film,Gate.FULL,Gate.FULL.length());
            v.equipment.show(2);
            if((sample%2==1)!=(v.kit.process()!=FilmProcess.NORMAL))v.equipment.choose(v,85);
            v.equipment.choose(v,20);
            check((v.kit.process()!=FilmProcess.NORMAL)==(sample%2==1),"process selection");
            v.session.speed=java.util.Arrays.binarySearch(CameraSession.SPEEDS,sample<2?400:100);
        }
        if(AERO)v.session.speed=java.util.Arrays.binarySearch(CameraSession.SPEEDS,sample==0?250:1000);
        v.kit.film=SAMPLES[sample];v.kit.recoverFilm(SAMPLES[sample],Gate.FULL,0);v.shutterButton();waiting=true;
    }
    private static void setupScene(Minecraft mc){
        var server=mc.getSingleplayerServer();
        if(server==null)return;
        server.execute(()->{
            var src=server.getPlayerList().getPlayers().getFirst().createCommandSourceStack();
            String[] commands={
                "gamemode spectator @s","time set midnight","weather clear","tp @s 2000.5 250 206.5 0 0",
                // Keep the test scene dark and uncluttered so the 800T red
                // halation ring can be judged around isolated bright sources.
                "forceload add 1992 218 2009 225",
                "fill 1992 249 218 2009 260 225 air",
                "fill 1992 249 224 2009 260 225 black_concrete",
                "fill 1992 249 218 2009 249 224 black_concrete",
                "setblock 1994 253 223 sea_lantern","setblock 1998 253 223 glowstone",
                "setblock 2002 253 223 shroomlight","setblock 2006 253 223 redstone_lamp[lit=true]",
                "setblock 2000 256 223 end_rod[facing=up]"
            };
            for(String command:commands)server.getCommands().performPrefixedCommand(src,command);
            if(AERO || CROSS){
                String[] day={"time set 9000","fill 1992 250 218 2009 260 225 air",
                    "fill 1992 249 218 2009 249 225 grass_block",
                    "fill 2003 250 222 2005 254 223 oak_leaves[persistent=true]",
                    "fill 1996 250 222 1997 254 223 birch_leaves[persistent=true]",
                    "fill 2002 250 222 2002 253 222 moss_block",
                    "fill 1998 250 222 1998 253 222 green_wool",
                    "fill 1999 250 222 1999 253 222 red_concrete",
                    "fill 1996 249 218 2005 249 220 grass_block",
                    "setblock 2002 250 219 fern","setblock 2001 250 219 short_grass",
                    "setblock 1999 249 219 farmland[moisture=7]","setblock 1999 250 219 wheat[age=5]",
                    "fill 2000 250 222 2000 253 222 white_concrete",
                    "fill 2001 250 222 2001 253 222 green_concrete"};
                for(String cmd:day)server.getCommands().performPrefixedCommand(src,cmd);
                if(AERO){
                    server.getCommands().performPrefixedCommand(src,"kill @e[tag=omt_nir_test]");
                    // Move leftover drops from earlier fixtures out of the frame.
                    server.getCommands().performPrefixedCommand(src,"tp @e[type=item,x=1995,y=249,z=218,dx=12,dy=3,dz=4] 1993 250 223");
                    server.getCommands().performPrefixedCommand(src,"fill 1996 250 218 2006 251 220 air");
                    server.getCommands().performPrefixedCommand(src,"tp @s 2001 250 205.5 0 3");
                    int x=1997;
                    for(String mob:new String[]{"cow","pig","mannequin","villager","sheep"}){
                        server.getCommands().performPrefixedCommand(src,"summon "+mob+" "+x+" 250 220.5 {NoAI:1b,Silent:1b,Rotation:[180f,0f],Tags:[omt_nir_test],DeathLootTable:'minecraft:empty'}");
                        x+=2;
                    }
                }
                return;
            }
            String[] patches={"white","light_gray","gray","black","red","orange","yellow","lime","cyan","blue","purple"};
            for(int i=0;i<patches.length;i++)
                server.getCommands().performPrefixedCommand(src,"setblock "+(2005-i)+" 251 223 "+patches[i]+"_concrete");
        });
    }
}
