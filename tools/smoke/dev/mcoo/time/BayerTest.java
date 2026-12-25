package dev.mcoo.time;

import java.nio.file.*;
import net.minecraft.client.Minecraft;
import static org.lwjgl.glfw.GLFW.*;

/** Run in stableLab only. Exercise the actual shutter, worker, playback and non-destructive edit. */
final class BayerTest {
    private static Viewfinder v;
    private static int time;
    private static Path dir;
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label+": "+Capture.status);}
    private static Path last(String suffix)throws Exception{
        try(var files=Files.list(dir)){
            return files.filter(p->p.toString().endsWith(suffix)).max(Path::compareTo).orElseThrow();
        }
    }
    static void tick(Minecraft mc){
        try{
            if(time>=241 && Capture.busy())return;
            switch(++time){
            case 8 -> {
                var server=mc.getSingleplayerServer();server.execute(()->{
                    var src=server.getPlayerList().getPlayers().getFirst().createCommandSourceStack();
                    for(var line:new String[]{"gamemode spectator @s","time set midnight","tp @s 1700.5 270 214.5 0 0"})server.getCommands().performPrefixedCommand(src,line);
                });
            }
            case 45 -> {
                check(Capture.supportsHdr(),"HDR unavailable");mc.setScreenAndShow(v=new Viewfinder());v.changeBody(CameraKit.Body.DIGITAL);
                v.kit.memory.setProperty("memory.media.folder","BayerTest_"+System.currentTimeMillis());dir=Capture.albumRoot();
                System.out.println("STABLE Bayer directory "+dir);
                v.kit.lens=LensSpec.STANDARD;v.fitLens();v.flash.enabled=false;
                var s=v.session;s.timing=new TimedDrive();s.ae.mode=Exposure.Mode.M;s.ae.autoIso=false;
                s.sensitivity=Exposure.BASE;s.stop=CameraSession.F4;s.speed=CameraSession.DEFAULT_SPEED;s.af.manualDistance(12.5f);
                s.white=CameraSession.CUSTOM;s.ae.customK=4300;s.ae.tint=-3;
            }
            case 70 -> {v.kit.photo=Capture.Format.BAYER;v.shutterButton();}
            case 82 -> {
                Path file=last(".dng");check(Files.isRegularFile(last(".png")),"companion PNG");
                var preview=Negative.read(file,0,0,1280,Recipe.PRESETS[0]);check(preview.asShot()==4300,"custom WB");
                javax.imageio.ImageIO.write(preview.image(),"png",dir.getParent().resolve("internal.png").toFile());
                System.out.println("STABLE Bayer + PNG "+preview.caption());
                v.kit.photo=Capture.Format.BOTH;v.shutterButton();
            }
            case 96 -> {
                check(Negative.read(last(".dng"),0,0,1280,Recipe.PRESETS[0]).asShot()==4300,"linear");
                check(Negative.read(last(".exr"),0,0,1280,Recipe.PRESETS[0]).asShot()==4300,"float");
                System.out.println("STABLE Linear DNG and EXR as-shot 4300 K");
                v.kit.photo=Capture.Format.BAYER_ONLY;v.session.timing.aspect=3;v.session.ae.customK=7200;v.session.ae.tint=4;
                v.session.sensitivity=9;v.shutterButton();
            }
            case 110 -> {
                var raw=Negative.read(last(".dng"),0,0,1280,Recipe.PRESETS[0]);
                check(raw.asShot()==7200 && raw.image().getWidth()==raw.image().getHeight(),"square as-shot");
                System.out.println("STABLE square "+raw.image().getWidth()+" "+raw.caption());
                v.album.show(dir,Recipe.PRESETS[0],CameraKit.Body.DIGITAL);
            }
            case 131 -> v.album.key(GLFW_KEY_ENTER);
            case 145 -> v.album.key(GLFW_KEY_D);
            case 158 -> {v.album.key(GLFW_KEY_UP);v.album.key(GLFW_KEY_LEFT_BRACKET);}
            case 175 -> v.album.key(GLFW_KEY_ENTER);
            case 204 -> {
                try(var files=Files.list(dir)){
                    var all=files.toList();check(all.stream().filter(p->p.toString().endsWith(".dng")).count()==3,"originals");
                    check(all.stream().anyMatch(p->p.getFileName().toString().contains("_EDIT_")),"RAW edit");
                }
                System.out.println("STABLE Bayer RAW edit and originals OK");
                v.album.close();v.session.timing.aspect=0;v.session.timing.noise=1;
                check(!v.capture.startDrive(false),"multi-frame CFA should be blocked");
                v.session.timing.noise=0;v.session.timing.nd=5;v.session.sensitivity=Exposure.BASE;
                v.session.speed=java.util.Arrays.binarySearch(CameraSession.SPEEDS,8.);v.shutterButton();
            }
            case 226 -> {
                var longShot=Negative.read(last(".dng"),0,0,1280,Recipe.PRESETS[0]);
                check(longShot.caption().contains("1/8 ") && longShot.image().getWidth()==1280,"long exposure");
                System.out.println("STABLE Bayer long exposure "+longShot.caption());
                v.session.speed=CameraSession.DEFAULT_SPEED;v.session.timing.nd=0;v.session.timing.size=4;
                v.session.sensitivity=1;v.session.ae.customK=5600;v.session.ae.tint=0;v.shutterButton();
            }
            case 242 -> {
                var scaled=Negative.read(last(".dng"),0,0,4096,Recipe.PRESETS[0]);
                check(scaled.image().getWidth()==1920 && scaled.asShot()==5600,"2x resolve");
                System.out.println("STABLE Bayer scaled "+scaled.caption());
                v.kit.photo=Capture.Format.PNG;
                v.session.timing.size=3;
                v.shutterButton();
            }
            case 246,250 -> {
                try(var stream=javax.imageio.ImageIO.createImageInputStream(last(".png").toFile())){
                    var reader=javax.imageio.ImageIO.getImageReaders(stream).next();
                    try{
                        reader.setInput(stream);
                        int edge=time==246?3840:7680;
                        check(reader.getWidth(0)==edge && reader.getHeight(0)==edge*9/16,"high resolution "+edge);
                        System.out.println("STABLE photo "+edge+" x "+reader.getHeight(0));
                    }finally{reader.dispose();}
                }
                if(time==246){v.session.timing.size=5;v.shutterButton();}
                else {System.out.println("STABLE done");mc.stop();}
            }
        }}catch(Exception e){throw new AssertionError(e);}
    }
}
