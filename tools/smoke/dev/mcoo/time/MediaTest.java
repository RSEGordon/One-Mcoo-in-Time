package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.entity.decoration.ItemFrame;
import static org.lwjgl.glfw.GLFW.*;
import static dev.mcoo.time.share.MediaPacket.*;
import java.nio.file.*;

final class MediaTest {
    private static int t,starts,stops;
    private static Path still;
    private static Viewfinder v;
    private static void log(String s){System.out.println("STABLE "+s);}
    private static void command(Minecraft mc,String... cmds){
        var s=mc.getSingleplayerServer();s.execute(()->{var player=s.getPlayerList().getPlayers().getFirst();
            for(String c:cmds)s.getCommands().performPrefixedCommand(player.createCommandSourceStack(),c);});
    }
    private static void key(Minecraft mc,int k){var e=new KeyEvent(k,0,0);var screen=mc.gui.screen();if(screen!=null){screen.keyPressed(e);screen.keyReleased(e);}else RideRecorder.key(mc,e);}
    private static void shot(Minecraft mc,String name){net.minecraft.client.Screenshot.grab(mc.gameDirectory,name+".png",mc.gameRenderer.mainRenderTarget(),1,c->{});}
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static void tick(Minecraft mc){
        if(Capture.busy())return;
        switch(++t){
            case 10 -> command(mc,"omt wall on","gamemode creative @s","tp @s 1700.5 250 206.5 0 0","time set midnight","kill @e[tag=mediaTest]",
                    "fill 1693 250 207 1707 260 224 air","fill 1696 249 205 1704 249 220 stone","fill 1699 250 209 1701 254 209 stone",
                    "summon sheep 1700.5 250 212 {Tags:[\"mediaTest\"],NoAI:1b,Silent:1b}");
            case 50 -> {
                mc.setScreenAndShow(v=new Viewfinder());v.changeBody(CameraKit.Body.DIGITAL);v.session.timing=new TimedDrive();
                v.session.af.select(Focus.Mode.CONTINUOUS);v.session.af.target=Focus.Target.MOB;v.session.af.center();
                v.kit.curve=CameraCurve.find("LogC4");v.kit.log=true;v.kit.photo=Capture.Format.LOG_TIFF;
                v.flash.enabled=false;v.kit.lens=LensSpec.FREE;v.fitLens();v.mode(Exposure.Mode.A);
                v.apertureItem().commit().accept(14);check(v.diffraction()==0,"f6.3");
                v.apertureItem().commit().accept(18);check(v.diffraction()>0,"f16");
                mc.getSoundManager().addListener((sound,event,range)->{switch(sound.getIdentifier().getPath()){case "rec_start"->starts++;case "rec_stop"->stops++;}});
                log("gallery="+GalleryClient.online()+" curves="+CameraCurve.ALL.size());
            }
            case 70 -> {check(!v.session.af.tracking(),"wall");command(mc,"fill 1699 250 209 1701 254 209 air");}
            case 90 -> {log("subject "+v.session.af.kind+" "+v.session.af.state);check(v.session.af.tracking(),"visible target");key(mc,GLFW_KEY_SPACE);}
            case 95 -> {v.kit.photo=Capture.Format.TIFF;key(mc,GLFW_KEY_SPACE);}
            case 97 -> {
                try(var images=Files.list(MediaFolders.media(CameraKit.Body.DIGITAL))){still=images.filter(f->f.toString().endsWith(".tif")).max(java.util.Comparator.comparingLong(f->f.toFile().lastModified())).orElseThrow();}
                catch(Exception e){throw new AssertionError(e);}
            }
            case 98 -> command(mc,"fill 1699 250 209 1701 254 209 stone");
            case 100 -> key(mc,GLFW_KEY_V);
            case 110 -> check(!v.session.af.tracking(),"lost on occlusion");
            case 134 -> key(mc,GLFW_KEY_V);
            case 158 -> {
                log("LogC4 "+LogRecorder.lastSaved);v.changeBody(CameraKit.Body.ACTION);v.kit.log=false;
                key(mc,GLFW_KEY_N);check(v.session.af.manual() && v.session.af.target==Focus.Target.OFF,"action focus");
                v.changeBody(CameraKit.Body.DIGITAL);v.onClose();
                command(mc,"fill 1699 250 209 1701 254 209 air","summon minecart 1700.5 250 206.5 {Tags:[\"mediaTest\"]}","ride @s mount @e[type=minecart,sort=nearest,limit=1]");
            }
            case 177 -> {check(mc.player.isPassenger(),"mount");key(mc,GLFW_KEY_F6);check(RideRecorder.running(),"quick start");}
            case 189 -> key(mc,GLFW_KEY_P);
            case 215 -> command(mc,"ride @s dismount");
            case 247 -> {
                check(mc.gui.screen() instanceof MediaConsole,"auto review");log("ride "+LogRecorder.lastSaved+" cues "+starts+"/"+stops);
                key(mc,GLFW_KEY_RIGHT);key(mc,GLFW_KEY_SPACE);
            }
            case 262 -> {shot(mc,"monitor110");key(mc,GLFW_KEY_SPACE);key(mc,GLFW_KEY_O);key(mc,GLFW_KEY_ENTER);}
            case 300 -> {key(mc,GLFW_KEY_S);key(mc,GLFW_KEY_S);}
            case 344 -> {key(mc,GLFW_KEY_TAB);log("share "+GalleryClient.status);}
            case 359 -> {check(!GalleryClient.works.isEmpty(),"gallery list");key(mc,GLFW_KEY_ENTER);}
            case 400 -> {
                log("download "+GalleryClient.status);key(mc,GLFW_KEY_ESCAPE);
                command(mc,"tp @s 1700.5 250 206.5 0 0","fill 1699 250 210 1701 253 210 stone");
                var s=mc.getSingleplayerServer();s.execute(()->{
                    var level=s.overworld();var frame=new ItemFrame(level,new net.minecraft.core.BlockPos(1700,251,209),net.minecraft.core.Direction.NORTH);
                    frame.addTag("mediaTest");level.addFreshEntity(frame);
                });
            }
            case 423 -> {
                var image=new java.awt.image.BufferedImage(300,300,1);var g=image.createGraphics();g.setColor(java.awt.Color.ORANGE);g.fillRect(0,0,300,300);g.dispose();
                log("confirm "+WallPrint.toggle(image));log("frame "+WallPrint.toggle(image));
            }
            case 454 -> {
                var frames=mc.level.getEntitiesOfClass(ItemFrame.class,mc.player.getBoundingBox().inflate(6));
                check(frames.stream().anyMatch(f->WallPrint.lookup(f)!=null),"shared wall");log("mounted="+GalleryClient.status);shot(mc,"gallery110");
            }
            case 465 -> mc.setScreenAndShow(new MediaConsole(still));
            case 485 -> {for(int i=0;i<4;i++)key(mc,GLFW_KEY_DOWN);key(mc,GLFW_KEY_RIGHT);key(mc,GLFW_KEY_RIGHT);key(mc,GLFW_KEY_RIGHT);key(mc,GLFW_KEY_ENTER);}
            case 510 -> {key(mc,GLFW_KEY_S);key(mc,GLFW_KEY_S);}
            case 550 -> {key(mc,GLFW_KEY_TAB);log("photo "+GalleryClient.status);}
            case 560 -> {check(GalleryClient.works.stream().anyMatch(w->w.kind()==PHOTO),"photo sharing");key(mc,GLFW_KEY_ESCAPE);}
            case 570 -> {
                command(mc,"gamemode spectator @s","tp @s 1700.5 290 206.5 0 0","fill 1680 280 255 1720 304 255 black_concrete",
                        "fill 1693 287 254 1695 297 254 sea_lantern","setblock 1708 291 254 stone","setblock 1708 292 254 torch",
                        "fill 1690 287 254 1691 297 254 wall_torch[facing=north]");
                mc.setScreenAndShow(v=new Viewfinder());v.changeBody(CameraKit.Body.DIGITAL);v.kit.photo=Capture.Format.BOTH;v.flash.enabled=false;
                v.kit.lens=LensSpec.FREE;v.fitLens();v.zoom(Math.log(32/v.mm())/.085);v.session.af.manualDistance(48);v.session.timing=new TimedDrive();v.mode(Exposure.Mode.A);v.kit.meter=3;
            }
            case 600 -> {v.apertureItem().commit().accept(14);v.starLevel(3);key(mc,GLFW_KEY_SPACE);}
            case 608 -> {v.apertureItem().commit().accept(18);v.starLevel(0);key(mc,GLFW_KEY_SPACE);}
            case 617 -> {v.starLevel(3);key(mc,GLFW_KEY_SPACE);}
            case 632 -> {v.onClose();command(mc,"gamemode creative @s","tp @s 1700.5 250 206.5 0 0");}
            case 640 -> {log("done");mc.stop();}
        }
    }
}
