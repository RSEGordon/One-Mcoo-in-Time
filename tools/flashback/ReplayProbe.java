package dev.mcoo.time.flashback;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.combo_options.*;
import com.moulberry.flashback.exporting.*;
import com.moulberry.flashback.keyframe.KeyframeRegistry;
import com.moulberry.flashback.keyframe.impl.CameraKeyframe;
import com.moulberry.flashback.keyframe.types.CameraKeyframeType;
import com.moulberry.flashback.keyframe.interpolation.InterpolationType;
import com.moulberry.flashback.record.ReplayExporter;
import com.moulberry.flashback.state.*;
import dev.mcoo.time.*;
import net.minecraft.client.Minecraft;
import java.nio.file.*;
import static dev.mcoo.time.flashback.McooFlashbackKeyframeType.INSTANCE;

public final class ReplayProbe {
    private static int tick;
    private static Path recording,frames,defocus;
    private static final McooCameraState start=new McooCameraState("STANDARD",24,2.8,3,1./125,-1);
    private static final McooCameraState end=new McooCameraState("STANDARD",70,8,40,1./60,1);
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    // Average the red channel over the uniform left rim. A clipped silhouette has one large
    // step even when the texture inside the lamp is blurred. A true near layer reaches the wall.
    private static double red(java.awt.image.BufferedImage image,int x){
        double sum=0;
        for(int y=440;y<515;y++)sum+=(image.getRGB(x,y)>>16)&255;
        return sum/75;
    }
    private static double step(java.awt.image.BufferedImage image){
        double peak=0;
        for(int x=427;x<478;x++)peak=Math.max(peak,Math.abs(red(image,x+1)-red(image,x)));
        return peak;
    }
    private static java.awt.image.BufferedImage filterFrame(int i)throws Exception{
        return javax.imageio.ImageIO.read(defocus.resolve(String.format(java.util.Locale.ROOT,"focus_%04d.png",i)).toFile());
    }
    private static void verifyGlass()throws Exception{
        var neutral=filterFrame(5);var black=filterFrame(6);var white=filterFrame(7);var mono=filterFrame(8);
        int b=0,w=0;
        for(int y=0;y<720;y+=5)for(int x=0;x<1280;x+=5){
            int sample=mono.getRGB(x,y);
            check((sample&255)==(sample>>8&255) && (sample&255)==(sample>>16&255),"monochrome recipe");
            if(black.getRGB(x,y)!=neutral.getRGB(x,y))b++;
            if(white.getRGB(x,y)!=black.getRGB(x,y))w++;
        }
        check(b>1000 && w>1000,"diffusion filters");
        var bare=filterFrame(9);
        for(int i=10;i<=12;i++){
            var star=filterFrame(i);int brighter=0;
            for(int y=290;y<430;y++)for(int x=570;x<710;x++)if((star.getRGB(x,y)>>16&255)-(bare.getRGB(x,y)>>16&255)>15)brighter++;
            System.out.println("STABLE "+(i*2-16)+" spikes: "+brighter+" brighter pixels");
            if(!Capture.shaders())check(brighter>100,"missing cross screen");
        }
    }
    private static void verifyForeground()throws Exception{
        var wide=javax.imageio.ImageIO.read(defocus.resolve("focus_0002.png").toFile());
        var stopped=javax.imageio.ImageIO.read(defocus.resolve("focus_0003.png").toFile());
        var focused=javax.imageio.ImageIO.read(defocus.resolve("focus_0004.png").toFile());
        check(wide.getWidth()==1280 && wide.getHeight()==720,"foreground resize");
        System.out.println("STABLE silhouette step F1.8="+step(wide)+" F16="+step(stopped)+" focused="+step(focused));
        if(Capture.shaders())return; // Iris packs can change contrast and add their own bloom.
        check(red(wide,444)>red(wide,418)+5,"foreground did not extend outside silhouette");
        check(step(wide)<step(stopped)*.5 && step(stopped)<step(focused) && step(focused)>40,"aperture/focus response");
        check(Math.abs(red(wide,972)-red(wide,971))>70,"in-focus pillar edge lost");
    }
    static void keys(EditorState state){
        LensPanel.put(state,0,start);LensPanel.put(state,20,end);
        long stamp=state.acquireWrite();
        try{state.getCurrentScene(stamp).keyframeTracks.getFirst().keyframesByTick.values().forEach(k->k.interpolationType(InterpolationType.LINEAR));}
        finally{state.release(stamp);}
    }
    private static void test(Path dir) throws Exception {
        MonitorProbe.test(dir);
        var legacy=new com.google.gson.Gson().fromJson("""
            {"lensId":"STANDARD","focalLength":35,"aperture":4,"focusDistance":9,"shutterSpeed":0.008,"exposureCompensation":0.5}
            """,McooCameraState.class);
        check(legacy.af().equals(ReplayFocus.MANUAL) && legacy.exposure().equals(ReplayExposure.LEGACY),"1.1.5 compatibility");
        check(legacy.exposure().solve(legacy,60,-2).gainEv()==.5,"legacy exposure");
        check(KeyframeRegistry.getTypes().stream().filter(t->t.id().equals(INSTANCE.id())).count()==1,"registry");
        var state=new EditorState();keys(state);Path file=dir.resolve("omt-editor.json");state.save(file);
        var copy=EditorState.load(file).copy();
        long edit=copy.acquireWrite();
        try{
            var scene=copy.getCurrentScene(edit);scene.undo(s->{});
            check(scene.keyframeTracks.getFirst().keyframesByTick.size()==1,"undo");
            scene.redo(s->{});check(scene.keyframeTracks.getFirst().keyframesByTick.size()==2,"redo");
        }finally{copy.release(edit);}
        for(var mode:InterpolationType.values()){
            var stamp=copy.acquireWrite();
            try{copy.getCurrentScene(stamp).keyframeTracks.getFirst().keyframesByTick.values().forEach(k->k.interpolationType(mode));}
            finally{copy.release(stamp);}
            var sample=LensSampler.at(copy,10);
            check(sample!=null && Double.isFinite(sample.aperture()) && sample.focalLength()>=24 && sample.focalLength()<=70,"interpolation "+mode);
            if(mode==InterpolationType.LINEAR)check(Math.abs(sample.focalLength()-47)<.001,"midpoint");
            if(mode==InterpolationType.HOLD)check(sample.equals(start),"hold");
        }
        check(LensSampler.at(copy,25).equals(end),"last");
        var switches=new EditorState();keys(switches);
        var legacyWrite=switches.acquireWrite();
        try{PhotoKey.channels(switches.getCurrentScene(legacyWrite).keyframeTracks.getFirst(),false);}
        finally{switches.release(legacyWrite);}
        LensPanel.enable(switches,10,end,false);
        var switchPath=dir.resolve("omt-switch.json");switches.save(switchPath);
        var toggle=EditorState.load(switchPath).copy();
        for(var mode:InterpolationType.values()){
            var stamp=toggle.acquireWrite();
            try{toggle.getCurrentScene(stamp).keyframeTracks.getFirst().keyframesByTick.values().forEach(k->k.interpolationType(mode));}
            finally{toggle.release(stamp);}
            check(LensSampler.at(toggle,9.9f).equals(start) && LensSampler.at(toggle,10)==null && LensSampler.at(toggle,19.9f)==null && LensSampler.at(toggle,20).equals(end),"enable cut "+mode);
        }
        long history=toggle.acquireWrite();
        try{toggle.getCurrentScene(history).undo(s->{});}finally{toggle.release(history);}
        check(LensSampler.at(toggle,10)!=null,"undo enable cut");
        history=toggle.acquireWrite();
        try{toggle.getCurrentScene(history).redo(s->{});}finally{toggle.release(history);}
        check(LensSampler.at(toggle,10)==null && LensSampler.sample(toggle,10).value.equals(end),"redo and preserve lens");
        System.out.println("STABLE lens enable across interpolation modes, history and copy OK");
        long stamp=copy.acquireWrite();
        try{copy.getCurrentScene(stamp).keyframeTracks.getFirst().enabled=false;}finally{copy.release(stamp);}
        check(LensSampler.at(copy,10)==null,"disabled");
        System.out.println("STABLE Flashback registry, JSON, project copy, interpolation and disabled track OK");
        check(LensPanel.focus(state,5,2) && LensPanel.focus(state,15,10),"add focus track");
        long lock=state.acquireWrite();
        try{
            var scene=state.getCurrentScene(lock);
            check(scene.keyframeTracks.size()==2 && scene.keyframeTracks.getFirst().keyframesByTick.size()==2,"focus modified lens keys");
            scene.keyframeTracks.getLast().keyframesByTick.values().forEach(k->k.interpolationType(InterpolationType.LINEAR));
        }finally{state.release(lock);}
        state.save(file);var focused=EditorState.load(file).copy();
        var midpoint=LensSampler.at(focused,10);
        check(Math.abs(midpoint.focusDistance()-10./3)<1e-4 && midpoint.focalLength()==47 && midpoint.exposureCompensation()==0,"independent focus interpolation");
        check(LensSampler.at(focused,0).equals(start) && LensSampler.at(focused,20).equals(end.focused(10)),"focus boundaries");
        lock=focused.acquireWrite();
        try{focused.getCurrentScene(lock).keyframeTracks.getLast().enabled=false;}finally{focused.release(lock);}
        check(LensSampler.at(focused,10).focusDistance()==21.5,"restore lens focus");
        System.out.println("STABLE independent focus track, JSON, dioptres and fallback OK");
        var auto=new EditorState();
        var af=new ReplayFocus(ReplayFocus.Mode.CONTINUOUS,ReplayFocus.Area.SPOT,.3,.6);
        var a=McooCameraState.defaults().withAf(af);
        var b=a.withExposure(8,1./60,2,new ReplayExposure(ReplayExposure.Mode.M,true,1600,2,90));
        LensPanel.put(auto,0,a);
        for(var field:ExposureKeyframe.Field.values()){
            check(LensPanel.exposure(auto,0,field,a),"add "+field);
            check(LensPanel.exposure(auto,20,field,b),"write "+field);
        }
        lock=auto.acquireWrite();
        try{for(var track:auto.getCurrentScene(lock).keyframeTracks)track.keyframesByTick.values().forEach(k->k.interpolationType(InterpolationType.LINEAR));}
        finally{auto.release(lock);}
        auto.save(dir.resolve("omt-automatic.json"));
        var restored=EditorState.load(dir.resolve("omt-automatic.json")).copy();
        var mid=LensSampler.at(restored,10);
        check(mid.af().equals(af) && Math.abs(mid.aperture()-Math.sqrt(32))<.001 && mid.exposureCompensation()==1 &&
                Math.abs(mid.exposure().iso()-800)<.01 && mid.exposure().nd()==1 &&
                Math.abs(mid.exposure().angle()-Math.sqrt(90*180))<.001,"independent exposure "+mid);
        var held=LensSampler.at(restored,30);
        check(held.aperture()==8 && held.exposureCompensation()==2 && Math.abs(held.exposure().angle()-90)<.01,"last exposure "+held);
        for(var interpolation:InterpolationType.values()){
            lock=restored.acquireWrite();
            try{for(var track:restored.getCurrentScene(lock).keyframeTracks)track.keyframesByTick.values().forEach(k->k.interpolationType(interpolation));}
            finally{restored.release(lock);}
            var sample=LensSampler.at(restored,10);
            check(sample.af().equals(af) && sample.aperture()>=4 && sample.aperture()<=8 && sample.exposure().angle()>=89.99 && sample.exposure().angle()<=180.01,"exposure curve "+interpolation);
        }
        lock=restored.acquireWrite();
        try{for(var track:restored.getCurrentScene(lock).keyframeTracks)if(track.keyframeType!=INSTANCE)track.enabled=false;}
        finally{restored.release(lock);}
        check(LensSampler.at(restored,10).equals(a),"disabled controls restore original lens");
        LensPanel.lockFocus(restored,0,4);LensPanel.lockFocus(restored,20,20);
        check(LensSampler.at(restored,19).focusDistance()==4 && LensSampler.at(restored,20).focusDistance()==20,"AF-S hold");
        var black=new ReplayFilter(ReplayFilter.Kind.BLACK,0,2,4);
        var star=new ReplayFilter(ReplayFilter.Kind.STAR,2,3);
        check(LensPanel.filter(restored,5,black) && LensPanel.filter(restored,15,star) && LensPanel.filter(restored,25,ReplayFilter.NONE),"filter track");
        var fileWithGlass=dir.resolve("omt-filters.json");restored.save(fileWithGlass);
        var glass=EditorState.load(fileWithGlass).copy();
        check(LensSampler.sample(glass,4).filter.equals(ReplayFilter.NONE) && LensSampler.sample(glass,14.9f).filter.equals(black)
                && LensSampler.sample(glass,15).filter.equals(star) && LensSampler.sample(glass,26).filter.equals(ReplayFilter.NONE),"filter cut");
        check(LensSampler.at(glass,7).equals(LensSampler.at(restored,7)),"independent filter");
        lock=glass.acquireWrite();
        try{var scene=glass.getCurrentScene(lock);scene.undo(s->{});}finally{glass.release(lock);}
        check(LensSampler.sample(glass,26).filter.equals(star),"undo filter removal");
        lock=glass.acquireWrite();
        try{var scene=glass.getCurrentScene(lock);scene.redo(s->{});scene.keyframeTracks.getLast().enabled=false;}finally{glass.release(lock);}
        check(LensSampler.sample(glass,15).filter.equals(ReplayFilter.NONE),"disabled filter");
        System.out.println("STABLE filter JSON, copy, discrete swaps, history, disable OK");
        var wbState=new EditorState();
        var customWb=new ReplayWhiteBalance(ReplayWhiteBalance.Mode.CUSTOM,3800,-4);
        var awb=ReplayWhiteBalance.DEFAULT.preset(ReplayWhiteBalance.Mode.AWB);
        LensPanel.put(wbState,0,a);
        LensPanel.balance(wbState,0,customWb);
        LensPanel.balance(wbState,10,new ReplayWhiteBalance(ReplayWhiteBalance.Mode.CUSTOM,5800,4));
        LensPanel.balance(wbState,20,awb);
        var wbPath=dir.resolve("omt-whitebalance.json");wbState.save(wbPath);
        var copied=EditorState.load(wbPath).copy();
        check(LensSampler.at(copied,5).whiteBalance().kelvin()==4800 && LensSampler.at(copied,5).whiteBalance().tint()==0 && !LensSampler.at(copied,19).whiteBalance().automatic(),"WB transition");
        check(LensSampler.at(copied,0).whiteBalance().equals(customWb) && LensSampler.at(copied,20).whiteBalance().equals(awb),"WB JSON and copy");
        System.out.println("STABLE white balance JSON and copy OK");
        var night=new ReplayFilm("NIGHT",75,150);var silver=new ReplayFilm("TRIX",125,0);
        LensPanel.film(wbState,3,night);LensPanel.film(wbState,13,silver);LensPanel.film(wbState,16,ReplayFilm.OFF);
        var filmPath=dir.resolve("omt-film.json");wbState.save(filmPath);
        var films=EditorState.load(filmPath).copy();
        check(!LensSampler.sample(films,2).film.enabled() && LensSampler.sample(films,12.9f).film.equals(night)
                && LensSampler.sample(films,13).film.equals(silver) && !LensSampler.sample(films,17).film.enabled(),"film boundaries");
        check(LensSampler.at(films,5).equals(LensSampler.at(copied,5)),"film changed camera");
        lock=films.acquireWrite();
        try{films.getCurrentScene(lock).undo(s->{});}finally{films.release(lock);}
        check(LensSampler.sample(films,17).film.equals(silver),"film undo");
        lock=films.acquireWrite();
        try{var scene=films.getCurrentScene(lock);scene.redo(s->{});scene.keyframeTracks.getLast().enabled=false;}finally{films.release(lock);}
        check(!LensSampler.sample(films,13).film.enabled(),"disable film");
        System.out.println("STABLE film hold, copy, undo and disable OK");
        System.out.println("STABLE 1.1.5 fallback, AF, independent exposure keys, copy and interpolation OK");
    }
    public static void tick(Minecraft mc)throws Exception{
        if(tick>=145 && !Flashback.isInReplay())return;
        if(Flashback.isExporting())return;
        var root=mc.gameDirectory.toPath().toAbsolutePath().normalize();
        switch(++tick){
            case 30 -> {
                test(root);ChannelProbe.test(root);
                if(Boolean.getBoolean("mcoo.logChart"))Class.forName("dev.mcoo.time.LogChart").getMethod("run",Path.class).invoke(null,root);
            }
            case 45 -> {
                var server=mc.getSingleplayerServer();server.execute(()->{
                    var src=server.getPlayerList().getPlayers().getFirst().createCommandSourceStack();
                    server.getCommands().performPrefixedCommand(src,"tp @s 1700.5 270 214.5 0 0");
                    server.getCommands().performPrefixedCommand(src,"fill 1695 268 213 1705 275 220 air");
                    server.getCommands().performPrefixedCommand(src,"fill 1699 270 227 1701 272 227 sea_lantern");
                    server.getCommands().performPrefixedCommand(src,"fill 1697 268 227 1697 274 227 red_concrete");
                    // Separate optical bench: near lantern against an in-focus wall with contrast markers.
                    for(var cmd:new String[]{"fill 1711 268 214 1719 275 227 air","fill 1711 268 228 1719 275 228 gray_concrete",
                            "fill 1713 268 228 1713 275 228 quartz_pillar","fill 1717 268 228 1717 275 228 brick_wall",
                            "setblock 1715 270 217 polished_deepslate","setblock 1715 271 217 lantern",
                            "fill 1706 258 261 1748 286 261 black_concrete","setblock 1727 270 254 black_concrete","setblock 1727 271 254 lantern"})
                        server.getCommands().performPrefixedCommand(src,cmd);
                    server.getCommands().performPrefixedCommand(src,"time set midnight");
                    // A close flower and rows of small distant lamps for optical/film tests.
                    for(String line:new String[]{"fill 1697 299 213 1703 304 220 air","setblock 1700 300 217 grass_block",
                            "setblock 1700 301 217 poppy","setblock 1701 301 216 light[level=13]",
                            "fill 1688 294 257 1712 310 257 black_concrete"})server.getCommands().performPrefixedCommand(src,line);
                    for(int x=-9;x<=9;x+=2)for(int y=297;y<=305;y+=2){
                        String pos=(1700+x)+" "+y+" "+(250+Math.floorMod(5*x+y,6));
                        server.getCommands().performPrefixedCommand(src,"setblock "+(1700+x)+" "+(y-1)+" "+(250+Math.floorMod(5*x+y,6))+" black_concrete");
                        server.getCommands().performPrefixedCommand(src,"setblock "+pos+" "+((x+y)%3==0?"soul_lantern":"lantern"));
                    }
                });
            }
            case 80 -> {Flashback.startRecordingReplay();check(Flashback.RECORDER!=null,"start replay "+Flashback.getRecordingIncompatibleMods());}
            case 135 -> {
                var recorder=Flashback.RECORDER;Flashback.RECORDER=null;recorder.endTickWithContext(true);
                recording=root.resolve("probe-"+System.currentTimeMillis()+".zip");
                ReplayExporter.export(recorder.finish(),recording,"OMT lab");check(Files.isRegularFile(recording),"recording");
                System.out.println("STABLE replay created");
            }
            case 145 -> Flashback.openReplayWorld(recording);
            case 180 -> {
                var state=EditorStateManager.getCurrent();check(state!=null,"editor");keys(state);
                int revision=state.modCount;
                var snapshot=LensSampler.at(state,10);
                boolean wasOpen=LensWindow.open();
                try{
                    LensWindow.setOpen(!wasOpen);
                    check(LensWindow.open()!=wasOpen,"lens window toggle");
                    LensWindow.setOpen(!wasOpen);
                    check(LensWindow.open()!=wasOpen,"lens window idempotence");
                }finally{LensWindow.setOpen(wasOpen);}
                check(state.modCount==revision && snapshot.equals(LensSampler.at(state,10)),"window altered authored lens");
                System.out.println("STABLE lens window toggle preserves project and sample");
                // Flashback draws the path wireframe into vanilla depth, exactly across the test target.
                state.replayVisuals.cameraPath=false;
                var af=new ReplayFocus(ReplayFocus.Mode.CONTINUOUS,ReplayFocus.Area.CENTER,.5,.5);
                LensPanel.put(state,0,start.withExposure(2.8,1./60,-1,ReplayExposure.DEFAULT).withAf(af));
                LensPanel.put(state,20,end.withExposure(8,1./60,1,ReplayExposure.DEFAULT).withAf(af));
                LensPanel.focus(state,0,3);LensPanel.focus(state,20,12);
                LensPanel.balance(state,0,ReplayWhiteBalance.DEFAULT.preset(ReplayWhiteBalance.Mode.AWB));
                LensPanel.balance(state,15,new ReplayWhiteBalance(ReplayWhiteBalance.Mode.CUSTOM,3800,3));
                LensPanel.film(state,0,new ReplayFilm("GOLD",100,100));
                LensPanel.film(state,8,new ReplayFilm("TRIX",100,100));
                LensPanel.film(state,14,ReplayFilm.OFF);
                long stamp=state.acquireWrite();
                try{
                    var camera=new KeyframeTrack(CameraKeyframeType.INSTANCE);
                    for(int tick:new int[]{0,25})camera.keyframesByTick.put(tick,new CameraKeyframe(new org.joml.Vector3d(1700.5,270,214.5+tick*.2),0,0,0));
                    state.getCurrentScene(stamp).keyframeTracks.add(camera);
                }finally{state.release(stamp);}
                var server=Flashback.getReplayServer();server.replayPaused=true;server.goToReplayTick(10);
            }
            case 201,205 -> {
                // Move clear of the recorded player's head, which can occlude vanilla depth at spawn.
                mc.player.setPos(1700.5,270,216.5);mc.player.setYRot(0);mc.player.setXRot(0);
            }
            case 215 -> {
                var s=McooReplayState.current();check(s!=null,"active sampling");
                System.out.println("STABLE replay "+s+" FOV="+mc.gameRenderer.mainCamera().getFov());
                check(Math.abs(s.focalLength()-47)<.01,"replay midpoint");
                var r=McooReplayState.reading();
                System.out.println("STABLE live AF "+McooReplayState.distance()+" linear="+McooReplayState.sceneLinear()+" "+r);
                check(s.whiteBalance().automatic() && McooReplayState.kelvin()>=3200 && McooReplayState.kelvin()<=7500,"live AWB");
                check(McooReplayState.film().stockId().equals("TRIX"),"preview stock");
                System.out.println("STABLE live AWB "+McooReplayState.kelvin());
                check(r!=null && Math.abs(r.seconds()*r.fps()-.5)<1e-5 && Math.abs(McooReplayState.distance()-10.5)<.1,"meter and AF-C");
                check(Math.abs(mc.gameRenderer.mainCamera().getFov()-s.verticalFov(16./9))<.1,"FOV");
                check(Viewfinder.active()==null,"camera UI opened");
                System.out.println("STABLE replay camera "+mc.gameRenderer.mainCamera().position());
                net.minecraft.client.Screenshot.grab(mc.gameDirectory,"replay114.png",mc.gameRenderer.mainRenderTarget(),1,c->{});
                var state=EditorStateManager.getCurrent();
                var still=LensSampler.screenshot(state);
                check(still!=null && still.camera().equals(s) && still.film().equals(McooReplayState.film())
                        && still.filter().equals(McooReplayState.filter()) && still.fps()==r.fps(),"screenshot preview snapshot");
                long stamp=state.acquireWrite();
                try{check(state.getCurrentScene(stamp).keyframeTracks.getFirst().enabled,"track active");}finally{state.release(stamp);}
                LensPanel.enable(state,10,LensSampler.sample(state,10).value,false);
                check(LensSampler.screenshot(state)==null && still.camera().equals(s),"disabled lens or mutable screenshot");
            }
            case 222 -> {
                check(McooReplayState.current()==null && Math.abs(mc.gameRenderer.mainCamera().getFov()-24.34)>1,"FOV restored");
                var state=EditorStateManager.getCurrent();long stamp=state.acquireWrite();
                try{state.getCurrentScene(stamp).undo(s->{});}finally{state.release(stamp);}
            }
            case 230 -> {
                frames=Files.createTempDirectory(root,"probe-frames-");
                var settings=new ExportSettings("OMT lab",EditorStateManager.getCurrent().copy(),mc.player.position(),0,0,640,360,0,20,
                        ExportProjection.PERSPECTIVE,1,10,false,false,VideoContainer.PNG_SEQUENCE,VideoCodec.PNG,"png",0,false,false,true,false,null,frames,"frame_%04d");
                LogExport.bind(settings,0);
                Flashback.EXPORT_JOB=new ExportJob(settings);
            }
            case 260 -> {
                LinearProbe.verifyExport();
                try(var list=Files.list(frames)){
                    var files=list.filter(p->p.toString().endsWith(".png")).sorted().toList();check(files.size()==10,"PNG export");
                    var first=javax.imageio.ImageIO.read(files.getFirst().toFile());var last=javax.imageio.ImageIO.read(files.getLast().toFile());
                    check(first.getWidth()==640 && first.getHeight()==360,"output shape");
                    int changes=0;for(int y=0;y<360;y++)for(int x=0;x<640;x++)if(first.getRGB(x,y)!=last.getRGB(x,y))changes++;
                    check(changes>1000,"unchanged output");
                    var mono=javax.imageio.ImageIO.read(files.get(5).toFile());
                    check(chroma(first)>1 && chroma(mono)<.1 && chroma(last)>1,"film cut or bypass");
                    System.out.println("STABLE film chroma "+chroma(first)+" -> "+chroma(mono)+" -> "+chroma(last));
                }
                System.out.println("STABLE export "+frames.getFileName());
                System.out.println("STABLE SLog3 "+ReplayLog.status());
                check(Files.exists(frames.resolve("OneMcoo_SLog3_SGamut3Cine.mov"))==ReplayLog.available(),"SLog3 export or fallback");
                var bench=EditorStateManager.getCurrent().copy();long stamp=bench.acquireWrite();
                try{
                    var tracks=bench.getCurrentScene(stamp).keyframeTracks;tracks.clear();
                    var camera=new KeyframeTrack(CameraKeyframeType.INSTANCE);
                    for(int i:new int[]{0,32}){
                        var k=new CameraKeyframe(new org.joml.Vector3d(i==0?1715.5:1727.5,269.7,214.3),0,0,0);
                        k.interpolationType(InterpolationType.HOLD);camera.keyframesByTick.put(i,k);
                    }
                    tracks.add(camera);
                }finally{bench.release(stamp);}
                for(int i:new int[]{0,6,12})LensPanel.put(bench,i,new McooCameraState("PRIME",85,i==6?16:1.8,i==12?3.0:13.7,1./60,0));
                LensPanel.put(bench,32,new McooCameraState("STANDARD",24,4,40,1./60,0));
                stamp=bench.acquireWrite();
                try{bench.getCurrentScene(stamp).keyframeTracks.getLast().keyframesByTick.values().forEach(k->k.interpolationType(InterpolationType.HOLD));}
                finally{bench.release(stamp);}
                LensPanel.filter(bench,20,new ReplayFilter(ReplayFilter.Kind.BLACK,3,2));
                LensPanel.filter(bench,24,new ReplayFilter(ReplayFilter.Kind.WHITE,3,2));
                LensPanel.filter(bench,28,ReplayFilter.NONE.withPreset(5));
                LensPanel.filter(bench,32,ReplayFilter.NONE);
                for(int i=0;i<3;i++)LensPanel.filter(bench,36+i*4,new ReplayFilter(ReplayFilter.Kind.STAR,i,2));
                LensPanel.filter(bench,48,ReplayFilter.NONE);
                defocus=Files.createTempDirectory(root,"foreground-");
                var settings=new ExportSettings("OMT foreground",bench,mc.player.position(),0,0,1280,720,0,52,
                        ExportProjection.PERSPECTIVE,1,5,false,false,VideoContainer.PNG_SEQUENCE,VideoCodec.PNG,"png",0,false,false,true,false,null,defocus,"focus_%04d");
                if(ReplayLog.available())LogExport.bind(settings,4);
                Flashback.EXPORT_JOB=new ExportJob(settings);
            }
            case 295 -> {
                System.out.println("STABLE foreground "+defocus.getFileName());
                verifyForeground();
                verifyGlass();
                if(ReplayLog.available())check(Files.exists(defocus.resolve("OneMcoo_LogC4.mov")),"LogC4 export");
                if(ReplayLog.available() && VideoCodec.H264.getEncoders().length>0){
                    var encoders=java.util.Arrays.asList(VideoCodec.H264.getEncoders());
                    String encoder=encoders.contains("libx264")?"libx264":encoders.getFirst();
                    System.out.println("STABLE audio export "+encoder);
                    var settings=new ExportSettings("OMT audio",EditorStateManager.getCurrent().copy(),mc.player.position(),0,0,640,360,0,20,
                            ExportProjection.PERSPECTIVE,1,24000./1001,false,false,VideoContainer.MP4,VideoCodec.H264,encoder,0,false,true,true,true,AudioCodec.AAC,frames.resolve("sound.mp4"),"frame_%04d");
                    LogExport.bind(settings,21);Flashback.EXPORT_JOB=new ExportJob(settings);
                }
            }
            case 330 -> {
                if(ReplayLog.available() && VideoCodec.H264.getEncoders().length>0){
                    check(Files.isRegularFile(frames.resolve("sound.mp4")) && Files.isRegularFile(frames.resolve("sound_SLog3Wide.mov")),"SSAA sound export "+ReplayLog.status());
                    System.out.println("STABLE audio export and SLog3 wide OK");
                }
                if(VideoCodec.H264.getEncoders().length>0){
                    var film=EditorStateManager.getCurrent().copy();long stamp=film.acquireWrite();
                    try{
                        var tracks=film.getCurrentScene(stamp).keyframeTracks;tracks.clear();
                        var camera=new KeyframeTrack(CameraKeyframeType.INSTANCE);
                        for(int i:new int[]{0,50})camera.keyframesByTick.put(i,new CameraKeyframe(new org.joml.Vector3d(1700.57,299.8,213.9),0,0,0));
                        tracks.add(camera);
                    }finally{film.release(stamp);}
                    LensPanel.put(film,0,new McooCameraState("BRASS85",85,2,3.6,1./60,0));
                    LensPanel.put(film,27,new McooCameraState("BUBBLE",100,2.8,3.6,1./60,0));
                    LensPanel.film(film,0,new ReplayFilm("PORTRA",100,100));
                    LensPanel.film(film,13,new ReplayFilm("NIGHT",100,100));
                    LensPanel.film(film,27,new ReplayFilm("TRIX",150,100));
                    LensPanel.film(film,40,new ReplayFilm("VELVIA",100,100));
                    var encoders=java.util.Arrays.asList(VideoCodec.H264.getEncoders());
                    var settings=new ExportSettings("OMT film",film,mc.player.position(),0,0,1280,720,0,50,
                            ExportProjection.PERSPECTIVE,1,24,false,false,VideoContainer.MP4,VideoCodec.H264,
                            encoders.contains("libx264")?"libx264":encoders.getFirst(),24000000,false,false,true,false,null,frames.resolve("film.mp4"),"frame_%04d");
                    Flashback.EXPORT_JOB=new ExportJob(settings);
                }
            }
            case 360 -> {
                if(VideoCodec.H264.getEncoders().length>0)check(Files.size(frames.resolve("film.mp4"))>1000,"film MP4");
                System.out.println("STABLE done");mc.stop();
            }
        }
    }
    private static double chroma(java.awt.image.BufferedImage image){
        double sum=0;
        for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++){
            int rgb=image.getRGB(x,y);sum+=Math.abs((rgb>>16&255)-(rgb&255));
        }
        return sum/(image.getWidth()*image.getHeight());
    }
}
