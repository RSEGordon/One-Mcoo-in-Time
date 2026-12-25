package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

final class LaserTest {
    private static int time;
    private static final boolean GLASS=Boolean.getBoolean("mcoo.glassTest");
    private static void glass(Minecraft mc){
        int step=(time-60)/26;
        if(step==4){
            view.cycleScreen(-1);
            check(view.kit.screen==2,"reverse screen");
            view.onClose();mc.stop();return;
        }
        if((time-60)%26==0)view.screen(step);
        if((time-60)%26==9){
            net.minecraft.client.Screenshot.grab(mc.gameDirectory,"frame-"+System.currentTimeMillis()+"-"+step+".png",mc.gameRenderer.mainRenderTarget(),1,c->{});
        }
        if((time-60)%26==12){
            check(view.finderPower()==1,"loupe reset");
            view.toggleLoupe();
            if(view.slr())view.stopDown=true;
            check(view.finderPower()==(step==0?4:step==2?2:1),"loupe power "+step);
        }
        if((time-60)%26==22){
            check(view.waist()==(step==0) && view.rf()==(step==2) && view.focusScreen()==step,"glass "+step);
            net.minecraft.client.Screenshot.grab(mc.gameDirectory,"loupe-"+step+".png",mc.gameRenderer.mainRenderTarget(),1,c->{});
        }
    }
    private static final boolean PAPER=Boolean.getBoolean("mcoo.paperLaser");
    private static float initialYaw;
    private static void paperShot(int thirds){
        view.session.thirds=thirds;
        check(!Capture.busy() && !InstantPrint.waiting(),"paper ready");
        check(view.aperture()==8 && view.iso()==800 && !view.session.ae.fixedTime(),"automatic F8");
        System.out.println("STABLE instant shutter "+view.shutter()+" compensation "+thirds);
        view.shutterButton();
    }
    private static void paper(Minecraft mc){
        if(time==72 || time==81 || time==89){
            view.session.thirds=time==72?-9:time==81?9:0;
            view.overlay.invalidate();
        }
        if(time==78 || time==84)net.minecraft.client.Screenshot.grab(mc.gameDirectory,
                "instant-finder-"+time+".png",mc.gameRenderer.mainRenderTarget(),1,c->{});

        if(time==460)initialYaw=mc.player.getYRot();
        if(time>=460 && time<=492)mc.player.setYRot(initialYaw+(time-481)*.03f);
        if(time==500)mc.player.setYRot(initialYaw);
        switch(time){
            case 85 -> {
                check(view.kit.remaining()==8,"paper unchanged in finder");
                commands(mc,"setblock 2000 251 209 air","time set midnight");
            }
            case 110 -> {
                check(view.laserDamage.trace(view)!=null,"instant beam at lens");
                paperShot(-9);
            }
            case 230 -> paperShot(0);
            case 350,470 -> paperShot(9);
            case 520 -> commands(mc,"kill @e[tag=omt_laser_test]");
            case 590 -> {
                check(view.laserDamage.trace(view)==null,"instant no beam");
                paperShot(9);
            }
            case 650 -> {
                check(view.kit.remaining()==3,"five paper exposures");
                commands(mc,"time set 9000");
                System.out.println("STABLE paper folder "+Capture.albumRoot());
                view.onClose();mc.stop();
            }
        }
    }
    private static final boolean FILM=Boolean.getBoolean("mcoo.filmLaser");
    private static java.util.concurrent.CompletableFuture<Void> develop;
    private static void shoot(double speed){
        check(!Capture.busy(),"shutter ready "+speed);
        view.session.speed=java.util.Arrays.binarySearch(CameraSession.SPEEDS,speed);
        check(view.session.speed>=0 && view.shutter()==speed,"film shutter "+speed);
        view.shutterButton();
    }
    private static final float[] SWEEPS={0,.3f,1.2f,4.8f,9.6f};
    private static void sweep(Minecraft mc){
        int sample=(time-100)/50,step=(time-100)%50;
        if(sample<SWEEPS.length){
            float yaw=SWEEPS[sample]*(step-21)/20f;
            mc.player.setYRot(yaw);
            if(step==10){
                check(view.laserDamage.trace(view)!=null,"beam before sweep "+SWEEPS[sample]);
                shoot(1);
            }
        }else if(time==350){
            check(view.kit.remaining()==36-SWEEPS.length,"five equal shutter exposures");
            commands(mc,"kill @e[tag=omt_laser_test]","tp @s 2000.5 250 206.5 0 0",
                    "fill 1996 248 215 2004 255 215 air","time set 9000");
            PhotoWriter.rewind();
        }else if(time==380){
            var root=Capture.albumRoot();
            develop=java.util.concurrent.CompletableFuture.runAsync(()->{
                try(var dirs=java.nio.file.Files.list(root)){
                    var roll=FilmRoll.develop(dirs.filter(FilmRoll::selectable).findFirst().orElseThrow(),FilmProcess.PUSH_ONE);
                    System.out.println("STABLE sweep roll "+roll);
                }catch(Exception e){throw new AssertionError(e);}
            });
        }
        if(develop!=null && develop.isDone()){develop.join();view.onClose();mc.stop();develop=null;}
        if(time>850)throw new AssertionError("sweep timeout");
    }
    private static void film(Minecraft mc){
        if(time>=100 && Boolean.getBoolean("mcoo.sweep")){sweep(mc);return;}
        if(time>=217 && time<=234){
            double t=(time-216)/18.;
            commands(mc,"tp @s 2000.5 250 206.5 "+(2.5*t)+" "+(-1.5*t));
        }
        switch(time){
            case 90 -> {
                check(view.kit.remaining()==36,"no exposure while viewing");
                commands(mc,"setblock 2000 251 209 air","time set midnight",
                        "fill 1996 248 215 2004 255 215 black_concrete");
            }
            case 110 -> {
                check(view.laserDamage.trace(view)!=null,"laser at lens");
                check(view.kit.remaining()==36,"no burn from finder");
                shoot(1000);
            }
            case 145 -> shoot(125);
            case 180 -> shoot(4);
            case 215 -> shoot(1);
            case 255 -> commands(mc,"kill @e[tag=omt_laser_test]","tp @s 2000.5 250 206.5 0 0",
                    "fill 1996 248 215 2004 255 215 air","time set 9000");
            case 270 -> shoot(125);
            case 295 -> {
                var eye=mc.gameRenderer.mainCamera().position();
                commands(mc,"summon block_display 2000.4375 "+(eye.y-.0625)+" 212.5 {Tags:[omt_laser_test],block_state:{Name:'minecraft:quartz_block'},brightness:{block:15,sky:15},transformation:{scale:[0.125f,0.125f,0.0625f],translation:[0f,0f,0f],left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f]}}");
            }
            case 320 -> shoot(.5);
            case 390 -> {
                commands(mc,"kill @e[tag=omt_laser_test]");
                check(view.kit.remaining()==30,"six exposures");
                PhotoWriter.rewind();
            }
            case 420 -> {
                var root=Capture.albumRoot();
                develop=java.util.concurrent.CompletableFuture.runAsync(()->{
                    try(var folders=java.nio.file.Files.list(root)){
                        var dir=folders.filter(FilmRoll::selectable).findFirst().orElseThrow();
                        try(var frames=java.nio.file.Files.list(dir)){
                            var source=frames.filter(f->f.getFileName().toString().startsWith("005_")).findFirst().orElseThrow();
                            for(var process:FilmRoll.choices(dir))
                                LatentFrame.develop(source,root.resolve(process.name()+".png"),Stock.PORTRA,Gate.FULL,process);
                        }
                        var roll=FilmRoll.develop(dir,FilmProcess.PUSH_ONE);
                        System.out.println("STABLE laser developed "+roll);
                        try(var shots=java.nio.file.Files.list(roll)){
                            var photo=shots.filter(f->f.getFileName().toString().startsWith("006_") && f.toString().endsWith(".png")).findFirst().orElseThrow();
                            check(java.nio.file.Files.exists(java.nio.file.Path.of(photo+".holes")),"perforated base");
                            var cut=FilmDesk.export(java.nio.file.Path.of(photo.toString().replace(".png","")),true);
                            var image=javax.imageio.ImageIO.read(cut.toFile());
                            check((image.getRGB(image.getWidth()/2,image.getHeight()/2)>>>24)==0,"transparent cut");
                        }
                    }catch(Exception e){throw new AssertionError(e);}
                });
            }
        }
        if(develop!=null && develop.isDone()){
            develop.join();view.onClose();mc.stop();develop=null;
        }
        if(time>900)throw new AssertionError("film timeout");
    }
    private static Viewfinder view;
    private static void commands(Minecraft mc,String... lines){
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            var src=server.getPlayerList().getPlayers().getFirst().createCommandSourceStack();
            for(var line:lines)server.getCommands().performPrefixedCommand(src,line);
        });
    }
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
        System.out.println("STABLE laser "+message);
    }
    static void tick(Minecraft mc){
        time++;
        if(GLASS && time>60){glass(mc);return;}
        if(PAPER && time>60){paper(mc);return;}
        if(FILM && time>60){film(mc);return;}
        switch(time){
            case 10 -> {
                var axis=new Vec3(0,0,-1);
                check(LaserDamage.inside(new Vec3(0,0,-4),axis,5)
                    && !LaserDamage.inside(new Vec3(.04,0,-4),axis,5)
                    && !LaserDamage.inside(new Vec3(0,0,4),axis,5)
                    && !LaserDamage.inside(new Vec3(0,0,-6),axis,5),"axis, radius and range");
                commands(mc,"gamemode spectator @s","tp @s 2000.5 250 206.5 0 0","kill @e[tag=omt_laser_test]");
            }
            case 60 -> {
                var eye=mc.gameRenderer.mainCamera().position();
                commands(mc,"setblock 2000 251 209 stone",
                    "summon block_display 2000.4375 "+(eye.y-.0625)+" 212.5 {Tags:[omt_laser_test],block_state:{Name:'minecraft:quartz_block'},brightness:{block:15,sky:15},transformation:{scale:[0.125f,0.125f,0.0625f],translation:[0f,0f,0f],left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f]}}");
                mc.setScreenAndShow(view=new Viewfinder());
                if(PAPER && !GLASS){
                    view.changeBody(CameraKit.Body.INSTANT);
                    view.kit.memory.setProperty("memory.media.folder","LaserPaper"+System.currentTimeMillis());
                    view.kit.instant=Stock.COLOR;
                    view.kit.recoverFilm(Stock.COLOR,Gate.FULL,0);
                    view.mode(Exposure.Mode.M);
                    check(view.session.ae.mode==Exposure.Mode.A,"instant mode locked");
                    check(Math.abs(view.session.af.plane-CameraSession.INSTANT_FOCUS)<.001,"instant focus fixed");
                }else if(FILM || GLASS){
                    view.changeBody(CameraKit.Body.FILM);
                    if(GLASS){
                        commands(mc,"kill @e[tag=omt_laser_test]","setblock 2000 251 209 air","time set 9000");
                        view.screen(0);
                    }
                    view.kit.memory.setProperty("memory.media.folder","LaserFilm"+System.currentTimeMillis());
                    view.kit.manualWind=false;view.kit.film=Stock.PORTRA;view.kit.gate=Gate.FULL;
                    view.kit.recoverFilm(Stock.PORTRA,Gate.FULL,0);
                    view.kit.lens=LensSpec.TAK50;view.fitLens();view.session.af.manualDistance(6);
                    view.session.ae.mode=Exposure.Mode.M;view.session.stop=8;view.session.timing.nd=0;
                }else{
                    view.changeBody(CameraKit.Body.DIGITAL);
                    LaserDamage.repair(view,true);
                }
            }
            case 85 -> {
                for(int i=0;i<12;i++)view.laserDamage.dwell(view,123,.2f+i*.01f,.5f,1.78f);
                check(LaserDamage.count(view.kit)==0,"sweep ignored");
            }
            case 100 -> {
                check(LaserDamage.defect(view.kit)==0,"wall blocks");
                commands(mc,"setblock 2000 251 209 air");
            }
            case 115 -> {
                check(LaserDamage.count(view.kit)==1,"one stationary cluster");
                commands(mc,"tp @s 2000.5 250 206.5 3 -2");
            }
            case 135 -> {
                check(LaserDamage.count(view.kit)==2,"second projected position");
                check(LaserDamage.defect(view.kit)!=0,"digital hit");
                commands(mc,"setblock 2000 251 209 stone");
            }
            case 150 -> {
                view.kit.memory.setProperty("memory.media.folder","LaserLab");
                view.kit.photo=Capture.Format.PNG;
                view.shutterButton();
                System.out.println("STABLE laser photo "+Capture.albumRoot());
            }
            case 170 -> {
                check(!Capture.busy(),"random capture completed");
                // Force a row and a column for reproducible coverage, regardless of the random draw.
                String key="memory.laser.DIGITAL";
                check(view.kit.memory.containsKey(key+".seed") && view.kit.memory.containsKey(key+".1.seed"),"per-hit seeds");
                view.kit.memory.setProperty(key+".seed","1540097");
                view.kit.memory.setProperty(key+".1.seed","7702820");
                view.shutterButton();
            }
            case 190 -> {
                check(!Capture.busy(),"capture completed");
                commands(mc,"setblock 2000 251 209 air");
                view.changeBody(CameraKit.Body.FILM);
            }
            case 215 -> {
                check(LaserDamage.defect(view.kit)==0,"film unaffected");
                view.changeBody(CameraKit.Body.ACTION);
                check(LaserDamage.defect(view.kit)==0,"independent action sensor");
            }
            case 245 -> {
                check(LaserDamage.defect(view.kit)!=0,"action hit");
                view.bag();
                check(view.equipment.hit(410,330)==86,"repair button");
                view.kit.memory.setProperty("memory.laser.ACTION.line","true");
                view.equipment.choose(view,86);
                check(LaserDamage.defect(view.kit)!=0,"mapping cannot repair a line");
                LaserDamage.repair(view,true);
                check(LaserDamage.defect(view.kit)==0,"action repair");
                view.changeBody(CameraKit.Body.DIGITAL);
                check(LaserDamage.defect(view.kit)!=0,"digital retained");
                view.kit.memory.remove("memory.laser.DIGITAL.line");
                view.kit.memory.setProperty("memory.laser.DIGITAL.1.line","true");
                LaserDamage.repair(view);
                check(LaserDamage.count(view.kit)==1,"mixed defect mapping");
                LaserDamage.repair(view,true);
                check(LaserDamage.count(view.kit)==0 && !view.kit.memory.containsKey("memory.laser.DIGITAL.1.seed"),"all clusters cleared");
                commands(mc,"kill @e[tag=omt_laser_test]");
                view.onClose();
            }
            case 255 -> mc.stop();
        }
    }
}
