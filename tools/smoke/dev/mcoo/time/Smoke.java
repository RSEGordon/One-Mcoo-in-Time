package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import static org.lwjgl.glfw.GLFW.*;

/** Test-only mixin fixture. Run in an isolated, disposable world with the release JAR. */
public final class Smoke {
    private static int t,beeps,frames;
    private static int paperBefore,filmBefore;
    private static long bench;
    private static Viewfinder v;
    private static void report(String message){System.out.println("STABLE "+message);}
    private static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static void tap(int key){mod(key,0);}
    private static void mod(int key,int flags){var e=new KeyEvent(key,0,flags);v.keyPressed(e);v.keyReleased(e);}
    private static void fixture(Minecraft mc){
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            var src=server.getPlayerList().getPlayers().getFirst().createCommandSourceStack();
            for(String cmd:new String[]{"gamemode spectator @s","time set midnight","tp @s 1700.5 250 206.5 0 0",
                    "fill 1693 250 209 1706 257 224 air","fill 1687 249 225 1712 262 225 black_concrete",
                    "setblock 1700 252 224 sea_lantern","setblock 1696 251 224 glowstone","setblock 1704 251 224 shroomlight",
                    "setblock 1692 253 224 redstone_torch","setblock 1708 253 224 lantern","fill 1697 253 225 1703 258 225 air",
                    "setblock 1694 264 280 lantern","setblock 1700 264 280 sea_lantern","setblock 1706 263 280 stone","setblock 1706 264 280 torch"})
                server.getCommands().performPrefixedCommand(src,cmd);
        });
    }
    private static void layoutChecks(){
        for(var body:CameraKit.Body.values()){
            v.changeBody(body);
            for(var layout:CameraKit.Layout.values()){
                if(body==CameraKit.Body.DIGITAL?layout==CameraKit.Layout.DJI:layout!=v.kit.layout)continue;
                v.kit.layout=layout;
                for(var dial:CameraMenu.Dial.values()){
                    if(!v.kit.digital() && dial!=CameraMenu.Dial.PHOTO)continue;
                    v.setDial(dial);
                    boolean alternate=v.kit.digital() && layout!=CameraKit.Layout.SONY;
                    v.settings.show(v);
                    v.settings.key(GLFW_KEY_END);
                    v.settings.key(GLFW_KEY_HOME);
                    v.settings.key(GLFW_KEY_TAB);
                    require(!v.settings.open,"Home/End navigation "+layout);
                    for(int tab=0;tab<4;tab++){
                        var catalog=new MenuCatalog(v,()->{},false,alternate,tab);
                        require(!catalog.groups().isEmpty(),"empty menu");
                        if(v.kit.digital() && !alternate){
                            for(var id:dial==CameraMenu.Dial.PHOTO?SettingId.PHOTO:SettingId.VIDEO){
                                var item=catalog.setting(id);
                                require(item.option()!=null && item.commit()!=null && item.current()>=item.min() && item.current()<=item.max(),id.name());
                            }
                        }
                    }
                }
                v.setDial(CameraMenu.Dial.PHOTO);
            }
        }
        v.changeBody(CameraKit.Body.DIGITAL);v.kit.layout=CameraKit.Layout.SONY;
        report("menus and Fn OK");
    }
    private static void photoLab(Minecraft mc){
        switch(++t){
            case 10 -> fixture(mc);
            case 50 -> {
                mc.setScreenAndShow(v=new Viewfinder());layoutChecks();
                v.changeBody(CameraKit.Body.FILM);v.screen(1);v.kit.lens=LensSpec.TAK50;v.fitLens();
                v.kit.memory.setProperty("memory.media.folder","Mirror"+System.currentTimeMillis());
                v.kit.recoverFilm(v.kit.film,v.kit.gate,0);
                v.session.af.manualDistance(16);v.session.ae.mode=Exposure.Mode.M;
                v.session.speed=CameraSession.DEFAULT_SPEED;v.session.stop=CameraSession.F8;
                v.session.drive=0;v.mirrorLock=true;tap(GLFW_KEY_K);
                require(v.stopDown,"stop down");
            }
            case 62 -> {tap(GLFW_KEY_SPACE);require(v.mechanism.lifted(System.nanoTime()),"mirror lift");}
            case 64 -> {tap(GLFW_KEY_ESCAPE);require(!v.mechanism.lifted(System.nanoTime()),"cancel lift");}
            case 73 -> {filmBefore=v.kit.remaining();v.shutterButton();}
            case 114 -> {
                if(Capture.busy()){t--;return;}
                require(v.kit.remaining()==filmBefore-1,"mirror exposure");
                v.changeBody(CameraKit.Body.INSTANT);v.kit.instant=Stock.COLOR;
                v.kit.recoverFilm(Stock.COLOR,Gate.FULL,8);v.kit.reload();
                require(InstantPrint.waiting() && v.kit.remaining()==8,"slide");
                v.kit.ui.put("paperAutoFlash",true);v.kit.ui.put("paperTemp",12);v.kit.ui.put("rollers",2);
            }
            case 132,183,225 -> net.minecraft.client.Screenshot.grab(mc.gameDirectory,"paper-phase-"+t+".png",mc.gameRenderer.mainRenderTarget(),1,c->{});
            case 140 -> {
                var m=v.settings;m.show(v);
                m.click(350,265,false); // paper chemistry
                m.click(350,100,false); // roller control
                m.key(GLFW_KEY_DOWN);m.key(GLFW_KEY_ENTER);
                require(v.kit.ui.get("rollers",0,0,3)==3,"paper submenu item");
                m.key(GLFW_KEY_ESCAPE);require(m.open,"paper parent menu");
            }
            case 145 -> net.minecraft.client.Screenshot.grab(mc.gameDirectory,"paper-menu.png",mc.gameRenderer.mainRenderTarget(),1,c->{});
            case 150 -> {v.settings.key(GLFW_KEY_ESCAPE);v.session.thirds=9;v.shutterButton();}
            case 260 -> {
                require(v.kit.remaining()==7,"paper exposure");
                v.kit.ui.put("paperAutoFlash",false);v.kit.ui.put("paperTemp",21);v.kit.ui.put("rollers",0);
                report("lift, cancellation, slide, cold paper OK");v.onClose();mc.stop();
            }
        }
    }
    private static Exposure.Reading fixed;
    private static void filmMeter(Minecraft mc){
        switch(++t){
            case 45 -> {
                mc.setScreenAndShow(v=new Viewfinder());
                v.changeBody(CameraKit.Body.FILM);v.autoMeter(true);
                v.meterMode(0);
            }
            case 62 -> {
                require(v.histogram.sampled!=0 && v.session.ae.mode==Exposure.Mode.A,"continuous meter");
                tap(GLFW_KEY_U);require(v.session.ae.locked,"AE lock");
                fixed=v.reading();
                v.histogram.correction+=2;
                v.autoMeter(false);
                require(!v.session.ae.locked && v.reading().equals(fixed),"manual handover");
                v.session.resetShooting();
                require(v.session.ae.mode==Exposure.Mode.M,"manual reset");
                v.changeBody(CameraKit.Body.DIGITAL);v.changeBody(CameraKit.Body.FILM);
                fixed=v.reading();
            }
            case 70 -> {
                require(v.histogram.sampled==0 && !v.kit.filmAutoMeter,"meter still active");
                var tab=new KeyEvent(GLFW_KEY_TAB,0,0);
                v.keyPressed(tab);v.keyPressed(tab);v.keyReleased(tab);
                require(v.settings.open,"Tab repeats");
                tap(GLFW_KEY_END);tap(GLFW_KEY_HOME);tap(GLFW_KEY_TAB);
                require(!v.settings.open,"menu exit");
                var j=new KeyEvent(GLFW_KEY_J,0,0);
                v.keyPressed(j);v.keyPressed(j);v.keyReleased(j);
                require(v.handMeter.open,"J repeats");
            }
            case 80 -> {
                require(Float.isFinite(v.handMeter.held),"no reading");
                report("film held "+v.handMeter.held);
                net.minecraft.client.Screenshot.grab(mc.gameDirectory,"meter140.png",mc.gameRenderer.mainRenderTarget(),1,c->{});
                tap(GLFW_KEY_RIGHT);tap(GLFW_KEY_SPACE);
            }
            case 83,86,89,92 -> {
                require(Float.isFinite(v.handMeter.held),"invalid meter mode "+v.kit.meter);
                v.meterMode((t-80)/3);
                tap(GLFW_KEY_SPACE);
            }
            case 96 -> {
                require(Float.isFinite(v.handMeter.held) && !v.handMeter.requested,"remeasure");
                tap(GLFW_KEY_J);
                require(!v.handMeter.open && fixed.equals(v.reading()) && v.histogram.correction==0,"meter changed dials");
                v.meterMode(0);
                v.autoMeter(true);
            }
            case 105 -> {
                require(v.session.ae.mode==Exposure.Mode.A && v.histogram.sampled!=0,"resume auto");
                v.onClose();report("film meter OK");report("done");mc.stop();
            }
        }
    }
    public static void tick(){
        var mc=Minecraft.getInstance();
        if(mc.player==null || mc.level==null)return;
        if(Boolean.getBoolean("mcoo.galleryTest")){GalleryTest.tick(mc);return;}
        if(Boolean.getBoolean("mcoo.flashbackTest")){FlashbackTest.tick(mc);return;}
        if(mc.getSingleplayerServer()==null || !mc.gameDirectory.toPath().toAbsolutePath().normalize().endsWith("stableLab"))throw new AssertionError("sandbox only");
        if(Boolean.getBoolean("mcoo.filmMeter")){filmMeter(mc);return;}
        if(Boolean.getBoolean("mcoo.photoLab")){photoLab(mc);return;}
        if(Boolean.getBoolean("mcoo.autoInput")){AutoInputTest.tick(mc);return;}
        if(Boolean.getBoolean("mcoo.laserTest") || Boolean.getBoolean("mcoo.filmLaser")){LaserTest.tick(mc);return;}
        if(Boolean.getBoolean("mcoo.tabsTest")){AlbumTabsTest.tick(mc);return;}
        if(Boolean.getBoolean("mcoo.grainTest")){GrainTest.run();mc.stop();return;}
        if(Boolean.getBoolean("mcoo.baseTest") || Boolean.getBoolean("mcoo.crossTest") || Boolean.getBoolean("mcoo.specialTest") || Boolean.getBoolean("mcoo.aeroTest")){SpecialMediaTest.tick(mc);return;}
        if(Boolean.getBoolean("mcoo.inputChart")){InputChart.tick(mc);return;}
        if(Boolean.getBoolean("mcoo.soundTest")){SoundTest.tick(mc);return;}
        if(Boolean.getBoolean("mcoo.mediaTest")){MediaTest.tick(mc);return;}
        if(Boolean.getBoolean("mcoo.albumTest")){AlbumTest.tick(mc);return;}
        if(Boolean.getBoolean("mcoo.mountTest")){MountTest.tick(mc);return;}
        if(Boolean.getBoolean("mcoo.bench")){VideoBench.tick(mc);return;}
        if(Boolean.getBoolean("mcoo.fieldTest")){FieldTest.tick(mc);return;}
        if(Boolean.getBoolean("mcoo.videoAspect")){VideoAspectTest.tick(mc);return;}
        if(Boolean.getBoolean("mcoo.cropTest")){CropTest.tick(mc);return;}
        if(Capture.busy())return;
        if(Boolean.getBoolean("mcoo.flashTest")){FlashTest.tick(mc);return;}
        if(Boolean.getBoolean("mcoo.bayerTest")){BayerTest.tick(mc);return;}
        switch(++t){
            case 8 -> fixture(mc);
            case 45 -> {
                mc.setScreenAndShow(v=new Viewfinder());v.changeBody(CameraKit.Body.DIGITAL);
                report(v.capture.clair.profile());v.kit.layout=CameraKit.Layout.SONY;
                v.kit.photo=Capture.supportsHdr()?Capture.Format.BOTH:Capture.Format.PNG;
                v.kit.lens=LensSpec.FREE;v.fitLens();v.zoom(Math.log(35./v.mm())/.085);
                var s=v.session;s.timing=new TimedDrive();s.ae.mode=Exposure.Mode.A;s.ae.autoIso=false;
                s.sensitivity=3;s.white=s.look=s.thirds=0;v.kit.meter=3;s.recipe=Recipe.PRESETS[0];
                s.af.manualDistance(17.5f);v.flash.enabled=false;v.kit.scale(0);tap(GLFW_KEY_SLASH);
            }
            case 50 -> {v.kit.scale(7);v.starLevel(2);}
            case 60 -> {for(int i=0;i<3;i++)tap(GLFW_KEY_RIGHT);tap(GLFW_KEY_ENTER);require(v.folders.open,"output dialog");}
            case 69 -> {
                v.folders.type("../bad");tap(GLFW_KEY_ENTER);require(v.folders.open,"unsafe folder");
                mod(GLFW_KEY_A,GLFW_MOD_CONTROL);v.folders.type("Studio16");tap(GLFW_KEY_ENTER);
                require(MediaFolders.name().equals("Studio16"),"folder persistence");
            }
            case 78 -> {v.kit.scale(1);tap(GLFW_KEY_SLASH);for(int i=0;i<3;i++)tap(GLFW_KEY_DOWN);tap(GLFW_KEY_ENTER);require(v.settings.open,"menu");}
            case 88 -> {tap(GLFW_KEY_ESCAPE);tap(GLFW_KEY_F5);for(int i=0;i<4;i++)tap(GLFW_KEY_DOWN);}
            case 99 -> {tap(GLFW_KEY_RIGHT);for(int i=0;i<3;i++)tap(GLFW_KEY_DOWN);require(v.session.look==4 && v.session.white==3,"live preview");}
            case 109 -> {tap(GLFW_KEY_ESCAPE);require(v.session.look==0 && v.session.white==0,"cancel");mod(GLFW_KEY_O,GLFW_MOD_SHIFT);}
            case 120 -> {
                tap(GLFW_KEY_ENTER);v.starLevel(0);v.apertureItem().commit().accept(18);
                v.session.optics.coating=v.session.optics.diffuser=0;bench=System.nanoTime();frames=v.sampleSeed;tap(GLFW_KEY_SPACE);
            }
            case 132 -> {v.session.optics.coating=2;tap(GLFW_KEY_SPACE);}
            case 142 -> {v.session.optics.coating=0;v.session.optics.diffuser=1;v.session.optics.grade=2;tap(GLFW_KEY_SPACE);}
            case 152 -> {v.session.optics.diffuser=2;tap(GLFW_KEY_SPACE);}
            case 162 -> {v.session.optics.diffuser=0;v.starLevel(2);tap(GLFW_KEY_SPACE);}
            case 176 -> {
                v.kit.scale(0);mc.getSoundManager().addListener((sound,event,range)->{
                    if(sound.getIdentifier().toString().equals("one_mcoo_in_time:focus")){
                        require(v.session.af.state==Focus.State.LOCK,"beep without lock");beeps++;
                    }
                });
                v.session.af.select(Focus.Mode.SINGLE);v.session.af.target=Focus.Target.OFF;v.session.af.motor=1;
            }
            case 190 -> {report("ms/frame "+(System.nanoTime()-bench)/1e6/(v.sampleSeed-frames));require(beeps==0,"startup");v.session.af.touch(.5f,.55f);}
            case 211 -> {require(beeps==1,"AF-S");v.session.af.select(Focus.Mode.CONTINUOUS);v.session.af.touch(.4f,.6f);}
            case 247 -> {require(beeps==2,"AF-C");v.session.af.select(Focus.Mode.MANUAL);v.session.af.touch(.5f,.5f);}
            case 256 -> {require(beeps==2,"MF");v.session.af.select(Focus.Mode.DMF);v.session.af.refocus();}
            case 282 -> {
                require(beeps==3,"DMF");v.settings.direct(v,3);for(int i=0;i<3;i++)tap(GLFW_KEY_DOWN);
                tap(GLFW_KEY_ENTER);tap(GLFW_KEY_HOME);tap(GLFW_KEY_ENTER);tap(GLFW_KEY_ESCAPE);
                require(!v.kit.focusSound,"mute");v.session.af.refocus();
            }
            case 307 -> {require(beeps==3,"muted");v.kit.focusSound=true;v.setDial(CameraMenu.Dial.MOVIE);v.session.af.select(Focus.Mode.SINGLE);v.session.af.touch(.5f,.5f);}
            case 329 -> {require(beeps==3,"video");v.setDial(CameraMenu.Dial.PHOTO);v.kit.save();v.session.timing.noise=1;tap(GLFW_KEY_SPACE);}
            case 332 -> {report("stack "+Capture.status);v.session.timing.noise=0;v.flash.enabled=true;tap(GLFW_KEY_SPACE);}
            case 333 -> {v.flash.enabled=false;v.kit.log=false;tap(GLFW_KEY_V);}
            case 358 -> tap(GLFW_KEY_V);
            case 364 -> {report("video "+Capture.status);tap(GLFW_KEY_BACKSPACE);}
            case 390 -> {require(v.album.open,"playback");tap(GLFW_KEY_ESCAPE);layoutChecks();}
            case 399 -> {v.onClose();mc.setScreenAndShow(v=new Viewfinder());}
            case 411 -> {
                require(!Capture.busy() && v.session.white==0,"reopen");
                tap(GLFW_KEY_X);require(v.menu,"Fn open");tap(GLFW_KEY_DOWN);require(v.selected==6,"Fn 2x6");
                tap(GLFW_KEY_ENTER);require(v.picker!=null,"Fn picker");tap(GLFW_KEY_ESCAPE);tap(GLFW_KEY_ESCAPE);
                if(Capture.supportsHdr()){v.kit.log=true;tap(GLFW_KEY_V);}
            }
            case 433 -> {if(Capture.supportsHdr())tap(GLFW_KEY_V);}
            case 455 -> {
                v.kit.log=false;v.changeBody(CameraKit.Body.FILM);
                v.filmGate(Gate.M66.ordinal());
                checkGlass(LensSpec.MF120,LensSpec.MFOPAL);
                v.filmGate(Gate.FULL.ordinal());
                v.kit.recoverFilm(Stock.VELVIA,Gate.FULL,0);
                checkGlass(LensSpec.SWIRL,LensSpec.BRASS85,LensSpec.BUBBLE,LensSpec.CY50,LensSpec.CY85,LensSpec.MIRROR);
                v.equipment.show(1);v.equipment.choose(v,51);v.equipment.choose(v,1);v.equipment.choose(v,20);
                require(v.kit.lens==LensSpec.BRASS85,"135 mount");
                report("film bokeh mounts and manual focus OK");
                v.kit.wind();filmBefore=v.kit.remaining();require(filmBefore>1,"film");tap(GLFW_KEY_SPACE);
            }
            case 460 -> {
                if(Capture.busy() || v.kit.remaining()==filmBefore){t--;return;}
                report("film consumed "+filmBefore+" -> "+v.kit.remaining()+" status="+Capture.status);
                require(v.kit.remaining()<filmBefore && v.kit.remaining()>=0,"roll advance");
                boolean wind=v.kit.needsWind();
                v.equipment.show(1);v.equipment.choose(v,51);v.equipment.choose(v,2);v.equipment.choose(v,20);
                require(v.kit.lens==LensSpec.BUBBLE && v.kit.remaining()==filmBefore-1 && v.kit.needsWind()==wind,"loaded lens swap");
                if(v.kit.needsWind())v.kit.wind();
                v.changeBody(CameraKit.Body.INSTANT);v.kit.reload();paperBefore=v.kit.remaining();tap(GLFW_KEY_SPACE);
            }
            case 472 -> {
                require(v.kit.remaining()==paperBefore-1,"instant");v.changeBody(CameraKit.Body.FILM);
                report("resume film remaining "+v.kit.remaining()+" expected <= "+filmBefore);
                require(v.kit.remaining()<=filmBefore,"resume film");
                mod(GLFW_KEY_O,GLFW_MOD_CONTROL);v.folders.type("SmokeArchive");tap(GLFW_KEY_ENTER);
                require(MediaFolders.name().equals("SmokeArchive"),"switch project");
                if(v.kit.needsWind())v.kit.wind();tap(GLFW_KEY_SPACE);
            }
            case 482 -> {
                if(Capture.busy() || v.kit.remaining()>=filmBefore-1){t--;return;}
                report("second film remaining "+v.kit.remaining());PhotoWriter.rewind();
            }
            case 490 -> {
                require(!v.kit.locked() && v.kit.remaining()==0 && Capture.status.contains("整卷完成"),"sealed roll: "+Capture.status);
                report("film + instant OK");v.changeBody(CameraKit.Body.DIGITAL);v.onClose();
            }
            case 496 -> {report("done");mc.stop();}
        }
    }
    private static void checkGlass(LensSpec... lenses){
        v.equipment.show(1);v.equipment.choose(v,51);
        for(int i=0;i<lenses.length;i++){
            v.equipment.choose(v,i);
            require(v.kit.lens==lenses[i] && v.session.af.manual() && v.mm()==lenses[i].min,"film lens "+lenses[i]);
            v.apertureItem().commit().accept(java.util.Arrays.binarySearch(CameraSession.STOPS,lenses[i].open));
            require(v.aperture()==lenses[i].open,"film iris "+lenses[i]);
        }
        v.equipment.choose(v,20);
    }
}
